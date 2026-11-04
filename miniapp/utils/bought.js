/** 顾客私有历史与虚拟分类；服务器预览才决定哪些历史菜品可以再次选购。 */
const network = require('./request');
const auth = require('./auth');
const image = require('./image');
function getHistory() {
  if (!auth.getToken())
    return Promise.resolve({
      enabled: true,
      latest: null,
      dishes: [],
      message: '登录后可查看买过的菜品'
    });
  return network
    .request({ url: '/api/orders/bought' })
    .then((data) => Object.assign({ enabled: true }, data))
    .catch((error) => {
      if (error.statusCode === 403) return { enabled: false };
      return {
        enabled: true,
        latest: null,
        dishes: [],
        message:
          error.statusCode === 401
            ? '请重新登录后查看购买历史'
            : '购买历史暂不可用，可重新加载菜单重试'
      };
    });
}
function preview(orderId, sourceType) {
  return network.request({ url: sourceType === 'DINE_IN' ? '/api/dining/bills/'+orderId+'/reorder-preview' : '/api/orders/' + orderId + '/reorder-preview' });
}
function formatPreview(data) {
  return Object.assign({}, data, {
    totalText: Number(data.currentTotal || 0).toFixed(2),
    historicalTotalText:
      data.historicalTotal == null ? '金额缺失' : Number(data.historicalTotal).toFixed(2),
    timeText: data.createTime ? data.createTime.replace('T', ' ').slice(0, 16) : '历史订单',
    availableCount: data.items.filter((row) => row.available).length,
    items: data.items.map((row) =>
      Object.assign({}, row, {
        imageUrl: image.buildImageUrl(row.imageUrl),
        priceText: row.price == null ? '不可购买' : Number(row.price).toFixed(2),
        historicalPriceText:
          row.historicalPrice == null ? '未知' : Number(row.historicalPrice).toFixed(2),
        selectionText: (function () {
          const text = (row.selections || [])
            .map((s) => s.groupName + '：' + s.dishName + ' ×' + s.quantity)
            .join('；');
          return text.length > 500
            ? text.slice(0, 500) + '…（搭配摘要过长，请到订单详情核对完整内容）'
            : text;
        })(),
        selections: []
      })
    )
  });
}
function makeCategory(history, categories) {
  if (!history || !history.enabled) return null;
  const current = {};
  categories.forEach((category) =>
    category.dishes.forEach((dish) => {
      current[dish.id] = dish;
    })
  );
  return {
    id: -1,
    name: '买过',
    displayNameLines: ['买过'],
    virtualBought: true,
    message: history.message || '',
    latest: history.latest ? formatPreview(history.latest) : null,
    dishes: (history.dishes || []).map((row) =>
      Object.assign({}, row, current[row.id] || {}, {
        boughtCount: row.boughtCount,
        boughtUnavailable: !row.available || !current[row.id],
        unavailableReason: row.reason || (!current[row.id] ? '当前暂不可选' : ''),
        imageUrl: image.buildImageUrl((current[row.id] || row).imageUrl),
        quantity: (current[row.id] || {}).quantity || 0
      })
    )
  };
}
function signature(data) {
  return JSON.stringify({
    sourceType: data.sourceType || 'ORDER',
    orderId: data.orderId,
    items: data.items,
    differences: data.differences,
    currentTotal: data.currentTotal
  });
}
function cartLines(data) {
  return data.items
    .filter((row) => row.available)
    .map((row) => ({
      id: row.dishId,
      name: row.name,
      imageUrl: image.buildImageUrl(row.imageUrl),
      price: Number(row.price),
      quantity: row.quantity,
      dishType: row.dishType,
      packageSelections: row.selections || []
    }));
}
module.exports = { getHistory, preview, formatPreview, makeCategory, signature, cartLines };
