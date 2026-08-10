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

  if (
    role === ROLE_MERCHANT ||
    role === ROLE_ADMIN
  ) {
    return '/pages/merchant-home/index';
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
      message:
        '当前用户信息不能为空'
    });
  }

  const role = Number(user.role);
  const url = getHomeUrl(user);

  if (!url) {
    return Promise.reject({
      code: 'UNKNOWN_ROLE',
      message:
        '无法识别当前用户角色',
      user: user
    });
  }

  console.log(
    '[角色路由]',
    {
      userId: user.id,
      role: role,
      targetUrl: url
    }
  );

  if (role === ROLE_CUSTOMER) {
    return switchToCustomerMenu();
  }

  return relaunchToMerchantHome();
}

/**
 * 顾客进入点餐tab。
 */
function switchToCustomerMenu() {
  return new Promise(
    function (resolve, reject) {
      wx.switchTab({
        url: '/pages/menu/index',

        success: function () {
          resolve(
            '/pages/menu/index'
          );
        },

        fail: function (error) {
          console.error(
            '[顾客页面跳转失败]',
            error
          );

          reject({
            code:
              'CUSTOMER_ROUTE_FAILED',
            message:
              '进入顾客菜单失败',
            data: error
          });
        }
      });
    }
  );
}

/**
 * 商家或管理员进入工作台。
 */
function relaunchToMerchantHome() {
  return new Promise(
    function (resolve, reject) {
      wx.reLaunch({
        url:
          '/pages/merchant-home/index',

        success: function () {
          resolve(
            '/pages/merchant-home/index'
          );
        },

        fail: function (error) {
          console.error(
            '[商家工作台跳转失败]',
            error
          );

          reject({
            code:
              'MERCHANT_ROUTE_FAILED',
            message:
              '进入商家工作台失败',
            data: error
          });
        }
      });
    }
  );
}

module.exports = {
  ROLE_CUSTOMER:
    ROLE_CUSTOMER,

  ROLE_MERCHANT:
    ROLE_MERCHANT,

  ROLE_ADMIN:
    ROLE_ADMIN,

  getHomeUrl:
    getHomeUrl,

  routeByUser:
    routeByUser
};