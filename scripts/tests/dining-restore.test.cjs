const test=require('node:test'),assert=require('node:assert/strict'),fs=require('node:fs'),path=require('node:path'),vm=require('node:vm');
function runtime(options={}){
  let page,context=options.context || null,store=1;
  const storage=new Map([['token','t'],['user',{id:13,role:0}]]),routes=[],modals=[],calls=[];
  const bill={id:1,tableId:5,tableCode:'A01',state:'OPEN',locationVerificationRequired:false,...options.bill};
  const dining={context:()=>context,remember:b=>{context={billId:b.id,tableId:b.tableId};},forget:()=>{context=null;},
    mine:options.mine || (async()=>options.history || [bill]),detail:async id=>{calls.push('detail:'+id);return bill;}};
  const config={getConfig:async()=>({orderMode:options.mode===undefined?0:options.mode})};
  const tables={getAvailableTable:async()=>{if(options.disabled)throw new Error('餐桌已停用');return {id:5,tableCode:'A01',tableName:'大厅一号桌'};}};
  const restaurant={id:()=>store};
  const wx={getStorageSync:k=>storage.get(k),setStorageSync:(k,v)=>storage.set(k,v),navigateTo:o=>routes.push(o.url),showToast(){},showModal:o=>modals.push(o)};
  const modules={'../../utils/dining':dining,'../../utils/table':tables,'../../utils/restaurant-config':config,'../../utils/restaurant':restaurant};
  vm.runInNewContext(fs.readFileSync(path.resolve(__dirname,'../../miniapp/pages/menu/index.js'),'utf8'),{
    Page:p=>page=p,wx,require:n=>modules[n] || {log(){},error(){},warn(){}},setTimeout,clearTimeout
  });
  page.data={...page.data,totalCount:1,totalPrice:'50.00',cartItems:[{id:1,name:'菜品',price:50,quantity:1,subtotal:50}]};
  page.setData=v=>Object.assign(page.data,v);
  return {page,storage,routes,modals,calls,context:()=>context,changeStore:id=>store=id};
}
test('后端已入桌但没有扫码/本地账单记录：菜单恢复关系并可进入确认订单',async()=>{
  const r=runtime();await r.page.refreshOrderingContext();
  assert.equal(r.page.data.currentTable.id,5);assert.equal(r.context().billId,1);
  assert.equal(r.storage.has('entryContext'),false);
  r.page.goCheckout();assert.equal(r.modals.length,0);assert.equal(r.routes[0],'/pages/confirm/index');
  assert.equal(r.storage.get('checkoutData').tableInfo.tableCode,'A01');
});
test('定位过期或已锁定仍恢复身份，但拦截加菜并引导核对账单',async()=>{
  for(const bill of [{locationVerificationRequired:true},{state:'LOCKED'},{state:'SETTLED'}]){
    const r=runtime({bill});await r.page.refreshOrderingContext();r.page.goCheckout();
    assert.equal(r.routes.length,0);assert.equal(r.modals.length,1);assert.ok(r.page.data.tableError);
  }
});
test('停用餐桌、已结束账单不会作为可提交的当前用餐',async()=>{
  for(const options of [{disabled:true},{bill:{state:'CLOSED'}},{bill:{state:'CANCELED'}}]){
    const r=runtime(options);await r.page.refreshOrderingContext();r.page.goCheckout();
    assert.equal(r.page.data.currentTable,null);assert.equal(r.context(),null);assert.equal(r.routes.length,0);
  }
});
test('多桌未结束且无选择时不擅自绑定；有匹配本地账单时恢复指定桌',async()=>{
  const history=[{id:1,state:'OPEN',tableCode:'A01'},{id:2,state:'OPEN',tableCode:'B01'}];
  const r=runtime({history});await r.page.refreshOrderingContext();assert.equal(r.calls.length,0);assert.match(r.page.data.tableError,/多桌/);
  const chosen=runtime({history,context:{billId:1}});await chosen.page.refreshOrderingContext();assert.equal(chosen.page.data.currentTable.id,5);
});
test('换店、切账号及离开页面后，迟到的恢复结果不会污染新上下文',async()=>{
  for(const change of ['store','user','page']){
    let resolve;const r=runtime({mine:()=>new Promise(r=>resolve=r)});
    const pending=r.page.refreshOrderingContext();await new Promise(r=>setImmediate(r));
    if(change==='store')r.changeStore(2);
    if(change==='user')r.storage.set('user',{id:14,role:0});
    if(change==='page')r.page.orderingSequence++;
    resolve([{id:1,state:'OPEN'}]);await pending;
    assert.equal(r.page.data.currentTable,null);assert.equal(r.context(),null);assert.equal(r.calls.length,0);
  }
});
test('取餐模式不恢复堂食成员；查询失败不能退回信任旧缓存',async()=>{
  const pickup=runtime({mode:1});await pickup.page.refreshOrderingContext();assert.equal(pickup.calls.length,0);assert.equal(pickup.page.data.currentTable,null);
  const failed=runtime({context:{billId:1,tableId:5},mine:async()=>{throw new Error('网络中断');}});
  await failed.page.refreshOrderingContext();assert.equal(failed.context(),null);assert.equal(failed.page.data.tableError,'网络中断');
});
