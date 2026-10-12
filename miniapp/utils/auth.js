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

  wx.setStorageSync(TOKEN_KEY, loginData.token);

  wx.setStorageSync(USER_KEY, loginData.user || null);

  return loginData;
}

/**
 * 保存 /api/users/me 返回的用户。
 */
function saveCurrentUser(user) {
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
  return mockLoginByUser('miniapp_mock_merchant_001', '小程序测试商家');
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
    if (role !== 1 && role !== 2) {
      return Promise.reject({ message: '当前账号没有商家权限', statusCode: 403 });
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
  wx.removeStorageSync(TOKEN_KEY);

  wx.removeStorageSync(USER_KEY);
}

module.exports = {
  getMerchantUser: getMerchantUser,
  mockLogin: mockLogin,
  mockCustomerLogin: mockCustomerLogin,
  mockMerchantLogin: mockMerchantLogin,

  wxLogin: wxLogin,
  ensureLogin: ensureLogin,

  getCurrentUser: getCurrentUser,
  getToken: getToken,
  getLocalUser: getLocalUser,

  clearLogin: clearLogin
};
