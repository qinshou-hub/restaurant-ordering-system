const config = require('../config');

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

module.exports = {
  buildImageUrl: buildImageUrl
};
