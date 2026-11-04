const auth=require('../../utils/auth'),api=require('../../utils/dining'),menu=require('../../utils/menu');
const cart=require('../../utils/staff-menu-cart'),image=require('../../utils/image');
Page({
  data:{loading:true,busy:false,error:'',tableCode:'',tableName:'',billId:null,categories:[],categoryIndex:0,keyword:'',dishes:[],items:[],count:0,total:'0.00',remark:'',confirming:false,submitted:false,pending:false,packageSelectorVisible:false,currentPackage:null},
  onLoad:function(options){this.billId=Number(options.billId);},
  onHide:function(){this._seq=(this._seq||0)+1;},onUnload:function(){this.onHide();},
  onShow:function(){
    const seq=this._seq=(this._seq||0)+1;
    this._key=null;this._identity=null;this._menu=[];this._pending=null;
    this.setData({loading:true,busy:false,error:'',items:[],count:0,total:'0.00',categories:[],dishes:[],submitted:false,confirming:false,pending:false,packageSelectorVisible:false,currentPackage:null});
    return auth.getMerchantUser().then(user=>{
      if(seq!==this._seq)return;
      if(!(user.permissions || []).includes('ORDER_FOR_GUEST') || user.restaurantOrderMode!==0)throw new Error('当前岗位或餐厅模式不支持代客点餐');
      this._key=cart.key(user.id,user.restaurantId,this.billId);
      this._identity=JSON.stringify([user.id,user.restaurantId,auth.getToken()]);
      return Promise.all([api.detail(this.billId,true),menu.getMenu()]).then(([bill,categories])=>{
        if(seq!==this._seq)return;
        if(bill.state!=='OPEN')throw new Error('本桌正在结账或已结束，不能继续点餐');
        return require('../../utils/table').getAvailableTable(bill.tableCode).then(table=>{
          if(seq!==this._seq)return;
          if(table.id!==bill.tableId)throw new Error('餐桌信息已变更，请返回桌台重新核对');
          const normalized=categories.map(c=>({id:c.id,name:c.name,dishes:(c.dishes || []).map(d=>Object.assign({},d,{price:Number(d.price),priceText:Number(d.price).toFixed(2),displayImage:image.buildImageUrl(d.imageUrl)}))}));
          this._menu=normalized;
          const stored=wx.getStorageSync(this._key) || {};
          const valid=new Map();normalized.forEach(c=>c.dishes.forEach(d=>valid.set(d.id,d)));
          const items=(Array.isArray(stored.items)?stored.items:[]).filter(i=>valid.has(i.id) && Number.isInteger(i.quantity) && i.quantity>0 && i.quantity<=99 && (i.dishType!=='PACKAGE' || (Array.isArray(i.packageSelections) && i.packageSelections.length>0 && Number.isFinite(Number(i.price)) && Number(i.price)>=0))).map(i=>{
            const dish=valid.get(i.id);return Object.assign({},i,{name:dish.name,price:i.dishType==='PACKAGE'?Number(i.price):dish.price});
          });
          this._pending=stored.pending || null;
          this.setData({billId:bill.id,tableCode:bill.tableCode,tableName:table.tableName,categories:normalized.map(c=>({id:c.id,name:c.name})),categoryIndex:0,items:this._pending?(stored.items || []):items,remark:stored.remark || '',pending:!!this._pending,confirming:!!this._pending});
          this.render();
          if(!this._pending && items.length!==(stored.items || []).length)this.setData({error:'部分菜品已不可售，已从本桌草稿移除。套餐提交时仍会校验最新搭配。'});
        });
      });
    }).catch(e=>{if(seq===this._seq)this.setData({error:e.message || '菜单加载失败'});})
      .finally(()=>{if(seq===this._seq)this.setData({loading:false});});
  },
  active:function(){
    const u=wx.getStorageSync('user') || {};
    return this._identity===JSON.stringify([u.id,u.restaurantId,auth.getToken()]);
  },
  render:function(){
    const keyword=this.data.keyword.trim().toLowerCase(),categories=this._menu || [];
    const source=keyword?categories.flatMap(c=>c.dishes):((categories[this.data.categoryIndex] || {}).dishes || []);
    const quantity={};this.data.items.forEach(i=>quantity[i.id]=(quantity[i.id] || 0)+i.quantity);
    this.setData(Object.assign(cart.summary(this.data.items),{dishes:source.filter(d=>!keyword || d.name.toLowerCase().includes(keyword)).map(d=>Object.assign({},d,{quantity:quantity[d.id] || 0}))}));
  },
  category:function(e){this.setData({categoryIndex:Number(e.currentTarget.dataset.index),keyword:''});this.render();},
  search:function(e){this.setData({keyword:e.detail.value});this.render();},
  saveDraft:function(items,remark){
    try{wx.setStorageSync(this._key,{items,remark,pending:this._pending || null});this.setData({items,remark,error:''});this.render();return true;}
    catch(e){this.setData({error:'本机草稿保存失败，请检查存储空间后重试'});return false;}
  },
  editable:function(){return !this.data.loading && !this.data.busy && !this.data.pending && !this.data.submitted && this._key && this.active();},
  add:function(e){
    if(!this.editable())return;const dish=(this._menu || []).flatMap(c=>c.dishes).find(d=>d.id===Number(e.currentTarget.dataset.id));if(!dish)return;
    if(dish.dishType==='PACKAGE'){this.setData({currentPackage:dish,packageSelectorVisible:true});return;}
    this.append(dish,[],dish.price);
  },
  append:function(dish,selections,price){
    if(!this.editable())return;
    const key=cart.itemKey(dish,selections),items=this.data.items.map(i=>Object.assign({},i)),existing=items.find(i=>i.key===key);
    if((existing && existing.quantity>=99) || (!existing && items.length>=100)){this.setData({error:'每种搭配最多99份，每批最多100项'});return;}
    if(!Number.isFinite(Number(price)) || Number(price)<0){this.setData({error:'菜品价格异常，请重新加载'});return;}
    if(existing)existing.quantity++;else items.push({key,id:dish.id,name:dish.name,dishType:dish.dishType || 'NORMAL',price:Number(price),quantity:1,packageSelections:selections,options:selections.map(s=>s.dishName+' ×'+(s.quantity || 1)).join('；')});
    this.saveDraft(items,this.data.remark);
  },
  packageConfirm:function(e){if(this.data.currentPackage)this.append(this.data.currentPackage,e.detail.selections || [],e.detail.price);this.packageClose();},
  packageClose:function(){this.setData({packageSelectorVisible:false,currentPackage:null});},
  subtract:function(e){
    if(!this.editable())return;
    const id=Number(e.currentTarget.dataset.id),items=this.data.items.map(i=>Object.assign({},i));
    for(let i=items.length-1;i>=0;i--)if(items[i].id===id){items[i].quantity--;break;}
    this.saveDraft(items.filter(i=>i.quantity>0),this.data.remark);
  },
  changeLine:function(e){
    if(!this.editable())return;const index=Number(e.currentTarget.dataset.index),delta=Number(e.currentTarget.dataset.delta),items=this.data.items.map(i=>Object.assign({},i));
    if(!items[index] || ![-1,1].includes(delta) || items[index].quantity+delta>99)return;
    items[index].quantity+=delta;this.saveDraft(items.filter(i=>i.quantity>0),this.data.remark);
  },
  remark:function(e){if(this.editable())this.saveDraft(this.data.items,String(e.detail.value).slice(0,200));},
  confirm:function(){if(this.data.count && !this.data.loading && !this.data.submitted)this.setData({confirming:true});},
  closeConfirm:function(){if(!this.data.busy && !this.data.pending)this.setData({confirming:false});},
  stop:function(){},
  clear:function(){if(!this.editable())return;const seq=this._seq;wx.showModal({title:'清空本桌本批草稿',content:'仅清空这次尚未提交的菜品，不影响已提交批次或其他餐桌。',success:r=>{if(r.confirm && seq===this._seq && this.editable())this.saveDraft([],'');}});},
  submit:function(){
    if(this.data.busy || this.data.loading || this.data.submitted || !this.data.items.length || !this.active())return;
    const seq=this._seq,key=this._key;
    if(!this._pending){
      this._pending={clientRequestId:api.requestId(),items:this.data.items.map(i=>({dishId:i.id,quantity:i.quantity,packageSelections:(i.packageSelections || []).map(s=>({groupId:s.groupId,optionId:s.optionId,quantity:s.quantity || 1}))})),remark:this.data.remark};
      if(!this.saveDraft(this.data.items,this.data.remark)){this._pending=null;return;}
    }
    const payload=this._pending;
    this.setData({busy:true,pending:true,error:''});
    return require('../../utils/request').request({url:'/api/dining/manage/bills/'+this.billId+'/batches',method:'POST',data:payload}).then(()=>{
      const latest=wx.getStorageSync(key);
      if(latest && latest.pending && latest.pending.clientRequestId===payload.clientRequestId)wx.removeStorageSync(key);
      if(seq!==this._seq)return;
      this._pending=null;this.setData({items:[],remark:'',pending:false,confirming:false,submitted:true});this.render();
    }).catch(e=>{if(seq!==this._seq)return;
      if(e.statusCode===400){
        this._pending=null;
        if(this.saveDraft(this.data.items,this.data.remark)){this.setData({pending:false,error:e.message || '菜品校验失败，请修改后重试'});return;}
        this._pending=payload;
      }
      this.setData({error:(e.message || '提交失败')+'。为避免重复下单，本批已锁定，请使用“重试本批提交”；若需修改请先核对桌台账单。'});
    })
      .finally(()=>{if(seq===this._seq)this.setData({busy:false});});
  },
  continueOrder:function(){if(!this.data.busy){this.setData({submitted:false});return this.onShow();}},
  back:function(){
    if(this.data.busy)return;
    if(!this.data.count && !this.data.pending){wx.navigateBack({delta:1});return;}
    const seq=this._seq;
    wx.showModal({title:this.data.pending?'先核对本批提交结果':'返回桌台',content:this.data.pending?'本批结果尚未确定，返回后请先核对账单；再次进入可用相同请求重试，不要重复另下一批。':'本桌未提交菜品已保存为独立草稿，不会带入其他餐桌。确定返回吗？',success:r=>{if(r.confirm && seq===this._seq)wx.navigateBack({delta:1});}});
  }
});
