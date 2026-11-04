const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');

// setData 同步修改原 data 对象，复现微信运行时的引用语义，防止目标位置比较再次失效。
function runtime(columns = 2, count = 6, deferredQuery = false) {
  let page;
  let queryCallback;
  let timerId = 0;
  const timers = new Map();
  const saves = [];
  const patches = [];
  const categories = Array.from({ length: count }, (_, i) => ({ id: i + 1, name: '分类' + (i + 1), status: 1, dragX: 0, dragY: 0 }));
  const rects = categories.map((category, index) => ({
    dataset: { index }, left: 20 + index % columns * 172, top: 180 + Math.floor(index / columns) * 182,
    width: 160, height: 170
  }));
  const api = {
    sortCategories(ids) {
      saves.push(Array.from(ids));
      return Promise.resolve(ids.map(id => categories.find(item => item.id === id)));
    }
  };
  vm.runInNewContext(fs.readFileSync(require.resolve('../../miniapp/pages/merchant-categories/index.js'), 'utf8'), {
    Page: value => { page = value; },
    require: name => {
      if (name.endsWith('/category')) return api;
      if (name.endsWith('/logger')) return { log() {}, error() {} };
      if (name.endsWith('/staff-layout')) return require('../../miniapp/utils/staff-layout');
      return {};
    },
    setTimeout(callback, delay) { const id = ++timerId; timers.set(id, { callback, delay }); return id; },
    clearTimeout(id) { timers.delete(id); },
    wx: {
      showToast() {},
      createSelectorQuery() {
        const query = {
          selectAll() { return query; },
          boundingClientRect(callback) { queryCallback = callback; return query; },
          exec() { if (!deferredQuery) queryCallback(rects.slice().reverse()); }
        };
        return query;
      }
    }
  });
  page.data.categories = categories;
  page.setData = update => {
    patches.push(update);
    for (const [key, value] of Object.entries(update)) {
      const keys = key.replace(/\[(\d+)\]/g, '.$1').split('.');
      let target = page.data;
      for (const segment of keys.slice(0, -1)) target = target[segment];
      target[keys[keys.length - 1]] = value;
    }
  };
  const offset = { x: 150, y: 22 };
  function touch(index, dx = 0, dy = 0) {
    return { clientX: rects[index].left + offset.x + dx, clientY: rects[index].top + offset.y + dy };
  }
  return {
    page, saves, patches, timers, rects, api,
    start(index) { page.startCategoryDrag({ currentTarget: { dataset: { index } }, touches: [touch(index)] }); },
    move(index, dx = 0, dy = 0) { page.moveCategoryDrag({ touches: [touch(index, dx, dy)] }); },
    end(index) { page.finishCategoryDrag(index === undefined ? undefined : { changedTouches: [touch(index)] }); },
    resolveQuery() { queryCallback(rects.slice().reverse()); },
    runTimers() { const pending = [...timers.values()]; timers.clear(); pending.forEach(timer => timer.callback()); }
  };
}
const ids = page => Array.from(page.data.categories, item => item.id);

test('两列拖动越过多个位置时，邻卡在松手前实时让位且只更新一批数据', () => {
  const r = runtime();
  r.start(0);
  const previousPatchCount = r.patches.length;
  r.move(3);
  assert.equal(r.page.data.categoryDrag.targetIndex, 3);
  assert.equal(r.page.data.categoryDragMirror.left, r.rects[3].left);
  assert.equal(r.page.data.categoryDragMirror.top, r.rects[3].top);
  assert.equal(r.page.data.categories[1].dragX, -172);
  assert.equal(r.page.data.categories[2].dragX, 172);
  assert.equal(r.page.data.categories[2].dragY, -182);
  assert.equal(r.page.data.categories[3].dragX, -172);
  assert.equal(r.patches.length, previousPatchCount + 1);
  assert.deepEqual(ids(r.page), [1, 2, 3, 4, 5, 6]);
  assert.equal(r.saves.length, 0);
});

test('抓住右上角不误换位，鼠标小幅移动时只发送浮层坐标', () => {
  const r = runtime();
  r.start(0);
  r.move(0, 4, 3);
  assert.equal(r.page.data.categoryDrag.targetIndex, 0);
  assert.equal(r.page.data.categoryDragMirror.left, r.rects[0].left + 4);
  assert.equal(r.page.data.categoryDragMirror.top, r.rects[0].top + 3);
  assert.deepEqual(Object.keys(r.patches.at(-1)).sort(), ['categoryDragMirror.left', 'categoryDragMirror.top']);
});

test('快速拖回之前的位置，已让位的邻卡也会实时复位', () => {
  const r = runtime();
  r.start(0);
  r.move(3);
  r.move(1);
  assert.equal(r.page.data.categoryDrag.targetIndex, 1);
  assert.equal(r.page.data.categories[1].dragX, -172);
  assert.equal(r.page.data.categories[2].dragX, 0);
  assert.equal(r.page.data.categories[2].dragY, 0);
  r.move(0);
  assert.ok(r.page.data.categories.every(item => item.dragX === 0 && item.dragY === 0));
});

