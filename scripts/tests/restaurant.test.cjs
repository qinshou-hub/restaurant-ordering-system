const test=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs'),path=require('node:path'),vm=require('node:vm');
const root=path.resolve(__dirname,'../../miniapp');
function runtime(){
  const storage=new Map([['token','t'],['user',{id:1,role:0}]]),requests=[];
  const app={globalData:{entryContext:{tableCode:'A01'}}};
  const wx={getStorageSync:k=>storage.get(k),setStorageSync:(k,v)=>storage.set(k,v),removeStorageSync:k=>storage.delete(k),
    request:r=>requests.push(r),uploadFile:r=>requests.push(r),downloadFile:r=>requests.push(r),
    getFileSystemManager:()=>({unlink(){}}),navigateTo(){},switchTab(){}};
  const cache=new Map();
  function load(file){
    file=path.resolve(root,file);
    if(file===path.join(root,'config.js'))return {BASE_URL:'https://test.invalid'};
    if(cache.has(file))return cache.get(file).exports;
    const mod={exports:{}};cache.set(file,mod);
    vm.runInNewContext(fs.readFileSync(file,'utf8'),{module:mod,wx,getApp:()=>app,require:n=>load(path.resolve(path.dirname(file),n+'.js'))});
    return mod.exports;
  }
  return {storage,requests,wx,app,load};
}
test('换店清空购物车、结算草稿与旧扫码上下文；同店刷新保留购物车',()=>{
  const r=runtime(),store=r.load('utils/restaurant.js');
  store.select({id:1,name:'A'});
  for(const k of ['restaurantSharedCart','checkoutData','pendingOrderRequest','entryContext'])r.storage.set(k,{old:true});
  store.select({id:1,name:'A更新'});
  assert.ok(r.storage.has('restaurantSharedCart'));
  store.select({id:2,name:'B'});
  for(const k of ['restaurantSharedCart','checkoutData','pendingOrderRequest','entryContext'])assert.equal(r.storage.has(k),false);
  assert.equal(r.app.globalData.entryContext,null);
  assert.equal(store.id(),2);
});
test('普通请求和上传发送所选餐厅；商家使用绑定餐厅且覆盖外部传入的头',async()=>{
  const r=runtime(),store=r.load('utils/restaurant.js'),network=r.load('utils/request.js');
  store.select({id:3});
  let p=network.request({url:'/api/dishes',header:{'X-Restaurant-Id':'999'}});
  assert.equal(r.requests[0].header['X-Restaurant-Id'],'3');
  r.requests[0].success({statusCode:200,data:{code:200,data:[]}});await p;
  r.storage.set('user',{id:2,role:1,restaurantId:8});
  p=network.upload({url:'/api/ocr/recognize',filePath:'/tmp/a.png'});
  assert.equal(r.requests[1].header['X-Restaurant-Id'],'8');
  r.requests[1].success({statusCode:200,data:JSON.stringify({code:200,data:{}})});await p;
});
test('换店后旧菜单、账号改绑后的旧响应不能覆盖当前页面',async()=>{
  const r=runtime(),store=r.load('utils/restaurant.js'),network=r.load('utils/request.js');
  store.select({id:1});
  let p=network.request({url:'/api/dishes',needAuth:false});
  store.select({id:2});
  r.requests[0].success({statusCode:200,data:{code:200,data:[{name:'旧店'}]}});
  await assert.rejects(p,e=>e.statusCode===409);
  r.storage.set('user',{id:3,role:1,restaurantId:1});
  p=network.request({url:'/api/orders/manage'});
  r.storage.set('user',{id:3,role:1,restaurantId:2});
  r.requests[1].success({statusCode:200,data:[]});
  await assert.rejects(p,e=>e.statusCode===409);
});
test('无餐厅快照的旧版购物车不会混入，已保存购物车按店隔离',()=>{
  const r=runtime(),store=r.load('utils/restaurant.js'),cart=r.load('utils/cart.js');
  store.select({id:1});
  r.storage.set('restaurantSharedCart',{items:[{id:1,name:'旧数据',quantity:1,price:10}]});
  assert.equal(cart.getSummary().items.length,0);
  r.storage.set('restaurantSharedCart',{restaurantId:2,items:[{id:1,name:'其他店',quantity:1,price:10}]});
  assert.equal(cart.getSummary().items.length,0);
  r.storage.set('restaurantSharedCart',{restaurantId:1,items:[{id:1,name:'本店',quantity:1,price:10}]});
  assert.equal(cart.getSummary().items[0].name,'本店');
});
test('商家未绑定餐厅不可进入经营页面',async()=>{
  const r=runtime(),auth=r.load('utils/auth.js');
  const p=auth.getMerchantUser();
  r.requests[0].success({statusCode:200,data:{code:200,data:{id:4,role:1,restaurantId:null}}});
  await assert.rejects(p,e=>e.statusCode===403 && /分配餐厅/.test(e.message));
});
