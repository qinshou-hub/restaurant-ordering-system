const test=require('node:test'),assert=require('node:assert/strict'),fs=require('node:fs'),path=require('node:path'),vm=require('node:vm');
const root=path.resolve(__dirname,'../../miniapp');
const tick=()=>new Promise(r=>setImmediate(r));
function utility(){
  const storage=new Map([['user',{id:1,role:0}],['selectedRestaurant',{id:3}]]),calls=[];
  const module={exports:{}};
  vm.runInNewContext(fs.readFileSync(path.join(root,'utils/dining.js'),'utf8'),{
    module,wx:{getStorageSync:k=>storage.get(k),setStorageSync:(k,v)=>storage.set(k,v),removeStorageSync:k=>storage.delete(k)},
    require:n=>n==='./restaurant'?{id:()=>storage.get('selectedRestaurant').id}:{request:o=>new Promise((resolve,reject)=>calls.push({o,resolve,reject})),download:()=>{}}
  });
  return {api:module.exports,storage,calls};
}
test('入桌上下文按账号和餐厅隔离，切账号或切店不能带入旧账单',()=>{
  const r=utility();r.api.remember({id:9,tableId:4,tableCode:'A01'});assert.equal(r.api.context().billId,9);
  r.storage.set('user',{id:2,role:0});assert.equal(r.api.context(),null);
  r.storage.set('user',{id:1,role:0});r.storage.set('selectedRestaurant',{id:5});assert.equal(r.api.context(),null);
});
test('退菜或收款网络失败后保留相同请求编号，成功后才清理',async()=>{
  const r=utility();
  const first=r.api.change(9,'receive',{expectedTotal:'12.30',paymentMethod:'CASH'},true);
  const id=r.calls[0].o.data.clientRequestId;r.calls[0].reject({message:'断网'});await assert.rejects(first);
  const retry=r.api.change(9,'receive',{expectedTotal:'12.30',paymentMethod:'CASH'},true);
  assert.equal(r.calls[1].o.data.clientRequestId,id);
  assert.match(r.calls[1].o.url,/dining\/manage\/bills\/9\/receive/);
  r.calls[1].resolve({id:9,state:'SETTLED'});await retry;
  assert.equal(Array.from(r.storage.keys()).some(k=>k.startsWith('diningPending:')),false);
});
function confirmRuntime(mode=0,joined=true){
  let page,context=joined?{billId:9,tableId:4}:null;
  const calls=[],toasts=[],storage=new Map([['token','t']]);
  let clears=0;
  const dining={context:()=>context,submit:(id,dto)=>{calls.push({kind:'dining',id,dto});return Promise.resolve({id,state:'OPEN'});}};
  const order={createOrder:dto=>{calls.push({kind:'old',dto});return Promise.resolve({id:8,orderType:1,orderCode:'T008'});}};
  vm.runInNewContext(fs.readFileSync(path.join(root,'pages/confirm/index.js'),'utf8'),{
    Page:p=>page=p,console,
    require:n=>n.endsWith('/dining')?dining:n.endsWith('/order')?order:n.endsWith('/restaurant')?{id:()=>3}:n.endsWith('/cart')?{clearCart:()=>clears++}:{log(){},error(){}},
    wx:{getStorageSync:k=>storage.get(k),setStorageSync:(k,v)=>storage.set(k,v),removeStorageSync:k=>storage.delete(k),showToast:r=>toasts.push(r.title),showModal(){},navigateTo(){},switchTab(){}}
  });
  page.setData=o=>Object.assign(page.data,o);
  Object.assign(page.data,{restaurantConfig:{orderMode:mode},configLoading:false,canSubmit:true,tableOrderSupported:mode===0,pickupOrderSupported:mode===1,orderType:mode,hasTable:true,tableInfo:{id:4,tableCode:'A01'},checkoutData:{restaurantId:3,items:[{dishId:1,quantity:2}]},clientRequestId:'stable-request-id'});
  return {page,calls,toasts,clears:()=>clears,setContext:c=>context=c};
}
test('桌号确认页将菜品提交给当前总账单，不创建旧待支付订单',async()=>{
  const r=confirmRuntime();r.page.submitOrder();await tick();assert.equal(r.calls.length,1);
  assert.equal(r.calls[0].kind,'dining');assert.equal(r.calls[0].id,9);assert.equal(r.calls[0].dto.clientRequestId,'stable-request-id');assert.equal(r.clears(),1);
});
test('未加入当次用餐时拒绝提交，原取餐模式仍沿用旧订单接口',async()=>{
  const missing=confirmRuntime(0,false);missing.page.submitOrder();await tick();assert.equal(missing.calls.length,0);assert.match(missing.toasts[0],/餐桌二维码/);
  const pickup=confirmRuntime(1,false);pickup.page.submitOrder();await tick();assert.equal(pickup.calls[0].kind,'old');
});
test('提交返回前切换了用餐上下文，不能清掉新用餐的购物车',async()=>{
  const r=confirmRuntime();r.page.submitOrder();r.setContext({billId:10,tableId:4});await tick();
  assert.equal(r.clears(),0);assert.match(r.toasts[0],/用餐已切换/);
});
test('堂食账单格式化区分原份数与退菜份数，不产生浮点显示残留',()=>{
  const r=utility(),bill=r.api.format({id:1,state:'LOCKED',total:0.3,paidAmount:0,batches:[{id:2,state:'MAKING',total:0.3,lines:[{id:3,unitPrice:0.1,quantity:4,returnedQuantity:1,subtotal:0.3}]}]});
  assert.equal(bill.totalText,'0.30');assert.equal(bill.batches[0].lines[0].remaining,3);assert.equal(bill.batches[0].lines[0].subtotalText,'0.30');
});
test('堂食工作台与取餐工作台使用独立功能与排序，不将新账单送入旧接单页',()=>{
  const mod={exports:{}},storage=new Map([['user',{restaurantId:3}]]);
  vm.runInNewContext(fs.readFileSync(path.join(root,'utils/workbench-order.js'),'utf8'),{module:mod,wx:{getStorageSync:k=>storage.get(k),setStorageSync:(k,v)=>storage.set(k,v)}});
  const dining=mod.exports.rows(undefined,'dining');assert.equal(dining[0].url,'/pages/merchant-dining/index');assert.equal(dining.some(f=>f.id==='tables'),true);
  mod.exports.save(1,['report'],'dining');assert.equal(mod.exports.read(1,'pickup')[0].id,'orders');
  assert.equal(mod.exports.rows(undefined,'pickup').some(f=>f.id==='tables'),false);
});

