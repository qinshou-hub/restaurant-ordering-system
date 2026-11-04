const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const root = path.resolve(__dirname, '../../miniapp');

function pageRuntime(api, options = {}) {
  let page;
  const removed = [];
  const wx = options.wx || {};
  vm.runInNewContext(
    fs.readFileSync(path.join(root, 'pages/merchant-order-report/index.js'), 'utf8'),
    {
      require: (name) =>
        name.endsWith('/auth')
          ? { getMerchantUser: options.auth || (() => Promise.resolve({ role: 1 })) }
          : name.endsWith('/request')
            ? {
                removeTemporaryFile(file) {
                  if (file) removed.push(file);
                }
              }
            : Object.assign({ filters: (values) => Object.assign({}, values) }, api),
      Page: (definition) => {
        page = definition;
      },
      wx
    }
  );
  page.setData = (values) => Object.assign(page.data, values);
  return { page, removed };
}
const result = (id = 1) => ({
  items: [
    { id, statusName: '已完成', totalPrice: 25.5, createTime: '2026-10-22T12:00:00', items: [] }
  ],
  total: 21,
  page: 0,
  totalPages: 2
});

test('查询卡片预览两项，放大保留完整明细；关闭和修改筛选不触发导出或写订单', async () => {
  let exports = 0;
  const data = result(55);
  data.items[0].items = [1,2,3].map(id => ({ id, dishName: '菜品' + id, quantity: 2, price: 5, subtotal: 10 }));
  const { page } = pageRuntime({ search: () => Promise.resolve(data), exportFile: () => { exports++; } });
  await page.onShow();
  assert.equal(page.data.items[0].compactItems.length, 2);
  assert.equal(page.data.items[0].totalQuantity, 6);
  assert.equal(page.data.items[0].shortTime, '10-22 12:00');
  const filters = JSON.stringify(page._filters);
  page.viewFullOrder({ currentTarget: { dataset: { id: 55 } } });
  assert.equal(page.data.detailOrder.items.length, 3);
  assert.equal(page.data.detailOrder.items[0].subtotalText, '10.00');
  page.closeFullOrder();
  assert.equal(page.data.detailOrder, null);
  assert.equal(JSON.stringify(page._filters), filters);
  assert.equal(page.data.canExport, true);
  page.viewFullOrder({ currentTarget: { dataset: { id: 55 } } });
  page.onField({ currentTarget: { dataset: { field: 'code' } }, detail: { value: 'T001' } });
  assert.equal(page.data.detailOrder, null);
  assert.equal(exports, 0);
});

test('没有商家权限时不请求报表或导出', async () => {
  let calls = 0;
  const { page } = pageRuntime(
    {
      search() {
        calls++;
      }
    },
    { auth: () => Promise.reject({ message: '无商家权限' }) }
  );
  await page.onShow();
  assert.equal(page.data.ready, false);
  assert.equal(page.data.error, '无商家权限');
  assert.equal(calls, 0);
});

test('页面显示金额和北京时间，修改条件后必须重查，旧结果不能被导出', async () => {
  const { page } = pageRuntime({ search: () => Promise.resolve(result()) });
  await page.onShow();
  assert.equal(page.data.items[0].amountText, '25.50');
  assert.equal(page.data.items[0].timeText, '2026-10-22 12:00:00');
  assert.equal(page.data.canExport, true);
  page.onField({ currentTarget: { dataset: { field: 'code' } }, detail: { value: 'T002' } });
  assert.equal(page.data.canExport, false);
  assert.equal(page.data.items.length, 0);
  assert.equal(page.data.totalPages, 0);
});

test('修改输入时使仍在途的旧查询失效', async () => {
  let resolve;
  const { page } = pageRuntime({
    search: () =>
      new Promise((done) => {
        resolve = done;
      })
  });
  page.data.ready = true;
  page._filters = {};
  const loading = page.load(0);
  page.onStatus({ detail: { value: '1' } });
  resolve(result());
  await loading;
  assert.equal(page.data.canExport, false);
  assert.equal(page.data.items.length, 0);
  assert.equal(page.data.loading, false);
});

