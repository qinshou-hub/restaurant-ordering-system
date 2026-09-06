const orderApi =
  require('../../utils/order');

const restaurantConfigApi =
  require(
    '../../utils/restaurant-config'
  );

const cart =
  require('../../utils/cart');

const PENDING_ORDER_REQUEST_KEY =
  'pendingOrderRequest';

function createClientRequestId() {
  const template =
    'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx';
  return template.replace(/[xy]/g, function (character) {
    const random = Math.floor(Math.random() * 16);
    const value = character === 'x'
      ? random
      : (random & 3) | 8;
    return value.toString(16);
  });
}

function checkoutFingerprint(checkoutData) {
  const data = checkoutData || {};
  return JSON.stringify({
    items: data.items || [],
    tableCode: data.tableInfo && data.tableInfo.tableCode
      ? String(data.tableInfo.tableCode)
      : ''
  });
}

function resolveClientRequestId(checkoutData) {
  const fingerprint = checkoutFingerprint(checkoutData);
  const pending = wx.getStorageSync(PENDING_ORDER_REQUEST_KEY);
  if (pending && pending.fingerprint === fingerprint
      && pending.clientRequestId) {
    return pending.clientRequestId;
  }
  const clientRequestId = createClientRequestId();
  wx.setStorageSync(PENDING_ORDER_REQUEST_KEY, {
    fingerprint: fingerprint,
    clientRequestId: clientRequestId
  });
  return clientRequestId;
}

