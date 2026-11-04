const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

function runtime() {
  const storage = new Map();
  const patches = [];
  const wx = {
    getStorageSync: (key) => storage.get(key),
    setStorageSync: (key, value) => storage.set(key, value),
    getWindowInfo: () => ({ windowHeight: 667 }),
    showToast() {},
    navigateTo() {}
  };
  const module = { exports: {} };
  vm.runInNewContext(
    fs.readFileSync(path.resolve(__dirname, '../../miniapp/utils/workbench-order.js'), 'utf8'),
    { module, wx }
  );
  const order = module.exports;
  const workbench = { exports: {} };
  vm.runInNewContext(
    fs.readFileSync(path.resolve(__dirname, '../../miniapp/utils/merchant-workbench.js'), 'utf8'),
    {
      wx,
      module: workbench,
      require: (name) => (name.endsWith('/workbench-order') ? order : {}),
    }
  );
  const page = workbench.exports('legacy');
  page.setData = (update, callback) => {
    patches.push(update);
    // 微信 setData 同步修改 data，支持只更新邻卡坐标的路径补丁。
    for (const [key, value] of Object.entries(update)) {
      const keys = key.replace(/\[(\d+)\]/g, '.$1').split('.');
      let target = page.data;
      for (const segment of keys.slice(0, -1)) target = target[segment];
      target[keys[keys.length - 1]] = value;
    }
    if (callback) callback();
  };
  page.data.user = { id: 15, role: 1 };
  page.data.features = order.read(15);
  return { page, order, wx, storage, patches };
}
const ids = (rows) => Array.from(rows, (row) => row.id);
const visualRows = page => Array.from(page.data.sortRows).sort((a, b) => a.y - b.y || a.x - b.x);
const dragEvent = (id, x, y, source = 'touch') => ({ currentTarget: { dataset: { id } }, detail: { source, x, y } });

