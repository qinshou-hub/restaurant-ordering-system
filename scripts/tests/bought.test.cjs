const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const root = path.resolve(__dirname, '../../miniapp');

function runtime(request = () => Promise.resolve({})) {
  const storage = new Map([
    ['token', 'customer-token'],
    ['user', { id: 1, role: 0 }]
  ]);
  const calls = [],
    cache = new Map(),
    toasts = [];
  const wx = {
    getStorageSync: (key) => storage.get(key),
    setStorageSync: (key, value) => storage.set(key, value),
    removeStorageSync: (key) => storage.delete(key),
    getSystemInfoSync: () => ({ platform: 'devtools' }),
    showToast: (value) => toasts.push(value)
  };
  function load(relative) {
    const file = path.resolve(root, relative);
    if (file === path.join(root, 'config.js'))
      return { DEV_MODE: true, BASE_URL: 'https://test.invalid' };
    if (file === path.join(root, 'utils/logger.js')) return { log() {}, error() {}, warn() {} };
    if (file === path.join(root, 'utils/request.js'))
      return {
        request: (options) => {
          calls.push(options);
          return request(options);
        }
      };
    if (cache.has(file)) return cache.get(file).exports;
    const module = { exports: {} };
    cache.set(file, module);
    vm.runInNewContext(fs.readFileSync(file, 'utf8'), {
      module,
      wx,
      require: (name) => load(path.relative(root, path.resolve(path.dirname(file), name + '.js'))),
      setTimeout,
      clearTimeout
    });
    return module.exports;
  }
  function page() {
    let page;
    vm.runInNewContext(fs.readFileSync(path.join(root, 'pages/menu/index.js'), 'utf8'), {
      Page: (value) => {
        page = value;
      },
      wx,
      setTimeout,
      clearTimeout,
      require: (name) => load(path.relative(root, path.resolve(root, 'pages/menu', name + '.js')))
    });
    page.setData = (values, callback) => {
      Object.assign(page.data, values);
      if (callback) callback.call(page);
    };
    page.measureCategorySections = (callback) => {
      if (callback) callback();
    };
    return page;
  }
  return { load, page, storage, calls, toasts };
}
const normal = (quantity = 1, price = 12) => ({
  id: 1,
  name: '鸡丁',
  price,
  quantity,
  dishType: 'NORMAL',
  imageUrl: ''
});
function preview(price = 12) {
  return {
    orderId: 10,
    createTime: '2026-10-22T12:00:00',
    historicalTotal: 12,
    currentTotal: price,
    differences: price === 12 ? [] : ['鸡丁价格已变化'],
    items: [
      {
        itemId: 100,
        dishId: 1,
        historicalName: '鸡丁',
        name: '鸡丁',
        imageUrl: '',
        dishType: 'NORMAL',
        quantity: 1,
        historicalPrice: 12,
        price,
        available: true,
        reason: '',
        selections: []
      }
    ]
  };
}
const categories = () => [
  {
    id: 1,
    name: '川菜',
    dishes: [{ id: 1, name: '鸡丁', price: 12, dishType: 'NORMAL', imageUrl: '' }]
  }
];

test('买过虚拟分类固定在首位，商家分类数据不被修改，两处数量同步', async () => {
  const raw = categories();
  const r = runtime((options) =>
    Promise.resolve(
      options.url === '/api/categories/menu'
        ? raw
        : {
            latest: preview(),
            dishes: [
              { id: 1, name: '鸡丁', price: 12, available: true, boughtCount: 3, imageUrl: '' }
            ]
          }
    )
  );
  const page = r.page();
  await page.loadMenu();
  assert.equal(page.data.categories[0].id, -1);
  assert.equal(page.data.categories[0].name, '买过');
  assert.equal(page.data.categories[0].dishes[0].boughtCount, 3);
  assert.equal(raw.length, 1);
  page.addDish({ currentTarget: { dataset: { categoryIndex: 0, dishIndex: 0 } } });
  assert.equal(page.data.categories[0].dishes[0].quantity, 1);
  assert.equal(page.data.categories[1].dishes[0].quantity, 1);
  assert.equal(page.data.totalCount, 1);
});

test('购买历史请求失败不影响公开菜单，未登录不请求私有接口', async () => {
  const r = runtime((options) =>
    options.url === '/api/categories/menu'
      ? Promise.resolve(categories())
      : Promise.reject({ statusCode: 500 })
  );
  const page = r.page();
  await page.loadMenu();
  assert.equal(page.data.errorMessage, '');
  assert.equal(page.data.categories.length, 2);
  assert.match(page.data.categories[0].message, /暂不可用/);
  r.storage.delete('token');
  r.calls.length = 0;
  const history = await r.load('utils/bought.js').getHistory();
  assert.match(history.message, /登录后/);
  assert.equal(r.calls.length, 0);
});

test('弹出再来一单预览和取消都不改购物车，不发送创建订单请求', async () => {
  const r = runtime(() => Promise.resolve(preview()));
  const page = r.page();
  r.load('utils/cart.js').changeQuantity(normal(), 2);
  const before = JSON.stringify(r.storage.get('restaurantSharedCart'));
  await page.openLastReorder({ currentTarget: { dataset: { orderId: 10 } } });
  assert.ok(page.data.reorderPreview);
  assert.equal(JSON.stringify(r.storage.get('restaurantSharedCart')), before);
  page.cancelReorder();
  assert.equal(JSON.stringify(r.storage.get('restaurantSharedCart')), before);
  assert.ok(r.calls.every((call) => call.url.endsWith('/reorder-preview')));
});