test('横屏四列也支持跨行向前插入，松手后只保存一次新顺序', async () => {
  const r = runtime(4, 8);
  r.start(6);
  r.move(1);
  assert.equal(r.page.data.categories[3].dragX, -516);
  assert.equal(r.page.data.categories[3].dragY, 182);
  r.end();
  assert.equal(r.saves.length, 0);
  assert.equal(r.page.data.categoryDragMirror.dropping, true);
  assert.equal([...r.timers.values()][0].delay, 240);
  r.end();
  r.move(7);
  assert.equal(r.timers.size, 1);
  assert.equal(r.page.data.categoryDrag.targetIndex, 1);
  r.runTimers();
  assert.deepEqual(r.saves, [[1, 7, 2, 3, 4, 5, 6, 8]]);
  assert.equal(r.page.data.categoryDrag, null);
  assert.ok(r.page.data.categories.every(item => item.dragX === 0 && item.dragY === 0));
  await Promise.resolve();
  assert.deepEqual(ids(r.page), [1, 7, 2, 3, 4, 5, 6, 8]);
});

test('松手使用最终鼠标位置，没有移动则不保存', () => {
  const r = runtime();
  r.start(1);
  r.end(4);
  r.runTimers();
  assert.deepEqual(r.saves, [[1, 3, 4, 5, 2, 6]]);
  const unchanged = runtime();
  unchanged.start(0);
  unchanged.end(0);
  assert.equal(unchanged.timers.size, 0);
  assert.equal(unchanged.page.data.categoryDrag, null);
  assert.deepEqual(unchanged.saves, []);
});

test('取消、页面隐藏或卸载会恢复顺序，迟到的落位动画不能保存', () => {
  for (const action of ['cancelCategoryDrag', 'onHide', 'onUnload']) {
    const r = runtime();
    r.start(0);
    r.move(3);
    r.end();
    const stale = [...r.timers.values()][0].callback;
    r.page[action]();
    stale();
    assert.equal(r.timers.size, 0);
    assert.equal(r.page.data.categoryDragMirror, null);
    assert.deepEqual(ids(r.page), [1, 2, 3, 4, 5, 6]);
    assert.equal(r.saves.length, 0);
  }
});

test('测量期间已松手或列表已刷新，不再出现滞留拖动卡片', () => {
  const ended = runtime(2, 6, true);
  ended.start(0);
  ended.end();
  ended.resolveQuery();
  assert.equal(ended.page.data.categoryDrag, null);
  const refreshed = runtime(2, 6, true);
  refreshed.start(0);
  refreshed.page.handleCategoriesLoaded([{ id: 9, name: '新分类', status: 1 }]);
  refreshed.resolveQuery();
  assert.equal(refreshed.page.data.categoryDrag, null);
  assert.deepEqual(ids(refreshed.page), [9]);
});

test('快速开始拖动时，测量完成直接跟随最新鼠标位置', () => {
  const r = runtime(2, 6, true);
  r.start(0);
  r.move(3);
  r.resolveQuery();
  assert.equal(r.page.data.categoryDrag.targetIndex, 3);
  assert.equal(r.page.data.categoryDragMirror.left, r.rects[3].left);
});

test('旋转窗口会取消尚未完成的拖动测量，不使用旧卡片坐标', () => {
  const r = runtime(2, 6, true);
  r.start(0);
  r.page.onResize({ size: { windowWidth: 1000, windowHeight: 600 } });
  r.resolveQuery();
  assert.equal(r.page.data.categoryDrag, null);
  assert.equal(r.page.data.staffColumns, 4);
  assert.equal(r.saves.length, 0);
});

test('排序保存失败会恢复完整原顺序与零偏移', async () => {
  const r = runtime();
  r.api.sortCategories = () => Promise.reject(new Error('模拟保存失败'));
  r.start(0);
  r.move(3);
  r.end();
  r.runTimers();
  await Promise.resolve();
  await Promise.resolve();
  assert.deepEqual(ids(r.page), [1, 2, 3, 4, 5, 6]);
  assert.equal(r.page.data.sorting, false);
  assert.ok(r.page.data.categories.every(item => item.dragX === 0 && item.dragY === 0));
});

test('拖动浮层不套缓动，只有邻卡让位和松手归位播放动画', () => {
  const css = fs.readFileSync(require.resolve('../../miniapp/pages/merchant-categories/index.wxss'), 'utf8');
  const mirror = css.match(/\.category-drag-mirror\s*\{([^}]+)\}/)[1];
  assert.match(mirror, /transition:\s*none/);
  assert.doesNotMatch(mirror, /transition:\s*(?:left|top)/);
  assert.match(css, /\.category-list-dragging \.category-card\s*\{\s*transition: transform 280ms/);
  assert.match(css, /\.category-drag-dropping\s*\{\s*transition: transform 240ms/);
});
