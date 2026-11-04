/** 角色路由：根据后端返回的角色进入对应首页；不替代接口权限控制。 */
const logger = require('./logger');

const ROLE_CUSTOMER = 0;
const ROLE_MERCHANT = 1;
const ROLE_ADMIN = 2;

/**
 * 根据用户角色取得首页地址。
 */
function getHomeUrl(user) {
  if (!user) {
    return '';
  }

  const role = Number(user.role);

  if (role === ROLE_CUSTOMER) {
    return '/pages/menu/index';
  }

  if (role === ROLE_ADMIN) {
    return '/pages/admin-home/index';
  }

  if (role === ROLE_MERCHANT) {
    if(user.staffRole==='KITCHEN')return '/pages/staff-kitchen/index';
    if(user.staffRole===null || ['CASHIER','WAITER'].includes(user.staffRole))return '/pages/staff-home/index';
    return user.restaurantOrderMode === 1 ? '/pages/merchant-pickup-home/index' : user.restaurantOrderMode === 0 ? '/pages/merchant-dining-home/index' : '/pages/merchant-home/index';
  }

  return '';
}

/**
 * 根据后端角色进入对应首页。
 */
function routeByUser(user) {
  if (!user) {
    return Promise.reject({
      code: 'USER_MISSING',
      message: '当前用户信息不能为空'
    });
  }

  const role = Number(user.role);
  const url = getHomeUrl(user);

  if (!url) {
    return Promise.reject({
      code: 'UNKNOWN_ROLE',
      message: '无法识别当前用户角色',
      user: user
    });
  }

  logger.log('[角色路由]', {
    userId: user.id,
    role: role,
    targetUrl: url
  });

  if (role === ROLE_CUSTOMER) {
    if(require('./table-scan').pending()) return relaunchToRoleHome('/pages/dining/index');
    return switchToCustomerMenu();
  }

  return relaunchToRoleHome(url);
}

/**
 * 顾客进入点餐tab。
 */
function switchToCustomerMenu() {
  return new Promise(function (resolve, reject) {
    wx.switchTab({
      url: '/pages/menu/index',

      success: function () {
        resolve('/pages/menu/index');
      },

      fail: function (error) {
        logger.error('[顾客页面跳转失败]', error);

        reject({
          code: 'CUSTOMER_ROUTE_FAILED',
          message: '进入顾客菜单失败',
          data: error
        });
      }
    });
  });
}

/**
 * 商家与平台管理员分别进入独立首页，清除原页面栈。
 */
function relaunchToRoleHome(url) {
  return new Promise(function (resolve, reject) {
    wx.reLaunch({
      url: url,

      success: function () {
        resolve(url);
      },

      fail: function (error) {
        logger.error('[角色首页跳转失败]', error);

        reject({
          code: 'ROLE_ROUTE_FAILED',
          message: '进入对应角色首页失败',
          data: error
        });
      }
    });
  });
}

module.exports = {
  ROLE_CUSTOMER: ROLE_CUSTOMER,

  ROLE_MERCHANT: ROLE_MERCHANT,

  ROLE_ADMIN: ROLE_ADMIN,

  getHomeUrl: getHomeUrl,

  routeByUser: routeByUser
};
