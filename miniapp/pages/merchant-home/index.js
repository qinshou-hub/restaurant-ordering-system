/** 商家工作台：验证经营者身份，提供经营管理各模块入口。 */
const logger = require('../../utils/logger');

const auth = require('../../utils/auth');

Page({
  data: {
    loading: false,
    errorMessage: '',
    user: null
  },

  /**
   * 每次进入工作台时验证商家身份。
   */
  onShow: function () {
    this.checkMerchant();
  },

  /**
   * 验证当前用户是否为商家或管理员。
   */
  checkMerchant: function () {
    const that = this;
    const token = auth.getToken();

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
      errorMessage: ''
    });

    auth
      .getMerchantUser()
      .then(function (user) {
        that.setData({
          loading: false,
          errorMessage: '',
          user: user
        });

        logger.log('[商家工作台身份验证成功]', user);
      })
      .catch(function (error) {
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

  /**
   * 进入餐桌管理。
   */
  goToTables: function () {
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

  /**
   * 进入餐厅设置。
   */
  goToSettings: function () {
    wx.navigateTo({
      url: '/pages/merchant-settings/index'
    });
  },

  /**
   * 重新验证身份。
   */
  retryLoad: function () {
    this.checkMerchant();
  }
});
