const test=require('node:test'),assert=require('node:assert/strict');
const fs=require('node:fs'),path=require('node:path'),vm=require('node:vm');
const root=path.resolve(__dirname,'../../miniapp'),tick=()=>new Promise(r=>setImmediate(r));
function runtime(){
  const storage=new Map(),routes=[],events=[];
  let app,page;let selected=1;
  const restaurant={id:()=>selected,select:r=>{selected=r.id;},choose:()=>events.push('choose')};
  const wx={getStorageSync:k=>storage.get(k),setStorageSync:(k,v)=>storage.set(k,v),removeStorageSync:k=>storage.delete(k),
    navigateTo:o=>routes.push(o.url),reLaunch:o=>{routes.push(o.url);o.success();},switchTab:o=>{routes.push(o.url);o.success();},scanCode:o=>{wx.scanner=o;}};
  const mod={exports:{}};
  vm.runInNewContext(fs.readFileSync(path.join(root,'utils/table-scan.js'),'utf8'),{module:mod,require:()=>restaurant,wx});
  const scan=mod.exports;
  const bill={id:8,tableId:4,tableCode:'A01'};
  const api={mine:async()=>[],context:()=>null,locationChallenge:async()=>{events.push('challenge');return {ticket:'x'};},
    join:async(id,p)=>{events.push('join');assert.equal(id,4);assert.equal(p.ticket,'x');return bill;},remember:()=>events.push('remember'),format:x=>x};
  const deps={'../../utils/auth':{getCurrentUser:async()=>({role:0})},'../../utils/restaurant':restaurant,
    '../../utils/table':{getAvailableTable:async code=>{events.push('table:'+code);return {id:4,tableCode:code};}},
    '../../utils/dining':api,'../../utils/table-scan':scan,'../../utils/location':{current:async()=>{events.push('location');return {accuracy:10};}}};
  vm.runInNewContext(fs.readFileSync(path.join(root,'pages/dining/index.js'),'utf8'),{Page:p=>page=p,require:n=>deps[n],wx});
  page.data={...page.data};page.setData=v=>Object.assign(page.data,v);
  const logger={log(){},warn(){},error(){}};
  function appRuntime(pages=[]){
    vm.runInNewContext(fs.readFileSync(path.join(root,'app.js'),'utf8'),{App:v=>app=v,wx,getCurrentPages:()=>pages,
      require:n=>n==='./utils/table-scan'?scan:n==='./utils/restaurant'?restaurant:logger});
    return app;
  }
  return {scan,wx,storage,routes,events,page,deps,appRuntime,logger};
}
test('扫描本项目小程序码，保留餐厅和正确解码的桌号；拒绝外部链接和重复参数',()=>{
  const r=runtime();const parsed=r.scan.parse({path:'pages/index/index.html?restaurantId=2&tableCode=%E6%A1%8C%26%E4%B8%80'});
  assert.equal(parsed.restaurantId,2);assert.equal(parsed.tableCode,'桌&一');
  for(const raw of ['https://evil.test/?restaurantId=2&tableCode=A01','pages/index/index?restaurantId=NaN&tableCode=A01','pages/index/index?restaurantId=2&tableCode=A&tableCode=B'])
    assert.throws(()=>r.scan.parse({result:raw}));
});
test('内扫码成功后先验证餐桌，再定位入桌；不再要求手动点击',async()=>{
  const r=runtime();r.page.scanTable();assert.equal(r.wx.scanner.onlyFromCamera,true);
  r.page.onHide();r.page.onShow(); // 原生相机返回时不重复加载。
  r.wx.scanner.success({path:'pages/index/index?restaurantId=2&tableCode=A01'});await tick();
  assert.deepEqual(r.events,['table:A01','challenge','location','join','remember']);
  assert.equal(r.page.data.bill.id,8);assert.equal(r.scan.pending(),null);
});
test('取消扫码无错误；离开页面后扫码结果不修改餐厅或发入桌请求',()=>{
  const r=runtime();r.page.scanTable();r.wx.scanner.fail({errMsg:'scanCode:fail cancel'});assert.equal(r.page.data.error,'');
  r.page.scanTable();r.page.onUnload();r.wx.scanner.success({path:'pages/index/index?restaurantId=2&tableCode=A01'});
  assert.equal(r.scan.pending(),null);assert.equal(r.events.length,0);
});
test('定位失败不入桌，保留已识别桌号允许重试',async()=>{
  const r=runtime();r.deps['../../utils/location'].current=async()=>{throw new Error('定位失败');};
  r.scan.remember({restaurantId:2,tableCode:'A01'});await r.page.onShow();
  assert.equal(r.page.data.tableId,4);assert.equal(r.page.data.error,'定位失败');assert.ok(!r.events.includes('join'));
});
test('微信外扫码冷启动通过登录后的角色路由到入桌页，普通入口仍到菜单',async()=>{
  const r=runtime(),app=r.appRuntime();app.onLaunch({query:{restaurantId:'2',tableCode:'A01'}});
  const mod={exports:{}};
  vm.runInNewContext(fs.readFileSync(path.join(root,'utils/role-router.js'),'utf8'),{module:mod,wx:r.wx,require:n=>n==='./table-scan'?r.scan:r.logger});
  await mod.exports.routeByUser({role:0});assert.equal(r.routes[0],'/pages/dining/index');
  r.scan.take();await mod.exports.routeByUser({role:0});assert.equal(r.routes[1],'/pages/menu/index');
});
test('热启动扫码从其他顾客页打开入桌；无新扫码参数时不跳转',()=>{
  const r=runtime();r.storage.set('user',{role:0});const app=r.appRuntime([{route:'pages/orders/index'}]);
  app.onShow({query:{restaurantId:'2',tableCode:'A01'}});assert.equal(r.routes.length,1);
  app.onShow({query:{}});assert.equal(r.routes.length,1);
});
test('已有账单时扫描其他桌须确认，取消不会清理原桌上下文或入桌',()=>{
  const r=runtime();r.page.data.bill={id:8};r.page.data.tableCode='B01';
  r.storage.set('diningContext',{billId:8});r.wx.showModal=o=>o.success({confirm:false});
  r.page.scanTable();r.wx.scanner.success({path:'pages/index/index?restaurantId=2&tableCode=A01'});
  assert.equal(r.storage.get('diningContext').billId,8);assert.equal(r.scan.pending(),null);assert.equal(r.events.length,0);
});
test('过期的待处理扫码不会在以后普通打开时触发定位',()=>{
  const r=runtime();r.storage.set('pendingTableScan',{restaurantId:2,tableCode:'A01',createdAt:Date.now()-11*60*1000});
  assert.equal(r.scan.pending(),null);
});
