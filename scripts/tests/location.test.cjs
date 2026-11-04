const test=require('node:test'),assert=require('node:assert/strict'),vm=require('node:vm'),fs=require('node:fs'),path=require('node:path');
const root=path.resolve(__dirname,'../../miniapp');
const tick=()=>new Promise(r=>setImmediate(r));
function location(wx){const mod={exports:{}},timers=[];vm.runInNewContext(fs.readFileSync(path.join(root,'utils/location.js'),'utf8'),{module:mod,wx,setTimeout:f=>{timers.push(f);return timers.length;},clearTimeout(){}});return {api:mod.exports,timers};}
test('定位只在同意隐私说明后获取，并明确使用gcj02和高精度',async()=>{
  let auth,options;const r=location({requirePrivacyAuthorize:o=>auth=o,getLocation:o=>{options=o;o.success({latitude:31,longitude:121,accuracy:10});}});
  const pending=r.api.current();assert.equal(options,undefined);auth.success();const p=await pending;
  assert.equal(options.type,'gcj02');assert.equal(options.isHighAccuracy,true);assert.equal(p.accuracy,10);assert.equal(Object.keys(p).length,3);
});
test('拒绝隐私授权不获取位置，不支持授权的旧版不静默放行',async()=>{
  let called=false;const r=location({requirePrivacyAuthorize:o=>o.fail(),getLocation:()=>called=true});await assert.rejects(r.api.current(),/未同意/);assert.equal(called,false);
  await assert.rejects(location({}).api.current(),/升级微信/);
});
test('不可靠的定位精度和定位失败都不放行',async()=>{
  for(const accuracy of [0,81,NaN,Infinity])await assert.rejects(location({requirePrivacyAuthorize:o=>o.success(),getLocation:o=>o.success({latitude:31,longitude:121,accuracy})}).api.current(),/精度不足/);
  await assert.rejects(location({requirePrivacyAuthorize:o=>o.success(),getLocation:o=>o.fail()}).api.current(),/无法取得位置/);
});
test('超时后迟到的定位成功不会回填',async()=>{
  let options;const r=location({requirePrivacyAuthorize:o=>o.success(),getLocation:o=>options=o});const pending=r.api.current();await tick();r.timers[0]();await assert.rejects(pending,/超时/);options.success({latitude:31,longitude:121,accuracy:10});
});
function dining(api,position){let page;const wx={getStorageSync(){},showToast(){}};vm.runInNewContext(fs.readFileSync(path.join(root,'pages/dining/index.js'),'utf8'),{Page:p=>page=p,wx,require:n=>n.endsWith('/dining')?api:n.endsWith('/location')?{current:position}:{}});page.setData=o=>Object.assign(page.data,o);page._seq=1;page.data.tableId=4;return page;}
test('入桌必须先取得服务端票据并获取位置，然后才发送定位证明',async()=>{
  const events=[];let remembered=0;const p=dining({locationChallenge:id=>{events.push('challenge:'+id);return Promise.resolve({ticket:'nonce'});},join:(id,proof)=>{events.push('join');assert.equal(proof.ticket,'nonce');assert.equal(proof.latitude,31);return Promise.resolve({id:9});},remember:()=>remembered++,format:x=>x},()=>{events.push('location');return Promise.resolve({latitude:31,longitude:121,accuracy:10});});
  await p.join();assert.deepEqual(events,['challenge:4','location','join']);assert.equal(remembered,1);
});
test('定位失败或离开页面后绝不发入桌请求',async()=>{
  let calls=0;const api={locationChallenge:()=>Promise.resolve({ticket:'nonce'}),join:()=>{calls++;return Promise.resolve({});}};
  const p=dining(api,()=>Promise.reject(new Error('定位失败')));await p.join();assert.equal(calls,0);assert.equal(p.data.error,'定位失败');
  let resolve;const late=dining(api,()=>new Promise(done=>resolve=done));const pending=late.join();await tick();late.onHide();resolve({latitude:31,longitude:121,accuracy:10});await pending;assert.equal(calls,0);
});
test('小程序声明定位权限；不引入后台持续定位或第三方坐标上报',()=>{
  const app=JSON.parse(fs.readFileSync(path.join(root,'app.json'),'utf8'));assert.ok(app.requiredPrivateInfos.includes('getLocation'));assert.ok(app.requiredPrivateInfos.includes('chooseLocation'));assert.ok(app.permission['scope.userLocation']);
  const code=fs.readFileSync(path.join(root,'utils/location.js'),'utf8');assert.doesNotMatch(code,/startLocationUpdate|setStorageSync|console\./);
});
