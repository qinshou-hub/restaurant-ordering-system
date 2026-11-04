const staffLayout = require('../../utils/staff-layout');
/** 最小平台管理入口，不提供自助提权或日志删除能力。 */
const auth = require('../../utils/auth');
Page({
  onLoad: function () { staffLayout.update(this); },
  onResize: function (event) { staffLayout.resize(this, event); },
  data: {
    staffUnit: 0.5,
    staffWide: false,
    staffColumns: 2, ready: false, error: '', user: null },
  onShow: function () {
    const lifecycle = (this._lifecycle = (this._lifecycle || 0) + 1);
    this.setData({ ready: false, error: '', user: null });
    return auth
      .getAdminUser()
      .then((user) => {
        if (lifecycle === this._lifecycle) this.setData({ ready: true, user: user });
      })
      .catch((error) => {
        if (lifecycle === this._lifecycle) this.setData({ error: error.message || '身份校验失败' });
      });
  },
  onUnload: function () {
    this._lifecycle = (this._lifecycle || 0) + 1;
  },
  goUsers: function () {
    if (this.data.ready) wx.navigateTo({ url: '/pages/admin-users/index' });
  },
  goRestaurants: function () {
    if (this.data.ready) wx.navigateTo({url:'/pages/admin-restaurants/index'});
  },
  goLogs: function () {
    if (this.data.ready) wx.navigateTo({ url: '/pages/admin-audit/index' });
  }
});
