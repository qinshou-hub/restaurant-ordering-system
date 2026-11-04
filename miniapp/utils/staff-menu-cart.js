/** 服务员草稿独立于顾客购物车，并绑定员工、餐厅、当次账单。 */
function key(userId,restaurantId,billId){
  if(![userId,restaurantId,billId].every(v=>Number.isSafeInteger(Number(v)) && Number(v)>0))throw new Error('代点身份或账单无效');
  return 'staffMenuDraft:v1:'+userId+':'+restaurantId+':'+billId;
}
function itemKey(dish,selections){
  if(dish.dishType!=='PACKAGE')return 'dish:'+dish.id;
  return 'package:'+dish.id+':'+selections.map(s=>[Number(s.groupId),Number(s.optionId),Number(s.quantity || 1)]).sort((a,b)=>a[0]-b[0] || a[1]-b[1]).map(a=>a.join('=')).join(':');
}
function summary(items){
  const count=items.reduce((n,i)=>n+i.quantity,0),cents=items.reduce((n,i)=>n+Math.round(i.price*100)*i.quantity,0);
  return {count,total:(cents/100).toFixed(2)};
}
module.exports={key,itemKey,summary};