test('导出使用已提交的全部匹配条件，不传当前页或屏幕订单ID', async () => {
  let exported;
  const opened = [];
  const { page } = pageRuntime(
    {
      search: () => Promise.resolve(result()),
      exportFile: (criteria) => {
        exported = criteria;
        return Promise.resolve({ filePath: '/tmp/orders.xlsx', fileName: '订单导出_测试.xlsx' });
      }
    },
    {
      wx: {
        openDocument(options) {
          opened.push(options);
        }
      }
    }
  );
  page.data.statusIndex = 1;
  page.data.typeIndex = 1;
  page.data.code = 'A01';
  await page.onShow();
  page.data.page = 1;
  await page.exportOrders();
  assert.equal(exported.status, 0);
  assert.equal(exported.orderType, 0);
  assert.equal(exported.code, 'A01');
  assert.equal(exported.page, undefined);
  assert.equal(exported.items, undefined);
  assert.equal(opened[0].fileType, 'xlsx');
  assert.equal(page.data.hasFile, true);
  assert.equal(page.data.exporting, false);
});

test('离开页面后到达的下载会清理文件而不会弹出文件预览', async () => {
  let resolve;
  const { page, removed } = pageRuntime({
    exportFile: () =>
      new Promise((done) => {
        resolve = done;
      })
  });
  page.data.ready = true;
  page.data.canExport = true;
  page._filters = {};
  const download = page.exportOrders();
  page.onUnload();
  resolve({ filePath: '/tmp/late.xlsx', fileName: '订单导出_测试.xlsx' });
  await download;
  assert.deepEqual(removed, ['/tmp/late.xlsx']);
  assert.equal(page.data.hasFile, false);
});

test('预览API不可用时保留导出文件并给出发送说明，下载失败保留错误', async () => {
  const { page } = pageRuntime({
    exportFile: () =>
      Promise.resolve({ filePath: '/tmp/valid.xlsx', fileName: '订单导出_测试.xlsx' })
  });
  page.data.ready = true;
  page.data.canExport = true;
  page._filters = {};
  await page.exportOrders();
  assert.equal(page.data.hasFile, true);
  assert.match(page.data.notice, /不能预览/);
  const failed = pageRuntime({
    exportFile: () => Promise.reject({ message: '没有符合条件的订单，无法导出' })
  }).page;
  failed.data.ready = true;
  failed.data.canExport = true;
  failed._filters = {};
  await failed.exportOrders();
  assert.match(failed.data.error, /没有符合条件/);
  assert.equal(failed.data.hasFile, false);
});

test('报表参数保留状态0、用餐方式0，按URL编码发送，非法ID和日期被拒绝', () => {
  const mod = { exports: {} };
  const calls = [];
  vm.runInNewContext(fs.readFileSync(path.join(root, 'utils/order-report.js'), 'utf8'), {
    module: mod,
    require: () => ({
      request(options) {
        calls.push(options);
      },
      download(options) {
        calls.push(options);
      }
    })
  });
  mod.exports.search({ status: 0, orderType: 0, code: 'A01&x=1' }, 0);
  assert.match(calls[0].url, /status=0/);
  assert.match(calls[0].url, /orderType=0/);
  assert.match(calls[0].url, /code=A01%26x%3D1/);
  assert.throws(() => mod.exports.filters({ orderId: '9007199254740993' }));
  assert.throws(() => mod.exports.filters({ orderId: '-1' }));
  assert.throws(() => mod.exports.filters({ from: '2026-10-23', to: '2026-10-22' }));
});

function downloadRuntime() {
  const requests = [];
  const storage = new Map([
    ['token', 'old-token'],
    ['user', { id: 1 }]
  ]);
  const removed = [];
  const mod = { exports: {} };
  vm.runInNewContext(fs.readFileSync(path.join(root, 'utils/request.js'), 'utf8'), {
    module: mod,
    require: (name) => name === './restaurant' ? {id:()=>1} : { BASE_URL: 'https://test.invalid' },
    wx: {
      getStorageSync: (key) => storage.get(key),
      removeStorageSync: (key) => storage.delete(key),
      downloadFile: (options) => requests.push(options),
      getFileSystemManager: () => ({
        readFileSync: () => JSON.stringify({ message: '请缩小查询范围' }),
        unlink: (options) => removed.push(options.filePath)
      })
    }
  });
  return { api: mod.exports, requests, storage, removed };
}
test('下载将Token放入请求头且拒绝外部URL；服务端JSON错误不会当成Excel', async () => {
  const r = downloadRuntime();
  await assert.rejects(r.api.download({ url: '//evil.invalid' }));
  assert.equal(r.requests.length, 0);
  const pending = r.api.download({ url: '/api/orders/manage/report/export' });
  assert.equal(r.requests[0].header.Authorization, 'Bearer old-token');
  assert.equal(r.requests[0].url.includes('old-token'), false);
  r.requests[0].success({ statusCode: 400, tempFilePath: '/tmp/error.json' });
  await assert.rejects(pending, (error) => error.message === '请缩小查询范围');
  assert.deepEqual(r.removed, ['/tmp/error.json']);
});
test('旧下载请求的401不能清除新登录状态', async () => {
  const r = downloadRuntime();
  const pending = r.api.download({ url: '/api/orders/manage/report/export' });
  r.storage.set('token', 'new-token');
  r.requests[0].success({ statusCode: 401, tempFilePath: '/tmp/error.json' });
  await assert.rejects(pending);
  assert.equal(r.storage.get('token'), 'new-token');
});

