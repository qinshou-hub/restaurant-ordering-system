/**
 * 网络层：统一普通请求与文件上传的认证、响应解析和错误格式。
 * 只向固定后端发送请求；401 只清除发起该请求的旧登录状态。
 */
const config = require('../config');
const restaurant = require('./restaurant');
function scopeHeader() {
  const user = wx.getStorageSync('user');
  const id = user && Number(user.role)===1 ? user.restaurantId : restaurant.id();
  return id ? {'X-Restaurant-Id': String(id)} : {};
}
function scopeVersion() {
  const user=wx.getStorageSync('user') || {};
  return JSON.stringify([restaurant.id(), user.id || null, user.role, user.restaurantId || null]);
}

function createError(message, statusCode, data) {
  return { message: message || '请求失败', statusCode: statusCode || 0, data: data || null };
}

function clearExpiredLogin(statusCode, token) {
  if (statusCode === 401 && token && wx.getStorageSync('token') === token) {
    wx.removeStorageSync('token');
    wx.removeStorageSync('user');
    wx.removeStorageSync('restaurantSharedCart');
    wx.removeStorageSync('clearMenuCart');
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
    settings.header, scopeHeader()
  );
  if (token) header.Authorization = 'Bearer ' + token;
  const selected = scopeVersion();
  const scoped = /^\/api\/(dishes|categories|tables|orders|analytics|config|ocr|dining|staff)(\/|\?|$)/.test(settings.url);
  return new Promise(function (resolve, reject) {
    const callbacks = {
      url: config.BASE_URL + settings.url,
      header: header,
      timeout: settings.timeout || (upload ? 30000 : 10000),
      success: function (response) {
        try {
          if (scoped && (selected !== scopeVersion() || (token && token !== wx.getStorageSync('token'))))
            throw createError('餐厅或账号已切换，请刷新后重试', 409);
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

/** 带身份下载文件：Token 只放在固定后端的请求头，绝不放入 URL。 */
function download(options) {
  const settings = options || {};
  if (config.CONFIG_ERROR) return Promise.reject(createError(config.CONFIG_ERROR));
  if (typeof settings.url !== 'string' || !/^\/(?!\/)/.test(settings.url)) {
    return Promise.reject(createError('请求地址必须是后端相对路径'));
  }
  const token = wx.getStorageSync('token');
  if (!token) return Promise.reject(createError('请先登录', 401));
  const selected = scopeVersion();
  return new Promise(function (resolve, reject) {
    let responseHeaders = {};
    const task = wx.downloadFile({
      url: config.BASE_URL + settings.url,
      header: Object.assign({ Authorization: 'Bearer ' + token }, scopeHeader()),
      timeout: 60000,
      success: function (response) {
        if (selected !== scopeVersion() || token !== wx.getStorageSync('token')) {
          removeTemporaryFile(response.tempFilePath);
          reject(createError('餐厅或账号已切换，请重新导出',409)); return;
        }
        clearExpiredLogin(response.statusCode, token);
        if (response.statusCode >= 200 && response.statusCode < 300 && response.tempFilePath) {
          if (settings.includeFileName) {
            let fileName = '';
            try {
              const headers = Object.assign({}, responseHeaders, response.header || {});
              const key = Object.keys(headers).find(
                (name) => name.toLowerCase() === 'x-export-filename'
              );
              if (key) fileName = decodeURIComponent(headers[key]);
            } catch (error) {
              /* 不能用未经校验的响应头拼接文件路径。 */
            }
            resolve({ filePath: response.tempFilePath, fileName: fileName });
          } else resolve(response.tempFilePath);
          return;
        }
        let message = response.statusCode === 401 ? '请重新登录' : '导出失败，请稍后重试';
        // 后端业务错误仍返回 JSON，不能把它当成 Excel 文件打开。
        try {
          const fs = wx.getFileSystemManager();
          if (response.tempFilePath) {
            const body = JSON.parse(fs.readFileSync(response.tempFilePath, 'utf8'));
            message = body.message || message;
          }
        } catch (error) {
          /* 无法解析时使用安全的通用提示。 */
        }
        removeTemporaryFile(response.tempFilePath);
        reject(createError(message, response.statusCode));
      },
      fail: function () {
        reject(createError('下载失败，请检查网络连接'));
      }
    });
    if (task && typeof task.onHeadersReceived === 'function') {
      task.onHeadersReceived(function (event) {
        responseHeaders = event.header || {};
      });
    }
  });
}

function removeTemporaryFile(path) {
  if (!path) return;
  try {
    wx.getFileSystemManager().unlink({ filePath: path, fail: function () {} });
  } catch (error) {
    /* 已被微信清理。 */
  }
}

module.exports = {
  request: request,
  upload: upload,
  download: download,
  removeTemporaryFile: removeTemporaryFile
};
