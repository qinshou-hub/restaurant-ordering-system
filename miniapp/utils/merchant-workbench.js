const staffLayout = require('./staff-layout');
/** 共享工作台行为：独立模式页面复用排序与身份校验，不共享经营权限。 */
const logger = require('./logger');

const auth = require('./auth');
const workbenchOrder = require('./workbench-order');

module.exports = function createWorkbench(variant) {
  const pickup = variant === 'pickup';
  const dining = variant === 'dining';
  return {
  onLoad: function () { staffLayout.update(this); },
  onResize: function (event) { staffLayout.resize(this, event); },
  data: {
    workspaceVariant: variant || 'legacy',
    pickupWorkspace: pickup,
    diningWorkspace: dining,
    workspaceTitle: pickup ? '到店取餐工作台' : dining ? '堂食工作台' : '商家工作台',
    workspaceLabel: pickup ? '到店取餐 · 专属工作台' : dining ? '桌号点餐 · 餐后结账' : '历史混合模式 · 兼容工作台',
    workspaceDescription: pickup ? '付款后接单，按取餐号制作与交付' : dining ? '开台入桌、多次加菜、统一结账' : '订单处理、菜单维护与经营数据',
    staffUnit: 0.5,
    staffWide: false,
    staffColumns: 2,
    loading: false,
    errorMessage: '',
    user: null,
    features: [],
    sorting: false,
    sortRows: [],
    sortRowHeight: 56,
    sortColumns: 1,
    sortColumnWidth: 300,
    sortAreaHeight: 392,
    sortDraggingId: '',
    sortError: ''
  },

  /**
   * 每次进入工作台时验证商家身份。
   */
  onShow: function () {
    return this.checkMerchant();
  },

  onHide: function () {
    this.cancelFeatureSort();
    this.identityRequest = (this.identityRequest || 0) + 1;
  },

  onUnload: function () {
    this.cancelFeatureSort();
    this.identityRequest = (this.identityRequest || 0) + 1;
  },

  /**
   * 验证当前用户是否为商家；管理员使用独立的平台首页。
   */
  checkMerchant: function () {
    const that = this;
    const token = auth.getToken();
    const request = (this.identityRequest = (this.identityRequest || 0) + 1);

    if (!token) {
      wx.showModal({
        title: '请先登录',
        content: '当前没有登录信息，请重新登录。',
        showCancel: false,

        success: function () {
          wx.reLaunch({
            url: '/pages/index/index'
          });
        }
      });

      return;
    }

    that.setData({
      loading: true,
      errorMessage: '',
      user:null, features:[]
    });

    return auth
      .getMerchantUser()
      .then(function (user) {
        if (request !== that.identityRequest) return;
        if(user.staffRole===null || ['CASHIER','KITCHEN','WAITER'].includes(user.staffRole)) {
          wx.reLaunch({url:user.staffRole==='KITCHEN'?'/pages/staff-kitchen/index':'/pages/staff-home/index'});return;
        }
        const mode=user.restaurantOrderMode;
        if (![0,1,2].includes(mode)) throw new Error('餐厅经营模式缺失，请联系管理员检查配置');
        const targetVariant=mode===1?'pickup':mode===0?'dining':'legacy';
        if (targetVariant !== variant) {
          that.setData({user:null,features:[],loading:true});
          wx.reLaunch({
            url:mode===1?'/pages/merchant-pickup-home/index':mode===0?'/pages/merchant-dining-home/index':'/pages/merchant-home/index',
            fail:function(){
              if(request===that.identityRequest)that.setData({loading:false,errorMessage:'切换工作台失败，请点击重新验证'});
            }
          });
          return;
        }
        let features;
        try {
          features = workbenchOrder.read(user.id, variant);
        } catch (error) {
          features = workbenchOrder.rows(undefined, variant);
        }
        that.setData({
          loading: false,
          errorMessage: '',
          user: user,
          features: features
        });

        logger.log('[商家工作台身份验证成功]', user);
      })
      .catch(function (error) {
        if (request !== that.identityRequest) return;
        logger.error('[商家工作台身份验证失败]', error);

        const message = error && error.message ? error.message : '身份验证失败';

        that.setData({
          loading: false,
          errorMessage: message,
          user: null
        });

        wx.showToast({
          title: message,
          icon: 'none',
          duration: 3000
        });
      });
  },

  /**
   * 进入订单管理。
   */
  goToOrders: function () {
    wx.navigateTo({
      url: '/pages/merchant-orders/index'
    });
  },
  staffManagement:function(){wx.navigateTo({url:'/pages/staff-members/index'});},
  kitchen:function(){wx.navigateTo({url:'/pages/staff-kitchen/index'});},

  goToOrderReport: function () {
    wx.navigateTo({ url: '/pages/merchant-order-report/index' });
  },
  goDiningHistory: function () {
    if(this.data.user && !this.data.loading)wx.navigateTo({url:'/pages/merchant-dining-report/index?history=1'});
  },

  /** 进入近一天、一周、一月销售看板。 */
  goToDashboard: function () {
    wx.navigateTo({ url: '/pages/merchant-dashboard/index' });
  },

  /**
   * 进入餐桌管理。
   */
  goToTables: function () {
    if (pickup) return;
    wx.navigateTo({
      url: '/pages/merchant-tables/index'
    });
  },

  /**
   * 进入分类管理。
   */
  goToCategories: function () {
    wx.navigateTo({
      url: '/pages/merchant-categories/index'
    });
  },

  /**
   * 进入菜品管理。
   */
  goToDishes: function () {
    wx.navigateTo({
      url: '/pages/merchant-dishes/index'
    });
  },

  goToFunction: function (event) {
    if (this.data.sorting || !this.data.user || Number(this.data.user.role) !== 1) return;
    const feature = this.data.features.find(function (item) {
      return item.id === event.currentTarget.dataset.id;
    });
    if (feature) wx.navigateTo({ url: feature.url });
  },

  /** 编辑副本；只有点击保存才覆盖当前账号在本机的偏好。 */
  openFeatureSort: function () {
    if (this.data.sorting || !this.data.user || Number(this.data.user.role) !== 1 || this.data.loading) return;
    let height = 667;
    let width = 375;
    try {
      const windowInfo = wx.getWindowInfo ? wx.getWindowInfo() : wx.getSystemInfoSync();
      height = windowInfo.windowHeight || height;
      width = windowInfo.windowWidth || width;
    } catch (error) {
      /* 使用兼容尺寸 */
    }
    const columns = this.data.staffWide ? 2 : 1;
    const rowCount = Math.ceil(this.data.features.length / columns);
    const rowHeight = Math.max(
      38,
      Math.min(64, Math.floor((height * 0.85 - 145) / rowCount))
    );
    this.sortDraft = this.data.features.map(function (item) {
      return item.id;
    });
    this.setData({
      sorting: true,
      sortError: '',
      sortColumns: columns,
      sortColumnWidth: Math.max(1, Math.min(width, 680) - 56 * this.data.staffUnit) / columns,
      sortRowHeight: rowHeight,
      sortAreaHeight: rowHeight * rowCount
    });
    this.renderSortRows();
    // 以实际面板宽度校正拖动坐标，避免横屏留白和安全区域影响落位。
    const version = this.sortLayoutVersion = (this.sortLayoutVersion || 0) + 1;
    if (wx.createSelectorQuery) {
      const that = this;
      wx.createSelectorQuery().in(this).select('.sort-area').boundingClientRect(function (rect) {
        if (!rect || !that.data.sorting || that.data.sortDraggingId || that.sortLayoutVersion !== version) return;
        that.setData({ sortColumnWidth: rect.width / columns });
        that.renderSortRows();
      }).exec();
    }
  },

  renderSortRows: function (keepDragging) {
    const that = this;
    const activeId = keepDragging ? this.data.sortDraggingId : '';
    const rows = workbenchOrder.rows(this.sortDraft, variant).map(function (item, index) {
      return Object.assign(item, {
        x: (index % that.data.sortColumns) * that.data.sortColumnWidth,
        y: Math.floor(index / that.data.sortColumns) * that.data.sortRowHeight
      });
    });
    if (activeId) {
      // 拖动中保持原生节点及绑定顺序不变，只更新邻卡的目标坐标。
      // 重排 sortRows 数组或回写当前卡片的旧 x/y 会干扰原生鼠标/触摸跟随。
      const destinations = {};
      rows.forEach(function (item) { destinations[item.id] = item; });
      const updates = {};
      this.data.sortRows.forEach(function (item, index) {
        if (item.id === activeId || !destinations[item.id]) return;
        const destination = destinations[item.id];
        if (item.x !== destination.x) updates['sortRows[' + index + '].x'] = destination.x;
        if (item.y !== destination.y) updates['sortRows[' + index + '].y'] = destination.y;
      });
      if (Object.keys(updates).length) this.setData(updates);
      return;
    }
    // 松手后才整理逻辑顺序；原生动画负责把卡片平滑归位。
    this.setData({ sortRows: rows, sortDraggingId: activeId });
  },

  startFeatureDrag: function (event) {
    const id = event.currentTarget.dataset.id;
    const index = (this.sortDraft || []).indexOf(id);
    if (!this.data.sorting || this.data.sortDraggingId || index < 0) return;
    this.dragOriginalDraft = this.sortDraft.slice();
    this.dragPosition = {
      x: (index % this.data.sortColumns) * this.data.sortColumnWidth,
      y: Math.floor(index / this.data.sortColumns) * this.data.sortRowHeight
    };
    this.setData({ sortDraggingId: id });
  },

  moveFeatureDrag: function (event) {
    if (
      this.data.sorting && this.dragPosition &&
      event.detail.source === 'touch' &&
      event.currentTarget.dataset.id === this.data.sortDraggingId
    ) {
      this.dragPosition = {
        x: Number.isFinite(event.detail.x) ? event.detail.x : this.dragPosition.x,
        y: Number.isFinite(event.detail.y) ? event.detail.y : this.dragPosition.y
      };
      this.updateFeatureDragPreview();
    }
  },

  updateFeatureDragPreview: function () {
    if (!this.data.sortDraggingId) return;
    const column = Math.max(0, Math.min(this.data.sortColumns - 1, Math.round(this.dragPosition.x / this.data.sortColumnWidth)));
    const row = Math.max(0, Math.round(this.dragPosition.y / this.data.sortRowHeight));
    const next = workbenchOrder.move(
      this.sortDraft,
      this.data.sortDraggingId,
      row * this.data.sortColumns + column,
      variant
    );
    if (next.join(',') !== this.sortDraft.join(',')) {
      this.sortDraft = next;
      this.renderSortRows(true);
    }
  },

  settleFeatureDrag: function () {
    const that = this;
    const id = this.data.sortDraggingId;
    if (!id) return this.renderSortRows();
    const version = this.sortLayoutVersion;
    // 先同步真实触摸坐标，保证松手回到原格时也会触发落位动画。
    const rows = this.data.sortRows.map(function (item) {
      return item.id === id ? Object.assign({}, item, that.dragPosition) : item;
    });
    this.setData({ sortRows: rows, sortDraggingId: '' }, function () {
      if (that.data.sorting && !that.data.sortDraggingId && that.sortLayoutVersion === version) that.renderSortRows();
    });
    this.dragOriginalDraft = null;
    this.dragPosition = null;
  },

  finishFeatureDrag: function () {
    if (!this.data.sortDraggingId) return;
    this.updateFeatureDragPreview();
    this.settleFeatureDrag();
  },

  cancelFeatureDrag: function () {
    if (!this.data.sorting || !this.data.sortDraggingId) return;
    if (this.dragOriginalDraft) this.sortDraft = this.dragOriginalDraft.slice();
    this.settleFeatureDrag();
  },
  resetFeatureSort: function () {
    if (!this.data.sorting) return;
    // 恢复默认会终止当前手势，迟到的 touchcancel 不得覆盖默认草稿。
    this.sortLayoutVersion = (this.sortLayoutVersion || 0) + 1;
    this.dragOriginalDraft = null;
    this.dragPosition = null;
    this.sortDraft = workbenchOrder.normalize(undefined, variant);
    this.renderSortRows();
  },
  cancelFeatureSort: function () {
    this.sortLayoutVersion = (this.sortLayoutVersion || 0) + 1;
    this.sortDraft = null;
    this.dragOriginalDraft = null;
    this.dragPosition = null;
    this.setData({ sorting: false, sortRows: [], sortDraggingId: '', sortError: '' });
  },
  saveFeatureSort: function () {
    if (!this.data.sorting || !this.data.user || Number(this.data.user.role) !== 1) return;
    this.finishFeatureDrag();
    try {
      workbenchOrder.save(this.data.user.id, this.sortDraft, variant);
      this.setData({ features: workbenchOrder.rows(this.sortDraft, variant) });
      this.cancelFeatureSort();
      wx.showToast({ title: '功能顺序已保存', icon: 'success' });
    } catch (error) {
      this.setData({ sortError: '保存失败，请检查本机存储空间后重试' });
    }
  },
  stopSortTouch: function () {},

  /**
   * 重新验证身份。
   */
  retryLoad: function () {
    this.checkMerchant();
  }
};
};
