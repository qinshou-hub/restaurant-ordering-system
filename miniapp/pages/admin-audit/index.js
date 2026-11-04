const staffLayout = require('../../utils/staff-layout');
/** 只读审计查询，筛选提交后保持分页条件一致，旧响应不能覆盖新筛选结果。 */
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
    error: '',
    actorId: '',
    from: '',
    to: '',
    actionNames: ['全部操作'],
    actionIndex: 0,
    items: [],
    page: 0,
    total: 0,
    totalPages: 0,
    expandedId: 0
  },
  onShow: function () {
    const lifecycle = (this._lifecycle = (this._lifecycle || 0) + 1);
    this._requestId = (this._requestId || 0) + 1;
    this.setData({ ready: false, items: [], error: '' });
    return auth
      .getAdminUser()
      .then(() => {
        if (this._lifecycle !== lifecycle) return [];
        return api.actions();
      })
      .then((actions) => {
        if (this._lifecycle !== lifecycle) return;
        this.setData({ ready: true, actionNames: ['全部操作'].concat(actions), actionIndex: 0 });
        return this.search();
      })
      .catch((error) => {
        if (this._lifecycle === lifecycle) this.setData({ error: error.message || '身份校验失败' });
      });
  },
  onUnload: function () {
    this._lifecycle = (this._lifecycle || 0) + 1;
    this._requestId = (this._requestId || 0) + 1;
  },
  onActor: function (event) {
    this.setData({ actorId: event.detail.value });
  },
  onFrom: function (event) {
    this.setData({ from: event.detail.value });
  },
  onTo: function (event) {
    this.setData({ to: event.detail.value });
  },
  onAction: function (event) {
    this.setData({ actionIndex: Number(event.detail.value) });
  },
  reset: function () {
    this.setData({ actorId: '', from: '', to: '', actionIndex: 0 });
    this.search();
  },
  search: function () {
    this._filters = {
      actorId: this.data.actorId,
      from: this.data.from,
      to: this.data.to,
      action: this.data.actionIndex ? this.data.actionNames[this.data.actionIndex] : ''
    };
    return this.load(0);
  },
  previous: function () {
    if (this.data.page > 0) this.load(this.data.page - 1);
  },
  next: function () {
    if (this.data.page + 1 < this.data.totalPages) this.load(this.data.page + 1);
  },
  toggle: function (event) {
    const id = Number(event.currentTarget.dataset.id);
    this.setData({ expandedId: this.data.expandedId === id ? 0 : id });
  },
  load: function (page) {
    if (!this.data.ready) return;
    const requestId = (this._requestId = (this._requestId || 0) + 1);
    this.setData({ loading: true, items: [], error: '', expandedId: 0 });
    const filters = this._filters;
    return Promise.resolve()
      .then(() => api.listLogs(filters, page))
      .then((result) => {
        if (this._requestId !== requestId) return;
        this.setData({
          items: result.items.map((row) =>
            Object.assign({}, row, {
              timeText: row.occurredAt.replace('T', ' ').slice(0, 19),
              actorRoleName: ['普通顾客', '商家', '管理员'][row.actorRole] || '未知角色'
            })
          ),
          page: result.page,
          total: result.total,
          totalPages: result.totalPages
        });
      })
      .catch((error) => {
        if (this._requestId === requestId) this.setData({ error: error.message || '查询失败' });
      })
      .finally(() => {
        if (this._requestId === requestId) this.setData({ loading: false });
      });
  }
});
