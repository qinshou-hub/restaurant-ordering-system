const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const root = path.resolve(__dirname, '../../miniapp');

test('商家餐厅信息入口与路由已删除，管理员配置页面仍保留', () => {
  const app = JSON.parse(fs.readFileSync(path.join(root, 'app.json'), 'utf8'));
  assert.equal(app.pages.includes('pages/merchant-settings/index'), false);
  assert.equal(app.pages.includes('pages/admin-restaurants/index'), true);
  const home = fs.readFileSync(path.join(root, 'pages/merchant-home/index.js'), 'utf8');
  assert.equal(home.includes('goToSettings'), false);
  assert.equal(home.includes('/pages/merchant-settings/index'), false);
  assert.equal(fs.existsSync(path.join(root, 'pages/merchant-settings/index.js')), false);
});

test('旧排序缓存自动剔除餐厅信息，保留其他功能的自定义顺序', () => {
  const mod = { exports: {} };
  vm.runInNewContext(fs.readFileSync(path.join(root, 'utils/workbench-order.js'), 'utf8'), {
    module: mod,
    wx: { getStorageSync: key => key === 'user' ? { restaurantId: 1 } : ['report', 'settings', 'orders', 'dishes'] }
  });
  const rows = mod.exports.read(15);
  assert.deepEqual(Array.from(rows, row => row.id), ['report', 'orders', 'dishes', 'categories', 'tables', 'dashboard']);
  assert.equal(rows.some(row => row.url.includes('merchant-settings')), false);
});
