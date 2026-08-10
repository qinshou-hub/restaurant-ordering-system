const auth =
  require('../../utils/auth');

const categoryApi =
  require('../../utils/category');

Page({
  data: {
    loading: false,
    errorMessage: '',

    categories: [],

    totalCount: 0,
    enabledCount: 0,
    disabledCount: 0,

    formVisible: false,
    editingId: null,
    formTitle: '新增分类',

    formData: {
      name: ''
    },

    submitting: false,

    operatingId: null,
    operatingType: ''
  },

  /**
   * 每次进入页面时验证身份并加载分类。
   */
  onShow: function () {
    this.checkMerchantAndLoad();
  },

  /**
   * 下拉刷新。
   */
  onPullDownRefresh: function () {
    const that = this;

    categoryApi
      .getManageCategories()
      .then(function (categories) {
        that.handleCategoriesLoaded(
          categories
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
   * 验证商家身份并加载分类。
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

        return categoryApi
          .getManageCategories();
      })
      .then(function (categories) {
        that.handleCategoriesLoaded(
          categories
        );
      })
      .catch(function (error) {
        console.error(
          '[分类列表加载失败]',
          error
        );

        const message =
          error && error.message
            ? error.message
            : '分类列表加载失败';

        that.setData({
          loading: false,
          errorMessage: message,
          categories: [],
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
   * 统一处理分类列表。
   */
  handleCategoriesLoaded: function (
    categories
  ) {
    const sourceCategories =
      Array.isArray(categories)
        ? categories
        : [];

    const normalizedCategories =
      sourceCategories.map(
        function (category) {
          const status =
            Number(category.status);

          return Object.assign(
            {},
            category,
            {
              status: status,

              statusName:
                category.statusName ||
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
      normalizedCategories.filter(
        function (category) {
          return category.status === 1;
        }
      ).length;

    this.setData({
      loading: false,
      errorMessage: '',
      categories:
        normalizedCategories,
      totalCount:
        normalizedCategories.length,
      enabledCount: enabledCount,
      disabledCount:
        normalizedCategories.length -
        enabledCount
    });

    console.log(
      '[分类列表加载成功]',
      normalizedCategories
    );
  },

  /**
   * 打开新增表单。
   */
  openAddForm: function () {
    this.setData({
      formVisible: true,
      editingId: null,
      formTitle: '新增分类',

      formData: {
        name: ''
      }
    });
  },

  /**
   * 打开修改表单。
   */
  openEditForm: function (event) {
    const categoryId = Number(
      event.currentTarget.dataset.id
    );

    if (isNaN(categoryId)) {
      wx.showToast({
        title: '分类ID无效',
        icon: 'none'
      });

      return;
    }

    const category =
      this.data.categories.find(
        function (item) {
          return (
            Number(item.id) ===
            categoryId
          );
        }
      );

    if (!category) {
      wx.showToast({
        title: '没有找到分类',
        icon: 'none'
      });

      return;
    }

    this.setData({
      formVisible: true,
      editingId: categoryId,
      formTitle: '修改分类',

      formData: {
        name: category.name || ''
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
        name: ''
      }
    });
  },

  /**
   * 阻止点击表单内部关闭。
   */
  stopPropagation: function () {
    // 不执行额外操作
  },

  /**
   * 输入分类名称。
   */
  inputName: function (event) {
    this.setData({
      'formData.name':
        event.detail.value
    });
  },

  /**
   * 保存新增或修改。
   */
  submitForm: function () {
    const that = this;

    if (that.data.submitting) {
      return;
    }

    const name = String(
      that.data.formData.name || ''
    ).trim();

    if (!name) {
      wx.showToast({
        title: '请输入分类名称',
        icon: 'none'
      });

      return;
    }

    const requestData = {
      name: name
    };

    const editingId =
      that.data.editingId;

    that.setData({
      submitting: true
    });

    const requestPromise =
      editingId === null
        ? categoryApi.addCategory(
            requestData
          )
        : categoryApi.updateCategory(
            editingId,
            requestData
          );

    requestPromise
      .then(function (category) {
        console.log(
          editingId === null
            ? '[分类新增成功]'
            : '[分类修改成功]',
          category
        );

        that.setData({
          submitting: false,
          formVisible: false,
          editingId: null,

          formData: {
            name: ''
          }
        });

        wx.showToast({
          title:
            editingId === null
              ? '新增成功'
              : '修改成功',
          icon: 'success'
        });

        that.loadCategoriesOnly();
      })
      .catch(function (error) {
        console.error(
          '[分类保存失败]',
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
   * 直接刷新分类列表。
   */
  loadCategoriesOnly: function () {
    const that = this;

    that.setData({
      loading: true,
      errorMessage: ''
    });

    categoryApi
      .getManageCategories()
      .then(function (categories) {
        that.handleCategoriesLoaded(
          categories
        );
      })
      .catch(function (error) {
        const message =
          error && error.message
            ? error.message
            : '分类列表刷新失败';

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
   * 点击停用。
   */
  handleDown: function (event) {
    const categoryId = Number(
      event.currentTarget.dataset.id
    );

    const categoryName = String(
      event.currentTarget.dataset.name ||
      ''
    );

    if (isNaN(categoryId)) {
      wx.showToast({
        title: '分类ID无效',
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
      title: '停用分类',
      content:
        '停用“' +
        categoryName +
        '”后，该分类及其菜品将从顾客菜单隐藏。确定继续吗？',

      success: function (result) {
        if (!result.confirm) {
          return;
        }

        that.changeCategoryStatus(
          categoryId,
          'down'
        );
      }
    });
  },

  /**
   * 点击启用。
   */
  handleUp: function (event) {
    const categoryId = Number(
      event.currentTarget.dataset.id
    );

    const categoryName = String(
      event.currentTarget.dataset.name ||
      ''
    );

    if (isNaN(categoryId)) {
      wx.showToast({
        title: '分类ID无效',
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
      title: '启用分类',
      content:
        '确定重新启用“' +
        categoryName +
        '”吗？',

      success: function (result) {
        if (!result.confirm) {
          return;
        }

        that.changeCategoryStatus(
          categoryId,
          'up'
        );
      }
    });
  },

  /**
   * 调用启用或停用接口。
   */
  changeCategoryStatus: function (
    categoryId,
    operation
  ) {
    const that = this;

    that.setData({
      operatingId: categoryId,
      operatingType: operation
    });

    const requestPromise =
      operation === 'up'
        ? categoryApi.upCategory(
            categoryId
          )
        : categoryApi.downCategory(
            categoryId
          );

    requestPromise
      .then(function (category) {
        console.log(
          operation === 'up'
            ? '[分类启用成功]'
            : '[分类停用成功]',
          category
        );

        that.setData({
          operatingId: null,
          operatingType: ''
        });

        wx.showToast({
          title:
            operation === 'up'
              ? '分类已启用'
              : '分类已停用',
          icon: 'success'
        });

        that.loadCategoriesOnly();
      })
      .catch(function (error) {
        console.error(
          '[分类状态修改失败]',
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

  retryLoad: function () {
    this.checkMerchantAndLoad();
  }
});