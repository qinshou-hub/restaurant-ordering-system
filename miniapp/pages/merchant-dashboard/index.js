const staffLayout = require('../../utils/staff-layout');
/** 商家数据看板：区间切换、销量排行及分类销售汇总。 */
const auth = require('../../utils/auth');
const analytics = require('../../utils/analytics');

function decorateRows(rows) {
  const values = Array.isArray(rows) ? rows : [];
  const maximum = values.reduce((max, row) => Math.max(max, Number(row.quantity) || 0), 1);
  const total = values.reduce((sum, row) => sum + (Number(row.quantity) || 0), 0);
  return values.map((row, index) =>
    Object.assign({}, row, {
      key: row.id === null ? 'unknown' : String(row.id),
      rank: index + 1,
      amountText: Number(row.salesAmount || 0).toFixed(2),
      shareText: total > 0 ? ((Number(row.quantity) || 0) / total * 100).toFixed(1) : '0.0',
      barStyle: 'width:' + Math.max(1, (Number(row.quantity) / maximum) * 100) + '%'
    })
  );
}

Page({
  onLoad: function () { staffLayout.update(this); },
  onResize: function (event) { staffLayout.resize(this, event); },
  data: {
    staffUnit: 0.5,
    staffWide: false,
    staffColumns: 2,
    days: 1,
    periods: [
      { days: 1, label: '近一日' },
      { days: 7, label: '近一星期' },
      { days: 30, label: '近一月' }
    ],
    loading: false,
    errorMessage: '',
    report: null,
    showStatNotes: false
  },
  onShow: function () {
    this.loadReport();
  },
  onUnload: function () {
    this.sequence = (this.sequence || 0) + 1;
  },
  onPullDownRefresh: function () {
    this.loadReport().finally(() => wx.stopPullDownRefresh());
  },
  selectPeriod: function (event) {
    const days = Number(event.currentTarget.dataset.days);
    if (![1, 7, 30].includes(days) || days === this.data.days) return;
    this.setData({ days: days });
    this.loadReport();
  },
  loadReport: function () {
    const sequence = (this.sequence || 0) + 1;
    this.sequence = sequence;
    const days = this.data.days;
    this.setData({ loading: true, errorMessage: '', report: null });
    return auth
      .getMerchantUser()
      .then(() => {
        if (sequence !== this.sequence) return null;
        return analytics.getSales(days);
      })
      .then((report) => {
        if (sequence !== this.sequence) return;
        this.setData({
          loading: false,
          report: Object.assign({}, report, {
            amountText: Number(report.salesAmount || 0).toFixed(2),
            averageText: Number(report.orderCount) > 0 ? (Number(report.salesAmount || 0) / Number(report.orderCount)).toFixed(2) : '—',
            rangeText:
              String(report.from || '')
                .replace('T', ' ')
                .slice(0, 16) +
              ' 至 ' +
              String(report.to || '')
                .replace('T', ' ')
                .slice(0, 16),
            dishes: decorateRows(report.dishes),
            categories: decorateRows(report.categories)
          })
        });
      })
      .catch((error) => {
        if (sequence !== this.sequence) return;
        this.setData({ loading: false, errorMessage: error.message || '统计加载失败' });
      });
  },
  retryLoad: function () {
    this.loadReport();
  },
  toggleStatNotes: function () {
    this.setData({ showStatNotes: !this.data.showStatNotes });
  }
});