function pageRuntime(name,api={},extra={}){
  let page;
  const modals=[],removed=[],timers=[];
  vm.runInNewContext(fs.readFileSync(path.join(root,'pages',name,'index.js'),'utf8'),{
    Page:p=>page=p,console,
    require:n=>n.endsWith('/dining')?Object.assign({format:b=>b},api):n.endsWith('/request')?{removeTemporaryFile:p=>{if(p)removed.push(p);}}:n.endsWith('/restaurant')?{id:()=>3}:n.endsWith('/auth')?{getMerchantUser:()=>Promise.resolve({restaurantOrderMode:0})}:{update(){},resize(){}},
    setInterval:fn=>{timers.push(fn);return timers.length;},clearInterval:id=>{timers[id-1]=null;},
    wx:Object.assign({showModal:r=>modals.push(r),getStorageSync(){},showToast(){},env:{USER_DATA_PATH:'/saved'}},extra)
  });
  page.setData=o=>Object.assign(page.data,o);page._seq=1;
  return {page,modals,removed,timers};
}

test('关闭账单弹窗后旧详情响应不能再次打开弹窗',async()=>{
  let resolve;const r=pageRuntime('merchant-dining',{detail:()=>new Promise(done=>resolve=done)});
  const request=r.page.openDetail(9);r.page.closeDetail();resolve({id:9});await request;
  assert.equal(r.page.data.selected,null);
});

test('线下收款必须二次确认，确认时已换账单则不得写入另一桌',async()=>{
  const calls=[];const r=pageRuntime('merchant-dining',{change:(...args)=>{calls.push(args);return Promise.resolve({id:9});},board:()=>Promise.resolve({tables:[],bills:[]})});
  r.page.data.selected={id:9};r.page.data.receipt={amount:'12.30',method:1};r.page.saveReceipt();
  assert.equal(calls.length,0);assert.match(r.modals[0].content,/不会触发/);
  r.page.data.selected={id:10};r.modals[0].success({confirm:true});await tick();assert.equal(calls.length,0);
  r.page.data.selected={id:9};r.page.saveReceipt();r.modals[1].success({confirm:true});await tick();
  assert.equal(calls.length,1);assert.equal(calls[0][0],9);assert.equal(calls[0][2].expectedTotal,'12.30');assert.equal(calls[0][2].paymentMethod,'WECHAT_OFFLINE');
});

