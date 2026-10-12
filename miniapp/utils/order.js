/** 订单接口：提交、查询及状态操作，后端决定价格、归属和状态。 */
const requestUtil = require('./request');

/**
 * 顾客创建订单
 *
 * POST /api/orders
 */
function createOrder(orderData) {
  return requestUtil.request({
    url: '/api/orders',
    method: 'POST',
    needAuth: true,
    data: orderData
  });
}

/**
 * 顾客查询自己的订单
 *
 * GET /api/orders/my
 */
function getMyOrders() {
  return requestUtil.request({
    url: '/api/orders/my',
    method: 'GET',
    needAuth: true
  });
}

/**
 * 顾客支付自己的订单
 *
 * PUT /api/orders/{id}/pay
 */
function payOrder(orderId) {
  return requestUtil.request({
    url: '/api/orders/' + orderId + '/pay',
    method: 'PUT',
    needAuth: true
  });
}

/**
 * 顾客取消自己的订单
 *
 * PUT /api/orders/{id}/cancel
 */
function cancelOrder(orderId) {
  return requestUtil.request({
    url: '/api/orders/' + orderId + '/cancel',
    method: 'PUT',
    needAuth: true
  });
}

/**
 * 商家查询全部订单
 *
 * GET /api/orders/manage
 */
function getManageOrders() {
  return requestUtil.request({
    url: '/api/orders/manage',
    method: 'GET',
    needAuth: true
  });
}

/**
 * 商家接单
 *
 * PUT /api/orders/{id}/accept
 */
function acceptOrder(orderId) {
  return requestUtil.request({
    url: '/api/orders/' + orderId + '/accept',
    method: 'PUT',
    needAuth: true
  });
}

/**
 * 商家完成订单
 *
 * PUT /api/orders/{id}/finish
 */
function finishOrder(orderId) {
  return requestUtil.request({
    url: '/api/orders/' + orderId + '/finish',
    method: 'PUT',
    needAuth: true
  });
}

module.exports = {
  createOrder: createOrder,
  getMyOrders: getMyOrders,
  payOrder: payOrder,
  cancelOrder: cancelOrder,
  getManageOrders: getManageOrders,
  acceptOrder: acceptOrder,
  finishOrder: finishOrder
};
