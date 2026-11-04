/** 商家销售统计：由后端按订单快照计算。 */
const request = require('./request');
function getSales(days) {
  return request.request({ url: '/api/analytics/sales?days=' + Number(days), needAuth: true });
}
module.exports = { getSales: getSales };