test('离开商家账单页停止轮询，返回后不会重复注册定时器',async()=>{
  const r=pageRuntime('merchant-dining',{board:()=>Promise.resolve({tables:[],bills:[]})});
  await r.page.onShow();assert.equal(r.timers.filter(Boolean).length,1);
  await r.page.onShow();assert.equal(r.timers.filter(Boolean).length,1);
  r.page.onHide();assert.equal(r.timers.filter(Boolean).length,0);
});

test('顾客清除旧用餐后未完成的详情响应不能恢复旧上下文',async()=>{
  let resolve,remembered=0;
  const r=pageRuntime('dining',{detail:()=>new Promise(done=>resolve=done),remember:()=>remembered++,forget(){}});
  const pending=r.page.openBill(9);r.page.newMeal();resolve({id:9});await pending;
  assert.equal(r.page.data.bill,null);assert.equal(remembered,0);
});

test('堂食导出取消页面或文件打开失败时清理临时下载，并提示失败',async()=>{
  let resolve;
  const late=pageRuntime('merchant-dining-report',{exportFile:()=>new Promise(done=>resolve=done)});
  late.page.data.ready=true;late.page.export();late.page.onHide();resolve({filePath:'/tmp/late',fileName:'堂食账单_test.xlsx'});await tick();
  assert.deepEqual(late.removed,['/tmp/late']);
  const fail=pageRuntime('merchant-dining-report',{exportFile:()=>Promise.resolve({filePath:'/tmp/fail',fileName:'堂食账单_test.xlsx'})},{
    getFileSystemManager:()=>({access:o=>o.success(),copyFile:o=>o.success()}),openDocument:o=>o.fail({message:'无法打开文件'})
  });
  fail.page.data.ready=true;fail.page.export();await tick();await tick();
  assert.deepEqual(fail.removed,['/tmp/fail']);assert.equal(fail.page.data.exporting,false);assert.equal(fail.page.data.error,'无法打开文件');
});

test('扫码加入餐桌只发送餐桌编号，不再发送或要求手动入桌码',async()=>{
  const r=utility(),p=r.api.join(4);
  assert.equal(r.calls[0].o.data.tableId,4);assert.equal('joinCode' in r.calls[0].o.data,false);
  r.calls[0].resolve({id:9});await p;
  const wxml=fs.readFileSync(path.join(root,'pages/dining/index.wxml'),'utf8');
  assert.doesNotMatch(wxml,/<input[^>]+joinCode/);assert.match(wxml,/定位确认到店/);
});

test('待确认和已接单金额分开显示，拒绝原因保留',()=>{
  const r=utility(),b=r.api.format({total:12,pendingTotal:18,batches:[{state:'REJECTED',rejectionReason:'非本桌菜品',lines:[]},{state:'PENDING',lines:[]}]});
  assert.equal(b.totalText,'12.00');assert.equal(b.pendingText,'18.00');assert.equal(b.batches[0].rejectionReason,'非本桌菜品');assert.match(b.batches[1].stateText,/等待服务员核对/);
});

test('商家核对接单须现场确认，导出核对单不会调用接单',async()=>{
  const calls=[];const r=pageRuntime('merchant-dining',{change:(...a)=>{calls.push(a);return Promise.resolve({id:9});},board:()=>Promise.resolve({tables:[],bills:[]})});
  r.page.data.selected={id:9};r.page.accept({currentTarget:{dataset:{id:2}}});assert.equal(calls.length,0);
  assert.match(r.modals[0].content,/已向顾客核对/);r.modals[0].success({confirm:true});await tick();
  assert.equal(calls[0][1],'batches/2/accept');
  const source=fs.readFileSync(path.join(root,'pages/merchant-dining/index.js'),'utf8');
  const exportMethod=source.slice(source.indexOf('reviewSheet:function'),source.indexOf('orderForGuest:function'));
  assert.doesNotMatch(exportMethod,/\.run\(|\/accept/);
});

test('服务员代点跳转到绑定当前账单的菜单，不在桌台弹窗直接提交',()=>{
  const routes=[],calls=[];const r=pageRuntime('merchant-dining',{submitForGuest:()=>calls.push('submit')},{navigateTo:o=>routes.push(o.url)});
  r.page.data.selected={id:9,state:'OPEN'};r.page.orderForGuest();
  assert.equal(routes[0],'/pages/staff-menu/index?billId=9');assert.equal(calls.length,0);
  r.page.data.selected.state='LOCKED';r.page.orderForGuest();assert.equal(routes.length,1);
});
