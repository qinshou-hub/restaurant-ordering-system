const test=require('node:test'),assert=require('node:assert/strict'),fs=require('node:fs'),path=require('node:path'),vm=require('node:vm');
const root=path.resolve(__dirname,'../../miniapp'),plain=v=>JSON.parse(JSON.stringify(v));
function utility(net={request:()=>Promise.resolve({})}){const module={exports:{}};vm.runInNewContext(fs.readFileSync(path.join(root,'utils/dining-layout.js'),'utf8'),{module,require:()=>net});return module.exports;}
function runtime(role='MANAGER'){
 let page;const calls=[],modals=[];let response={revision:0,plan:{floors:[]},published:false};
 const api=utility({request:o=>{calls.push(o);return Promise.resolve(response);}});
 vm.runInNewContext(fs.readFileSync(path.join(root,'pages/merchant-layout/index.js'),'utf8'),{Page:p=>page=p,require:n=>n.endsWith('/auth')?{getMerchantUser:()=>Promise.resolve({id:1,restaurantId:2,staffRole:role,restaurantOrderMode:0})}:n.endsWith('/dining-layout')?api:n.endsWith('/request')?{request:()=>Promise.resolve([{id:4,tableCode:'A01',status:1}])}:{update(){},resize(){}},wx:{showModal:o=>modals.push(o),showToast(){}}});
 page.setData=o=>{for(const [key,value]of Object.entries(o)){const parts=key.replace(/\[(\d+)\]/g,'.$1').split('.');let target=page.data;parts.slice(0,-1).forEach(p=>target=target[p]);target[parts.at(-1)]=value;}};return {page,calls,api,modals,response:r=>response=r};
}
test('布局坐标吸附网格并限制在画布内，拒绝视觉越界',()=>{const api=utility();assert.deepEqual(plain(api.constrain({x:997,y:-20,width:110,height:80})),{x:890,y:0,width:110,height:80});assert.equal(api.constrain({x:26,y:34,width:100,height:80}).x,30);});
test('餐桌图形显示实时业务状态，不从草稿伪造账单',()=>{const api=utility(),elements=[{id:'t',kind:'TABLE',tableId:4}];assert.equal(api.display(elements,[{id:4,code:'A01',status:1,bill:{state:'OPEN',pendingText:'25.00'}}])[0].state,'待核对');assert.equal(api.display(elements,[])[0].state,'不可用');assert.equal(api.display(elements,[{id:4,code:'A01',status:1,bill:{state:'LOCKED'}}])[0].state,'待结账');});
test('编辑器先校验岗位，低权限不读取草稿或餐桌',async()=>{const r=runtime('WAITER');await r.page.load();assert.equal(r.calls.length,0);assert.equal(r.page.data.ready,false);assert.match(r.page.data.error,/店长、经理/);});
test('布置餐桌后从未布置列表移除；撤销重做与拖动取消不写服务器',async()=>{const r=runtime();await r.page.load();r.page.change(p=>p.floors.push({id:'f',name:'一楼',elements:[]}));r.page.addTable({detail:{value:0}});assert.equal(r.page.data.available.length,0);const item=r.page.data.selected;r.page.dragStart();r.page.dragMove({detail:{id:item.id,x:460,y:240}});r.page.cancelDrag();assert.equal(r.page.data.plan.floors[0].elements[0].x,40);r.page.undo();assert.equal(r.page.data.available.length,1);r.page.redo();assert.equal(r.page.data.available.length,0);assert.equal(r.calls.length,1);});
test('拖动结束只产生一次撤销记录，包含最终位置',async()=>{const r=runtime();await r.page.load();r.page.change(p=>p.floors.push({id:'f',name:'一楼',elements:[]}));r.page.addTable({detail:{value:0}});const before=r.page._undo.length,id=r.page.data.selected.id;r.page.dragStart();r.page.dragMove({detail:{id,x:180,y:130}});r.page.dragMove({detail:{id,x:320,y:200}});r.page.dragEnd();assert.equal(r.page._undo.length,before+1);assert.equal(r.page.data.plan.floors[0].elements[0].x,320);r.page.undo();assert.equal(r.page.data.plan.floors[0].elements[0].x,40);});
test('草稿和发布使用不同接口且携带旧版本，失败保留编辑内容',async()=>{const r=runtime();await r.page.load();r.page.change(p=>p.floors.push({id:'f',name:'一楼',elements:[]}));r.response({revision:1,plan:r.page.data.plan,published:false});await r.page.save(false);assert.match(r.calls[1].url,/layout\/draft$/);assert.equal(r.calls[1].data.revision,0);assert.equal(r.page.data.revision,1);r.api.save=()=>Promise.reject({message:'布局已被其他人修改，请重新加载'});await r.page.save(true);assert.equal(r.page.data.plan.floors[0].name,'一楼');assert.equal(r.page.data.revision,1);assert.match(r.page.data.error,/其他人修改/);});
test('离开后迟到的保存响应不覆盖页面',async()=>{const r=runtime();await r.page.load();let resolve;r.api.save=()=>new Promise(r=>resolve=r);const pending=r.page.save(false);r.page.onHide();resolve({revision:8,published:true});await pending;assert.equal(r.page.data.revision,0);assert.equal(r.page.data.published,false);});
test('移除楼层仅解除图形布置，原餐桌仍可重新放置',async()=>{const r=runtime();await r.page.load();r.page.change(p=>p.floors.push({id:'f',name:'一楼',elements:[]}));r.page.addTable({detail:{value:0}});r.page.removeFloor();r.modals[0].success({confirm:true});assert.equal(r.page.data.plan.floors.length,0);assert.equal(r.page.data.tables.length,1);assert.equal(r.page.data.available.length,1);});

