/** 菜单接口：读取后端公开菜单。 */
const requestUtil = require('./request');

/**
 * 获取顾客菜单
 *
 * 后端接口：
 * GET /api/categories/menu
 */
function getMenu() {
  return requestUtil.request({
    url: '/api/categories/menu',
    method: 'GET',

    // 菜单属于公开接口，不要求登录
    needAuth: false
  });
}

module.exports = {
  getMenu: getMenu
};
