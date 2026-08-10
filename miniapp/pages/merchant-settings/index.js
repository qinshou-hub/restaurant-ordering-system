const auth =
  require('../../utils/auth');

const restaurantConfigApi =
  require(
    '../../utils/restaurant-config'
  );

Page({
  data: {
    loading: false,
    errorMessage: '',

    config: null,

    selectedMode: 2,
    originalMode: 2,

    saving: false,

    modeOptions: [
      {
        value: 0,
        title: '仅桌号点餐',
        description:
          '顾客必须扫描有效餐桌二维码后才能下单。',
        icon: '桌'
      },
      {
        value: 1,
        title: '仅到店取餐',
        description:
          '所有顾客都使用取餐号，不创建桌号订单。',
        icon: '取'
      },
      {
        value: 2,
        title:
          '桌号点餐 + 到店取餐',
        description:
          '扫码顾客可以堂食，普通入口仍可使用到店取餐。',
        icon: '全'
      }
    ]
  },

  /**
   * 页面进入时验证身份并加载配置。
   */
  onShow: function () {
    this.checkMerchantAndLoad();
  },

  /**
   * 验证商家身份。
   */
  checkMerchantAndLoad:
    function () {
      const that = this;

      const token =
        auth.getToken();

      if (!token) {
        wx.showModal({
          title: '请先登录',
          content:
            '当前没有登录信息，请重新登录。',
          showCancel: false,

          success: function () {
            wx.reLaunch({
              url:
                '/pages/index/index'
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
          const role =
            Number(user.role);

          if (
            role !== 1 &&
            role !== 2
          ) {
            return Promise.reject({
              message:
                '当前账号没有商家权限'
            });
          }

          return restaurantConfigApi
            .getConfig();
        })
        .then(function (config) {
          const orderMode =
            Number(
              config.orderMode
            );

          that.setData({
            loading: false,
            errorMessage: '',
            config: config,
            selectedMode:
              orderMode,
            originalMode:
              orderMode
          });

          console.log(
            '[餐厅配置加载成功]',
            config
          );
        })
        .catch(function (error) {
          console.error(
            '[餐厅配置加载失败]',
            error
          );

          const message =
            error &&
            error.message
              ? error.message
              : '餐厅配置加载失败';

          that.setData({
            loading: false,
            errorMessage:
              message,
            config: null
          });

          wx.showToast({
            title: message,
            icon: 'none',
            duration: 3000
          });
        });
    },

  /**
   * 选择订单模式。
   */
  selectMode: function (event) {
    if (this.data.saving) {
      return;
    }

    const mode =
      Number(
        event.currentTarget
          .dataset.mode
      );

    if (
      mode !== 0 &&
      mode !== 1 &&
      mode !== 2
    ) {
      return;
    }

    this.setData({
      selectedMode: mode
    });
  },

  /**
   * 保存配置。
   */
  saveConfig: function () {
    const that = this;

    if (that.data.saving) {
      return;
    }

    const selectedMode =
      Number(
        that.data.selectedMode
      );

    if (
      selectedMode !== 0 &&
      selectedMode !== 1 &&
      selectedMode !== 2
    ) {
      wx.showToast({
        title: '订单模式无效',
        icon: 'none'
      });

      return;
    }

    if (
      selectedMode ===
      that.data.originalMode
    ) {
      wx.showToast({
        title: '设置没有变化',
        icon: 'none'
      });

      return;
    }

    const option =
      that.data.modeOptions.find(
        function (item) {
          return (
            item.value ===
            selectedMode
          );
        }
      );

    const title =
      option
        ? option.title
        : '';

    wx.showModal({
      title: '确认修改',
      content:
        '确定将餐厅用餐模式修改为“' +
        title +
        '”吗？',

      success: function (result) {
        if (!result.confirm) {
          return;
        }

        that.submitConfig(
          selectedMode
        );
      }
    });
  },

  /**
   * 调用保存接口。
   */
  submitConfig: function (
    orderMode
  ) {
    const that = this;

    that.setData({
      saving: true
    });

    restaurantConfigApi
      .updateConfig({
        orderMode: orderMode
      })
      .then(function (config) {
        console.log(
          '[餐厅配置保存成功]',
          config
        );

        that.setData({
          saving: false,
          config: config,
          selectedMode:
            Number(
              config.orderMode
            ),
          originalMode:
            Number(
              config.orderMode
            )
        });

        wx.showToast({
          title: '设置已保存',
          icon: 'success'
        });
      })
      .catch(function (error) {
        console.error(
          '[餐厅配置保存失败]',
          error
        );

        that.setData({
          saving: false
        });

        wx.showToast({
          title:
            error &&
            error.message
              ? error.message
              : '保存失败',
          icon: 'none',
          duration: 3000
        });
      });
  },

  /**
   * 加载失败重试。
   */
  retryLoad: function () {
    this.checkMerchantAndLoad();
  }
});