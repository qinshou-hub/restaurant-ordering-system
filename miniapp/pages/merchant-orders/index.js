const auth = require('../../utils/auth');
const orderApi = require('../../utils/order');

Page({
  data: {
    loading: false,
    errorMessage: '',

    // 后端返回的全部订单
    allOrders: [],

    // 当前筛选后显示的订单
    visibleOrders: [],

    /*
     * 筛选状态：
     * all = 全部
     * 1 = 已支付，待接单
     * 2 = 制作中
     * 3 = 已完成
     * 4 = 已取消
     * 0 = 待支付
     */
    activeFilter: 'all',

    filters: [
      {
        value: 'all',
        name: '全部'
      },
      {
        value: '1',
        name: '待接单'
      },
      {
        value: '2',
        name: '制作中'
      },
      {
        value: '3',
        name: '已完成'
      },
      {
        value: '4',
        name: '已取消'
      },
      {
        value: '0',
        name: '待支付'
      }
    ],

    // 当前正在操作的订单
    operatingId: null,
    operatingType: ''
  },

  /**
   * 每次进入页面时检查身份并加载订单
   */
  onShow: function () {
    this.checkMerchantAndLoad();
  },

  /**
   * 下拉刷新
   */
  onPullDownRefresh: function () {
    const that = this;

    orderApi
      .getManageOrders()
      .then(function (orders) {
        that.handleOrdersLoaded(orders);

        wx.stopPullDownRefresh();
      })
      .catch(function (error) {
        wx.stopPullDownRefresh();

        wx.showToast({
          title:
            error && error.message
              ? error.message
              : '刷新失败',
          icon: 'none'
        });
      });
  },

  /**
   * 验证当前用户是否为商家或管理员
   */
  checkMerchantAndLoad: function () {
    const that = this;
    const token = auth.getToken();

    if (!token) {
      wx.showModal({
        title: '请先登录',
        content: '当前没有登录Token。',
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
      errorMessage: ''
    });

    auth
      .getCurrentUser()
      .then(function (user) {
        const role = Number(user.role);

        if (
          role !== 1 &&
          role !== 2
        ) {
          return Promise.reject({
            message: '当前账号没有商家权限'
          });
        }

        return orderApi.getManageOrders();
      })
      .then(function (orders) {
        that.handleOrdersLoaded(orders);
      })
      .catch(function (error) {
        console.error(
          '[商家订单加载失败]',
          error
        );

        const message =
          error && error.message
            ? error.message
            : '商家订单加载失败';

        that.setData({
          loading: false,
          errorMessage: message,
          allOrders: [],
          visibleOrders: []
        });

        wx.showToast({
          title: message,
          icon: 'none',
          duration: 3000
        });
      });
  },

  /**
   * 统一处理后端返回的订单
   */
  handleOrdersLoaded: function (orders) {
    const sourceOrders = Array.isArray(orders)
      ? orders
      : [];

    const normalizedOrders = sourceOrders.map(
      function (order) {
        return normalizeOrder(order);
      }
    );

    this.setData({
      loading: false,
      errorMessage: '',
      allOrders: normalizedOrders
    });

    this.applyFilter(
      this.data.activeFilter,
      normalizedOrders
    );

    console.log(
      '[商家订单加载成功]',
      normalizedOrders
    );
  },

  /**
   * 切换筛选状态
   */
  selectFilter: function (event) {
    const value = String(
      event.currentTarget.dataset.value
    );

    this.setData({
      activeFilter: value
    });

    this.applyFilter(
      value,
      this.data.allOrders
    );
  },

  /**
   * 应用筛选
   */
  applyFilter: function (
    filterValue,
    orders
  ) {
    let visibleOrders = orders;

    if (filterValue !== 'all') {
      const status = Number(filterValue);

      visibleOrders = orders.filter(
        function (order) {
          return Number(order.status) === status;
        }
      );
    }

    this.setData({
      visibleOrders: visibleOrders
    });
  },

  /**
   * 点击接单
   */
  handleAccept: function (event) {
    const orderId = Number(
      event.currentTarget.dataset.id
    );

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
      title: '确认接单',
      content: '确认开始制作这笔订单吗？',

      success: function (result) {
        if (!result.confirm) {
          return;
        }

        that.acceptOrder(orderId);
      }
    });
  },

  /**
   * 调用接单接口
   */
  acceptOrder: function (orderId) {
    const that = this;

    that.setData({
      operatingId: orderId,
      operatingType: 'accept'
    });

    orderApi
      .acceptOrder(orderId)
      .then(function (order) {
        console.log(
          '[商家接单成功]',
          order
        );

        that.setData({
          operatingId: null,
          operatingType: ''
        });

        wx.showToast({
          title: '接单成功',
          icon: 'success'
        });

        that.checkMerchantAndLoad();
      })
      .catch(function (error) {
        console.error(
          '[商家接单失败]',
          error
        );

        that.setData({
          operatingId: null,
          operatingType: ''
        });

        wx.showToast({
          title:
            error && error.message
              ? error.message
              : '接单失败',
          icon: 'none',
          duration: 3000
        });
      });
  },

  /**
   * 点击完成订单
   */
  handleFinish: function (event) {
    const orderId = Number(
      event.currentTarget.dataset.id
    );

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
      title: '完成订单',
      content: '确认这笔订单已经制作完成吗？',

      success: function (result) {
        if (!result.confirm) {
          return;
        }

        that.finishOrder(orderId);
      }
    });
  },

  /**
   * 调用完成接口
   */
  finishOrder: function (orderId) {
    const that = this;

    that.setData({
      operatingId: orderId,
      operatingType: 'finish'
    });

    orderApi
      .finishOrder(orderId)
      .then(function (order) {
        console.log(
          '[订单完成成功]',
          order
        );

        that.setData({
          operatingId: null,
          operatingType: ''
        });

        wx.showToast({
          title: '订单已完成',
          icon: 'success'
        });

        that.checkMerchantAndLoad();
      })
      .catch(function (error) {
        console.error(
          '[订单完成失败]',
          error
        );

        that.setData({
          operatingId: null,
          operatingType: ''
        });

        wx.showToast({
          title:
            error && error.message
              ? error.message
              : '完成失败',
          icon: 'none',
          duration: 3000
        });
      });
  },

  /**
   * 重新加载
   */
  retryLoad: function () {
    this.checkMerchantAndLoad();
  }
});

/**
 * 规范化订单数据
 */
function normalizeOrder(order) {
  const status = Number(order.status);

  const sourceItems = Array.isArray(order.items)
    ? order.items
    : [];

  const items = sourceItems.map(
    function (item) {
      const price = Number(item.price) || 0;
      const quantity = Number(item.quantity) || 0;

      return Object.assign({}, item, {
        subtotalText: (
          price * quantity
        ).toFixed(2)
      });
    }
  );

  return Object.assign({}, order, {
    status: status,

    totalPriceText: (
      Number(order.totalPrice) || 0
    ).toFixed(2),

    items: items,

    // 已支付订单可以接单
    canAccept: status === 1,

    // 制作中订单可以完成
    canFinish: status === 2
  });
}