test('工作台显示账号接口返回的餐厅名称，不再仅显示餐厅编号', () => {
  const template=fs.readFileSync(path.resolve(__dirname, '../../miniapp/pages/merchant-home/index.wxml'), 'utf8');
  assert.match(template, /当前餐厅：\{\{user\.restaurantName/);
  assert.equal(template.includes('当前餐厅 #'), false);
});

test('拖动中就让位，卡片跟随新位置排列；手势取消恢复拖动前的草稿', () => {
  const { page, storage } = runtime();
  page.data.staffWide = true;
  page.openFeatureSort();
  const original = ids(page.data.sortRows);
  page.startFeatureDrag({ currentTarget: { dataset: { id: 'report' } } });
  page.moveFeatureDrag({ currentTarget: { dataset: { id: 'report' } }, detail: { source: 'touch', x: 0, y: 0 } });
  assert.equal(page.sortDraft[0], 'report');
  assert.equal(page.sortDraft[1], 'dishes');
  const firstFeature = page.data.sortRows.find(row => row.id === 'dishes');
  assert.equal(firstFeature.x, page.data.sortColumnWidth);
  assert.equal(firstFeature.y, 0);
  // 物理节点顺序保持稳定，原生控件负责当前卡片的即时位置。
  assert.deepEqual(ids(page.data.sortRows), original);
  assert.equal(page.data.sortDraggingId, 'report');
  assert.deepEqual(ids(page.data.features), original);
  assert.equal(storage.size, 0);
  // 原生动画产生的 change 事件不能再触发重新排序。
  page.moveFeatureDrag({ currentTarget: { dataset: { id: 'dishes' } }, detail: { source: '', x: 0, y: 0 } });
  assert.equal(page.sortDraft[0], 'report');
  page.cancelFeatureDrag();
  assert.deepEqual(ids(page.data.sortRows), original);
  assert.equal(page.data.sortDraggingId, '');
  assert.equal(storage.size, 0);
});

test('横屏功能排序两列排列，跨列拖动后按新位置保存', () => {
  const { page, order, wx } = runtime();
  wx.getWindowInfo = () => ({ windowWidth: 1000, windowHeight: 450 });
  page.data.staffWide = true;
  page.openFeatureSort();
  assert.equal(page.data.sortColumns, 2);
  assert.equal(page.data.sortAreaHeight, 3 * page.data.sortRowHeight);
  assert.equal(page.data.sortRows[1].x, page.data.sortColumnWidth);
  assert.equal(page.data.sortRows[1].y, 0);
  assert.equal(page.data.sortRows[2].x, 0);
  assert.equal(page.data.sortRows[2].y, page.data.sortRowHeight);
  page.startFeatureDrag({ currentTarget: { dataset: { id: 'report' } } });
  page.moveFeatureDrag({ currentTarget: { dataset: { id: 'report' } }, detail: { source: 'touch', x: page.data.sortColumnWidth, y: 0 } });
  page.finishFeatureDrag();
  assert.equal(page.data.sortRows[1].id, 'report');
  assert.equal(order.read(15)[1].id, 'categories');
  page.saveFeatureSort();
  assert.equal(order.read(15)[1].id, 'report');
});

test('两列排序拖出列表底部时落到末尾，取消不保存', () => {
  const { page, storage } = runtime();
  page.data.staffWide = true;
  page.openFeatureSort();
  page.startFeatureDrag({ currentTarget: { dataset: { id: 'dishes' } } });
  page.moveFeatureDrag({ currentTarget: { dataset: { id: 'dishes' } }, detail: { source: 'touch', x: page.data.sortColumnWidth, y: 3 * page.data.sortRowHeight } });
  page.finishFeatureDrag();
  assert.equal(page.data.sortRows[5].id, 'dishes');
  page.cancelFeatureSort();
  assert.equal(storage.size, 0);
});

test('过滤失效、重复和恶意存储入口，并补全新增功能', () => {
  const { order } = runtime();
  assert.deepEqual(Array.from(order.normalize(['dishes', 'dishes', 'evil', { url: 'evil' }])), [
    'dishes',
    'categories',
    'tables',
    'orders',
    'dashboard',
    'report'
  ]);
  assert.equal(order.rows(['dishes'])[0].url, '/pages/merchant-dishes/index');
  assert.throws(() => order.read('../other'));
});

test('拖动后只改变草稿；取消不影响已保存顺序', () => {
  const { page, storage } = runtime();
  const original = ids(page.data.features);
  page.openFeatureSort();
  page.startFeatureDrag({ currentTarget: { dataset: { id: 'report' } } });
  page.moveFeatureDrag({
    currentTarget: { dataset: { id: 'report' } },
    detail: { source: 'touch', y: 0 }
  });
  page.finishFeatureDrag();
  assert.equal(page.data.sortRows[0].id, 'report');
  assert.deepEqual(ids(page.data.features), original);
  assert.equal(storage.size, 0);
  page.cancelFeatureSort();
  assert.equal(page.data.sorting, false);
  assert.deepEqual(ids(page.data.features), original);
});

test('保存后重新读取仍保留顺序，不影响另一商家', () => {
  const { page, order } = runtime();
  page.openFeatureSort();
  page.sortDraft = order.move(page.sortDraft, 'report', 0);
  page.saveFeatureSort();
  assert.equal(page.data.features[0].id, 'report');
  assert.equal(order.read(15)[0].id, 'report');
  assert.equal(order.read(16)[0].id, 'dishes');
  assert.equal(page.data.sorting, false);
});

test('拖动取消回到原位，恢复默认也要确认保存', () => {
  const { page, order } = runtime();
  order.save(15, ['report']);
  page.data.features = order.read(15);
  page.openFeatureSort();
  page.startFeatureDrag({ currentTarget: { dataset: { id: 'report' } } });
  page.moveFeatureDrag({
    currentTarget: { dataset: { id: 'report' } },
    detail: { source: 'touch', y: 10000 }
  });
  page.cancelFeatureDrag();
  assert.equal(page.data.sortRows[0].id, 'report');
  page.resetFeatureSort();
  assert.equal(page.data.sortRows[0].id, 'dishes');
  assert.equal(order.read(15)[0].id, 'report');
  page.saveFeatureSort();
  assert.equal(order.read(15)[0].id, 'dishes');
});

test('存储失败保留编辑面板，非商家不能操作', () => {
  const { page, wx } = runtime();
  page.openFeatureSort();
  wx.setStorageSync = () => {
    throw new Error('storage full');
  };
  page.saveFeatureSort();
  assert.equal(page.data.sorting, true);
  assert.ok(page.data.sortError);
  page.cancelFeatureSort();
  page.data.user.role = 2;
  page.openFeatureSort();
  assert.equal(page.data.sorting, false);
});

test('拖动位置限制在列表内；只响应当前手指拖动的功能', () => {
  const { page, order } = runtime();
  assert.equal(order.move(undefined, 'dishes', -100)[0], 'dishes');
  assert.equal(order.move(undefined, 'report', 100).slice(-1)[0], 'report');
  page.openFeatureSort();
  page.startFeatureDrag({ currentTarget: { dataset: { id: 'dishes' } } });
  page.moveFeatureDrag({
    currentTarget: { dataset: { id: 'report' } },
    detail: { source: 'touch', y: 0 }
  });
  page.finishFeatureDrag();
  assert.equal(page.data.sortRows[0].id, 'dishes');
});

test('新默认为旧默认逆序，已保存的完整顺序不改变', () => {
  const { order } = runtime();
  const oldOrder = ['report', 'dashboard', 'orders', 'tables', 'categories', 'dishes'];
  assert.deepEqual(ids(order.read(16)), oldOrder.slice().reverse());
  order.save(15, oldOrder);
  assert.deepEqual(ids(order.read(15)), oldOrder);
});

test('拖动中只更新邻卡坐标，不重建节点或回写被拖动功能的旧位置', () => {
  const { page, patches, storage } = runtime();
  page.data.staffWide = true;
  page.openFeatureSort();
  const originalRows = page.data.sortRows;
  const nodeOrder = ids(originalRows);
  const report = originalRows.find(row => row.id === 'report');
  const originalPosition = { x: report.x, y: report.y };
  page.startFeatureDrag({ currentTarget: { dataset: { id: 'report' } } });
  const startPatchCount = patches.length;
  page.moveFeatureDrag(dragEvent('report', page.data.sortColumnWidth, 0));
  assert.equal(page.data.sortRows, originalRows);
  assert.deepEqual(ids(page.data.sortRows), nodeOrder);
  assert.equal(report.x, originalPosition.x);
  assert.equal(report.y, originalPosition.y);
  assert.equal(page.sortDraft[1], 'report');
  assert.equal(patches.length, startPatchCount + 1);
  assert.ok(Object.keys(patches.at(-1)).every(key => /^sortRows\[\d+\]\.[xy]$/.test(key)));
  assert.equal(Object.keys(patches.at(-1)).some(key => key.startsWith('sortRows[5]')), false);
  assert.equal(storage.size, 0);
});

test('同一格内移动不发送额外坐标补丁，快速跨行拖回时邻卡立即复位', () => {
  const { page, patches } = runtime();
  page.data.staffWide = true;
  page.openFeatureSort();
  const original = ids(page.data.sortRows);
  page.startFeatureDrag({ currentTarget: { dataset: { id: 'dishes' } } });
  const startPatchCount = patches.length;
  page.moveFeatureDrag(dragEvent('dishes', 2, 2));
  assert.equal(patches.length, startPatchCount);
  page.moveFeatureDrag(dragEvent('dishes', page.data.sortColumnWidth, 2 * page.data.sortRowHeight));
  assert.equal(page.sortDraft[5], 'dishes');
  page.moveFeatureDrag(dragEvent('dishes', 0, 0));
  assert.deepEqual(Array.from(page.sortDraft), original);
  page.data.sortRows.forEach((row, index) => {
    assert.equal(row.x, index % 2 * page.data.sortColumnWidth);
    assert.equal(row.y, Math.floor(index / 2) * page.data.sortRowHeight);
  });
  page.finishFeatureDrag();
  assert.deepEqual(ids(visualRows(page)), original);
});

test('恢复默认会终止手势，迟到的移动或取消事件不覆盖默认草稿', () => {
  const { page, order, storage } = runtime();
  order.save(15, ['report']);
  page.data.features = order.read(15);
  page.openFeatureSort();
  page.startFeatureDrag({ currentTarget: { dataset: { id: 'report' } } });
  page.moveFeatureDrag(dragEvent('report', 0, 1000));
  page.resetFeatureSort();
  page.moveFeatureDrag(dragEvent('report', 0, 0));
  page.cancelFeatureDrag();
  assert.deepEqual(Array.from(page.sortDraft), Array.from(order.normalize()));
  assert.equal(page.data.sortDraggingId, '');
  assert.equal(page.dragPosition, null);
  assert.equal(storage.size, 1);
  assert.equal(order.read(15)[0].id, 'report');
});

test('只响应当前拖动功能；邻卡动画、第二个触点不能抢走手势', () => {
  const { page } = runtime();
  page.openFeatureSort();
  page.startFeatureDrag({ currentTarget: { dataset: { id: 'report' } } });
  page.startFeatureDrag({ currentTarget: { dataset: { id: 'dishes' } } });
  page.moveFeatureDrag(dragEvent('dishes', 0, 0));
  page.moveFeatureDrag(dragEvent('report', 0, 0, ''));
  assert.equal(page.data.sortDraggingId, 'report');
  assert.equal(page.sortDraft.at(-1), 'report');
  page.moveFeatureDrag(dragEvent('report', 0, 0));
  page.finishFeatureDrag();
  assert.equal(visualRows(page)[0].id, 'report');
});

test('取消面板或离开页面后，迟到的手势与尺寸测量不重新打开排序', () => {
  for (const action of ['cancelFeatureSort', 'onHide', 'onUnload']) {
    const { page, wx, storage } = runtime();
    let callback;
    wx.createSelectorQuery = () => {
      const query = { in() { return query; }, select() { return query; }, boundingClientRect(fn) { callback = fn; return query; }, exec() {} };
      return query;
    };
    page.openFeatureSort();
    page.startFeatureDrag({ currentTarget: { dataset: { id: 'report' } } });
    page.moveFeatureDrag(dragEvent('report', 0, 0));
    page[action]();
    callback({ width: 600 });
    page.moveFeatureDrag(dragEvent('report', 0, 100));
    page.cancelFeatureDrag();
    page.finishFeatureDrag();
    assert.equal(page.data.sorting, false);
    assert.equal(page.data.sortRows.length, 0);
    assert.equal(page.sortDraft, null);
    assert.equal(storage.size, 0);
  }
});
