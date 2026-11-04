const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
function runtime() {
  let page;
  vm.runInNewContext(fs.readFileSync(require.resolve('../../miniapp/pages/merchant-dishes/index.js'), 'utf8'), { require: () => ({}), Page: value => { page = value; } });
  page.setData = (update, callback) => { Object.assign(page.data, update); if (callback) callback.call(page); };
  page.data.categoryFilterOptions = [{ id: null, label: '全部分类' }, { id: 1, label: '川菜（已停用）' }, { id: 2, label: '粤菜' }];
  page.data.allDishes = [{ id: 1, categoryId: 1, categoryName: '川菜', status: 1 }, { id: 2, categoryId: 1, categoryName: '川菜', status: 0 }, { id: 3, categoryId: 2, categoryName: '粤菜', status: 1 }];
  return page;
}
const input = value => ({ detail: { value } });
const ids = page => Array.from(page.data.visibleDishes, dish => dish.id);

test('名称关键词不区分大小写，忽略首尾空格，可与分类和状态组合', () => {
  const page = runtime();
  page.data.allDishes[0].name = '宫保鸡丁';
  page.data.allDishes[1].name = '宫保鸡丁套餐';
  page.data.allDishes[2].name = 'Chicken Rice';
  page.inputNameFilter(input(' 宫保 '));
  assert.deepEqual(ids(page), [1, 2]);
  page.changeStatusFilter(input('2'));
  assert.deepEqual(ids(page), [2]);
  page.changeCategoryFilter(input('2'));
  assert.deepEqual(ids(page), []);
  page.clearFilters();
  assert.equal(page.data.nameFilterText, '');
  page.inputNameFilter(input('CHICKEN'));
  assert.deepEqual(ids(page), [3]);
  page.inputNameFilter(input('不存在的菜品'));
  assert.deepEqual(ids(page), []);
  page.inputNameFilter(input('  '));
  assert.deepEqual(ids(page), [1, 2, 3]);
});

test('单独清空名称保留其他筛选，缺失名称不会误匹配或报错', () => {
  const page = runtime();
  page.data.allDishes[0].name = '鸡丁';
  page.changeCategoryFilter(input('1'));
  page.inputNameFilter(input('鸡'));
  assert.deepEqual(ids(page), [1]);
  page.clearNameFilter();
  assert.equal(page.data.categoryFilterIndex, 1);
  assert.deepEqual(ids(page), [1, 2]);
});

test('空输入默认全部，分类文字与状态文字组合筛选，未知输入不返回误匹配', () => {
  const page = runtime();
  page.applyFilters();
  assert.deepEqual(ids(page), [1,2,3]);
  page.inputCategoryFilter(input(' 川 '));
  page.inputStatusFilter(input('上架'));
  assert.deepEqual(ids(page), [1]);
  page.inputStatusFilter(input('下架'));
  assert.deepEqual(ids(page), [2]);
  page.inputCategoryFilter(input('不存在的分类'));
  assert.deepEqual(ids(page), []);
});

test('选择器回填输入，停用分类按ID匹配；改写和清空输入恢复文字筛选', () => {
  const page = runtime();
  page.changeCategoryFilter(input('1'));
  assert.equal(page.data.categoryFilterText, '川菜（已停用）');
  assert.deepEqual(ids(page), [1,2]);
  page.changeStatusFilter(input('2'));
  assert.equal(page.data.statusFilterText, '已下架');
  assert.deepEqual(ids(page), [2]);
  page.inputCategoryFilter(input('粤菜'));
  assert.deepEqual(ids(page), []);
  page.inputStatusFilter(input(''));
  assert.deepEqual(ids(page), [3]);
  page.clearFilters();
  assert.equal(page.data.categoryFilterText, '');
  assert.equal(page.data.statusFilterText, '');
  assert.deepEqual(ids(page), [1,2,3]);
});
