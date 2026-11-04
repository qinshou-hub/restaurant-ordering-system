const auth=require('../../utils/auth'),net=require('../../utils/request'),layout=require('../../utils/staff-layout');
Page({
  data:{staffWide:false,staffUnit:0.5,items:[],error:'',busy:false,days:1,tab:'MAKING'},
  onLoad:function(){layout.update(this);},onResize:function(e){layout.resize(this,e);},
  onShow:function(){this.onHide();const seq=this._seq;this.setData({items:[],error:'',busy:false});return auth.getMerchantUser().then(user=>{
    if(seq!==this._seq)return;if(!(user.permissions || []).includes('KITCHEN_VIEW'))throw new Error('当前岗位没有后厨权限');
    return this.load().then(()=>{if(seq===this._seq)this._timer=setInterval(()=>{if(!this.data.busy)this.load();},10000);});
  }).catch(e=>{if(seq===this._seq)this.setData({error:e.message});});},
  onHide:function(){this._seq=(this._seq||0)+1;if(this._timer){clearInterval(this._timer);this._timer=null;}},onUnload:function(){this.onHide();},
  load:function(){const seq=this._seq,request=this._request=(this._request||0)+1;return net.request({url:'/api/dining/manage/kitchen?days='+this.data.days}).then(items=>{
    if(seq!==this._seq || request!==this._request)return;this._items=items;this.applyTab();this.setData({error:''});
  }).catch(e=>{if(seq===this._seq && request===this._request){this.setData({error:e.message});if(e.statusCode===401 || e.statusCode===403){this._items=[];this.setData({items:[]});if(this._timer){clearInterval(this._timer);this._timer=null;}}}});},
  applyTab:function(){const tab=this.data.tab;this.setData({items:(this._items || []).filter(i=>i.returnAlert || (tab==='HISTORY'?['SERVED','VOID'].includes(i.state):i.state===tab)).map(i=>Object.assign({},i,{stateName:{MAKING:'制作中',READY:'已出餐 · 待上菜',SERVED:'已上菜',VOID:'已退整批'}[i.state]}))});},
  tab:function(e){this.setData({tab:e.currentTarget.dataset.tab});this.applyTab();},
  days:function(e){this.setData({days:Number(e.detail.value)?7:1});return this.load();},
  act:function(e){if(this.data.busy)return;const item=this.data.items.find(i=>i.batchId===Number(e.currentTarget.dataset.id));if(!item)return;
    const ack=e.currentTarget.dataset.action==='returns-ack',seq=this._seq;
    wx.showModal({title:ack?'确认已知悉退菜':'确认出餐',content:ack?'请确认已通知制作人员处理当前退菜数量。':'确认本批剩余菜品均已制作完成，通知服务员上菜。',success:r=>{
      if(!r.confirm || seq!==this._seq || this.data.busy)return;this.setData({busy:true,error:''});
      net.request({url:'/api/dining/manage/kitchen/bills/'+item.billId+'/batches/'+item.batchId+'/'+(ack?'returns-ack':'ready'),method:'PUT',data:{}})
        .then(()=>{if(seq===this._seq)return this.load();}).catch(error=>{if(seq===this._seq)this.setData({error:error.message});}).finally(()=>{if(seq===this._seq)this.setData({busy:false});});
    }});
  }
});
