const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const root = path.resolve(__dirname, '../../miniapp');
function runtime(variant = 'pickup', getMerchantUser) {
  let user = {id:15,role:1,restaurantId:1,restaurantName:'示例餐厅',restaurantOrderMode:1};
  const storage = new Map([['user',user],['token','test-token']]);
  const routes=[],patches=[];
  const wx = {
    getStorageSync:k=>storage.get(k),setStorageSync:(k,v)=>storage.set(k,v),
    showToast(){},showModal(){},getWindowInfo:()=>({windowWidth:1000,windowHeight:450}),
    navigateTo:r=>routes.push(r.url),reLaunch:r=>routes.push(r.url)
  };
  const orderModule={exports:{}};
  vm.runInNewContext(fs.readFileSync(path.join(root,'utils/workbench-order.js'),'utf8'),{module:orderModule,wx});
  const order=orderModule.exports;
  const module={exports:{}};
  vm.runInNewContext(fs.readFileSync(path.join(root,'utils/merchant-workbench.js'),'utf8'),{
    module,wx,require:name=>{
      if(name==='./auth')return {getToken:()=>storage.get('token'),getMerchantUser:getMerchantUser || (()=>Promise.resolve(user))};
      if(name==='./workbench-order')return order;
      if(name==='./logger')return {log(){},error(){}};
      return {};
    }
  });
  const page=module.exports(variant);
  page.setData=(update,cb)=>{
    patches.push(update);
    for(const [key,value] of Object.entries(update)){
      const parts=key.replace(/\[(\d+)\]/g,'.$1').split('.');
      let target=page.data;for(const part of parts.slice(0,-1))target=target[part];
      target[parts.at(-1)]=value;
    }
    if(cb)cb();
  };
  return {page,order,storage,routes,patches,setUser:value=>{user=value;storage.set('user',value);}};
}

test('取餐专属工作台默认以取餐订单为首，不展示餐桌与餐厅信息',async()=>{
  const r=runtime();await r.page.onShow();
  assert.equal(r.page.data.workspaceTitle,'到店取餐工作台');
  assert.equal(r.page.data.user.restaurantName,'示例餐厅');
  assert.deepEqual(Array.from(r.page.data.features,f=>f.id),['orders','dishes','categories','dashboard','report']);
  assert.equal(r.page.data.features[0].name,'取餐订单');
  r.page.goToFunction({currentTarget:{dataset:{id:'tables'}}});
  r.page.goToTables();
  assert.equal(r.routes.length,0);
  r.page.goToFunction({currentTarget:{dataset:{id:'orders'}}});
  assert.equal(r.routes[0],'/pages/merchant-orders/index');
});
test('旧入口和错误入口按后端经营模式纠正，不显示另一种工作台',async()=>{
  const r=runtime('legacy');await r.page.onShow();
  assert.deepEqual(r.routes,['/pages/merchant-pickup-home/index']);
  assert.equal(r.page.data.features.length,0);
  const pickup=runtime();
  pickup.setUser({id:15,role:1,restaurantId:1,restaurantOrderMode:0});
  await pickup.page.onShow();
  assert.deepEqual(pickup.routes,['/pages/merchant-dining-home/index']);
  assert.equal(pickup.page.data.user,null);
});
test('经营模式缺失或身份校验失败时，不开放工作台功能',async()=>{
  const r=runtime();r.setUser({id:15,role:1,restaurantId:1});
  await r.page.onShow();assert.match(r.page.data.errorMessage,/经营模式缺失/);
  assert.equal(r.page.data.features.length,0);
  const denied=runtime('pickup',()=>Promise.reject({message:'没有商家权限'}));
  await denied.page.onShow();assert.equal(denied.page.data.errorMessage,'没有商家权限');
  assert.equal(denied.routes.length,0);
});
test('离开工作台后忽略迟到身份结果，不跳转或展示旧餐厅',async()=>{
  let resolve;
  const r=runtime('legacy',()=>new Promise(done=>resolve=done));
  const pending=r.page.onShow();r.page.onHide();
  resolve({id:15,role:1,restaurantId:1,restaurantOrderMode:1});
  await pending;assert.equal(r.routes.length,0);assert.equal(r.page.data.user,null);
});
test('两种模式、不同餐厅的排序分别保存，不混入餐桌入口',()=>{
  const r=runtime();
  r.order.save(15,['report','tables','orders'],'legacy');
  r.order.save(15,['categories','tables','report'],'pickup');
  assert.equal(r.order.read(15,'legacy')[0].id,'report');
  assert.equal(r.order.read(15,'pickup')[0].id,'categories');
  assert.equal(r.order.read(15,'pickup').some(f=>f.id==='tables'),false);
  r.setUser({id:15,role:1,restaurantId:2,restaurantOrderMode:1});
  assert.equal(r.order.read(15,'pickup')[0].id,'orders');
});
test('取餐工作台的两列拖动实时让位，取消不保存，保存后只修改取餐顺序',async()=>{
  const r=runtime();await r.page.onShow();r.page.data.staffWide=true;r.page.openFeatureSort();
  assert.equal(r.page.data.sortColumns,2);
  assert.equal(r.page.data.sortRows.length,5);
  r.page.startFeatureDrag({currentTarget:{dataset:{id:'report'}}});
  r.page.moveFeatureDrag({currentTarget:{dataset:{id:'report'}},detail:{source:'touch',x:0,y:0}});
  assert.equal(r.page.sortDraft[0],'report');
  assert.equal(r.page.sortDraft.includes('tables'),false);
  r.page.cancelFeatureSort();
  assert.equal(r.order.read(15,'pickup')[0].id,'orders');
  r.page.openFeatureSort();
  r.page.sortDraft=r.order.move(r.page.sortDraft,'report',0,'pickup');
  r.page.saveFeatureSort();
  assert.equal(r.order.read(15,'pickup')[0].id,'report');
  assert.equal(r.order.read(15,'legacy')[0].id,'dishes');
});
test('商家登录路由由经营模式选择专属首页，管理员路由保持独立',()=>{
  const module={exports:{}};
  vm.runInNewContext(fs.readFileSync(path.join(root,'utils/role-router.js'),'utf8'),{module,require:()=>({})});
  assert.equal(module.exports.getHomeUrl({role:1,restaurantOrderMode:1}),'/pages/merchant-pickup-home/index');
  assert.equal(module.exports.getHomeUrl({role:1,restaurantOrderMode:0}),'/pages/merchant-dining-home/index');
  assert.equal(module.exports.getHomeUrl({role:2,restaurantOrderMode:1}),'/pages/admin-home/index');
});
