const requestUtil =
  require('./request');

/**
 * 商家查询全部分类。
 *
 * GET /api/categories
 */
function getManageCategories() {
  return requestUtil.request({
    url: '/api/categories',
    method: 'GET',
    needAuth: true
  });
}

/**
 * 商家新增分类。
 *
 * POST /api/categories
 */
function addCategory(categoryData) {
  return requestUtil.request({
    url: '/api/categories',
    method: 'POST',
    needAuth: true,
    data: categoryData
  });
}

/**
 * 商家修改分类。
 *
 * PUT /api/categories/{id}
 */
function updateCategory(
  categoryId,
  categoryData
) {
  return requestUtil.request({
    url:
      '/api/categories/' +
      categoryId,
    method: 'PUT',
    needAuth: true,
    data: categoryData
  });
}

/**
 * 商家启用分类。
 *
 * PUT /api/categories/{id}/up
 */
function upCategory(categoryId) {
  return requestUtil.request({
    url:
      '/api/categories/' +
      categoryId +
      '/up',
    method: 'PUT',
    needAuth: true
  });
}

/**
 * 商家停用分类。
 *
 * PUT /api/categories/{id}/down
 */
function downCategory(categoryId) {
  return requestUtil.request({
    url:
      '/api/categories/' +
      categoryId +
      '/down',
    method: 'PUT',
    needAuth: true
  });
}

/**
 * 商家保存分类展示顺序。
 *
 * PUT /api/categories/sort
 */
function sortCategories(categoryIds) {
  return requestUtil.request({
    url: '/api/categories/sort',
    method: 'PUT',
    needAuth: true,
    data: {
      categoryIds: categoryIds
    }
  });
}

module.exports = {
  getManageCategories:
    getManageCategories,

  addCategory:
    addCategory,

  updateCategory:
    updateCategory,

  upCategory:
    upCategory,

  downCategory:
    downCategory,

  sortCategories:
    sortCategories
};