test('下载读取后端编码文件名，预览和发送不再使用固定名称', async () => {
  const mod = { exports: {} };
  let response, headersCallback;
  const name = '订单导出_全部日期_全部状态_全部方式_20261022-220530.xlsx';
  vm.runInNewContext(fs.readFileSync(path.join(root, 'utils/request.js'), 'utf8'), {
    module: mod,
    require: (name) => name === './restaurant' ? {id:()=>1} : { BASE_URL: 'https://test.invalid' },
    wx: {
      getStorageSync: () => 'token',
      downloadFile: (options) => {
        response = options;
        return {
          onHeadersReceived(callback) {
            headersCallback = callback;
          }
        };
      }
    }
  });
  const downloading = mod.exports.download({
    url: '/api/orders/manage/report/export',
    includeFileName: true
  });
  headersCallback({ header: { 'x-export-filename': encodeURIComponent(name) } });
  response.success({ statusCode: 200, tempFilePath: '/tmp/random.tmp' });
  const file = await downloading;
  assert.equal(file.fileName, name);
  const shown = [],
    sent = [];
  const { page } = pageRuntime(
    { exportFile: () => Promise.resolve({ filePath: '/cache/' + name, fileName: name }) },
    {
      wx: {
        openDocument(options) {
          shown.push(options);
        },
        shareFileMessage(options) {
          sent.push(options);
        }
      }
    }
  );
  page.data.ready = true;
  page.data.canExport = true;
  page._filters = {};
  await page.exportOrders();
  page.shareFile();
  assert.equal(page.data.fileName, name);
  assert.equal(sent[0].fileName, name);
  assert.equal(shown[0].filePath, '/cache/' + name);
});

function namedFileRuntime(name, copyFails = false) {
  const mod = { exports: {} },
    removed = [],
    copied = [];
  const file = { filePath: '/tmp/download.tmp', fileName: name };
  vm.runInNewContext(fs.readFileSync(path.join(root, 'utils/order-report.js'), 'utf8'), {
    module: mod,
    require: () => ({
      download: () => Promise.resolve(file),
      removeTemporaryFile: (path) => removed.push(path)
    }),
    wx: {
      env: { USER_DATA_PATH: '/private-cache' },
      getFileSystemManager: () => ({
        access(options) {
          options.fail();
        },
        mkdir(options) {
          options.success();
        },
        copyFile(options) {
          copied.push(options);
          if (copyFails) options.fail();
          else options.success();
        }
      })
    }
  });
  return { api: mod.exports, removed, copied };
}
test('下载临时文件复制为可读中文文件名，然后清理原临时文件', async () => {
  const name = '订单导出_20261001起_待支付_桌号点餐_20261022-220530.xlsx';
  const r = namedFileRuntime(name);
  const file = await r.api.exportFile({});
  assert.equal(file.fileName, name);
  assert.equal(file.filePath, '/private-cache/order-exports/' + name);
  assert.equal(r.copied[0].srcPath, '/tmp/download.tmp');
  assert.deepEqual(r.removed, ['/tmp/download.tmp']);
});
test('缺失文件名、恶意路径和复制失败都不保留未命名下载文件', async () => {
  for (const name of ['', '../订单导出_逃逸.xlsx', '订单导出_非法:name.xlsx']) {
    const r = namedFileRuntime(name);
    await assert.rejects(r.api.exportFile({}));
    assert.equal(r.copied.length, 0);
    assert.deepEqual(r.removed, ['/tmp/download.tmp']);
  }
  const r = namedFileRuntime('订单导出_测试.xlsx', true);
  await assert.rejects(r.api.exportFile({}), (error) => error.message.includes('存储空间'));
  assert.deepEqual(r.removed, ['/tmp/download.tmp']);
});
