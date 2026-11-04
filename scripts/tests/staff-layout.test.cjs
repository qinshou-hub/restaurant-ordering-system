const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const layout = require('../../miniapp/utils/staff-layout');

test('手机旋转后切换四列，文字尺度按短边保持一致', () => {
  const portrait = layout.measure({ windowWidth: 375, windowHeight: 667 });
  const landscape = layout.measure({ windowWidth: 667, windowHeight: 375 });
  assert.equal(portrait.staffColumns, 2);
  assert.equal(landscape.staffColumns, 4);
  assert.equal(portrait.staffUnit, landscape.staffUnit);
  assert.equal(layout.measure({ windowWidth: 568, windowHeight: 320 }).staffColumns, 4);
});

test('电脑宽窗口四列、窄窗口两列，字号不会随窗口无限增大', () => {
  assert.equal(layout.measure({ windowWidth: 1200, windowHeight: 1500 }).staffColumns, 4);
  assert.equal(layout.measure({ windowWidth: 600, windowHeight: 900 }).staffColumns, 2);
  assert.equal(layout.measure({ windowWidth: 2400, windowHeight: 1600 }).staffUnit, 0.6);
  assert.equal(layout.measure({}).staffColumns, 2);
});

test('窗口改变先取消拖动，再重排；不调用保存操作', () => {
  const calls = [];
  const page = {
    data: { categoryDrag: {}, packageOptionDrag: {}, sorting: true, ocrZoomVisible: true },
    cancelCategoryDrag() { calls.push('category'); },
    cancelPackageOptionDrag() { calls.push('package'); },
    cancelFeatureSort() { calls.push('workbench'); },
    closeOcrZoom() { calls.push('zoom'); },
    setData(data) { Object.assign(this.data, data); calls.push('layout'); },
    onStaffResize() { calls.push('reflow'); }
  };
  layout.resize(page, { size: { windowWidth: 900, windowHeight: 600 } });
  assert.deepEqual(calls, ['category', 'package', 'workbench', 'zoom', 'layout', 'reflow']);
  assert.equal(page.data.staffColumns, 4);
});

test('订单切换四列、两列不丢失数据或更改原始时间顺序', () => {
  let page;
  vm.runInNewContext(fs.readFileSync(require.resolve('../../miniapp/pages/merchant-orders/index.js'), 'utf8'), {
    Page: definition => { page = definition; },
    require: name => name.endsWith('staff-layout') ? layout : {}
  });
  page.setData = data => Object.assign(page.data, data);
  const orders = Array.from({ length: 10 }, (_, i) => ({ id: 10 - i, status: i % 2 }));
  page.data.allOrders = orders;
  for (const width of [1000, 375, 800]) {
    layout.resize(page, { size: { windowWidth: width, windowHeight: 667 } });
    assert.equal(page.data.visibleOrders[0].id, 10);
    assert.deepEqual(Array.from(page.data.visibleOrders, row => row.id).sort((a,b) => a-b), [1,2,3,4,5,6,7,8,9,10]);
  }
  assert.deepEqual(orders.map(row => row.id), [10,9,8,7,6,5,4,3,2,1]);
  page.data.activeFilter = '1';
  layout.resize(page, { size: { windowWidth: 1000, windowHeight: 667 } });
  assert.ok(page.data.visibleOrders.every(row => row.status === 1));
  assert.equal(page.data.visibleOrders.length, 5);
});
