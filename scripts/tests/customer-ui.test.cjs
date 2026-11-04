const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const root = path.resolve(__dirname, '../../miniapp');

// 仅检查展示数据与配置，不发起真实登录、支付或订单请求。
function ordersPage(devMode) {
  let page;
  vm.runInNewContext(fs.readFileSync(path.join(root, 'pages/orders/index.js'), 'utf8'), {
    Page: (definition) => { page = definition; },
    require: (name) => {
      if (name === '../../config') return { DEV_MODE: devMode };
      if (name === '../../utils/logger') return { log() {}, error() {} };
      if (name === '../../utils/order') return {};
      throw new Error('Unexpected dependency: ' + name);
    }
  });
  return page;
}

test('顾客页面固定竖屏，不影响商家横屏配置', () => {
  for (const page of ['menu', 'dish-detail', 'confirm', 'orders']) {
    const config = JSON.parse(fs.readFileSync(path.join(root, `pages/${page}/index.json`), 'utf8'));
    assert.equal(config.pageOrientation, 'portrait', page);
  }
  const merchant = JSON.parse(fs.readFileSync(path.join(root, 'pages/merchant-home/index.json'), 'utf8'));
  assert.equal(merchant.pageOrientation, 'auto');
});

test('顾客订单简化时间显示，保留金额、数量和套餐信息', () => {
  const order = ordersPage(true).normalizeOrder({
    status: 2, totalPrice: 90, createTime: '2026-10-22T20:17:36.360051',
    items: [{ price: 45, quantity: 2, dishType: 'PACKAGE', packageSelections: [{ selectedDishName: '鸡翅' }] }]
  });
  assert.equal(order.timeText, '2026-10-22 20:17');
  assert.equal(order.statusTip, '商家正在制作，请耐心等候');
  assert.equal(order.totalPriceText, '90.00');
  assert.equal(order.items[0].subtotalText, '90.00');
  assert.equal(order.items[0].packageSelections[0].selectedDishName, '鸡翅');
  assert.equal(order.canPay, false);
  assert.equal(order.canCancel, false);
});

test('未知订单状态与缺失数据可安全展示，正式环境不开放模拟支付', () => {
  const page = ordersPage(false);
  const unknown = page.normalizeOrder({ status: 99 });
  assert.equal(unknown.timeText, '');
  assert.equal(unknown.statusTip, '查看下方订单明细');
  assert.equal(unknown.totalPriceText, '0.00');
  assert.equal(unknown.items.length, 0);
  assert.equal(unknown.canPay, false);
  assert.equal(page.normalizeOrder({ status: 0 }).canPay, false);
  assert.equal(page.normalizeOrder({ status: 1 }).canCancel, false);
  assert.equal(ordersPage(true).normalizeOrder({ status: 0 }).canPay, true);
});
