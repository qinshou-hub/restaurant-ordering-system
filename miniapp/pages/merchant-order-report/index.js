const staffLayout = require('../../utils/staff-layout');
/** 只读经营报表，保留原接单页面；身份验证、筛选版本和下载生命周期分别校验。 */
const auth = require('../../utils/auth');
const api = require('../../utils/order-report');
const network = require('../../utils/request');
Page({
  onLoad: function () { staffLayout.update(this); },
  onResize: function (event) { staffLayout.resize(this, event); },
  data: {
    staffUnit: 0.5,
    staffWide: false,
    staffColumns: 2,
    ready: false,
    loading: false,
    exporting: false,
    error: '',
    notice: '',
    from: '',
    to: '',
    orderId: '',
    code: '',
    statusIndex: 0,
    typeIndex: 0,
    statusNames: ['全部状态', '待支付', '已支付，待接单', '制作中', '已完成', '已取消'],
    typeNames: ['全部方式', '桌号点餐', '到店取餐'],
    items: [],
    page: 0,
    total: 0,
    totalPages: 0,
    searched: false,
    detailOrder: null,
    canExport: false,
    hasFile: false,
    fileName: '',
    filtersExpanded: true,
    exportNotesExpanded: false,
    criteriaText: ''
  },
  onShow: function () {
    const lifecycle = (this._lifecycle = (this._lifecycle || 0) + 1);
    this._requestId = (this._requestId || 0) + 1;
    this.setData({
      ready: false,
      detailOrder: null,
      items: [],
      total: 0,
      canExport: false,
      error: '',
      searched: false,
      loading: true
    });
    return auth
      .getMerchantUser()
      .then(() => {
        if (lifecycle !== this._lifecycle) return;
        this.setData({ ready: true });
        return this.search();
      })
      .catch((error) => {
        if (lifecycle === this._lifecycle)
          this.setData({ error: error.message || '商家身份验证失败', loading: false });
      });
  },
  onUnload: function () {
    this._lifecycle = (this._lifecycle || 0) + 1;
    this._requestId = (this._requestId || 0) + 1;
    this.discardFile();
  },
  onField: function (event) {
    const key = event.currentTarget.dataset.field;
    if (!['from', 'to', 'orderId', 'code'].includes(key)) return;
    this.setData({ [key]: event.detail.value });
    this.markDirty();
  },
  onStatus: function (event) {
    this.setData({ statusIndex: Number(event.detail.value) });
    this.markDirty();
  },
  onType: function (event) {
    this.setData({ typeIndex: Number(event.detail.value) });
    this.markDirty();
  },
  markDirty: function () {
    this._requestId = (this._requestId || 0) + 1;
    this.discardFile();
    this.setData({
      items: [],
      total: 0,
      totalPages: 0,
      detailOrder: null,
      page: 0,
      searched: false,
      hasFile: false,
      loading: false,
      canExport: false,
      notice: '条件已修改，请点击查询后再导出。'
    });
  },
  reset: function () {
    if (this.data.exporting) return;
    this.setData({ from: '', to: '', orderId: '', code: '', statusIndex: 0, typeIndex: 0 });
    return this.search();
  },
  search: function () {
    if (!this.data.ready || this.data.exporting) return;
    try {
      this._filters = api.filters({
        from: this.data.from,
        to: this.data.to,
        orderId: this.data.orderId,
        code: this.data.code,
        status: this.data.statusIndex ? this.data.statusIndex - 1 : '',
        orderType: this.data.typeIndex ? this.data.typeIndex - 1 : ''
      });
      const summary = [this.data.statusNames[this.data.statusIndex], this.data.typeNames[this.data.typeIndex]];
      summary.push(this.data.from || this.data.to ? (this.data.from || '不限') + ' 至 ' + (this.data.to || '不限') : '日期不限');
      if (this.data.orderId) summary.push('订单 #' + this.data.orderId);
      if (this.data.code) summary.push('桌号/取餐号 ' + this.data.code);
      this.setData({ criteriaText: summary.join(' · ') });
    } catch (error) {
      this._requestId = (this._requestId || 0) + 1;
      this.setData({ error: error.message, loading: false, canExport: false, items: [] });
      return;
    }
    return this.load(0);
  },
  load: function (page) {
    if (!this.data.ready || this.data.exporting) return;
    const requestId = (this._requestId = (this._requestId || 0) + 1);
    const criteria = Object.assign({}, this._filters);
    this.setData({
      loading: true,
      error: '',
      notice: '',
      items: [],
      detailOrder: null,
      canExport: false
    });
    return api
      .search(criteria, page)
      .then((result) => {
        if (requestId !== this._requestId) return;
        this.setData({
          items: result.items.map(decorateReportOrder),
          total: result.total,
          totalPages: result.totalPages,
          page: result.page,
          searched: true,
          canExport: result.total > 0 && result.total <= 1000,
          notice: result.total > 1000 ? '结果超过1000笔，请缩小范围后导出。' : ''
        });
      })
      .catch((error) => {
        if (requestId === this._requestId)
          this.setData({ error: error.message || '查询失败', canExport: false });
      })
      .finally(() => {
        if (requestId === this._requestId) this.setData({ loading: false });
      });
  },
  previous: function () {
    if (this.data.page > 0) return this.load(this.data.page - 1);
  },
  next: function () {
    if (this.data.page + 1 < this.data.totalPages) return this.load(this.data.page + 1);
  },
  viewFullOrder: function (event) {
    const id = Number(event.currentTarget.dataset.id);
    const order = this.data.items.find((item) => item.id === id);
    if (this.data.ready && order) this.setData({ detailOrder: order });
  },
  closeFullOrder: function () { this.setData({ detailOrder: null }); },
  stopDetailPropagation: function () {},
  toggleFilters: function () {
    this.setData({ filtersExpanded: !this.data.filtersExpanded });
  },
  toggleExportNotes: function () {
    this.setData({ exportNotesExpanded: !this.data.exportNotesExpanded });
  },
  discardFile: function () {
    network.removeTemporaryFile(this._filePath);
    this._filePath = '';
    this._fileName = '';
  },
  exportOrders: function () {
    if (!this.data.canExport || this.data.loading || this.data.exporting || !this.data.ready)
      return;
    const lifecycle = this._lifecycle;
    const criteria = Object.assign({}, this._filters);
    this.setData({
      exporting: true,
      error: '',
      notice: '正在生成全部匹配订单的 Excel 文件……',
      hasFile: false,
      fileName: ''
    });
    this.discardFile();
    return api
      .exportFile(criteria)
      .then((file) => {
        if (lifecycle !== this._lifecycle) {
          network.removeTemporaryFile(file.filePath);
          return;
        }
        this._filePath = file.filePath;
        this._fileName = file.fileName;
        this.setData({
          hasFile: true,
          fileName: file.fileName,
          notice: '导出成功。可打开 Excel，或发送文件。导出内容以本次生成时的数据为准。'
        });
        this.openFile();
      })
      .catch((error) => {
        if (lifecycle === this._lifecycle)
          this.setData({ error: error.message || '导出失败', notice: '' });
      })
      .finally(() => {
        if (lifecycle === this._lifecycle) this.setData({ exporting: false });
      });
  },
  openFile: function () {
    if (!this._filePath) return;
    if (typeof wx.openDocument !== 'function') {
      this.setData({ notice: '当前环境不能预览，请使用“发送文件”在手机或电脑打开。' });
      return;
    }
    wx.openDocument({
      filePath: this._filePath,
      fileType: 'xlsx',
      showMenu: true,
      fail: () =>
        this.setData({
          notice: '文件已生成，但当前环境无法预览；请使用“发送文件”后用 Excel/WPS 打开。'
        })
    });
  },
  shareFile: function () {
    if (!this._filePath) return;
    if (typeof wx.shareFileMessage !== 'function') {
      this.setData({
        notice: '当前环境不支持发送文件，请在手机微信中操作，或从文件预览菜单保存。'
      });
      return;
    }
    wx.shareFileMessage({
      filePath: this._filePath,
      fileName: this._fileName,
      fail: () => wx.showToast({ title: '文件未发送，可再次尝试', icon: 'none' })
    });
  }
});

/** 只格式化查询结果，不触发订单操作或改变导出条件。 */
function decorateReportOrder(row) {
  const items = (Array.isArray(row.items) ? row.items : []).map((item) => Object.assign({}, item, {
    priceText: item.price == null ? '数据缺失' : Number(item.price).toFixed(2),
    subtotalText: item.subtotal == null ? '数据缺失' : Number(item.subtotal).toFixed(2)
  }));
  const shortMatch = String(row.createTime || '').match(/^\d{4}-(\d{2}-\d{2})[T ](\d{2}:\d{2})/);
  return Object.assign({}, row, {
    timeText: row.createTime ? row.createTime.replace('T', ' ').slice(0, 19) : '历史时间缺失',
    shortTime: shortMatch ? shortMatch[1] + ' ' + shortMatch[2] : '时间未知',
    amountText: row.totalPrice == null ? '历史金额缺失' : Number(row.totalPrice).toFixed(2),
    items: items,
    compactItems: items.slice(0, 2),
    itemCount: items.length,
    totalQuantity: items.reduce((sum, item) => sum + (Number(item.quantity) || 0), 0)
  });
}
