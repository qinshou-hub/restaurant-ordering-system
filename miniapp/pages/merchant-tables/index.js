const auth =
  require('../../utils/auth');

const tableApi =
  require('../../utils/table');

Page({
  data: {
    loading: false,
    errorMessage: '',

    // 餐桌列表
    tables: [],

    // 统计数据
    totalCount: 0,
    enabledCount: 0,
    disabledCount: 0,

    // 新增或修改表单
    formVisible: false,
    editingId: null,
    formTitle: '新增餐桌',

    formData: {
      tableCode: '',
      tableName: ''
    },

    // 表单提交状态
    submitting: false,

    // 启用、停用操作状态
    operatingId: null,
    operatingType: ''
  },

  /**
   * 每次进入页面时验证身份并加载餐桌。
   */
  onShow: function () {
    this.checkMerchantAndLoad();
  },

  /**
   * 下拉刷新。
   */
  onPullDownRefresh: function () {
    const that = this;

    tableApi
      .getManageTables()
      .then(function (tables) {
        that.handleTablesLoaded(
          tables
        );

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
   * 验证商家身份并加载餐桌。
   */
  checkMerchantAndLoad: function () {
    const that = this;
    const token = auth.getToken();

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

        return tableApi
          .getManageTables();
      })
      .then(function (tables) {
        that.handleTablesLoaded(
          tables
        );
      })
      .catch(function (error) {
        console.error(
          '[餐桌列表加载失败]',
          error
        );

        const message =
          error && error.message
            ? error.message
            : '餐桌列表加载失败';

        that.setData({
          loading: false,
          errorMessage: message,
          tables: [],
          totalCount: 0,
          enabledCount: 0,
          disabledCount: 0
        });

        wx.showToast({
          title: message,
          icon: 'none',
          duration: 3000
        });
      });
  },

  /**
   * 处理餐桌列表。
   */
  handleTablesLoaded: function (
    tables
  ) {
    const sourceTables =
      Array.isArray(tables)
        ? tables
        : [];

    const normalizedTables =
      sourceTables.map(
        function (table) {
          const status =
            Number(table.status);

          return Object.assign(
            {},
            table,
            {
              status: status,

              statusName:
                table.statusName ||
                (
                  status === 1
                    ? '启用'
                    : '停用'
                )
            }
          );
        }
      );

    const enabledCount =
      normalizedTables.filter(
        function (table) {
          return table.status === 1;
        }
      ).length;

    const disabledCount =
      normalizedTables.length -
      enabledCount;

    this.setData({
      loading: false,
      errorMessage: '',
      tables: normalizedTables,
      totalCount:
        normalizedTables.length,
      enabledCount: enabledCount,
      disabledCount: disabledCount
    });

    console.log(
      '[餐桌列表加载成功]',
      normalizedTables
    );
  },

  /**
   * 打开新增餐桌表单。
   */
  openAddForm: function () {
    this.setData({
      formVisible: true,
      editingId: null,
      formTitle: '新增餐桌',

      formData: {
        tableCode: '',
        tableName: ''
      }
    });
  },

  /**
   * 打开修改餐桌表单。
   */
  openEditForm: function (event) {
    const tableId = Number(
      event.currentTarget.dataset.id
    );

    if (isNaN(tableId)) {
      wx.showToast({
        title: '餐桌ID无效',
        icon: 'none'
      });

      return;
    }

    const table =
      this.data.tables.find(
        function (item) {
          return (
            Number(item.id) ===
            tableId
          );
        }
      );

    if (!table) {
      wx.showToast({
        title: '没有找到餐桌',
        icon: 'none'
      });

      return;
    }

    this.setData({
      formVisible: true,
      editingId: tableId,
      formTitle: '修改餐桌',

      formData: {
        tableCode:
          table.tableCode || '',
        tableName:
          table.tableName || ''
      }
    });
  },

  /**
   * 关闭表单。
   */
  closeForm: function () {
    if (this.data.submitting) {
      return;
    }

    this.setData({
      formVisible: false,
      editingId: null,

      formData: {
        tableCode: '',
        tableName: ''
      }
    });
  },

  /**
   * 阻止点击表单内部时关闭弹窗。
   */
  stopPropagation: function () {
    // 不执行额外操作
  },

  /**
   * 输入餐桌编号。
   */
  inputTableCode: function (event) {
    this.setData({
      'formData.tableCode':
        event.detail.value
    });
  },

  /**
   * 输入餐桌名称。
   */
  inputTableName: function (event) {
    this.setData({
      'formData.tableName':
        event.detail.value
    });
  },

  /**
   * 提交新增或修改餐桌。
   */
  submitForm: function () {
    const that = this;

    if (that.data.submitting) {
      return;
    }

    const tableCode = String(
      that.data.formData.tableCode ||
      ''
    ).trim();

    const tableName = String(
      that.data.formData.tableName ||
      ''
    ).trim();

    if (!tableCode) {
      wx.showToast({
        title: '请输入餐桌编号',
        icon: 'none'
      });

      return;
    }

    if (!tableName) {
      wx.showToast({
        title: '请输入餐桌名称',
        icon: 'none'
      });

      return;
    }

    const requestData = {
      tableCode: tableCode,
      tableName: tableName
    };

    const editingId =
      that.data.editingId;

    that.setData({
      submitting: true
    });

    const requestPromise =
      editingId === null
        ? tableApi.addTable(
            requestData
          )
        : tableApi.updateTable(
            editingId,
            requestData
          );

    requestPromise
      .then(function (table) {
        console.log(
          editingId === null
            ? '[餐桌新增成功]'
            : '[餐桌修改成功]',
          table
        );

        that.setData({
          submitting: false,
          formVisible: false,
          editingId: null,

          formData: {
            tableCode: '',
            tableName: ''
          }
        });

        wx.showToast({
          title:
            editingId === null
              ? '新增成功'
              : '修改成功',
          icon: 'success'
        });

        that.loadTablesOnly();
      })
      .catch(function (error) {
        console.error(
          '[餐桌保存失败]',
          error
        );

        that.setData({
          submitting: false
        });

        wx.showToast({
          title:
            error && error.message
              ? error.message
              : '保存失败',
          icon: 'none',
          duration: 3000
        });
      });
  },

  /**
   * 不重新验证身份，直接刷新列表。
   */
  loadTablesOnly: function () {
    const that = this;

    that.setData({
      loading: true,
      errorMessage: ''
    });

    tableApi
      .getManageTables()
      .then(function (tables) {
        that.handleTablesLoaded(
          tables
        );
      })
      .catch(function (error) {
        const message =
          error && error.message
            ? error.message
            : '餐桌列表刷新失败';

        that.setData({
          loading: false,
          errorMessage: message
        });

        wx.showToast({
          title: message,
          icon: 'none'
        });
      });
  },

  /**
   * 点击停用餐桌。
   */
  handleDown: function (event) {
    const tableId = Number(
      event.currentTarget.dataset.id
    );

    const tableCode = String(
      event.currentTarget.dataset.code ||
      ''
    );

    if (isNaN(tableId)) {
      wx.showToast({
        title: '餐桌ID无效',
        icon: 'none'
      });

      return;
    }

    if (
      this.data.operatingId !== null
    ) {
      return;
    }

    const that = this;

    wx.showModal({
      title: '停用餐桌',
      content:
        '停用餐桌 ' +
        tableCode +
        ' 后，对应二维码将不能创建堂食订单。确定继续吗？',

      success: function (result) {
        if (!result.confirm) {
          return;
        }

        that.changeTableStatus(
          tableId,
          'down'
        );
      }
    });
  },

  /**
   * 点击启用餐桌。
   */
  handleUp: function (event) {
    const tableId = Number(
      event.currentTarget.dataset.id
    );

    const tableCode = String(
      event.currentTarget.dataset.code ||
      ''
    );

    if (isNaN(tableId)) {
      wx.showToast({
        title: '餐桌ID无效',
        icon: 'none'
      });

      return;
    }

    if (
      this.data.operatingId !== null
    ) {
      return;
    }

    const that = this;

    wx.showModal({
      title: '启用餐桌',
      content:
        '确定重新启用餐桌 ' +
        tableCode +
        ' 吗？',

      success: function (result) {
        if (!result.confirm) {
          return;
        }

        that.changeTableStatus(
          tableId,
          'up'
        );
      }
    });
  },

  /**
   * 调用启用或停用接口。
   */
  changeTableStatus: function (
    tableId,
    operation
  ) {
    const that = this;

    that.setData({
      operatingId: tableId,
      operatingType: operation
    });

    const requestPromise =
      operation === 'up'
        ? tableApi.upTable(tableId)
        : tableApi.downTable(tableId);

    requestPromise
      .then(function (table) {
        console.log(
          operation === 'up'
            ? '[餐桌启用成功]'
            : '[餐桌停用成功]',
          table
        );

        that.setData({
          operatingId: null,
          operatingType: ''
        });

        wx.showToast({
          title:
            operation === 'up'
              ? '餐桌已启用'
              : '餐桌已停用',
          icon: 'success'
        });

        that.loadTablesOnly();
      })
      .catch(function (error) {
        console.error(
          '[餐桌状态修改失败]',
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
              : '操作失败',
          icon: 'none',
          duration: 3000
        });
      });
  },

  /**
   * 页面加载失败后重试。
   */
  retryLoad: function () {
    this.checkMerchantAndLoad();
  }
});