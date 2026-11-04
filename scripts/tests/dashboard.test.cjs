const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

function pageRuntime(getSales, getUser = () => Promise.resolve({ role: 1 })) {
  let page;
  vm.runInNewContext(
    fs.readFileSync(
      path.resolve(__dirname, '../../miniapp/pages/merchant-dashboard/index.js'),
      'utf8'
    ),
    {
      require: (name) => (name.endsWith('/auth') ? { getMerchantUser: getUser } : { getSales }),
      Page: (definition) => {
        page = definition;
      },
      wx: { stopPullDownRefresh() {} }
    }
  );
  page.setData = (update) => Object.assign(page.data, update);
  return page;
}

function report(days, quantity = 0) {
  return {
    days,
    from: '2026-10-21T12:00:00',
    to: '2026-10-22T12:00:00',
    orderCount: quantity ? 1 : 0,
    quantity,
    salesAmount: 0.3,
    legacyItemCount: 0,
    dishes: quantity ? [{ id: 1, name: '测试菜品', quantity, salesAmount: 0.3 }] : [],
    categories: []
  };
}

test('看板格式化金额、份数排行与空列表', async () => {
  const page = pageRuntime(() => Promise.resolve(report(1, 3)));
  await page.loadReport();
  assert.equal(page.data.report.amountText, '0.30');
  assert.equal(page.data.report.averageText, '0.30');
  assert.equal(page.data.report.dishes[0].barStyle, 'width:100%');
  assert.equal(page.data.loading, false);
});

test('分类占比以分类总销量计算，无订单时均额不显示无效数字', async () => {
  const data = report(1);
  data.categories = [{ id: 1, name: '川菜', quantity: 3, salesAmount: 30 }, { id: 2, name: '粤菜', quantity: 1, salesAmount: 20 }];
  const page = pageRuntime(() => Promise.resolve(data));
  await page.loadReport();
  assert.equal(page.data.report.averageText, '—');
  assert.equal(page.data.report.categories[0].shareText, '75.0');
  assert.equal(page.data.report.categories[1].shareText, '25.0');
  page.toggleStatNotes();
  assert.equal(page.data.showStatNotes, true);
});

test('快速切换时间后，旧响应不能覆盖最新数据', async () => {
  const pending = [];
  const page = pageRuntime((days) => new Promise((resolve) => pending.push({ days, resolve })));
  const first = page.loadReport();
  await Promise.resolve();
  page.data.days = 7;
  const second = page.loadReport();
  await Promise.resolve();
  pending[1].resolve(report(7));
  await second;
  pending[0].resolve(report(1));
  await first;
  assert.equal(pending[0].days, 1);
  assert.equal(pending[1].days, 7);
  assert.equal(page.data.report.days, 7);
});

test('身份失败不请求统计，并展示可重试错误', async () => {
  let calls = 0;
  const page = pageRuntime(
    () => {
      calls++;
    },
    () => Promise.reject({ message: '请先登录' })
  );
  await page.loadReport();
  assert.equal(calls, 0);
  assert.equal(page.data.report, null);
  assert.equal(page.data.errorMessage, '请先登录');
});

test('离开页面后忽略返回的数据', async () => {
  let resolve;
  const page = pageRuntime(
    () =>
      new Promise((done) => {
        resolve = done;
      })
  );
  const loading = page.loadReport();
  await Promise.resolve();
  page.onUnload();
  resolve(report(1));
  await loading;
  assert.equal(page.data.report, null);
});
