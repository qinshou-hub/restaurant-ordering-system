/** 身份模块：保存登录结果、验证会话及切换开发与微信登录。 */
const logger = require('./logger');

const requestUtil = require('./request');

const config = require('../config');

const TOKEN_KEY = 'token';
const USER_KEY = 'user';

/**
 * 保存登录接口返回的数据。
 */
function saveLoginData(loginData) {
  if (!loginData || !loginData.token) {
    return Promise.reject({
      code: 'TOKEN_MISSING',
      message: '后端没有返回Token',
      statusCode: 0,
      data: loginData
    });
  }

  const previousUser = wx.getStorageSync(USER_KEY);
  if (previousUser && (!loginData.user || previousUser.id !== loginData.user.id || previousUser.role!==loginData.user.role || previousUser.restaurantId!==loginData.user.restaurantId)) {
    ['restaurantSharedCart','clearMenuCart','checkoutData','pendingOrderRequest','diningContext'].forEach(k=>wx.removeStorageSync(k));
  }
  wx.setStorageSync(TOKEN_KEY, loginData.token);

  wx.setStorageSync(USER_KEY, loginData.user || null);

  return loginData;
}

/**
 * 保存 /api/users/me 返回的用户。
 */
function saveCurrentUser(user) {
  const previous=wx.getStorageSync(USER_KEY);
  if(previous && user && (previous.id!==user.id || previous.role!==user.role || previous.restaurantId!==user.restaurantId)){
    ['restaurantSharedCart','checkoutData','pendingOrderRequest','clearMenuCart','diningContext'].forEach(k=>wx.removeStorageSync(k));
  }
  wx.setStorageSync(USER_KEY, user || null);

  return user;
}

/**
 * 通用模拟登录。
 */
function mockLoginByUser(openid, nickname) {
  if (!config.DEV_MODE) {
    return Promise.reject({ message: '模拟登录仅供开发环境使用', statusCode: 403 });
  }
  return requestUtil
    .request({
      url: '/api/users/mock-login',
      method: 'POST',
      needAuth: false,

      data: {
        openid: openid,
        nickname: nickname,
        avatar: ''
      }
    })
    .then(saveLoginData);
}

/**
 * 顾客模拟登录。
 */
function mockCustomerLogin() {
  return mockLoginByUser('miniapp_mock_customer_001', '小程序测试顾客');
}

/**
 * 兼容此前代码中的 auth.mockLogin()。
 */
function mockLogin() {
  return mockCustomerLogin();
}

/**
 * 商家模拟登录。
 */
function mockMerchantLogin() {
  return mockStaffLogin('OWNER');
}

function mockFastfoodOwnerLogin() {
  if (!config.DEV_MODE) return Promise.reject({ message: '模拟登录仅供开发环境使用', statusCode: 403 });
  return requestUtil.request({url:'/api/users/mock-fastfood-owner',method:'POST',needAuth:false}).then(saveLoginData);
}
function mockStaffLogin(role) {
  if(!config.DEV_MODE || !['OWNER','MANAGER','CASHIER','KITCHEN','WAITER'].includes(role))return Promise.reject({message:'模拟岗位登录仅供开发环境使用',statusCode:403});
  return requestUtil.request({url:'/api/users/mock-staff/'+role,method:'POST',needAuth:false}).then(saveLoginData);
}

/**
 * 正式微信登录。
 *
 * 使用临时 code 调用后端，由后端验证真实微信身份。
 */
function wxLogin() {
  return getWxLoginCode()
    .then(function (code) {
      return requestUtil.request({
        url: config.WX_LOGIN_PATH,
        method: 'POST',
        needAuth: false,

        data: {
          code: code
        }
      });
    })
    .then(saveLoginData);
}

/**
 * 调用微信 wx.login 获取临时code。
 */
function getWxLoginCode() {
  return new Promise(function (resolve, reject) {
    wx.login({
      success: function (result) {
        if (result && result.code) {
          resolve(result.code);

          return;
        }

        reject({
          code: 'WX_CODE_MISSING',
          message: '微信登录没有返回临时code',
          data: result
        });
      },

      fail: function (error) {
        reject({
          code: 'WX_LOGIN_FAILED',
          message: '微信登录调用失败',
          data: error
        });
      }
    });
  });
}

/**
 * 获取当前登录用户。
 */
function getCurrentUser() {
  return requestUtil
    .request({
      url: '/api/users/me',
      method: 'GET',
      needAuth: true
    })
    .then(saveCurrentUser);
}

/** 商家页面复用同一身份检查；最终访问权限仍由后端安全链决定。 */
function getMerchantUser() {
  return getCurrentUser().then(function (user) {
    const role = Number(user && user.role);
    if (role !== 1) {
      return Promise.reject({ message: '当前账号没有商家权限', statusCode: 403 });
    }
    if (!user.restaurantId) return Promise.reject({message:'商家尚未分配餐厅，请联系管理员',statusCode:403});
    return user;
  });
}

/** 管理页面每次进入均向后端验证，不能依赖本地保存的角色。 */
function getAdminUser() {
  return getCurrentUser().then(function (user) {
    if (Number(user && user.role) !== 2) {
      return Promise.reject({ message: '仅管理员可以使用平台管理', statusCode: 403 });
    }
    return user;
  });
}

/**
 * 启动时确保用户已经登录。
 *
 * 1. 有Token：验证Token
 * 2. Token失效：清除Token
 * 3. 开发模式：要求选择模拟身份
 * 4. 正式模式：自动微信登录
 */
function ensureLogin() {
  const token = getToken();

  if (token) {
    return getCurrentUser().catch(function (error) {
      // 网络故障、服务器错误和权限不足不代表 Token 失效，保留登录并允许重试。
      if (!error || error.statusCode !== 401) return Promise.reject(error);
      logger.warn(
        '[本地Token失效]',
        error && error.statusCode ? 'HTTP ' + error.statusCode : '认证失败'
      );

      return loginWithoutToken();
    });
  }

  return loginWithoutToken();
}

/**
 * 当前没有有效Token时的处理。
 */
function loginWithoutToken() {
  if (config.DEV_MODE) {
    return Promise.reject({
      code: 'DEV_LOGIN_REQUIRED',
      message: '开发模式下请选择模拟登录身份'
    });
  }

  return wxLogin().then(function (loginData) {
    if (loginData && loginData.user) {
      return saveCurrentUser(loginData.user);
    }

    return getCurrentUser();
  });
}

/**
 * 获取本地Token。
 */
function getToken() {
  return wx.getStorageSync(TOKEN_KEY);
}

/**
 * 获取本地用户。
 */
function getLocalUser() {
  return wx.getStorageSync(USER_KEY);
}

/**
 * 清除登录状态。
 */
function clearLogin() {
  wx.removeStorageSync('diningContext');
  wx.removeStorageSync('restaurantSharedCart');
  wx.removeStorageSync('clearMenuCart');
  wx.removeStorageSync(TOKEN_KEY);

  wx.removeStorageSync(USER_KEY);
}

module.exports = {
  mockStaffLogin: mockStaffLogin,
  getAdminUser: getAdminUser,
  getMerchantUser: getMerchantUser,
  mockLogin: mockLogin,
  mockCustomerLogin: mockCustomerLogin,
  mockMerchantLogin: mockMerchantLogin,
  mockFastfoodOwnerLogin: mockFastfoodOwnerLogin,

  wxLogin: wxLogin,
  ensureLogin: ensureLogin,

  getCurrentUser: getCurrentUser,
  getToken: getToken,
  getLocalUser: getLocalUser,

  clearLogin: clearLogin
};
