const auth=require('../../utils/auth');
const api=require('../../utils/dining');
const restaurant=require('../../utils/restaurant');
const tables=require('../../utils/table');
Page({
  data:{loading:false,busy:false,error:'',tableId:null,tableCode:'',bill:null,history:[]},
  onLoad:function(options){this.setData({tableId:Number(options.tableId)||null,tableCode:options.tableCode || ''});},
  onShow:function(){
    if(this._scanning)return;
    const seq=this._seq=(this._seq||0)+1;
    const scanned=require('../../utils/table-scan').take();
    if(scanned)this.setData({tableId:null,tableCode:scanned.tableCode,bill:null});
    if(!restaurant.id()){restaurant.choose();return;}
    this.setData({loading:true,error:'',busy:false,bill:null,history:[]});
    return auth.getCurrentUser().then(user=>{
      if(seq!==this._seq)return;
      if(user.role!==0)throw new Error('请使用顾客账号查看堂食用餐');
      if(scanned) {
        return tables.getAvailableTable(scanned.tableCode).then(t=>{
          if(seq!==this._seq)return;
          this.setData({tableId:t.id,tableCode:t.tableCode});
          return this.join();
        });
      }
      const c=api.context();
      return api.mine().then(history=>{
        if(seq!==this._seq)return;
        this.setData({history:history.map(api.format)});
        if(c && (!this.data.tableId || c.tableId===this.data.tableId))return this.loadBill(c.billId);
        const entry=wx.getStorageSync('entryContext') || {};
        const checkout=wx.getStorageSync('checkoutData') || {};
        if(!this.data.tableId && checkout.restaurantId===restaurant.id() && checkout.tableInfo)
          this.setData({tableId:checkout.tableInfo.id,tableCode:checkout.tableInfo.tableCode});
        if(!this.data.tableId && entry.restaurantId===restaurant.id() && entry.tableCode)
          return tables.getAvailableTable(entry.tableCode).then(t=>{if(seq===this._seq)this.setData({tableId:t.id,tableCode:t.tableCode});});
      });
    }).catch(e=>{if(seq===this._seq)this.setData({error:e.message || '加载用餐失败'});})
      .finally(()=>{if(seq===this._seq)this.setData({loading:false});});
  },
  onHide:function(){this._seq=(this._seq||0)+1;},
  onUnload:function(){this._scanGone=true;this.onHide();},
  scanTable:function(){
    if(this.data.busy || this.data.loading || this._scanning)return;
    this._scanning=true;
    this.setData({error:''});
    wx.scanCode({onlyFromCamera:true,scanType:['qrCode','wxCode'],
      success:result=>{
        if(this._scanGone)return;
        try {
          const scan=require('../../utils/table-scan'),entry=scan.parse(result);
          const enter=()=>{
            if(this._scanGone)return;
            scan.remember(entry);this._scanning=false;this.onShow();
          };
          if(this.data.bill && (entry.restaurantId!==restaurant.id() || entry.tableCode!==this.data.tableCode)) {
            wx.showModal({title:'切换餐桌',content:'将进入新扫描的餐桌。原桌账单不会取消或转移；如需换桌，请先联系服务员。',
              success:r=>{if(r.confirm)enter();else this._scanning=false;},fail:()=>{this._scanning=false;}});
          }else enter();
        }catch(e){this._scanning=false;this.setData({error:e.message});}
      },
      fail:error=>{
        if(this._scanGone)return;
        this._scanning=false;
        if(!/cancel/i.test(error.errMsg || ''))this.setData({error:'无法扫码，请检查相机权限后重试'});
      }
    });
  },
  loadBill:function(id){
    const seq=this._seq,request=this._detailRequest=(this._detailRequest||0)+1;
    return api.detail(id,false).then(b=>{if(seq===this._seq && request===this._detailRequest){api.remember(b);this.setData({bill:api.format(b),tableId:b.tableId,tableCode:b.tableCode,error:''});}});
  },
  refresh:function(){if(this.data.bill)return this.openBill(this.data.bill.id);return this.onShow();},
  openBill:function(id){
    const seq=this._seq;
    const pending=this.loadBill(id),request=this._detailRequest;
    return pending.catch(e=>{if(seq===this._seq && request===this._detailRequest)this.setData({error:e.message});});
  },
  join:function(){
    if(this.data.busy || !this.data.tableId)return;
    const seq=this._seq;this.setData({busy:true,error:''});
    return api.locationChallenge(this.data.tableId).then(challenge=>{
      if(seq!==this._seq)throw new Error('页面已切换，请重新定位');
      return require('../../utils/location').current().then(position=>{
        if(seq!==this._seq)throw new Error('页面已切换，请重新定位');
        return api.join(this.data.tableId,Object.assign({},position,{ticket:challenge.ticket}));
      });
    }).then(b=>{if(seq===this._seq){api.remember(b);this.setData({bill:api.format(b),joinCode:''});}})
      .catch(e=>{if(seq===this._seq)this.setData({error:e.message});}).finally(()=>{if(seq===this._seq)this.setData({busy:false});});
  },
  openHistory:function(e){if(!this.data.busy)return this.openBill(Number(e.currentTarget.dataset.id));},
  newMeal:function(){this._detailRequest=(this._detailRequest||0)+1;api.forget();this.setData({bill:null,joinCode:'',error:''});},
  locationSettings:function(){wx.openSetting({});},
  privacyPolicy:function(){if(wx.openPrivacyContract)wx.openPrivacyContract({});},
  menu:function(){wx.switchTab({url:'/pages/menu/index'});},
  checkout:function(){
    const bill=this.data.bill,seq=this._seq;
    if(!bill || bill.state!=='OPEN' || this.data.busy)return;
    wx.showModal({title:'申请整桌结账',content:'将暂停本桌所有顾客继续加菜，应付金额以退菜后的账单为准，请联系店员核对并线下结账。',success:r=>{
      if(!r.confirm || seq!==this._seq || this.data.busy)return;
      this.setData({busy:true,error:''});
      api.change(bill.id,'checkout',{},false).then(b=>{if(seq===this._seq)this.setData({bill:api.format(b)});})
      .catch(e=>{if(seq===this._seq)this.setData({error:e.message});}).finally(()=>{if(seq===this._seq)this.setData({busy:false});});
    }});
  }
});
