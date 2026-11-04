const auth=require('../../utils/auth'),net=require('../../utils/request'),layout=require('../../utils/staff-layout');
Page({
  data:{staffWide:false,staffUnit:0.5,user:null,items:[],error:'',busy:false,editing:null,roles:[],roleNames:[],roleIndex:0,enabled:true,delegated:false,reason:''},
  onLoad:function(){layout.update(this);},onResize:function(e){layout.resize(this,e);},
  onHide:function(){this._seq=(this._seq||0)+1;},onUnload:function(){this.onHide();},
  onShow:function(){const seq=this._seq=(this._seq||0)+1;this.setData({busy:false,editing:null,items:[],error:''});return auth.getMerchantUser().then(user=>{
    if(seq!==this._seq)return;
    let roles=user.staffRole==='OWNER'?['MANAGER','CASHIER','KITCHEN','WAITER']:user.staffRole==='MANAGER'?['CASHIER','KITCHEN','WAITER']:user.staffRole==='CASHIER' && user.staffManageDelegated?['KITCHEN','WAITER']:[];
    if(!roles.length)throw new Error('当前岗位没有人员管理权限');
    roles=[null].concat(roles);const names={MANAGER:'经理',CASHIER:'前台',KITCHEN:'后厨',WAITER:'服务员'};
    this.setData({user,roles,roleNames:roles.map(r=>names[r] || '撤销岗位 / 待分配')});return this.load();
  }).catch(e=>{if(seq===this._seq)this.setData({error:e.message});});},
  load:function(){const seq=this._seq;return net.request({url:'/api/staff'}).then(items=>{if(seq===this._seq)this.setData({items:items.map(i=>Object.assign({},i,{editable:i.id!==this.data.user.id && (!i.staffRole || this.data.roles.includes(i.staffRole))}))});});},
  edit:function(e){if(this.data.busy)return;const item=this.data.items.find(i=>i.id===Number(e.currentTarget.dataset.id));if(!item || !item.editable)return;this.setData({editing:item,roleIndex:Math.max(0,this.data.roles.indexOf(item.staffRole)),enabled:item.enabled,delegated:item.delegated,reason:'',error:''});},
  role:function(e){const index=Number(e.detail.value);this.setData({roleIndex:index});if(this.data.roles[index]!=='CASHIER')this.setData({delegated:false});},
  enabled:function(e){this.setData({enabled:e.detail.value});},delegated:function(e){this.setData({delegated:e.detail.value});},reason:function(e){this.setData({reason:e.detail.value});},
  cancel:function(){if(!this.data.busy)this.setData({editing:null});},
  save:function(){if(this.data.busy || !this.data.editing)return;const seq=this._seq,id=this.data.editing.id,reason=this.data.reason.trim();if(!reason){this.setData({error:'请填写操作原因'});return;}
    const dto={staffRole:this.data.roles[this.data.roleIndex],enabled:this.data.enabled,delegated:this.data.delegated,reason};
    wx.showModal({title:'确认调整员工权限',content:'岗位与停用状态立即影响员工后续操作，历史订单不会删除。',success:r=>{
      if(!r.confirm || seq!==this._seq || this.data.busy)return;this.setData({busy:true,error:''});
      net.request({url:'/api/staff/'+id,method:'PUT',data:dto}).then(()=>{if(seq!==this._seq)return;this.setData({editing:null});return this.load();})
        .catch(e=>{if(seq===this._seq)this.setData({error:e.message});}).finally(()=>{if(seq===this._seq)this.setData({busy:false});});
    }});
  }
});
