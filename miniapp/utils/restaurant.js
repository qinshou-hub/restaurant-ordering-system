/** 顾客主动选店；商家范围由后端绑定，不接受客户端授权。 */
const KEY = 'selectedRestaurant';
function current() { return wx.getStorageSync(KEY) || null; }
function id() { const r=current(); return r && Number(r.id) > 0 ? Number(r.id) : null; }
function select(restaurant) {
  if (!restaurant || !Number.isSafeInteger(Number(restaurant.id)) || Number(restaurant.id)<=0)
    throw new Error('请选择有效餐厅');
  if (id() !== Number(restaurant.id)) {
    ['restaurantSharedCart','checkoutData','pendingOrderRequest','clearMenuCart','entryContext','tableInfo','diningContext'].forEach(k=>wx.removeStorageSync(k));
    if(typeof getApp==='function') { const app=getApp(); if(app && app.globalData) app.globalData.entryContext=null; }
  }
  wx.setStorageSync(KEY,{id:Number(restaurant.id),name:restaurant.name || '餐厅 #'+restaurant.id});
}
function choose() { wx.navigateTo({url:'/pages/restaurants/index'}); }
module.exports={current,id,select,choose};
