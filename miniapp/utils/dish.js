const requestUtil =
  require('./request');

/**
 * 商家查询全部菜品。
 *
 * GET /api/dishes/manage
 */
function getManageDishes() {
  return requestUtil.request({
    url: '/api/dishes/manage',
    method: 'GET',
    needAuth: true
  });
}

/**
 * 商家新增菜品。
 *
 * POST /api/dishes
 */
function addDish(dishData) {
  return requestUtil.request({
    url: '/api/dishes',
    method: 'POST',
    needAuth: true,
    data: dishData
  });
}

/**
 * 商家修改菜品。
 *
 * PUT /api/dishes/{id}
 */
function updateDish(
  dishId,
  dishData
) {
  return requestUtil.request({
    url:
      '/api/dishes/' +
      dishId,
    method: 'PUT',
    needAuth: true,
    data: dishData
  });
}

/**
 * 商家上架菜品。
 *
 * PUT /api/dishes/{id}/up
 */
function upDish(dishId) {
  return requestUtil.request({
    url:
      '/api/dishes/' +
      dishId +
      '/up',
    method: 'PUT',
    needAuth: true
  });
}

/**
 * 商家下架菜品。
 *
 * PUT /api/dishes/{id}/down
 */
function downDish(dishId) {
  return requestUtil.request({
    url:
      '/api/dishes/' +
      dishId +
      '/down',
    method: 'PUT',
    needAuth: true
  });
}

module.exports = {
  getManageDishes:
    getManageDishes,

  addDish:
    addDish,

  updateDish:
    updateDish,

  upDish:
    upDish,

  downDish:
    downDish
};