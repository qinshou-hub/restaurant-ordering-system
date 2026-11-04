const network=require('../../utils/request');
const restaurant=require('../../utils/restaurant');
Page({
  data:{items:[],loading:false,error:''},
  onShow:function(){this.load();},
  load:function(){
    this.setData({loading:true,error:''});
    return network.request({url:'/api/restaurants',needAuth:false})
      .then(items=>this.setData({items}))
      .catch(e=>this.setData({error:e.message || '加载餐厅失败'}))
      .finally(()=>this.setData({loading:false}));
  },
  select:function(e){
    const r=this.data.items.find(r=>r.id===Number(e.currentTarget.dataset.id));
    if(!r)return;
    restaurant.select(r);
    wx.switchTab({url:'/pages/menu/index'});
  }
});
