const staffLayout = require('../../utils/staff-layout');
/** 权限管理：先确认真实角色，再查询；提交前二次确认，防止误授管理员。 */
const auth = require('../../utils/auth');
const api = require('../../utils/admin');
Page({
  onLoad: function () { staffLayout.update(this); },
  onResize: function (event) { staffLayout.resize(this, event); },
  data: {
    staffUnit: 0.5,
    staffWide: false,
    staffColumns: 2,
    ready: false,
    loading: false,
    saving: false,
    error: '',
    userId: '',
    selfId: 0,
    items: [],
    page: 0,
    total: 0,
    totalPages: 0,
    restaurants: [], assignUser: null, assignRole: 0, assignRestaurant: -1,
    roleNames: ['普通顾客', '商家', '管理员']
  },
  onShow: function () {
    const lifecycle = (this._lifecycle = (this._lifecycle || 0) + 1);
    this._requestId = (this._requestId || 0) + 1;
    this.setData({ ready: false, items: [], error: '' });
    return auth
      .getAdminUser()
      .then((user) => {
        if (lifecycle !== this._lifecycle) return;
        this.setData({ ready: true, selfId: user.id });
        return api.listRestaurants().then(restaurants => {
          if (lifecycle !== this._lifecycle) return;
          this.setData({restaurants:restaurants.map(r=>Object.assign({},r,{displayName:r.name+(r.status===1?'':'（已停用）')}))});
          return this.search();
        });
      })
      .catch((error) => {
        if (lifecycle === this._lifecycle) this.setData({ error: error.message || '身份校验失败' });
      });
  },
  onUnload: function () {
    this._lifecycle = (this._lifecycle || 0) + 1;
    this._requestId = (this._requestId || 0) + 1;
  },
  onId: function (event) {
    this.setData({ userId: event.detail.value });
  },
  search: function () {
    this._userId = this.data.userId;
    return this.load(0);
  },
  previous: function () {
    if (this.data.page > 0) this.load(this.data.page - 1);
  },
  next: function () {
    if (this.data.page + 1 < this.data.totalPages) this.load(this.data.page + 1);
  },
  load: function (page) {
    if (!this.data.ready || this.data.saving) return;
    const requestId = (this._requestId = (this._requestId || 0) + 1);
    this.setData({ loading: true, error: '', items: [] });
    return Promise.resolve()
      .then(() => api.listUsers(this._userId || '', page))
      .then((result) => {
        if (requestId !== this._requestId) return;
        this.setData({
          items: result.items.map(user => {
            const restaurant=this.data.restaurants.find(r=>r.id===user.restaurantId);
            return Object.assign({},user,{restaurantName:restaurant?restaurant.name:''});
          }),
          page: result.page,
          total: result.total,
          totalPages: result.totalPages
        });
      })
      .catch((error) => {
        if (requestId === this._requestId) this.setData({ error: error.message || '查询失败' });
      })
      .finally(() => {
        if (requestId === this._requestId) this.setData({ loading: false });
      });
  },
  openAssignment: function (event) {
    const user=this.data.items.find(r=>r.id===Number(event.currentTarget.dataset.id));
    if (!user || user.id===this.data.selfId || this.data.saving) return;
    this.setData({assignUser:user,assignRole:user.role,assignRestaurant:this.data.restaurants.findIndex(r=>r.id===user.restaurantId),error:''});
  },
  closeAssignment: function () { if(!this.data.saving)this.setData({assignUser:null}); },
  assignmentRole: function (e) {this.setData({assignRole:Number(e.detail.value)});},
  assignmentRestaurant: function (e) {this.setData({assignRestaurant:Number(e.detail.value)});},
  submitAssignment: function () {
    const user=this.data.assignUser,role=this.data.assignRole;
    if(!user || this.data.saving)return;
    const r=this.data.restaurants[this.data.assignRestaurant];
    if(role===1 && (!r || r.status!==1)){this.setData({error:'请为商家选择已启用的餐厅'});return;}
    const restaurantId=role===1?r.id:null,lifecycle=this._lifecycle;
    wx.showModal({
      title:'确认账号分配',
      content:'用户 #'+user.id+' 将设为'+this.data.roleNames[role]+(role===1?'，所属餐厅：'+r.name:'')+(role===2?'。管理员可授权其他账号，请谨慎。':'。修改后立即生效。'),
      success: result=>{
        if(!result.confirm || lifecycle!==this._lifecycle || this.data.saving)return;
        this.setData({saving:true,error:''});
        api.updateRole(user.id,role,restaurantId).then(()=>{
          if(lifecycle!==this._lifecycle)return;
          this.setData({assignUser:null,saving:false});
          return this.load(this.data.page);
        }).catch(e=>{if(lifecycle===this._lifecycle)this.setData({error:e.message || '分配失败'});})
        .finally(()=>{if(lifecycle===this._lifecycle)this.setData({saving:false});});
      }
    });
  }
});
