/** 餐桌接口：扫码验证和经营者的餐桌维护。 */
const requestUtil = require('./request');

/**
 * 顾客根据餐桌编号验证餐桌。
 *
 * GET /api/tables/code/{tableCode}
 */
function getAvailableTable(tableCode) {
  const code = String(tableCode || '').trim();

  if (!code) {
    return Promise.reject({
      message: '餐桌编号不能为空',
      statusCode: 0,
      data: null
    });
  }

  return requestUtil.request({
    url: '/api/tables/code/' + encodeURIComponent(code),
    method: 'GET',
    needAuth: false
  });
}

/**
 * 商家查询全部餐桌。
 *
 * GET /api/tables/manage
 */
function getManageTables() {
  return requestUtil.request({
    url: '/api/tables/manage',
    method: 'GET',
    needAuth: true
  });
}

/**
 * 商家新增餐桌。
 *
 * POST /api/tables
 */
function addTable(tableData) {
  return requestUtil.request({
    url: '/api/tables',
    method: 'POST',
    needAuth: true,
    data: tableData
  });
}

/**
 * 商家修改餐桌。
 *
 * PUT /api/tables/{id}
 */
function updateTable(tableId, tableData) {
  return requestUtil.request({
    url: '/api/tables/' + tableId,
    method: 'PUT',
    needAuth: true,
    data: tableData
  });
}

/**
 * 商家启用餐桌。
 *
 * PUT /api/tables/{id}/up
 */
function upTable(tableId) {
  return requestUtil.request({
    url: '/api/tables/' + tableId + '/up',
    method: 'PUT',
    needAuth: true
  });
}

/**
 * 商家停用餐桌。
 *
 * PUT /api/tables/{id}/down
 */
function downTable(tableId) {
  return requestUtil.request({
    url: '/api/tables/' + tableId + '/down',
    method: 'PUT',
    needAuth: true
  });
}

module.exports = {
  generateCode: function(id) {
    return requestUtil.request({url:'/api/tables/manage/' + id + '/code', method:'POST', timeout:45000});
  },
  getAvailableTable: getAvailableTable,

  getManageTables: getManageTables,

  addTable: addTable,

  updateTable: updateTable,

  upTable: upTable,

  downTable: downTable
};
