const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const root = path.resolve(__dirname, '../../miniapp');

/** 每个测试都有独立的微信存储与模块上下文，禁止真实网络请求。 */
function runtime(config = {}) {
  const storage = new Map([
    ['token', 'old-token'],
    ['user', { id: 1 }]
  ]);
  const requests = [];
  const wx = {
    getStorageSync: (key) => storage.get(key),
    setStorageSync: (key, value) => storage.set(key, value),
    removeStorageSync: (key) => storage.delete(key),
    request: (options) => requests.push(options),
    uploadFile: (options) => requests.push(options)
  };
  const cache = new Map();
  function load(relative) {
    const file = path.resolve(root, relative);
    if (file === path.join(root, 'config.js'))
      return Object.assign({ BASE_URL: 'https://test.invalid', DEV_MODE: true }, config);
    if (cache.has(file)) return cache.get(file).exports;
    const module = { exports: {} };
    cache.set(file, module);
    vm.runInNewContext(
      fs.readFileSync(file, 'utf8'),
      {
        module,
        wx,
        console,
        require: (name) => load(path.relative(root, path.resolve(path.dirname(file), name + '.js')))
      },
      { filename: file }
    );
    return module.exports;
  }
  return { load, storage, requests };
}

test('请求解析统一响应，且携带正确身份', async () => {
  const r = runtime();
  const promise = r.load('utils/request.js').request({ url: '/api/users/me' });
  assert.equal(r.requests[0].header.Authorization, 'Bearer old-token');
  r.requests[0].success({ statusCode: 200, data: { code: 200, data: { id: 1 } } });
  assert.equal((await promise).id, 1);
});

test('旧请求的401不会清除新登录', async () => {
  const r = runtime();
  const promise = r.load('utils/request.js').request({ url: '/api/users/me' });
  r.storage.set('token', 'new-token');
  r.requests[0].success({ statusCode: 401, data: { message: '请先登录' } });
  await assert.rejects(promise, (error) => error.statusCode === 401);
  assert.equal(r.storage.get('token'), 'new-token');
});

test('有效的401清除失效身份', async () => {
  const r = runtime();
  const promise = r.load('utils/request.js').request({ url: '/api/users/me' });
  r.requests[0].success({ statusCode: 401, data: {} });
  await assert.rejects(promise);
  assert.equal(r.storage.has('token'), false);
  assert.equal(r.storage.has('user'), false);
});

test('网络故障不清除登录，也不重新发起微信登录', async () => {
  const r = runtime();
  const promise = r.load('utils/auth.js').ensureLogin();
  r.requests[0].fail({ errMsg: 'offline' });
  await assert.rejects(promise, (error) => error.statusCode === 0);
  assert.equal(r.storage.get('token'), 'old-token');
  assert.equal(r.requests.length, 1);
});

test('文件上传解析字符串响应，拒绝无效JSON', async () => {
  const r = runtime();
  const api = r.load('utils/dish.js');
  const upload = api.uploadDishImage(1, '/tmp/menu.png');
  assert.equal(r.requests[0].name, 'file');
  r.requests[0].success({ statusCode: 200, data: '{"code":200,"data":{"id":9}}' });
  assert.equal((await upload).id, 9);
  const ocr = api.recognizeDishText('/tmp/menu.png');
  assert.equal(r.requests[1].name, 'image');
  assert.equal(r.requests[1].timeout, 30000);
  r.requests[1].success({ statusCode: 200, data: '<html>' });
  await assert.rejects(ocr, (error) => error.message.includes('格式错误'));
});

test('生产版拒绝模拟登录，外部URL不能携带Token', async () => {
  const r = runtime({ DEV_MODE: false });
  await assert.rejects(r.load('utils/auth.js').mockMerchantLogin());
  await assert.rejects(r.load('utils/request.js').request({ url: '//untrusted.invalid' }));
  assert.equal(r.requests.length, 0);
});

test('OCR跨行中文成段，英文单词之间保留空格', () => {
  const ocr = runtime().load('utils/ocr.js');
  assert.equal(ocr.normalizeFillText('宫保鸡\n丁介绍'), '宫保鸡丁介绍');
  assert.equal(ocr.normalizeFillText('Kung\nPao Chicken'), 'Kung Pao Chicken');
});

test('OCR坐标截断到原图范围，缺失坐标保留为备用文本', () => {
  const ocr = runtime().load('utils/ocr.js');
  const blocks = ocr.normalizeBlocks(
    [
      { text: '川菜', x: 90, y: 10, width: 30, height: 20 },
      { text: '无坐标', x: null, y: 10, width: 20, height: 20 }
    ],
    { width: 100, height: 100 },
    [{ name: '川菜' }]
  );
  assert.equal(blocks[0].matchedCategoryIndex, 0);
  assert.match(blocks[0].overlayStyle, /width:10%/);
  assert.equal(blocks[1].hasBounds, false);
});

test('不同套餐搭配分开保存，相同搭配合并数量', () => {
  const cart = runtime().load('utils/cart.js');
  const dish = { id: 1, name: '套餐' };
  const selection = { price: 25, selections: [{ groupId: 1, optionId: 11 }] };
  cart.addPackage(dish, selection);
  cart.addPackage(dish, selection);
  const result = cart.addPackage(dish, { price: 30, selections: [{ groupId: 1, optionId: 12 }] });
  assert.equal(result.items.length, 2);
  assert.equal(result.totalCount, 3);
  assert.equal(result.totalPrice, '80.00');
});

test('分类名称按显示宽度处理，保留合法换行', () => {
  const names = runtime().load('utils/category-name.js');
  assert.equal(names.measureWidth('川菜AB'), 6);
  assert.equal(names.hasValidManualLines('川菜\n饮品'), true);
  assert.equal(names.hasValidManualLines('川菜\n'), false);
});

test('商家身份检查只接受商家，拒绝顾客与平台管理员', async () => {
  const r = runtime();
  const auth = r.load('utils/auth.js');
  const denied = auth.getMerchantUser();
  r.requests[0].success({ statusCode: 200, data: { code: 200, data: { id: 1, role: 0 } } });
  await assert.rejects(denied, (error) => error.statusCode === 403);
  const allowed = auth.getMerchantUser();
  r.requests[1].success({ statusCode: 200, data: { code: 200, data: { id: 1, role: 1, restaurantId: 1 } } });
  assert.equal((await allowed).role, 1);
  const adminDenied = auth.getMerchantUser();
  r.requests[2].success({ statusCode: 200, data: { code: 200, data: { id: 15, role: 2 } } });
  await assert.rejects(adminDenied, (error) => error.statusCode === 403);
});

test('三种角色分别进入独立首页，管理员跳转不经过商家工作台', async () => {
  const routes = [];
  const mod = { exports: {} };
  vm.runInNewContext(fs.readFileSync(path.join(root, 'utils/role-router.js'), 'utf8'), {
    module: mod,
    require: () => ({ log() {}, error() {}, pending() { return null; } }),
    wx: {
      reLaunch(options) {
        routes.push(options.url);
        options.success();
      },
      switchTab(options) {
        routes.push(options.url);
        options.success();
      }
    }
  });
  const router = mod.exports;
  for (const role of [0, 1, 2]) await router.routeByUser({ id: 15, role });
  assert.deepEqual(routes, [
    '/pages/menu/index',
    '/pages/merchant-home/index',
    '/pages/admin-home/index'
  ]);
  assert.equal(router.getHomeUrl({ role: 999 }), '');
});
