const config = require('../config');

const displayImageCache = {};

/**
 * 将后端返回的相对图片地址转换成小程序可访问的完整地址。
 *
 * 完整的HTTP(S)地址保持不变，便于以后迁移到OSS/COS。
 */
function buildImageUrl(imageUrl) {
  const value = String(
    imageUrl || ''
  ).trim();

  if (!value) {
    return '';
  }

  if (/^https?:\/\//i.test(value)) {
    return value;
  }

  return config.BASE_URL +
    (value.indexOf('/') === 0
      ? value
      : '/' + value);
}

/**
 * 真机的 image 组件可能拒绝直接渲染局域网 HTTP 资源。
 * 先通过微信下载 API 保存到临时目录，再使用本地临时路径展示。
 */
function prepareImageUrl(imageUrl) {
  const remoteUrl = buildImageUrl(imageUrl);
  const platform =
    wx.getSystemInfoSync().platform;

  if (
    !remoteUrl ||
    platform === 'devtools' ||
    !/^https?:\/\//i.test(remoteUrl)
  ) {
    return Promise.resolve(remoteUrl);
  }

  if (displayImageCache[remoteUrl]) {
    return Promise.resolve(
      displayImageCache[remoteUrl]
    );
  }

  return new Promise(function (resolve) {
    wx.downloadFile({
      url: remoteUrl,

      success: function (response) {
        if (
          response.statusCode === 200 &&
          response.tempFilePath
        ) {
          displayImageCache[remoteUrl] =
            response.tempFilePath;
          resolve(response.tempFilePath);
          return;
        }

        console.error('[菜品图片下载失败]', {
          imageUrl: remoteUrl,
          statusCode: response.statusCode,
          response: response
        });
        resolve(remoteUrl);
      },

      fail: function (error) {
        console.error('[菜品图片下载失败]', {
          imageUrl: remoteUrl,
          error: error
        });
        resolve(remoteUrl);
      }
    });
  });
}

module.exports = {
  buildImageUrl: buildImageUrl,
  prepareImageUrl: prepareImageUrl
};
