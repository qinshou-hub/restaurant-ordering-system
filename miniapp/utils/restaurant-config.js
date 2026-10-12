/** 餐厅配置接口：公开读取模式，经营者请求保存设置。 */
const requestUtil = require('./request');

/**
 * 公开读取餐厅配置。
 *
 * GET /api/config
 */
function getConfig() {
  return requestUtil.request({
    url: '/api/config',
    method: 'GET',
    needAuth: false
  });
}

/**
 * 商家修改餐厅配置。
 *
 * PUT /api/config
 */
function updateConfig(configData) {
  return requestUtil.request({
    url: '/api/config',
    method: 'PUT',
    needAuth: true,
    data: configData
  });
}

module.exports = {
  getConfig: getConfig,

  updateConfig: updateConfig
};
