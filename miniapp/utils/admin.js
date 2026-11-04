/** 管理接口和参数校验；所有接口仍由后端执行管理员权限校验。 */
const network = require('./request');

function positiveId(value) {
  const text = String(value || '').trim();
  if (!text) return '';
  if (!/^[1-9]\d*$/.test(text) || !Number.isSafeInteger(Number(text))) {
    throw new Error('用户ID必须是有效正整数');
  }
  return text;
}

function queryString(filters) {
  return Object.keys(filters)
    .filter(function (key) {
      return filters[key] !== '' && filters[key] !== undefined;
    })
    .map(function (key) {
      return encodeURIComponent(key) + '=' + encodeURIComponent(filters[key]);
    })
    .join('&');
}

function listUsers(userId, page) {
  return network.request({
    url:
      '/api/admin/users/page?' + queryString({ userId: positiveId(userId), page: page, size: 20 })
  });
}

function listLogs(filters, page) {
  if (filters.from && filters.to && filters.from > filters.to)
    throw new Error('开始日期不能晚于结束日期');
  return network.request({
    url:
      '/api/admin/audit-logs?' +
      queryString({
        actorId: positiveId(filters.actorId),
        action: filters.action,
        from: filters.from,
        to: filters.to,
        page: page,
        size: 20
      })
  });
}

function actions() {
  return network.request({ url: '/api/admin/audit-logs/actions' });
}
function updateRole(userId, role, restaurantId) {
  if (![0, 1, 2].includes(role)) return Promise.reject(new Error('角色无效'));
  if (role === 1 && (!Number.isSafeInteger(Number(restaurantId)) || Number(restaurantId) <= 0))
    return Promise.reject(new Error('请为商家选择所属餐厅'));
  return network.request({
    url: '/api/admin/users/' + positiveId(userId) + '/role',
    method: 'PUT',
    data: { role: role, restaurantId: role === 1 ? Number(restaurantId) : null }
  });
}

module.exports = {
  restaurantLocation: function(id){return network.request({url:'/api/admin/restaurants/'+positiveId(id)+'/location'});},
  saveRestaurantLocation: function(id,data){return network.request({url:'/api/admin/restaurants/'+positiveId(id)+'/location',method:'PUT',data});},
  listRestaurants: function () { return network.request({url:'/api/admin/restaurants'}); },
  saveRestaurant: function (id,data) { return network.request({url:'/api/admin/restaurants'+(id?'/'+id:''),method:id?'PUT':'POST',data:data}); },
  positiveId: positiveId,
  queryString: queryString,
  listUsers: listUsers,
  listLogs: listLogs,
  actions: actions,
  updateRole: updateRole
};
