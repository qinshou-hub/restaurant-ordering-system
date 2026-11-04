const api=require('../../utils/dining');
const auth=require('../../utils/auth');
const layout=require('../../utils/staff-layout');
const router=require('../../utils/role-router');
const floorApi=require('../../utils/dining-layout');
Page({
  data:{staffUnit:0.5,staffWide:false,staffColumns:2,permissions:{},staffRole:null,loading:false,busy:false,error:'',tables:[],bills:[],selected:null,returning:null,receipt:null,
    floorPlan:{floors:[]},floorIndex:0,floorNames:[],mapItems:[],unplaced:[],viewMode:'list',mapZoom:1,layoutError:'',layoutLoaded:false,
    ordering:null,orderDishes:[],orderIndex:0,orderQuantity:'1',orderRemark:'',packageSelectorVisible:false,currentPackage:null,
    methods:['现金','微信线下收款','支付宝线下收款','零元无需收款'],methodKeys:['CASH','WECHAT_OFFLINE','ALIPAY_OFFLINE','NO_CHARGE']},
  onLoad:function(options){layout.update(this);this.initialBillId=Number(options.billId)||null;this.historyOnly=options.history==='1';},
  onResize:function(e){layout.resize(this,e);},
  onShow:function(){
    if(this._timer){clearInterval(this._timer);this._timer=null;}
    const seq=this._seq=(this._seq||0)+1;this.setData({loading:true,busy:false,error:'',ordering:null,packageSelectorVisible:false,returning:null,receipt:null,selected:null,tables:[],bills:[],floorPlan:{floors:[]},floorNames:[],mapItems:[],unplaced:[],layoutLoaded:false,layoutError:''});
    return auth.getMerchantUser().then(user=>{
      if(seq!==this._seq)return;
      const permissions={};(user.permissions || []).forEach(p=>permissions[p]=true);this.setData({permissions,staffRole:user.staffRole});
      if(user.restaurantOrderMode!==0){
        if(this.historyOnly && this.initialBillId){const id=this.initialBillId;this.initialBillId=null;return this.detail(id);}
        wx.reLaunch({url:router.getHomeUrl(user)});return;
      }
      return Promise.all([this.loadBoard(),this.loadLayout()]).then(()=>{
        if(seq!==this._seq)return;
        if(typeof setInterval==='function')this._timer=setInterval(()=>{if(!this.data.busy && !this.data.ordering && !this.data.receipt && !this.data.returning)this.refresh();},10000);
        if(this.initialBillId){const id=this.initialBillId;this.initialBillId=null;return this.detail(id);}
      });
    }).catch(e=>{if(seq===this._seq)this.setData({error:e.message});}).finally(()=>{if(seq===this._seq)this.setData({loading:false});});
  },
  onHide:function(){this._seq=(this._seq||0)+1;if(this._timer){clearInterval(this._timer);this._timer=null;}},
  onUnload:function(){this.onHide();},
  loadBoard:function(){
    const seq=this._seq,request=this._boardRequest=(this._boardRequest||0)+1;return api.board().then(data=>{
      if(seq!==this._seq || request!==this._boardRequest)return;
      const bills=data.bills.map(api.format),byId={};bills.forEach(b=>byId[b.id]=b);
      this.setData({bills,tables:data.tables.map(t=>Object.assign({},t,{bill:byId[t.activeBillId] || null}))});
      this.renderMap();
    });
  },
  loadLayout:function(){const seq=this._seq,request=this._layoutRequest=(this._layoutRequest||0)+1;return Promise.resolve().then(()=>floorApi.read(false)).then(doc=>{if(seq!==this._seq || request!==this._layoutRequest)return;const wasLoaded=this.data.layoutLoaded;this.setData({floorPlan:doc.plan,layoutLoaded:true,layoutError:'',viewMode:wasLoaded?this.data.viewMode:(doc.plan.floors.length?'map':'list')});this.renderMap();}).catch(e=>{if(seq===this._seq && request===this._layoutRequest)this.setData({layoutError:e.message || '布局读取失败，可继续使用餐桌列表'});});},
  renderMap:function(){const floors=this.data.floorPlan.floors,index=Math.min(this.data.floorIndex,Math.max(0,floors.length-1)),floor=floors[index],used=floors.reduce((a,f)=>a.concat(f.elements.filter(e=>e.kind==='TABLE').map(e=>e.tableId)),[]);this.setData({floorIndex:index,floorNames:floors.map(f=>f.name),mapItems:floor?floorApi.display(floor.elements,this.data.tables):[],unplaced:this.data.tables.filter(t=>!used.includes(t.id))});},
  switchFloor:function(e){this.setData({floorIndex:Number(e.currentTarget.dataset.index)});this.renderMap();},
  switchView:function(e){this.setData({viewMode:e.currentTarget.dataset.mode});},
  mapSelect:function(e){const element=this.data.mapItems.find(i=>i.id===e.detail.id);if(element && element.kind==='TABLE')return this.table({currentTarget:{dataset:{id:element.tableId}}});},
  mapZoom:function(e){this.setData({mapZoom:Math.max(.75,Math.min(3,this.data.mapZoom+Number(e.currentTarget.dataset.step)))});},
  editLayout:function(){if(this.data.permissions.TABLE_MANAGE)wx.navigateTo({url:'/pages/merchant-layout/index'});},
  refresh:function(){if(this.data.busy)return;const seq=this._seq;return Promise.all([this.loadBoard(),this.loadLayout()]).then(()=>seq===this._seq && !this.data.busy && this.data.selected?this.detail(this.data.selected.id):null).catch(e=>{if(seq===this._seq)this.setData({error:e.message});});},
  detail:function(id){const seq=this._seq,request=this._detailRequest=(this._detailRequest||0)+1;return api.detail(id,true).then(b=>{if(seq===this._seq && request===this._detailRequest)this.setData({selected:api.format(b),error:''});});},
  openDetail:function(id){
    const seq=this._seq,pending=this.detail(id),request=this._detailRequest;
    return pending.catch(e=>{if(seq===this._seq && request===this._detailRequest)this.setData({error:e.message});});
  },
  table:function(e){
    if(this.data.busy)return;const table=this.data.tables.find(t=>t.id===Number(e.currentTarget.dataset.id));if(!table)return;
    if(table.activeBillId)return this.openDetail(table.activeBillId);
    if(table.status!==1){wx.showToast({title:'餐桌已停用，请先启用',icon:'none'});return;}
    const seq=this._seq;
    wx.showModal({title:'确认开台 '+table.code,content:'将为该桌创建全新的用餐总账单。顾客扫码提交后等待现场核对，商家接单后才会进入制作。',success:r=>{
      if(!r.confirm || seq!==this._seq || this.data.busy)return;
      this.setData({busy:true,error:''});
      api.open(table.id).then(b=>{if(seq!==this._seq)return;this.setData({selected:api.format(b)});return this.loadBoard();})
        .catch(e=>{if(seq===this._seq)this.setData({error:e.message});}).finally(()=>{if(seq===this._seq)this.setData({busy:false});});
    }});
  },
  closeDetail:function(){if(!this.data.busy){this._detailRequest=(this._detailRequest||0)+1;this.setData({selected:null,receipt:null,returning:null,ordering:null,packageSelectorVisible:false});}},
  stop:function(){},
  run:function(action,data){
    if(this.data.busy || !this.data.selected)return;
    this._detailRequest=(this._detailRequest||0)+1;
    const id=this.data.selected.id,seq=this._seq;this.setData({busy:true,error:''});
    return api.change(id,action,data || {},true).then(b=>{
      if(seq!==this._seq)return;this.setData({selected:api.format(b),returning:null,receipt:null});return this.loadBoard();
    }).catch(e=>{if(seq===this._seq)this.setData({error:e.message});}).finally(()=>{if(seq===this._seq)this.setData({busy:false});});
  },
  accept:function(e){const id=Number(e.currentTarget.dataset.id);this.confirm('核对完成，接单并送厨','请确认已向顾客核对菜品、份数和备注；接单后才进入制作。',()=>this.run('batches/'+id+'/accept',{}));},
  reject:function(e){const id=Number(e.currentTarget.dataset.id),bill=this.data.selected && this.data.selected.id,seq=this._seq;wx.showModal({title:'拒绝本批菜品',editable:true,placeholderText:'必填：拒绝原因',success:r=>{if(r.confirm && seq===this._seq && this.data.selected && this.data.selected.id===bill)this.run('batches/'+id+'/reject',{reason:r.content || ''});}});},
  reviewSheet:function(e){if(this.data.busy || !this.data.selected)return;const seq=this._seq;this.setData({busy:true});return api.reviewFile(this.data.selected.id,Number(e.currentTarget.dataset.id)).then(f=>require('../../utils/dining-document').open(f,()=>seq===this._seq)).catch(e=>{if(seq===this._seq)this.setData({error:e.message || '核对单打开失败'});}).finally(()=>{if(seq===this._seq)this.setData({busy:false});});},
  orderForGuest:function(){
    if(this.data.busy || !this.data.selected || this.data.selected.state!=='OPEN')return;
    wx.navigateTo({url:'/pages/staff-menu/index?billId='+this.data.selected.id});
  },
  serve:function(e){this.run('batches/'+Number(e.currentTarget.dataset.id)+'/serve',{});},
  checkout:function(){this.confirm('申请结账','将暂停本桌所有顾客继续加菜，请先核对菜品与退菜信息。',()=>this.run('checkout',{}));},
  confirm:function(title,content,callback){const seq=this._seq,id=this.data.selected && this.data.selected.id;wx.showModal({title,content,success:r=>{if(r.confirm && seq===this._seq && !this.data.busy && this.data.selected && this.data.selected.id===id)callback();}});},
  closeMeal:function(){this.confirm('结束本次用餐','仅在顾客离桌后结束用餐。结束后餐桌可重新开台，原顾客不能访问下一次用餐。',()=>this.run('close',{}));},
  reopen:function(){
    const seq=this._seq,id=this.data.selected && this.data.selected.id;wx.showModal({title:'解除结账锁定',editable:true,placeholderText:'填写恢复加菜的原因',success:r=>{if(r.confirm && seq===this._seq && !this.data.busy && this.data.selected && this.data.selected.id===id)this.run('reopen',{reason:r.content || ''});}});
  },
  cancelMeal:function(){
    const seq=this._seq,id=this.data.selected && this.data.selected.id;wx.showModal({title:'取消开台',content:'仅零元、无有效菜品的账单可以取消。',editable:true,placeholderText:'填写取消原因',success:r=>{if(r.confirm && seq===this._seq && !this.data.busy && this.data.selected && this.data.selected.id===id)this.run('cancel',{reason:r.content || ''});}});
  },
  returnLine:function(e){
    if(this.data.busy)return;
    const b=this.data.selected.batches.find(b=>b.id===Number(e.currentTarget.dataset.batch));
    const l=b && b.lines.find(l=>l.id===Number(e.currentTarget.dataset.id));
    if(l)this.setData({returning:{batchId:b.id,lineId:l.id,name:l.name,max:l.remaining,quantity:'1',reason:''}});
  },
  returnQuantity:function(e){this.setData({'returning.quantity':e.detail.value});},
  returnReason:function(e){this.setData({'returning.reason':e.detail.value});},
  cancelForm:function(){if(!this.data.busy)this.setData({returning:null,receipt:null});},
  saveReturn:function(){
    const r=this.data.returning;if(!r || this.data.busy)return;
    const q=Number(r.quantity);
    if(!Number.isInteger(q) || q<=0 || q>r.max || !r.reason.trim()){this.setData({error:'请输入有效退菜份数与原因'});return;}
    this.confirm('确认退菜',r.name+' 退 '+q+' 份。操作将留痕并扣减账单应付金额。',()=>this.run('batches/'+r.batchId+'/lines/'+r.lineId+'/return',{quantity:q,reason:r.reason.trim()}));
  },
  receive:function(){if(!this.data.busy)this.setData({receipt:{amount:'',method:0}});},
  amount:function(e){this.setData({'receipt.amount':e.detail.value});},
  method:function(e){this.setData({'receipt.method':Number(e.detail.value)});},
  saveReceipt:function(){
    const r=this.data.receipt;if(!r || this.data.busy)return;
    if(!/^\d+(\.\d{1,2})?$/.test(r.amount)){this.setData({error:'请填写已实际收取的金额，最多两位小数'});return;}
    this.confirm('确认线下已收款','请确认已经实际收款 ¥'+r.amount+'。本按钮不会触发微信或支付宝扣款；收款后不可继续加菜或退菜。',()=>this.run('receive',{expectedTotal:r.amount,paymentMethod:this.data.methodKeys[r.method]}));
  }
});
