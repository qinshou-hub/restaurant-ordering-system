/**
 * 网络层：统一普通请求与文件上传的认证、响应解析和错误格式。
 * 只向固定后端发送请求；401 只清除发起该请求的旧登录状态。
 */
const config = require('../config');

function createError(message, statusCode, data) {
  return { message: message || '请求失败', statusCode: statusCode || 0, data: data || null };
}

function clearExpiredLogin(statusCode, token) {
  if (statusCode === 401 && token && wx.getStorageSync('token') === token) {
    wx.removeStorageSync('token');
    wx.removeStorageSync('user');
  }
}

function unwrapResponse(response, token, parseJson, requireResult) {
  const status = response.statusCode;
  clearExpiredLogin(status, token);
  let body = response.data;
  if (parseJson && typeof body === 'string') {
    try {
      body = JSON.parse(body);
    } catch (error) {
      throw createError('服务器响应格式错误', status);
    }
  }
  if (status < 200 || status >= 300) {
    throw createError((body && body.message) || '请求失败，HTTP状态码：' + status, status, body);
  }
  const isResult =
    body &&
    typeof body === 'object' &&
    !Array.isArray(body) &&
    Object.prototype.hasOwnProperty.call(body, 'code');
  if (isResult) {
    if (body.code !== 200) throw createError(body.message || '业务处理失败', status, body);
    return body.data;
  }
  if (requireResult) throw createError('服务器响应格式错误', status);
  // 兼容目前直接返回数组或对象的订单接口。
  return body;
}

function send(options, upload) {
  const settings = options || {};
  if (config.CONFIG_ERROR) return Promise.reject(createError(config.CONFIG_ERROR));
  if (typeof settings.url !== 'string' || !/^\/(?!\/)/.test(settings.url)) {
    return Promise.reject(createError('请求地址必须是后端相对路径'));
  }
  if (upload && !settings.filePath) return Promise.reject(createError('没有找到待上传图片'));
  const needAuth = settings.needAuth !== false;
  const token = needAuth ? wx.getStorageSync('token') : '';
  if (needAuth && !token) return Promise.reject(createError('请先登录', 401));

  const header = Object.assign(
    upload ? {} : { 'Content-Type': 'application/json' },
    settings.header
  );
  if (token) header.Authorization = 'Bearer ' + token;
  return new Promise(function (resolve, reject) {
    const callbacks = {
      url: config.BASE_URL + settings.url,
      header: header,
      timeout: settings.timeout || (upload ? 30000 : 10000),
      success: function (response) {
        try {
          resolve(unwrapResponse(response, token, upload, upload));
        } catch (error) {
          reject(error);
        }
      },
      fail: function (error) {
        reject(
          createError(settings.errorMessage || '网络请求失败，请检查网络与后端连接', 0, error)
        );
      }
    };
    if (upload) {
      wx.uploadFile(
        Object.assign(callbacks, {
          filePath: settings.filePath,
          name: settings.name || 'file'
        })
      );
    } else {
      wx.request(
        Object.assign(callbacks, {
          method: settings.method || 'GET',
          data: settings.data === undefined ? {} : settings.data
        })
      );
    }
  });
}

function request(options) {
  return send(options, false);
}
function upload(options) {
  return send(options, true);
}

module.exports = { request: request, upload: upload };
