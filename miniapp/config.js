/** 环境配置：隔离开发、体验和正式地址，提供页面及网络层所需开关。 */
/**
 * 后端地址按微信小程序版本隔离。
 *
 * develop：开发者工具使用本机，真机调试使用当前电脑局域网地址。
 * trial/release：获得 HTTPS 试用或正式域名后在这里明确配置；
 *                未配置时会直接提示，不会降级到不安全的局域网 HTTP。
 */
const DEVELOP_DEVTOOLS_BASE_URL = 'http://127.0.0.1:8080';

const DEVELOP_DEVICE_BASE_URL = 'http://192.168.1.6:8080';

const TRIAL_BASE_URL = '';
const RELEASE_BASE_URL = '';

function getEnvironmentVersion() {
  try {
    const accountInfo = wx.getAccountInfoSync();

    return (
      (accountInfo && accountInfo.miniProgram && accountInfo.miniProgram.envVersion) || 'develop'
    );
  } catch (error) {
    // 较旧开发工具不支持该 API 时，仅按开发环境处理。
    return 'develop';
  }
}

function isDevtools() {
  try {
    return wx.getSystemInfoSync().platform === 'devtools';
  } catch (error) {
    return false;
  }
}

const ENV_VERSION = getEnvironmentVersion();

const DEV_MODE = ENV_VERSION === 'develop';

let BASE_URL = '';

if (ENV_VERSION === 'develop') {
  BASE_URL = isDevtools() ? DEVELOP_DEVTOOLS_BASE_URL : DEVELOP_DEVICE_BASE_URL;
} else if (ENV_VERSION === 'trial') {
  BASE_URL = TRIAL_BASE_URL;
} else if (ENV_VERSION === 'release') {
  BASE_URL = RELEASE_BASE_URL;
}

const CONFIG_ERROR = BASE_URL
  ? !DEV_MODE && !/^https:\/\//i.test(BASE_URL)
    ? '体验版和正式版必须配置 HTTPS 后端地址'
    : ''
  : ENV_VERSION === 'trial'
    ? '尚未配置体验版 HTTPS 后端地址'
    : ENV_VERSION === 'release'
      ? '尚未配置正式版 HTTPS 后端地址'
      : '无法识别当前小程序运行环境';

/**
 * 正式微信登录接口，后端使用临时 code 换取真实身份。
 */
const WX_LOGIN_PATH = '/api/users/wx-login';

module.exports = {
  BASE_URL: BASE_URL,
  DEV_MODE: DEV_MODE,
  WX_LOGIN_PATH: WX_LOGIN_PATH,
  ENV_VERSION: ENV_VERSION,
  CONFIG_ERROR: CONFIG_ERROR
};
