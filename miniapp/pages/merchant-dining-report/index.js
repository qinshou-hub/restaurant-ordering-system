const api=require('../../utils/dining');
const auth=require('../../utils/auth');
const layout=require('../../utils/staff-layout');
const router=require('../../utils/role-router');
const network=require('../../utils/request');
function today(offset){const d=new Date(Date.now()+8*3600000-offset*86400000);return d.toISOString().slice(0,10);}
Page({
  data:{staffUnit:0.5,staffWide:false,staffColumns:2,ready:false,loading:false,exporting:false,error:'',days:1,stats:null,from:today(29),to:today(0),stateIndex:0,
    states:['全部状态','用餐中','申请结账中','已收款待结束','已结束','已取消'],stateKeys:['ALL','OPEN','LOCKED','SETTLED','CLOSED','CANCELED'],items:[],page:0,total:0,totalPages:0},
  onLoad:function(options){layout.update(this);this.historyOnly=options.history==='1';this.setData({analyticsOnly:options.section==='analytics'});},
  onResize:function(e){layout.resize(this,e);},
  onShow:function(){
    const seq=this._seq=(this._seq||0)+1;this.setData({ready:false,error:'',items:[],stats:null,loading:false,exporting:false});
    return auth.getMerchantUser().then(u=>{
      if(seq!==this._seq)return;if(u.restaurantOrderMode!==0 && !this.historyOnly){wx.reLaunch({url:router.getHomeUrl(u)});return;}
      this.setData({ready:true});return this.data.analyticsOnly?this.stats():this.search();
    }).catch(e=>{if(seq===this._seq)this.setData({error:e.message});});
  },
  onHide:function(){this._seq=(this._seq||0)+1;this._request=(this._request||0)+1;this._stats=(this._stats||0)+1;},
  onUnload:function(){this.onHide();},
  from:function(e){this.setData({from:e.detail.value});},
  to:function(e){this.setData({to:e.detail.value});},
  state:function(e){this.setData({stateIndex:Number(e.detail.value)});},
  period:function(e){this.setData({days:Number(e.currentTarget.dataset.days)});this.stats();},
  stats:function(){
    if(!this.data.ready)return;const seq=this._seq,request=this._stats=(this._stats||0)+1;
    return api.analytics(this.data.days).then(s=>{if(seq===this._seq && request===this._stats)this.setData({stats:Object.assign({},s,{receivedText:Number(s.received || 0).toFixed(2),unsettledText:Number(s.unsettled || 0).toFixed(2),
      sales:(s.sales || []).map((r,i)=>Object.assign({},r,{key:i,amountText:Number(r.amount || 0).toFixed(2)})),
      categories:(s.categories || []).map((r,i)=>Object.assign({},r,{key:i,amountText:Number(r.amount || 0).toFixed(2)}))})});})
      .catch(e=>{if(seq===this._seq && request===this._stats)this.setData({error:e.message});});
  },
  criteria:function(){if(this.data.from>this.data.to)throw new Error('开始日期不能晚于结束日期');return {from:this.data.from,to:this.data.to,state:this.data.stateKeys[this.data.stateIndex]};},
  search:function(){try{this._criteria=this.criteria();return this.load(0);}catch(e){this.setData({error:e.message});}},
  load:function(page){
    if(!this.data.ready)return;
    const seq=this._seq,request=this._request=(this._request||0)+1;this.setData({loading:true,error:''});
    return api.report(this._criteria,page).then(r=>{if(seq===this._seq && request===this._request)this.setData({items:r.items.map(api.format),page:r.page,total:r.total,totalPages:r.totalPages});})
      .catch(e=>{if(seq===this._seq && request===this._request)this.setData({error:e.message});})
      .finally(()=>{if(seq===this._seq && request===this._request)this.setData({loading:false});});
  },
  previous:function(){if(this.data.page>0)this.load(this.data.page-1);},
  next:function(){if(this.data.page+1<this.data.totalPages)this.load(this.data.page+1);},
  detail:function(e){wx.navigateTo({url:'/pages/merchant-dining/index?history=1&billId='+Number(e.currentTarget.dataset.id)});},
  legacyOrders:function(){wx.navigateTo({url:'/pages/merchant-orders/index'});},
  legacyReport:function(){wx.navigateTo({url:'/pages/merchant-order-report/index'});},
  export:function(){
    if(!this.data.ready || this.data.exporting)return;const seq=this._seq;
    let criteria;try{criteria=this.criteria();}catch(e){this.setData({error:e.message});return;}
    this.setData({exporting:true,error:''});
    let temporaryPath;
    api.exportFile(criteria).then(file=>{
      temporaryPath=file.filePath;
      if(seq!==this._seq)return;
      if(!file.fileName || file.fileName.length>200 || !file.fileName.startsWith('堂食账单_') || !file.fileName.endsWith('.xlsx') || /[\\/:*?"<>|\x00-\x1f]/.test(file.fileName))throw new Error('导出文件名无效，请更新后端后重试');
      const fs=wx.getFileSystemManager(),dir=wx.env.USER_DATA_PATH+'/dining-exports',target=dir+'/'+file.fileName;
      return new Promise((resolve,reject)=>{
        const copy=()=>fs.copyFile({srcPath:file.filePath,destPath:target,success:()=>resolve(target),fail:reject});
        fs.access({path:dir,success:copy,fail:()=>fs.mkdir({dirPath:dir,recursive:true,success:copy,fail:reject})});
      }).then(path=>{
        if(seq!==this._seq){network.removeTemporaryFile(path);return;}
        return new Promise((resolve,reject)=>wx.openDocument({filePath:path,fileType:'xlsx',showMenu:true,success:resolve,fail:reject}));
      });
    }).catch(e=>{if(seq===this._seq)this.setData({error:e.message || '导出失败'});})
      .finally(()=>{network.removeTemporaryFile(temporaryPath);if(seq===this._seq)this.setData({exporting:false});});
  }
});
