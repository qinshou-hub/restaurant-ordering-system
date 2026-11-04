const auth=require('../../utils/auth');
const api=require('../../utils/admin');
const layout=require('../../utils/staff-layout');
Page({
  data:{locationEditing:false,locationId:null,latitude:'',longitude:'',radius:'150',locationName:'',ready:false,items:[],error:'',saving:false,editing:false,editId:null,name:'',status:1,mode:1,modeNames:['桌号点餐（餐后统一结账）','到店取餐'],staffUnit:0.5,staffWide:false,staffColumns:2},
  onLoad:function(){layout.update(this);},
  appointOwner:function(e){
    if(this.data.saving || !this.data.ready)return;
    const restaurant=Number(e.currentTarget.dataset.id),seq=this._seq;
    wx.showModal({title:'指定或交接店长',editable:true,placeholderText:'输入已分配到本餐厅的员工用户ID',success:r=>{
      if(!r.confirm || seq!==this._seq)return;const id=String(r.content || '').trim();
      if(!/^[1-9]\d*$/.test(id) || !Number.isSafeInteger(Number(id))){this.setData({error:'请输入有效员工用户ID'});return;}
      wx.showModal({title:'确认店长任命',content:'原店长将被撤销为待分配岗位。请输入任命或交接原因。',editable:true,placeholderText:'必填：操作原因',success:confirm=>{
        if(!confirm.confirm || seq!==this._seq || this.data.saving)return;
        this.setData({saving:true,error:''});
        require('../../utils/request').request({url:'/api/admin/restaurants/'+restaurant+'/owner',method:'PUT',data:{userId:Number(id),reason:confirm.content || ''}})
          .then(()=>{if(seq===this._seq)wx.showToast({title:'店长已任命',icon:'success'});})
          .catch(error=>{if(seq===this._seq)this.setData({error:error.message});}).finally(()=>{if(seq===this._seq)this.setData({saving:false});});
      }});
    }});
  },
  onResize:function(e){layout.resize(this,e);},
  onShow:function(){
    const seq=this._seq=(this._seq||0)+1;
    return auth.getAdminUser().then(()=>{if(seq===this._seq){this.setData({ready:true});return this.load();}})
      .catch(e=>{if(seq===this._seq)this.setData({error:e.message});});
  },
  onUnload:function(){this._chooseRequest=(this._chooseRequest||0)+1;this._seq=(this._seq||0)+1;},
  load:function(){const seq=this._seq;return api.listRestaurants().then(items=>{if(seq===this._seq)this.setData({items});});},
  editLocation:function(e){
    if(this.data.saving)return;const id=Number(e.currentTarget.dataset.id),seq=this._seq;this.setData({saving:true,error:''});
    return api.restaurantLocation(id).then(c=>{if(seq===this._seq)this.setData({locationEditing:true,locationId:id,latitude:c.latitude==null?'':String(c.latitude),longitude:c.longitude==null?'':String(c.longitude),radius:String(c.radius || 150),locationName:''});})
      .catch(e=>{if(seq===this._seq)this.setData({error:e.message});}).finally(()=>{if(seq===this._seq)this.setData({saving:false});});
  },
  latitude:function(e){this.setData({latitude:e.detail.value});},
  longitude:function(e){this.setData({longitude:e.detail.value});},
  radius:function(e){this.setData({radius:e.detail.value});},
  closeLocation:function(){if(!this.data.saving){this._chooseRequest=(this._chooseRequest||0)+1;this.setData({locationEditing:false});}},
  chooseLocation:function(){
    if(this.data.saving)return;const id=this.data.locationId,request=this._chooseRequest=(this._chooseRequest||0)+1;
    return require('../../utils/location').privacy().then(()=>new Promise((resolve,reject)=>wx.chooseLocation({success:resolve,fail:reject})))
      .then(r=>{if(request===this._chooseRequest && this.data.locationEditing && this.data.locationId===id)this.setData({latitude:String(r.latitude),longitude:String(r.longitude),locationName:r.name || r.address || ''});})
      .catch(()=>{if(request===this._chooseRequest && this.data.locationEditing)this.setData({error:'地图选点未完成，也可手动填写地图提供的GCJ-02经纬度'});});
  },
  saveLocation:function(){
    if(this.data.saving)return;
    const latitude=Number(this.data.latitude),longitude=Number(this.data.longitude),radius=Number(this.data.radius),id=this.data.locationId,seq=this._seq;
    if(!this.data.latitude.trim()||!this.data.longitude.trim()||!Number.isFinite(latitude)||!Number.isFinite(longitude)||Math.abs(latitude)>90||Math.abs(longitude)>180||!Number.isInteger(radius)||radius<50||radius>300){this.setData({error:'请填写有效经纬度及50至300米的整数范围'});return;}
    wx.showModal({title:'确认餐厅定位范围',content:'请将标记放在真实门店中心，而非管理员当前位置。允许距离为'+radius+'米，顾客精度误差必须不超过80米。',success:r=>{
      if(!r.confirm || seq!==this._seq || this.data.saving)return;
      this.setData({saving:true,error:''});api.saveRestaurantLocation(id,{latitude,longitude,radius,coordinateType:'gcj02'})
        .then(()=>{if(seq===this._seq)this.setData({locationEditing:false});})
        .catch(e=>{if(seq===this._seq)this.setData({error:e.message});}).finally(()=>{if(seq===this._seq)this.setData({saving:false});});
    }});
  },
  add:function(){if(this.data.saving)return;this.setData({editing:true,editId:null,name:'',status:1,mode:1,error:''});},
  edit:function(e){if(this.data.saving)return;const r=this.data.items.find(r=>r.id===Number(e.currentTarget.dataset.id));if(r)this.setData({editing:true,editId:r.id,name:r.name,status:r.status,mode:r.orderMode,error:''});},
  name:function(e){this.setData({name:e.detail.value});},
  mode:function(e){this.setData({mode:Number(e.detail.value)});},
  status:function(e){this.setData({status:e.detail.value?1:0});},
  close:function(){if(!this.data.saving)this.setData({editing:false});},
  save:function(){
    if(this.data.saving || !this.data.ready)return;
    const name=this.data.name.trim();
    if(!name){this.setData({error:'请填写餐厅名称'});return;}
    const seq=this._seq;
    const dto={name,status:this.data.status,orderMode:this.data.mode};
    wx.showModal({title:'确认保存餐厅配置',content:'经营模式由平台统一设置。存在未完成订单时不能切换模式或停用餐厅。',success:r=>{
      if(!r.confirm || seq!==this._seq || this.data.saving)return;
      this.setData({saving:true,error:''});
      api.saveRestaurant(this.data.editId,dto).then(()=>{if(seq!==this._seq)return;this.setData({editing:false});return this.load();})
      .catch(e=>{if(seq===this._seq)this.setData({error:e.message || '保存失败'});})
      .finally(()=>{if(seq===this._seq)this.setData({saving:false});});
    }});
  }
});
