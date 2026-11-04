const test=require('node:test'),assert=require('node:assert/strict'),fs=require('node:fs'),path=require('node:path'),vm=require('node:vm');
const cart=require('../../miniapp/utils/staff-menu-cart');
const tick=()=>new Promise(r=>setImmediate(r));
const event=(id)=>({currentTarget:{dataset:{id}}});
function runtime(options={}){
  let page,sequence=0;const user={id:23,role:1,restaurantId:1,restaurantOrderMode:0,permissions:['ORDER_FOR_GUEST'],...options.user};
  const storage=options.storage || new Map();storage.set('user',user);storage.set('token','t');
  const calls=[],modals=[],routes=[];
  const menu=options.menu || [{id:1,name:'热菜',dishes:[{id:1,name:'鱼',price:0.1,dishType:'NORMAL'},{id:3,name:'双人套餐',price:20,dishType:'PACKAGE'}]},{id:2,name:'主食',dishes:[{id:2,name:'米饭',price:2,dishType:'NORMAL'}]}];
  const deps={
    '../../utils/auth':{getMerchantUser:async()=>user,getToken:()=>storage.get('token')},
    '../../utils/dining':{detail:options.detail || (async id=>({id,tableId:5,tableCode:'A01',state:options.state || 'OPEN'})),requestId:()=>('request-'+(++sequence))},
    '../../utils/menu':{getMenu:async()=>menu},'../../utils/staff-menu-cart':cart,'../../utils/image':{buildImageUrl:x=>x || ''},
    '../../utils/table':{getAvailableTable:async()=>{if(options.disabled)throw new Error('已停用');return {id:5,tableName:'大厅一号桌'};}},
    '../../utils/request':{request:r=>{calls.push(r);return options.request?options.request(r):Promise.resolve({id:9});}}
  };
  const wx={getStorageSync:k=>storage.get(k),setStorageSync:(k,v)=>{if(options.storageFail)throw new Error('full');storage.set(k,JSON.parse(JSON.stringify(v)));},removeStorageSync:k=>storage.delete(k),showModal:o=>modals.push(o),navigateBack:o=>routes.push(o)};
  vm.runInNewContext(fs.readFileSync(path.resolve(__dirname,'../../miniapp/pages/staff-menu/index.js'),'utf8'),{Page:p=>page=p,require:n=>deps[n],wx});
  page.data={...page.data};page.setData=v=>Object.assign(page.data,v);page.onLoad({billId:options.billId || 9});
  return {page,user,storage,calls,modals,routes,menu,options,deps};
}
test('分类、跨分类搜索、加减和金额计算，独立于顾客购物车',async()=>{
  const r=runtime();r.storage.set('restaurantSharedCart',{customer:true});await r.page.onShow();
  assert.equal(r.page.data.tableCode,'A01');r.page.add(event(1));r.page.add(event(1));assert.equal(r.page.data.total,'0.20');
  r.page.search({detail:{value:'米'}});assert.equal(r.page.data.dishes[0].id,2);r.page.add(event(2));assert.equal(r.page.data.count,3);
  r.page.subtract(event(1));assert.equal(r.page.data.total,'2.10');assert.equal(r.storage.get('restaurantSharedCart').customer,true);
});
test('套餐不同搭配分行，相同搭配合并；最终只提交待核对接口',async()=>{
  const r=runtime();await r.page.onShow();r.page.add(event(3));
  const one=[{groupId:1,optionId:5,dishName:'鱼',quantity:1}];
  r.page.packageConfirm({detail:{price:22,selections:one}});r.page.add(event(3));r.page.packageConfirm({detail:{price:22,selections:one}});
  r.page.add(event(3));r.page.packageConfirm({detail:{price:23,selections:[{groupId:1,optionId:6,dishName:'鸡',quantity:1}]}});
  assert.equal(r.page.data.items.length,2);assert.equal(r.page.data.items[0].quantity,2);
  r.page.confirm();assert.equal(r.calls.length,0);await r.page.submit();
  assert.equal(r.calls.length,1);assert.equal(r.calls[0].url,'/api/dining/manage/bills/9/batches');
  assert.equal(r.calls[0].data.items[0].packageSelections[0].optionId,5);assert.equal(r.page.data.submitted,true);
  assert.equal(r.storage.has(cart.key(23,1,9)),false);
});
test('草稿按员工、餐厅和账单隔离，返回原桌可以恢复',async()=>{
  const r=runtime();await r.page.onShow();r.page.add(event(1));
  const other=runtime({storage:r.storage,billId:10});await other.page.onShow();assert.equal(other.page.data.count,0);
  const same=runtime({storage:r.storage});await same.page.onShow();assert.equal(same.page.data.count,1);
  const worker=runtime({storage:r.storage,user:{id:24}});await worker.page.onShow();assert.equal(worker.page.data.count,0);
  assert.notEqual(cart.key(23,1,9),cart.key(23,2,9));
});
test('网络失败后锁定本批，重试沿用相同请求ID；期间不能改菜',async()=>{
  let failed=true;const r=runtime({request:async()=>{if(failed)throw {message:'断网',statusCode:0};return {};}});
  await r.page.onShow();r.page.add(event(1));await r.page.submit();const id=r.calls[0].data.clientRequestId;
  assert.equal(r.page.data.pending,true);r.page.add(event(2));assert.equal(r.page.data.items.length,1);
  await r.page.onShow();assert.equal(r.page.data.pending,true);failed=false;await r.page.submit();
  assert.equal(r.calls[1].data.clientRequestId,id);assert.equal(r.page.data.submitted,true);
});
test('明确的业务校验失败允许修改菜品；本机存储失败不发送订单',async()=>{
  const r=runtime({request:async()=>{throw {message:'菜品已下架',statusCode:400};}});await r.page.onShow();r.page.add(event(1));await r.page.submit();
  assert.equal(r.page.data.pending,false);assert.equal(r.page.data.error,'菜品已下架');r.page.subtract(event(1));assert.equal(r.page.data.count,0);
  const bad=runtime();await bad.page.onShow();bad.page.add(event(1));bad.options.storageFail=true;await bad.page.submit();assert.equal(bad.calls.length,0);
});
test('离开后迟到成功清理原批次草稿，但不修改已离开的页面',async()=>{
  let resolve;const r=runtime({request:()=>new Promise(r=>resolve=r)});await r.page.onShow();r.page.add(event(1));const request=r.page.submit();r.page.onHide();resolve({});await request;
  assert.equal(r.storage.has(cart.key(23,1,9)),false);assert.equal(r.page.data.submitted,false);
});
test('无权限、已结账或停用桌不能点餐；切换账号后不能提交旧草稿',async()=>{
  for(const options of [{user:{permissions:[]}},{state:'LOCKED'},{disabled:true}]){const r=runtime(options);await r.page.onShow();r.page.add(event(1));assert.equal(r.page.data.count,0);assert.ok(r.page.data.error);}
  const r=runtime();await r.page.onShow();r.page.add(event(1));r.storage.set('user',{id:24,restaurantId:1});await r.page.submit();assert.equal(r.calls.length,0);
});
test('返回桌台时提醒草稿隔离，取消返回不离开当前桌',async()=>{
  const r=runtime();await r.page.onShow();r.page.add(event(1));r.page.back();assert.match(r.modals[0].content,/不会带入其他餐桌/);r.modals[0].success({confirm:false});assert.equal(r.routes.length,0);
});
