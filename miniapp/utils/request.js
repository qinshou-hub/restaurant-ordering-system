const config = require('../config');

function createError(message, statusCode, data) {
  return {
    message: message || '请求失败',
    statusCode: statusCode || 0,
    data: data || null
  };
}

function request(options) {
  const requestOptions = options || {};

  if (config.CONFIG_ERROR) {
    return Promise.reject(
      createError(
        config.CONFIG_ERROR,
        0,
        null
      )
    );
  }

  const url = requestOptions.url;
  const method = requestOptions.method || 'GET';
  const data = requestOptions.data || {};
  const needAuth = requestOptions.needAuth !== false;
  const customHeader = requestOptions.header || {};

  if (!url) {
    return Promise.reject(
      createError(
        '请求地址不能为空',
        0,
        null
      )
    );
  }

  const token = wx.getStorageSync('token');

  if (needAuth && !token) {
    return Promise.reject(
      createError(
        '本地没有Token，请先登录',
        401,
        null
      )
    );
  }

  const header = Object.assign(
    {
      'Content-Type': 'application/json'
    },
    customHeader
  );

  if (needAuth && token) {
    header.Authorization =
      'Bearer ' + token;
  }

  return new Promise(function (resolve, reject) {
    wx.request({
      url: config.BASE_URL + url,
      method: method,
      data: data,
      header: header,
      timeout: 10000,

      success: function (res) {
        const statusCode = res.statusCode;
        const responseData = res.data;

        // 只记录请求元数据，避免登录响应中的 Token、openid
        // 或其他业务数据出现在开发者工具控制台。
        console.log(
          '[请求完成]',
          method,
          url,
          statusCode
        );

        // Token无效或过期时清除本地登录状态
        if (statusCode === 401) {
          wx.removeStorageSync('token');
          wx.removeStorageSync('user');
        }

        const httpSuccess =
          statusCode >= 200 &&
          statusCode < 300;

        // HTTP状态码不是2xx
        if (!httpSuccess) {
          const httpErrorMessage =
            responseData &&
            responseData.message
              ? responseData.message
              : '请求失败，HTTP状态码：' +
                statusCode;

          reject(
            createError(
              httpErrorMessage,
              statusCode,
              responseData
            )
          );

          return;
        }

        /*
         * 判断后端返回的是否为统一Result格式：
         *
         * {
         *   code: 200,
         *   message: "success",
         *   data: ...
         * }
         */
        const isResultObject =
          responseData !== null &&
          typeof responseData === 'object' &&
          !Array.isArray(responseData) &&
          Object.prototype.hasOwnProperty.call(
            responseData,
            'code'
          );

        // 后端返回统一Result格式
        if (isResultObject) {
          if (responseData.code === 200) {
            resolve(responseData.data);
          } else {
            reject(
              createError(
                responseData.message ||
                  '业务处理失败',
                statusCode,
                responseData
              )
            );
          }

          return;
        }

        /*
         * 后端直接返回数组、字符串或普通对象时，
         * 只要HTTP状态码为2xx，就直接认为成功。
         *
         * /api/categories/menu 当前返回的就是数组。
         */
        resolve(responseData);
      },

      fail: function (error) {
        console.error(
          '[网络请求失败]',
          method,
          url,
          error && error.errMsg
            ? error.errMsg
            : '未知网络错误'
        );

        reject(
          createError(
            '网络请求失败，请确认后端已启动且地址正确',
            0,
            error
          )
        );
      }
    });
  });
}

module.exports = {
  request: request
};
