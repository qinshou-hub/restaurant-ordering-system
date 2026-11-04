const net=require('./request');
const clone=value=>JSON.parse(JSON.stringify(value));
function id(){return 'n'+Date.now().toString(36)+Math.random().toString(36).slice(2,9);}
function constrain(e){const width=Math.max(10,Math.min(1000,Math.round(Number(e.width)||100))),height=Math.max(10,Math.min(700,Math.round(Number(e.height)||70)));return Object.assign({},e,{width,height,x:Math.max(0,Math.min(1000-width,Math.round((Number(e.x)||0)/10)*10)),y:Math.max(0,Math.min(700-height,Math.round((Number(e.y)||0)/10)*10))});}
function used(plan){return (plan.floors||[]).reduce((a,f)=>a.concat(f.elements.filter(e=>e.kind==='TABLE').map(e=>e.tableId)),[]);}
function display(elements,tables){const byId={};tables.forEach(t=>byId[t.id]=t);return elements.map(e=>{const t=byId[e.tableId],b=t&&t.bill;return Object.assign({},e,{label:e.kind==='TABLE'?(t?(t.code||t.tableCode):'餐桌已移除'):(e.label||{WALL:'',STAIRS:'楼梯',ENTRY:'出入口',TEXT:'区域'}[e.kind]),state:e.kind==='TABLE'?(t?(t.status!==1?'已停用':b?(b.state==='LOCKED'?'待结账':b.pendingText && Number(b.pendingText)>0?'待核对':'用餐中'):'空闲'):'不可用'):'',tone:t?(t.status!==1?'disabled':b?(b.state==='LOCKED'?'checkout':Number(b.pendingText)>0?'pending':'occupied'):'free'):'disabled'});});}
module.exports={clone,id,constrain,used,display,
  read:draft=>net.request({url:'/api/dining/manage/layout'+(draft?'/draft':'')}),
  save:(revision,plan,publish)=>net.request({url:'/api/dining/manage/layout/'+(publish?'publish':'draft'),method:'PUT',data:{revision,plan}})};
