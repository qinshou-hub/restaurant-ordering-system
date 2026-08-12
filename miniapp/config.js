/**
 * 后端基础地址
 *
 * 开发者工具模拟器通过 127.0.0.1 访问本机后端。
 * 真机调试通过电脑的局域网 IPv4 地址访问后端。
 * 手机和电脑需要连接同一个 Wi-Fi；更换网络后需要重新确认局域网地址。
 */
const IS_DEVTOOLS =
  wx.getSystemInfoSync().platform === 'devtools';

const BASE_URL =
  IS_DEVTOOLS
    ? 'http://127.0.0.1:8080'
    : 'http://192.168.1.11:8080';

/**
 * 开发模式开关
 *
 * true：
 * 保留顾客和商家模拟登录。
 *
 * false：
 * 不显示模拟登录，
 * 没有Token时自动调用微信登录。
 *
 * 当前必须保持 true，
 * 因为后端 /api/users/wx-login
 * 还没有实现。
 */
const DEV_MODE = true;

/**
 * 正式微信登录接口。
 *
 * 本轮只预留，
 * 下一阶段实现后端接口。
 */
const WX_LOGIN_PATH =
  '/api/users/wx-login';

module.exports = {
  BASE_URL: BASE_URL,
  DEV_MODE: DEV_MODE,
  WX_LOGIN_PATH: WX_LOGIN_PATH
};
