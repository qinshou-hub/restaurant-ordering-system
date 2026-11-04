const network=require('./request');
const restaurant=require('./restaurant');
const KEY='diningContext';
function context(){
  const c=wx.getStorageSync(KEY),u=wx.getStorageSync('user');
  return c && u && c.restaurantId===restaurant.id() && c.userId===u.id ? c : null;
}
function remember(bill){
  const user=wx.getStorageSync('user');
  if(user)wx.setStorageSync(KEY,{restaurantId:restaurant.id(),userId:user.id,billId:bill.id,tableId:bill.tableId,tableCode:bill.tableCode});
}
function requestId(){return 'd-'+Date.now().toString(36)+'-'+Math.random().toString(36).slice(2)+'-'+Math.random().toString(36).slice(2);}
function mutation(url,data,method){
  const user=wx.getStorageSync('user') || {};
  const scope=user.role===1?user.restaurantId:restaurant.id();
  const key='diningPending:'+user.id+':'+scope;
  const signature=JSON.stringify([url,data || {}]);
  const old=wx.getStorageSync(key);
  const id=old && old.signature===signature?old.id:requestId();
  wx.setStorageSync(key,{signature,id});
  return network.request({url,method:method || 'PUT',data:Object.assign({},data,{clientRequestId:id})})
    .then(result=>{const pending=wx.getStorageSync(key);if(pending && pending.id===id)wx.removeStorageSync(key);return result;});
}
function format(bill){
  const stateNames={OPEN:'用餐中',LOCKED:'申请结账中',SETTLED:'已收款 · 待结束',CLOSED:'已结束',CANCELED:'已取消'};
  return Object.assign({},bill,{stateText:stateNames[bill.state] || bill.state,totalText:Number(bill.total || 0).toFixed(2),pendingText:Number(bill.pendingTotal || 0).toFixed(2),paidText:Number(bill.paidAmount || 0).toFixed(2),
    batches:(bill.batches || []).map(b=>Object.assign({},b,{stateText:{PENDING:'待确认 · 等待服务员核对',REJECTED:'已拒绝',MAKING:'制作中',READY:'已出餐 · 等待上菜',SERVED:'已上菜',VOID:'已退整批'}[b.state] || b.state,timeText:(b.submittedAt || '').replace('T',' ').slice(5,16),totalText:Number(b.total || 0).toFixed(2),
      lines:(b.lines || []).map(l=>Object.assign({},l,{priceText:Number(l.unitPrice || 0).toFixed(2),subtotalText:Number(l.subtotal || 0).toFixed(2),remaining:l.quantity-l.returnedQuantity}))}))});
}
function qs(data){return Object.keys(data).map(k=>encodeURIComponent(k)+'='+encodeURIComponent(data[k])).join('&');}
module.exports={
  context,remember,requestId,format,
  forget:()=>wx.removeStorageSync(KEY),
  join:(tableId,location)=>network.request({url:'/api/dining/join',method:'POST',data:{tableId,location}}),
  locationChallenge:tableId=>network.request({url:'/api/dining/location-challenge',method:'POST',data:{tableId}}),
  mine:()=>network.request({url:'/api/dining/my'}),
  detail:(id,manager)=>network.request({url:'/api/dining/'+(manager?'manage/':'')+'bills/'+id}),
  reviewFile:(id,batch)=>network.download({url:'/api/dining/manage/bills/'+id+'/batches/'+batch+'/review-sheet',includeFileName:true}),
  board:()=>network.request({url:'/api/dining/manage/board'}),
  open:tableId=>mutation('/api/dining/manage/open',{tableId},'POST'),
  submit:(id,data)=>network.request({url:'/api/dining/bills/'+id+'/batches',method:'POST',data}),
  submitForGuest:(id,data)=>mutation('/api/dining/manage/bills/'+id+'/batches',data,'POST'),
  change:(id,action,data,manager)=>mutation('/api/dining/'+(manager?'manage/':'')+'bills/'+id+'/'+action,data),
  report:(criteria,page)=>network.request({url:'/api/dining/manage/reports?'+qs(Object.assign({},criteria,{page:page || 0}))}),
  analytics:days=>network.request({url:'/api/dining/manage/analytics?days='+days}),
  exportFile:criteria=>network.download({url:'/api/dining/manage/reports/export?'+qs(criteria),includeFileName:true})
};
