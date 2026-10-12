/** 日志只保留故障标签与少量诊断字段，避免输出 Token、openid、订单备注或整份响应。 */
const config = require('../config');

function summarize(value) {
  if (!value || typeof value !== 'object') return value;
  const result = {};
  ['id', 'role', 'status', 'statusCode', 'code', 'message', 'errMsg'].forEach(function (key) {
    if (value[key] !== undefined) result[key] = value[key];
  });
  return result;
}

function write(level, args) {
  if (level === 'log' && !config.DEV_MODE) return;
  const values = Array.prototype.slice.call(args);
  // 生产环境只记录事件标签，详细诊断留在后端受控日志中。
  console[level].apply(console, config.DEV_MODE ? values.map(summarize) : values.slice(0, 1));
}

module.exports = {
  log: function () {
    write('log', arguments);
  },
  warn: function () {
    write('warn', arguments);
  },
  error: function () {
    write('error', arguments);
  }
};
