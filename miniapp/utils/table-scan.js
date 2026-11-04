/** 只接受本项目的餐桌入口；二维码不授予入桌权限。 */
const restaurant=require('./restaurant');
const KEY='pendingTableScan';
function validate(entry) {
  const restaurantId=Number(entry.restaurantId),tableCode=String(entry.tableCode || '').trim();
  if(!Number.isSafeInteger(restaurantId) || restaurantId<=0 || !tableCode || tableCode.length>30)
    throw new Error('这不是有效的餐桌码，请扫描桌面上的本小程序餐桌码');
  return {restaurantId,tableCode};
}
function parse(result) {
  const raw=String(result.path || result.result || '');
  if(!/^\/?pages\/index\/index(?:\.html)?\?/.test(raw))throw new Error('请扫描本小程序的餐桌码');
  const params={};
  raw.slice(raw.indexOf('?')+1).split('&').forEach(part=>{
    const at=part.indexOf('=');if(at<0)return;
    const key=part.slice(0,at);
    if(key!=='restaurantId' && key!=='tableCode')return;
    if(Object.prototype.hasOwnProperty.call(params,key))throw new Error('餐桌码参数重复');
    try{params[key]=decodeURIComponent(part.slice(at+1));}catch(e){throw new Error('餐桌码格式错误');}
  });
  return validate(params);
}
function remember(entry) {
  const value=validate(entry);
  restaurant.select({id:value.restaurantId});
  // 清除旧桌的选择，但不改变服务器上任何账单或菜品。
  ['tableInfo','checkoutData','diningContext'].forEach(k=>wx.removeStorageSync(k));
  wx.setStorageSync('entryContext',value);
  wx.setStorageSync(KEY,Object.assign({},value,{createdAt:Date.now()}));
  return value;
}
function pending(){
  const value=wx.getStorageSync(KEY);
  if(!value)return null;
  if(!value.createdAt || Date.now()-value.createdAt>10*60*1000){wx.removeStorageSync(KEY);return null;}
  return value;
}
function take(){const value=pending();if(value)wx.removeStorageSync(KEY);return value;}
module.exports={parse,remember,pending,take};
