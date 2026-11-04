const auth=require('../../utils/auth'),layout=require('../../utils/staff-layout'),router=require('../../utils/role-router');
Page({
  data:{staffUnit:0.5,staffWide:false,user:null,items:[],error:'',loading:true},
  onLoad:function(){layout.update(this);},onResize:function(e){layout.resize(this,e);},
  onHide:function(){this._seq=(this._seq||0)+1;},onUnload:function(){this.onHide();},
  onShow:function(){const seq=this._seq=(this._seq||0)+1;this.setData({loading:true,user:null,items:[],error:''});
    return auth.getMerchantUser().then(user=>{
      if(seq!==this._seq)return;
      if(['OWNER','MANAGER','KITCHEN'].includes(user.staffRole)){wx.reLaunch({url:router.getHomeUrl(user)});return;}
      const p=user.permissions || [],items=[];
      if(user.restaurantOrderMode!==0 && user.staffRole){this.setData({user,error:'当前岗位工作台仅支持堂食模式，请联系店长处理取餐业务'});return;}
      if(p.includes('BILL_VIEW'))items.push({title:user.staffRole==='WAITER'?'桌台与代客点餐':'堂食开台与账单',description:user.staffRole==='WAITER'?'开台、选菜加菜、现场核对与上菜':'账单核对、收款与结束用餐',url:'/pages/merchant-dining/index'});
      if(p.includes('ANALYTICS'))items.push({title:'堂食数据看板',description:'查看经营数据与已收款情况',url:'/pages/merchant-dining-report/index?section=analytics'});
      if(p.includes('EXPORT'))items.push({title:'堂食账单查询与导出',description:'查询历史用餐并导出明细',url:'/pages/merchant-dining-report/index?section=report'});
      if(user.staffRole==='CASHIER' && user.staffManageDelegated)items.push({title:'员工管理',description:'管理本餐厅后厨与服务员',url:'/pages/staff-members/index'});
      this.setData({user,items});
    }).catch(e=>{if(seq===this._seq)this.setData({error:e.message});}).finally(()=>{if(seq===this._seq)this.setData({loading:false});});
  },
  open:function(e){const item=this.data.items[Number(e.currentTarget.dataset.index)];if(item)wx.navigateTo({url:item.url});}
});
