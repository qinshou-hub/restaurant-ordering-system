/** 组合查询、分页、导出使用同一份已提交条件，不从屏幕列表拼接导出数据。 */
const network = require('./request');

function filters(value) {
  const source = value || {};
  const result = {};
  ['from', 'to', 'code', 'orderId', 'status', 'orderType'].forEach(function (key) {
    const text =
      source[key] === undefined || source[key] === null ? '' : String(source[key]).trim();
    if (text !== '') result[key] = text;
  });
  if (result.from && result.to && result.from > result.to)
    throw new Error('开始日期不能晚于结束日期');
  if (
    result.orderId &&
    (!/^[1-9]\d*$/.test(result.orderId) || !Number.isSafeInteger(Number(result.orderId)))
  )
    throw new Error('订单ID必须是有效正整数');
  if (result.status && !/^[0-4]$/.test(result.status)) throw new Error('订单状态无效');
  if (result.orderType && !/^[01]$/.test(result.orderType)) throw new Error('用餐方式无效');
  if (result.code && result.code.length > 30) throw new Error('桌号或取餐号不能超过30个字符');
  return result;
}
function query(values) {
  return Object.keys(values)
    .map((key) => encodeURIComponent(key) + '=' + encodeURIComponent(values[key]))
    .join('&');
}
function search(criteria, page) {
  return network.request({
    url:
      '/api/orders/manage/report?' +
      query(Object.assign({}, filters(criteria), { page: page, size: 20 }))
  });
}
function exportFile(criteria) {
  return network
    .download({
      url: '/api/orders/manage/report/export?' + query(filters(criteria)),
      includeFileName: true
    })
    .then(function (file) {
      // 下载、预览、发送复用同一个服务器文件名，不各自生成时间戳。
      if (
        !file.fileName ||
        file.fileName.length > 200 ||
        /[\\/:*?"<>|\x00-\x1f\x7f]/.test(file.fileName) ||
        !file.fileName.startsWith('订单导出_') ||
        !file.fileName.endsWith('.xlsx')
      ) {
        network.removeTemporaryFile(file.filePath);
        throw new Error('无法取得有效导出文件名，请重启后端并重试；若微信版本过旧，请更新微信');
      }
      return new Promise(function (resolve, reject) {
        const fs = wx.getFileSystemManager();
        const directory = wx.env.USER_DATA_PATH + '/order-exports';
        const target = directory + '/' + file.fileName;
        function fail() {
          network.removeTemporaryFile(file.filePath);
          reject(new Error('导出文件命名保存失败，请检查微信存储空间后重试'));
        }
        function copy() {
          fs.copyFile({
            srcPath: file.filePath,
            destPath: target,
            success: function () {
              network.removeTemporaryFile(file.filePath);
              resolve({ filePath: target, fileName: file.fileName });
            },
            fail: fail
          });
        }
        // 已存在的目录也可以继续用；不删除目录中任何其他文件。
        fs.access({
          path: directory,
          success: copy,
          fail: function () {
            fs.mkdir({ dirPath: directory, recursive: true, success: copy, fail: fail });
          }
        });
      });
    });
}
module.exports = { filters: filters, search: search, exportFile: exportFile };