test('平面图拖动按缩放换算坐标，只响应起始手指并处理最终落点',()=>{
 let definition;const events=[];vm.runInNewContext(fs.readFileSync(path.join(root,'components/floor-map/index.js'),'utf8'),{Component:d=>definition=d});
 const component=Object.assign({data:{editing:true,width:500,items:[{id:'t',x:40,y:60}]},setData(o){Object.assign(this.data,o);},triggerEvent(name,data){events.push({name,data});}},definition.methods);
 component.start({currentTarget:{dataset:{id:'t'}},touches:[{identifier:1,clientX:100,clientY:100}]});
 component.move({touches:[{identifier:2,clientX:500,clientY:500}]});assert.equal(events.length,1);
 component.move({touches:[{identifier:1,clientX:150,clientY:120}]});assert.equal(events[1].data.x,140);assert.equal(events[1].data.y,100);
 component.end({changedTouches:[{identifier:1,clientX:160,clientY:125}]});assert.equal(events[2].data.x,160);assert.equal(events[2].data.y,110);assert.equal(events.at(-1).name,'dragend');assert.equal(component.data.dragging,false);
});

test('营业平面图按楼层显示且未布置餐桌仍可见，图形点击使用原餐桌ID',()=>{
 let page;const api=utility();vm.runInNewContext(fs.readFileSync(path.join(root,'pages/merchant-dining/index.js'),'utf8'),{Page:p=>page=p,require:n=>n.endsWith('/dining-layout')?api:{}});page.setData=o=>Object.assign(page.data,o);
 page.data.floorPlan={floors:[{name:'一楼',elements:[{id:'t1',kind:'TABLE',tableId:4}]},{name:'二楼',elements:[{id:'t2',kind:'TABLE',tableId:5}]}]};page.data.tables=[{id:4,code:'A01',status:1},{id:5,code:'B01',status:1},{id:6,code:'C01',status:1}];
 page.renderMap();assert.equal(page.data.mapItems[0].label,'A01');assert.deepEqual(plain(page.data.unplaced.map(t=>t.id)),[6]);page.switchFloor({currentTarget:{dataset:{index:1}}});assert.equal(page.data.mapItems[0].label,'B01');let clicked;page.table=e=>clicked=e.currentTarget.dataset.id;page.mapSelect({detail:{id:'t2'}});assert.equal(clicked,5);
});

test('营业布局请求乱序和离开页面后迟到的响应不覆盖新布局',async()=>{
 let page;const pending=[];vm.runInNewContext(fs.readFileSync(path.join(root,'pages/merchant-dining/index.js'),'utf8'),{Page:p=>page=p,require:n=>n.endsWith('/dining-layout')?{read:()=>new Promise(resolve=>pending.push(resolve))}:{} });page.setData=o=>Object.assign(page.data,o);page._seq=1;
 const one=page.loadLayout(),two=page.loadLayout();await Promise.resolve();pending[1]({plan:{floors:[]}});await two;pending[0]({plan:{floors:[{name:'旧楼层',elements:[]}]}});await one;assert.equal(page.data.floorNames.length,0);
 const three=page.loadLayout();await Promise.resolve();page.onHide();pending[2]({plan:{floors:[{name:'迟到楼层',elements:[]}]}});await three;assert.equal(page.data.floorNames.length,0);
});
