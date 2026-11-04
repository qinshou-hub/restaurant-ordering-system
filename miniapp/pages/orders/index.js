/** 顾客订单：展示本人订单并请求支付或取消；订单归属由后端强制检查。 */
const logger = require('../../utils/logger');

const orderApi = require('../../utils/order');
const config = require('../../config');

Page({
  goDining:function(){wx.navigateTo({url:'/pages/dining/index'});},
  data: {
    // 页面加载状态
    loading: false,

    // 接口错误信息
    errorMessage: '',

    // 当前顾客的订单
    orders: [],

    // 当前正在操作的订单ID
    operatingId: null,

    // 当前操作类型：pay 或 cancel
    operatingType: ''
  },

  /**
   * 每次进入或返回本页面时重新加载订单。
   *
   * 这样支付、取消或新建订单后，
   * 页面都能显示最新状态。
   */
  onShow: function () {
    this.checkLoginAndLoad();
  },

  /**
   * 下拉刷新
   */
  onPullDownRefresh: function () {
    const that = this;

    orderApi
      .getMyOrders()
      .then(function (orders) {
        const sourceOrders = Array.isArray(orders) ? orders : [];

        const normalizedOrders = sourceOrders.map(function (order) {
          return that.normalizeOrder(order);
        });

        that.setData({
          loading: false,
          errorMessage: '',
          orders: normalizedOrders
        });

        wx.stopPullDownRefresh();
      })
      .catch(function (error) {
        const message = error && error.message ? error.message : '刷新失败';

        wx.showToast({
          title: message,
          icon: 'none'
        });

        wx.stopPullDownRefresh();
      });
  },

  /**
   * 检查登录状态
   */
  checkLoginAndLoad: function () {
    const token = wx.getStorageSync('token');

    if (!token) {
      this.setData({
        loading: false,
        errorMessage: '请先登录',
        orders: []
      });

      wx.showModal({
        title: '请先登录',
        content: '当前没有登录信息，请返回登录页面完成登录。',
        showCancel: false,

        success: function () {
          wx.reLaunch({
            url: '/pages/index/index'
          });
        }
      });

      return;
    }

    this.loadOrders();
  },

  /**
   * 查询我的订单
   */
  loadOrders: function () {
    const that = this;

    that.setData({
      loading: true,
      errorMessage: ''
    });

    orderApi
      .getMyOrders()
      .then(function (orders) {
        logger.log('[我的订单加载成功]', orders);

        const sourceOrders = Array.isArray(orders) ? orders : [];

        const normalizedOrders = sourceOrders.map(function (order) {
          return that.normalizeOrder(order);
        });

        that.setData({
          loading: false,
          errorMessage: '',
          orders: normalizedOrders
        });
      })
      .catch(function (error) {
        logger.error('[我的订单加载失败]', error);

        const message = error && error.message ? error.message : '订单加载失败';

        that.setData({
          loading: false,
          errorMessage: message,
          orders: []
        });

        wx.showToast({
          title: message,
          icon: 'none',
          duration: 3000
        });
      });
  },

  /**
   * 规范化一条订单的数据。
   *
   * 增加页面展示所需字段：
   * totalPriceText
   * canPay
   * canCancel
   * items
   */
  normalizeOrder: function (order) {
    const status = Number(order.status);

    const sourceItems = Array.isArray(order.items) ? order.items : [];

    const items = sourceItems.map(function (item) {
      const price = Number(item.price) || 0;
      const quantity = Number(item.quantity) || 0;

      return Object.assign({}, item, {
        priceText: price.toFixed(2),
        subtotalText: (price * quantity).toFixed(2)
      });
    });

    return Object.assign({}, order, {
      status: status,
      timeText: String(order.createTime || '').replace('T', ' ').slice(0, 16),
      statusTip: ['订单待支付，请核对订单信息', '等待商家接单后开始制作', '商家正在制作，请耐心等候', '订单已完成，感谢您的光临', '此订单已取消'][status] || '查看下方订单明细',

      totalPriceText: (Number(order.totalPrice) || 0).toFixed(2),

      items: items,

      // 只有待支付订单可以支付
      canPay: config.DEV_MODE && status === 0,

      // 当前后端规则：待支付或已支付可以取消
      canCancel: status === 0 || (config.DEV_MODE && status === 1)
    });
  },

  /**
   * 点击支付
   */
  handlePay: function (event) {
    const orderId = Number(event.currentTarget.dataset.id);

    if (isNaN(orderId)) {
      wx.showToast({
        title: '订单ID无效',
        icon: 'none'
      });

      return;
    }

    if (this.data.operatingId !== null) {
      return;
    }

    const that = this;

    wx.showModal({
      title: '确认支付',
      content: '当前为模拟支付，确定将订单标记为已支付吗？',

      success: function (result) {
        if (!result.confirm) {
          return;
        }

        that.payOrder(orderId);
      }
    });
  },

  /**
   * 调用支付接口
   */
  payOrder: function (orderId) {
    const that = this;

    that.setData({
      operatingId: orderId,
      operatingType: 'pay'
    });

    orderApi
      .payOrder(orderId)
      .then(function (order) {
        logger.log('[订单支付成功]', order);

        that.setData({
          operatingId: null,
          operatingType: ''
        });

        wx.showToast({
          title: '支付成功',
          icon: 'success'
        });

        that.loadOrders();
      })
      .catch(function (error) {
        logger.error('[订单支付失败]', error);

        that.setData({
          operatingId: null,
          operatingType: ''
        });

        wx.showToast({
          title: error && error.message ? error.message : '支付失败',
          icon: 'none',
          duration: 3000
        });
      });
  },

  /**
   * 点击取消订单
   */
  handleCancel: function (event) {
    const orderId = Number(event.currentTarget.dataset.id);

    if (isNaN(orderId)) {
      wx.showToast({
        title: '订单ID无效',
        icon: 'none'
      });

      return;
    }

    if (this.data.operatingId !== null) {
      return;
    }

    const that = this;

    wx.showModal({
      title: '取消订单',
      content: '确定要取消这笔订单吗？',

      success: function (result) {
        if (!result.confirm) {
          return;
        }

        that.cancelOrder(orderId);
      }
    });
  },

  /**
   * 调用取消订单接口
   */
  cancelOrder: function (orderId) {
    const that = this;

    that.setData({
      operatingId: orderId,
      operatingType: 'cancel'
    });

    orderApi
      .cancelOrder(orderId)
      .then(function (order) {
        logger.log('[订单取消成功]', order);

        that.setData({
          operatingId: null,
          operatingType: ''
        });

        wx.showToast({
          title: '订单已取消',
          icon: 'success'
        });

        that.loadOrders();
      })
      .catch(function (error) {
        logger.error('[订单取消失败]', error);

        that.setData({
          operatingId: null,
          operatingType: ''
        });

        wx.showToast({
          title: error && error.message ? error.message : '取消失败',
          icon: 'none',
          duration: 3000
        });
      });
  },

  /**
   * 重新加载
   */
  retryLoad: function () {
    this.loadOrders();
  },

  /**
   * 空订单时前往菜单
   */
  goToMenu: function () {
    wx.switchTab({
      url: '/pages/menu/index'
    });
  }
});