test('确认前价格再次变化时必须重新确认，之后按新价原子合并而不清空原车', async () => {
  let count = 0;
  const r = runtime(() => Promise.resolve(++count === 1 ? preview() : preview(18)));
  const cart = r.load('utils/cart.js');
  cart.changeQuantity(normal(), 2);
  const page = r.page();
  page.data.categories = categories();
  await page.openLastReorder({ currentTarget: { dataset: { orderId: 10 } } });
  await page.confirmReorder();
  assert.equal(cart.getSummary().totalCount, 2);
  assert.match(page.data.reorderMessage, /重新核对/);
  await page.confirmReorder();
  assert.equal(cart.getSummary().totalCount, 3);
  assert.equal(cart.getSummary().totalPrice, '54.00');
  assert.equal(page.data.reorderPreview, null);
  assert.ok(r.calls.every((call) => call.url !== '/api/orders'));
});

test('离开页面或切换账号后，迟到的预览不能回填购物车', async () => {
  let resolve;
  const r = runtime(
    () =>
      new Promise((done) => {
        resolve = done;
      })
  );
  const page = r.page();
  const pending = page.openLastReorder({ currentTarget: { dataset: { orderId: 10 } } });
  page.onHide();
  resolve(preview());
  await pending;
  assert.equal(page.data.reorderPreview, null);
  assert.equal(r.load('utils/cart.js').getSummary().totalCount, 0);
  const next = page.openLastReorder({ currentTarget: { dataset: { orderId: 10 } } });
  r.storage.set('token', 'other-account-token');
  resolve(preview());
  await next;
  assert.equal(page.data.reorderPreview, null);
});

test('合并校验失败时整车保持原样，不能留下部分成功的菜品', () => {
  const r = runtime();
  const cart = r.load('utils/cart.js');
  cart.changeQuantity(normal(), 2);
  const before = JSON.stringify(r.storage.get('restaurantSharedCart'));
  assert.throws(() => cart.addReorder([normal(), normal(100)]));
  assert.equal(JSON.stringify(r.storage.get('restaurantSharedCart')), before);
  assert.throws(() => cart.addReorder([normal(98)]));
  assert.equal(JSON.stringify(r.storage.get('restaurantSharedCart')), before);
});

test('套餐按搭配分别合并，使用后端当前选项ID和价格并保留历史份数', () => {
  const r = runtime();
  const cart = r.load('utils/cart.js');
  const packageLine = (optionId, quantity) => ({
    id: 2,
    name: '套餐',
    price: 23,
    dishType: 'PACKAGE',
    quantity,
    packageSelections: [
      {
        groupId: 1,
        optionId,
        dishId: optionId,
        groupName: '主食',
        dishName: '鸡丁',
        quantity: 1,
        additionalPrice: 3
      }
    ]
  });
  cart.addReorder([packageLine(11, 2), packageLine(12, 1)]);
  cart.addReorder([packageLine(11, 3)]);
  const summary = cart.getSummary();
  assert.equal(summary.items.length, 2);
  assert.equal(summary.totalCount, 6);
  assert.equal(summary.totalPrice, '138.00');
});

test('登出和切换账号清理旧共享购物车，避免历史回填跨账号残留', async () => {
  const r = runtime(() => Promise.resolve({ token: 'new-token', user: { id: 2, role: 0 } }));
  const cart = r.load('utils/cart.js'),
    auth = r.load('utils/auth.js');
  cart.changeQuantity(normal(), 1);
  await auth.mockCustomerLogin();
  assert.equal(cart.getSummary().totalCount, 0);
  cart.changeQuantity(normal(), 1);
  auth.clearLogin();
  assert.equal(cart.getSummary().totalCount, 0);
});

test('买过但已下架的条目不能直接加购，切换账号时旧历史不会显示', async () => {
  let resolveHistory;
  const r = runtime((options) =>
    options.url === '/api/categories/menu'
      ? Promise.resolve(categories())
      : new Promise((resolve) => {
          resolveHistory = resolve;
        })
  );
  const page = r.page();
  const pending = page.loadMenu();
  r.storage.set('token', 'different-account-token');
  resolveHistory({
    latest: preview(),
    dishes: [{ id: 2, name: '另一个账号的旧菜品', price: 10, boughtCount: 1, available: false }]
  });
  await pending;
  assert.equal(page.data.categories[0].latest, null);
  assert.equal(page.data.categories[0].dishes.length, 0);
  const bought = r
    .load('utils/bought.js')
    .makeCategory(
      {
        enabled: true,
        dishes: [{ id: 2, name: '下架菜', price: 10, available: false, boughtCount: 1 }]
      },
      categories()
    );
  page.data.categories = [bought].concat(categories());
  page.addDish({ currentTarget: { dataset: { categoryIndex: 0, dishIndex: 0 } } });
  assert.equal(r.load('utils/cart.js').getSummary().totalCount, 0);
});