Page({
  data: {
    checkoutData: {
      items: [],
      totalCount: 0,
      totalPrice: '0.00',
      tableInfo: null
    },

    /*
     * 0 = 桌号订单
     * 1 = 到店取餐
     */
    orderType: 1,

    hasTable: false,

    tableInfo: null,

    /*
     * 餐厅配置。
     */
    configLoading: true,
    configError: '',
    restaurantConfig: null,

    tableOrderSupported: false,
    pickupOrderSupported: false,

    /*
     * 当前是否允许提交。
     */
    canSubmit: false,

    /*
     * 页面提示。
     */
    modeWarning: '',

    remark: '',

    submitting: false,

    clientRequestId: ''
  },

  /**
   * 读取结算数据。
   */
  onLoad: function () {
    const checkoutData =
      wx.getStorageSync(
        'checkoutData'
      );

    const valid =
      checkoutData &&
      Array.isArray(
        checkoutData.items
      ) &&
      checkoutData.items.length > 0;

    if (!valid) {
      wx.showModal({
        title: '无法结算',
        content:
          '没有找到已选菜品，请返回菜单重新选择。',
        showCancel: false,

        success: function () {
          wx.navigateBack();
        }
      });

      return;
    }

    const tableInfo =
      checkoutData.tableInfo;

    const hasTable =
      Boolean(
        tableInfo &&
        tableInfo.id !== null &&
        tableInfo.id !== undefined &&
        tableInfo.tableCode
      );

    this.setData({
      checkoutData:
        checkoutData,

      hasTable:
        hasTable,

      tableInfo:
        hasTable
          ? tableInfo
          : null,

      clientRequestId:
        resolveClientRequestId(checkoutData)
    });

    console.log(
      '[确认订单基础数据]',
      {
        checkoutData:
          checkoutData,
        hasTable:
          hasTable
      }
    );
  },

  /**
   * 每次重新显示确认页时
   * 读取最新餐厅配置。
   */
  onShow: function () {
    this.loadRestaurantConfig();
  },

  /**
   * 加载餐厅订单模式。
   */
  loadRestaurantConfig:
    function () {
      const that = this;

      that.setData({
        configLoading: true,
        configError: '',
        canSubmit: false
      });

      restaurantConfigApi
        .getConfig()
        .then(function (config) {
          const orderMode =
            Number(
              config.orderMode
            );

          if (
            orderMode !== 0 &&
            orderMode !== 1 &&
            orderMode !== 2
          ) {
            return Promise.reject({
              message:
                '餐厅订单模式配置无效'
            });
          }

          const hasTable =
            that.data.hasTable;

          let orderType = 1;

          let tableSupported =
            false;

          let pickupSupported =
            false;

          let canSubmit =
            true;

          let modeWarning =
            '';

          /*
           * 仅桌号点餐。
           */
          if (orderMode === 0) {
            tableSupported = true;
            pickupSupported = false;

            orderType = 0;

            if (!hasTable) {
              canSubmit = false;

              modeWarning =
                '当前餐厅仅支持桌号点餐，请返回并扫描有效餐桌二维码。';
            }
          }

          /*
           * 仅到店取餐。
           */
          if (orderMode === 1) {
            tableSupported = false;
            pickupSupported = true;

            orderType = 1;

            if (hasTable) {
              modeWarning =
                '当前餐厅仅支持到店取餐，本次不会使用已识别的餐桌。';
            }
          }

          /*
           * 两种模式都支持。
           */
          if (orderMode === 2) {
            tableSupported = true;
            pickupSupported = true;

            /*
             * 扫码进入默认堂食，
             * 普通入口默认取餐。
             */
            orderType =
              hasTable ? 0 : 1;

            if (!hasTable) {
              modeWarning =
                '当前未识别餐桌，因此只能选择到店取餐。';
            }
          }

          const normalizedConfig =
            Object.assign(
              {},
              config,
              {
                orderMode:
                  orderMode
              }
            );

          that.setData({
            configLoading: false,
            configError: '',

            restaurantConfig:
              normalizedConfig,

            tableOrderSupported:
              tableSupported,

            pickupOrderSupported:
              pickupSupported,

            orderType:
              orderType,

            canSubmit:
              canSubmit,

            modeWarning:
              modeWarning
          });

          console.log(
            '[确认页餐厅配置加载成功]',
            {
              config:
                normalizedConfig,
              orderType:
                orderType,
              hasTable:
                hasTable,
              canSubmit:
                canSubmit
            }
          );
        })
        .catch(function (error) {
          console.error(
            '[确认页餐厅配置加载失败]',
            error
          );

          const message =
            error &&
            error.message
              ? error.message
              : '餐厅设置加载失败';

          that.setData({
            configLoading: false,
            configError:
              message,
            restaurantConfig:
              null,

            tableOrderSupported:
              false,

            pickupOrderSupported:
              false,

            canSubmit:
              false,

            modeWarning:
              '无法读取当前餐厅设置，请稍后重试。'
          });
        });
    },

  /**
   * 选择用餐方式。
   */
  selectOrderType: function (
    event
  ) {
    if (
      this.data.configLoading
    ) {
      return;
    }

    const orderType =
      Number(
        event.currentTarget
          .dataset.type
      );

    if (
      orderType !== 0 &&
      orderType !== 1
    ) {
      return;
    }

    /*
     * 桌号点餐。
     */
    if (orderType === 0) {
      if (
        !this.data
          .tableOrderSupported
      ) {
        wx.showToast({
          title:
            '当前餐厅不支持桌号点餐',
          icon: 'none'
        });

        return;
      }

      if (!this.data.hasTable) {
        wx.showToast({
          title:
            '桌号点餐需要扫描餐桌二维码',
          icon: 'none',
          duration: 2500
        });

        return;
      }
    }

    /*
     * 到店取餐。
     */
    if (
      orderType === 1 &&
      !this.data
        .pickupOrderSupported
    ) {
      wx.showToast({
        title:
          '当前餐厅不支持到店取餐',
        icon: 'none'
      });

      return;
    }

    this.setData({
      orderType:
        orderType
    });
  },

  /**
   * 输入备注。
   */
  inputRemark: function (
    event
  ) {
    this.setData({
      remark:
        event.detail.value
    });
  },

  /**
   * 提交订单。
   */
  submitOrder: function () {
    const that = this;

    if (that.data.submitting) {
      return;
    }

    /*
     * 配置必须读取成功。
     */
    if (
      that.data.configLoading
    ) {
      wx.showToast({
        title:
          '正在读取餐厅设置',
        icon: 'none'
      });

      return;
    }

    if (
      !that.data
        .restaurantConfig
    ) {
      wx.showToast({
        title:
          that.data.configError ||
          '餐厅设置加载失败',
        icon: 'none'
      });

      return;
    }

    if (!that.data.canSubmit) {
      wx.showToast({
        title:
          that.data.modeWarning ||
          '当前无法下单',
        icon: 'none',
        duration: 3000
      });

      return;
    }

    const token =
      wx.getStorageSync(
        'token'
      );

    if (!token) {
      wx.showToast({
        title: '请先登录',
        icon: 'none'
      });

      return;
    }

    const checkoutData =
      that.data.checkoutData;

    if (
      !checkoutData ||
      !Array.isArray(
        checkoutData.items
      ) ||
      checkoutData.items
        .length <= 0
    ) {
      wx.showToast({
        title:
          '订单中没有菜品',
        icon: 'none'
      });

      return;
    }

    const orderType =
      Number(
        that.data.orderType
      );

    /*
     * 再次在前端检查当前模式。
     *
     * 后端还会做最终校验。
     */
    if (
      orderType === 0 &&
      !that.data
        .tableOrderSupported
    ) {
      wx.showToast({
        title:
          '当前餐厅不支持桌号点餐',
        icon: 'none'
      });

      return;
    }

    if (
      orderType === 1 &&
      !that.data
        .pickupOrderSupported
    ) {
      wx.showToast({
        title:
          '当前餐厅不支持到店取餐',
        icon: 'none'
      });

      return;
    }

    const tableInfo =
      that.data.tableInfo;

    if (
      orderType === 0 &&
      (
        !that.data.hasTable ||
        !tableInfo ||
        !tableInfo.tableCode
      )
    ) {
      wx.showToast({
        title:
          '当前没有有效餐桌，请重新扫码',
        icon: 'none',
        duration: 3000
      });

      return;
    }

    const remark =
      String(
        that.data.remark ||
        ''
      ).trim();

    const items =
      checkoutData.items.map(
        function (item) {
          return {
            dishId:
              Number(
                item.dishId
              ),
            quantity:
              Number(
                item.quantity
              ),
            packageSelections:
              item.dishType === 'PACKAGE'
                ? (item.packageSelections || []).map(function (selection) {
                  return {
                    groupId: Number(selection.groupId),
                    optionId: Number(selection.optionId),
                    quantity: Math.max(1, Math.floor(Number(selection.quantity) || 1))
                  };
                })
                : []
          };
        }
      );

    const hasInvalidItem =
      items.some(
        function (item) {
          return (
            isNaN(
              item.dishId
            ) ||
            item.quantity <= 0 ||
            isNaN(
              item.quantity
            )
          );
        }
      );

    if (hasInvalidItem) {
      wx.showToast({
        title:
          '订单菜品数据异常',
        icon: 'none'
      });

      return;
    }

    const requestData = {
      clientRequestId:
        that.data.clientRequestId,
      orderType:
        orderType,
      remark:
        remark,
      items:
        items
    };

    /*
     * 只有桌号订单才发送tableCode。
     */
    if (orderType === 0) {
      requestData.tableCode =
        String(
          tableInfo.tableCode
        ).trim();
    }

    console.log(
      '[准备提交订单]',
      requestData
    );

    that.setData({
      submitting: true
    });

    orderApi
      .createOrder(
        requestData
      )
      .then(function (order) {
        that.setData({
          submitting: false
        });

        wx.setStorageSync(
          'clearMenuCart',
          true
        );

        cart.clearCart();

        wx.removeStorageSync(
          'checkoutData'
        );

        wx.removeStorageSync(
          PENDING_ORDER_REQUEST_KEY
        );

        const orderId =
          order &&
          order.id
            ? order.id
            : '';

        let successContent =
          '订单已经提交成功。';

        if (orderId) {
          successContent +=
            '\n订单ID：' +
            orderId;
        }

        if (
          order &&
          Number(
            order.orderType
          ) === 0
        ) {
          const tableCode =
            order.tableCode ||
            order.orderCode ||
            '';

          if (tableCode) {
            successContent +=
              '\n餐桌：' +
              tableCode;
          }
        }

        if (
          order &&
          Number(
            order.orderType
          ) === 1 &&
          order.orderCode
        ) {
          successContent +=
            '\n取餐号：' +
            order.orderCode;
        }

        wx.showModal({
          title: '下单成功',
          content:
            successContent,
          showCancel: false,

          success: function () {
            wx.switchTab({
              url:
                '/pages/orders/index'
            });
          }
        });
      })
      .catch(function (error) {
        console.error(
          '[订单创建失败]',
          error
        );

        that.setData({
          submitting: false
        });

        wx.showToast({
          title:
            error &&
            error.message
              ? error.message
              : '订单提交失败',
          icon: 'none',
          duration: 3000
        });
      });
  }
});
