const test=require('node:test'),assert=require('node:assert/strict'),vm=require('node:vm'),fs=require('node:fs'),path=require('node:path');
const root=path.resolve(__dirname,'../../miniapp'),tick=()=>new Promise(r=>setImmediate(r));
function load(file,context){vm.runInNewContext(fs.readFileSync(path.join(root,file),'utf8'),context);}
test('五岗位路由独立；未分配岗位不进入全功能工作台',()=>{
  const mod={exports:{}};load('utils/role-router.js',{module:mod,require:()=>({})});
  const router=mod.exports;
  assert.equal(router.getHomeUrl({role:1,staffRole:'OWNER',restaurantOrderMode:0}),'/pages/merchant-dining-home/index');
  assert.equal(router.getHomeUrl({role:1,staffRole:'MANAGER',restaurantOrderMode:1}),'/pages/merchant-pickup-home/index');
  for(const staffRole of ['CASHIER','WAITER',null])assert.equal(router.getHomeUrl({role:1,staffRole}),'/pages/staff-home/index');
  assert.equal(router.getHomeUrl({role:1,staffRole:'KITCHEN'}),'/pages/staff-kitchen/index');
});
test('模拟岗位使用固定开发接口；正式环境及未知岗位不发请求',async()=>{
  const storage=new Map([['user',{id:13}],['diningContext',{billId:1}],['checkoutData',{}]]),calls=[];
  let dev=true;const mod={exports:{}};
  load('utils/auth.js',{module:mod,wx:{getStorageSync:k=>storage.get(k),setStorageSync:(k,v)=>storage.set(k,v),removeStorageSync:k=>storage.delete(k)},
    require:n=>n==='../config'?{get DEV_MODE(){return dev;}}:n==='./request'?{request:async r=>{calls.push(r);return {token:'test',user:{id:20,role:1,staffRole:'OWNER'}};}}:{log(){}}});
  await mod.exports.mockMerchantLogin();assert.equal(calls[0].url,'/api/users/mock-staff/OWNER');assert.equal(storage.has('diningContext'),false);assert.equal(storage.has('checkoutData'),false);
  await mod.exports.mockStaffLogin('WAITER');assert.equal(calls[1].url,'/api/users/mock-staff/WAITER');
  await mod.exports.mockFastfoodOwnerLogin();assert.equal(calls[2].url,'/api/users/mock-fastfood-owner');
  dev=false;await assert.rejects(mod.exports.mockStaffLogin('MANAGER'));await assert.rejects(mod.exports.mockFastfoodOwnerLogin());dev=true;await assert.rejects(mod.exports.mockStaffLogin('ADMIN'));assert.equal(calls.length,3);
});
function home(user){let page;load('pages/staff-home/index.js',{Page:p=>page=p,wx:{},require:n=>n.endsWith('/auth')?{getMerchantUser:async()=>user}: {}});page.data={...page.data};page.setData=v=>Object.assign(page.data,v);return page;}
test('服务员仅桌台代点，前台仅账单和经营查询；人员管理需要授权',async()=>{
  const waiter=home({staffRole:'WAITER',restaurantOrderMode:0,permissions:['BILL_VIEW','ORDER_FOR_GUEST']});await waiter.onShow();assert.equal(waiter.data.items.length,1);assert.match(waiter.data.items[0].title,/代客点餐/);
  const cashier=home({staffRole:'CASHIER',restaurantOrderMode:0,permissions:['BILL_VIEW','ANALYTICS','EXPORT']});await cashier.onShow();assert.equal(cashier.data.items.length,3);
  const delegated=home({staffRole:'CASHIER',restaurantOrderMode:0,staffManageDelegated:true,permissions:['BILL_VIEW','ANALYTICS','EXPORT']});await delegated.onShow();assert.equal(delegated.data.items.length,4);
});
test('未分配岗位和取餐模式受限岗位不展示经营入口',async()=>{
  const pending=home({staffRole:null,restaurantOrderMode:0,permissions:[]});await pending.onShow();assert.equal(pending.data.items.length,0);
  const pickup=home({staffRole:'WAITER',restaurantOrderMode:1,permissions:['BILL_VIEW']});await pickup.onShow();assert.equal(pickup.data.items.length,0);assert.match(pickup.data.error,/仅支持堂食/);
});
test('服务员代点使用公开可售菜单，而非拥有菜品维护权限',()=>{
  const code=fs.readFileSync(path.join(root,'pages/merchant-dining/index.js'),'utf8');
  assert.match(code,/staff-menu\/index\?billId=/);assert.doesNotMatch(code,/getManageDishes/);
  const menuCode=fs.readFileSync(path.join(root,'pages/staff-menu/index.js'),'utf8');
  assert.match(menuCode,/menu\.getMenu\(\)/);assert.match(menuCode,/ORDER_FOR_GUEST/);
  const view=fs.readFileSync(path.join(root,'pages/merchant-dining/index.wxml'),'utf8');
  for(const permission of ['RECEIVE','RETURN','CLOSE','REOPEN','ORDER_FOR_GUEST','SERVE'])assert.ok(view.includes('permissions.'+permission));
});
test('退出人员管理页后迟到列表不能显示，低权限岗位不发送列表请求',async()=>{
  let page,requests=0,resolve;
  const user={id:1,staffRole:'OWNER'};
  load('pages/staff-members/index.js',{Page:p=>page=p,wx:{},require:n=>n.endsWith('/auth')?{getMerchantUser:async()=>user}:n.endsWith('/request')?{request:()=>{requests++;return new Promise(r=>resolve=r);}}:{}});
  page.data={...page.data};page.setData=v=>Object.assign(page.data,v);
  const pending=page.onShow();await tick();page.onHide();resolve([{id:2,staffRole:'WAITER'}]);await pending;assert.equal(page.data.items.length,0);
  user.staffRole='WAITER';await page.onShow();assert.equal(requests,1);assert.match(page.data.error,/没有人员管理权限/);
});
