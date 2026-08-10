/**
 * 后端基础地址
 *
 * 微信开发者工具模拟器中，
 * 127.0.0.1 指向当前电脑。
 */
const BASE_URL =
  'http://127.0.0.1:8080';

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