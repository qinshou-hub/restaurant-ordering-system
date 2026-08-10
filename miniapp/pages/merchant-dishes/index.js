const auth =
  require('../../utils/auth');

const dishApi =
  require('../../utils/dish');

const categoryApi =
  require('../../utils/category');

Page({
  data: {
    loading: false,
    errorMessage: '',

    // 全部菜品
    allDishes: [],

    // 筛选后显示的菜品
    visibleDishes: [],

    // 全部分类
    categories: [],

    // 分类筛选器
    categoryFilterOptions: [
      {
        id: null,
        label: '全部分类'
      }
    ],
    categoryFilterIndex: 0,

    // 状态筛选器
    statusFilterOptions: [
      {
        value: 'all',
        label: '全部状态'
      },
      {
        value: '1',
        label: '已上架'
      },
      {
        value: '0',
        label: '已下架'
      }
    ],
    statusFilterIndex: 0,

    // 统计
    totalCount: 0,
    upCount: 0,
    downCount: 0,
    customerVisibleCount: 0,

    // 新增/修改表单
    formVisible: false,
    editingId: null,
    formTitle: '新增菜品',

    formData: {
      name: '',
      price: '',
      categoryId: null,
      description: '',
      imageUrl: ''
    },

    formCategoryIndex: 0,

    submitting: false,

    // 上下架状态
    operatingId: null,
    operatingType: ''
  },

  /**
   * 每次进入页面：
   * 检查身份并加载数据。
   */
  onShow: function () {
    this.checkMerchantAndLoad();
  },

  /**
   * 下拉刷新。
   */
  onPullDownRefresh: function () {
    this.loadDataOnly(true);
  },

  /**
   * 检查商家身份。
   */
  checkMerchantAndLoad: function () {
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

        return Promise.all([
          dishApi.getManageDishes(),
          categoryApi
            .getManageCategories()
        ]);
      })
      .then(function (result) {
        that.handleDataLoaded(
          result[0],
          result[1]
        );
      })
      .catch(function (error) {
        console.error(
          '[菜品管理加载失败]',
          error
        );

        const message =
          error && error.message
            ? error.message
            : '菜品管理加载失败';

        that.setData({
          loading: false,
          errorMessage: message,
          allDishes: [],
          visibleDishes: []
        });

        wx.showToast({
          title: message,
          icon: 'none',
          duration: 3000
        });
      });
  },

  /**
   * 只重新加载数据。
   *
   * pullDown：
   * 是否来自下拉刷新。
   */
  loadDataOnly: function (
    pullDown
  ) {
    const that = this;

    that.setData({
      loading: true,
      errorMessage: ''
    });

    Promise.all([
      dishApi.getManageDishes(),
      categoryApi
        .getManageCategories()
    ])
      .then(function (result) {
        that.handleDataLoaded(
          result[0],
          result[1]
        );

        if (pullDown) {
          wx.stopPullDownRefresh();
        }
      })
      .catch(function (error) {
        if (pullDown) {
          wx.stopPullDownRefresh();
        }

        const message =
          error && error.message
            ? error.message
            : '菜品数据刷新失败';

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
   * 统一处理菜品和分类。
   */
  handleDataLoaded: function (
    dishes,
    categories
  ) {
    const sourceDishes =
      Array.isArray(dishes)
        ? dishes
        : [];

    const sourceCategories =
      Array.isArray(categories)
        ? categories
        : [];

    const normalizedDishes =
      sourceDishes.map(
        function (dish) {
          const status =
            Number(dish.status);

          const categoryStatus =
            Number(
              dish.categoryStatus
            );

          return Object.assign(
            {},
            dish,
            {
              status: status,

              categoryStatus:
                categoryStatus,

              priceText: (
                Number(dish.price) ||
                0
              ).toFixed(2),

              statusName:
                dish.statusName ||
                (
                  status === 1
                    ? '上架'
                    : '下架'
                ),

              categoryStatusName:
                dish
                  .categoryStatusName ||
                (
                  categoryStatus === 1
                    ? '启用'
                    : '停用'
                ),

              customerVisible:
                dish.customerVisible ===
                true
            }
          );
        }
      );

    const normalizedCategories =
      sourceCategories.map(
        function (category) {
          const status =
            Number(
              category.status
            );

          return Object.assign(
            {},
            category,
            {
              status: status,

              pickerLabel:
                category.name +
                (
                  status === 1
                    ? ''
                    : '（已停用）'
                )
            }
          );
        }
      );

    const categoryFilterOptions =
      [
        {
          id: null,
          label: '全部分类'
        }
      ].concat(
        normalizedCategories.map(
          function (category) {
            return {
              id: category.id,
              label:
                category
                  .pickerLabel
            };
          }
        )
      );

    const upCount =
      normalizedDishes.filter(
        function (dish) {
          return dish.status === 1;
        }
      ).length;

    const downCount =
      normalizedDishes.filter(
        function (dish) {
          return dish.status === 0;
        }
      ).length;

    const customerVisibleCount =
      normalizedDishes.filter(
        function (dish) {
          return (
            dish.customerVisible ===
            true
          );
        }
      ).length;

    this.setData(
      {
        loading: false,
        errorMessage: '',

        allDishes:
          normalizedDishes,

        categories:
          normalizedCategories,

        categoryFilterOptions:
          categoryFilterOptions,

        totalCount:
          normalizedDishes.length,

        upCount: upCount,

        downCount: downCount,

        customerVisibleCount:
          customerVisibleCount
      },

      function () {
        this.applyFilters();
      }
    );

    console.log(
      '[菜品管理数据加载成功]',
      {
        dishes:
          normalizedDishes,
        categories:
          normalizedCategories
      }
    );
  },

  /**
   * 分类筛选改变。
   */
  changeCategoryFilter: function (
    event
  ) {
    const index =
      Number(
        event.detail.value
      );

    this.setData(
      {
        categoryFilterIndex:
          index
      },

      function () {
        this.applyFilters();
      }
    );
  },

  /**
   * 状态筛选改变。
   */
  changeStatusFilter: function (
    event
  ) {
    const index =
      Number(
        event.detail.value
      );

    this.setData(
      {
        statusFilterIndex:
          index
      },

      function () {
        this.applyFilters();
      }
    );
  },

  /**
   * 应用筛选条件。
   */
  applyFilters: function () {
    const categoryOption =
      this.data
        .categoryFilterOptions[
          this.data
            .categoryFilterIndex
        ];

    const statusOption =
      this.data
        .statusFilterOptions[
          this.data
            .statusFilterIndex
        ];

    const categoryId =
      categoryOption
        ? categoryOption.id
        : null;

    const statusValue =
      statusOption
        ? statusOption.value
        : 'all';

    const visibleDishes =
      this.data.allDishes.filter(
        function (dish) {
          const categoryMatched =
            categoryId === null ||
            Number(
              dish.categoryId
            ) ===
              Number(categoryId);

          const statusMatched =
            statusValue === 'all' ||
            Number(dish.status) ===
              Number(statusValue);

          return (
            categoryMatched &&
            statusMatched
          );
        }
      );

    this.setData({
      visibleDishes:
        visibleDishes
    });
  },

  /**
   * 清除筛选。
   */
  clearFilters: function () {
    this.setData(
      {
        categoryFilterIndex: 0,
        statusFilterIndex: 0
      },

      function () {
        this.applyFilters();
      }
    );
  },

  /**
   * 打开新增菜品表单。
   */
  openAddForm: function () {
    const categories =
      this.data.categories;

    if (categories.length <= 0) {
      wx.showModal({
        title: '无法新增菜品',
        content:
          '当前还没有分类，请先到分类管理中新增分类。',
        showCancel: false
      });

      return;
    }

    /*
     * 优先选择第一个启用分类。
     */
    let defaultIndex =
      categories.findIndex(
        function (category) {
          return (
            category.status === 1
          );
        }
      );

    if (defaultIndex < 0) {
      defaultIndex = 0;
    }

    const defaultCategory =
      categories[defaultIndex];

    this.setData({
      formVisible: true,
      editingId: null,
      formTitle: '新增菜品',

      formCategoryIndex:
        defaultIndex,

      formData: {
        name: '',
        price: '',
        categoryId:
          defaultCategory.id,
        description: '',
        imageUrl: ''
      }
    });
  },

  /**
   * 打开修改菜品表单。
   */
  openEditForm: function (event) {
    const dishId =
      Number(
        event.currentTarget
          .dataset.id
      );

    if (isNaN(dishId)) {
      wx.showToast({
        title: '菜品ID无效',
        icon: 'none'
      });

      return;
    }

    const dish =
      this.data.allDishes.find(
        function (item) {
          return (
            Number(item.id) ===
            dishId
          );
        }
      );

    if (!dish) {
      wx.showToast({
        title: '没有找到菜品',
        icon: 'none'
      });

      return;
    }

    let categoryIndex =
      this.data.categories.findIndex(
        function (category) {
          return (
            Number(category.id) ===
            Number(
              dish.categoryId
            )
          );
        }
      );

    if (categoryIndex < 0) {
      categoryIndex = 0;
    }

    this.setData({
      formVisible: true,
      editingId: dishId,
      formTitle: '修改菜品',

      formCategoryIndex:
        categoryIndex,

      formData: {
        name:
          dish.name || '',

        price:
          String(
            dish.price !== null &&
            dish.price !== undefined
              ? dish.price
              : ''
          ),

        categoryId:
          dish.categoryId,

        description:
          dish.description || '',

        imageUrl:
          dish.imageUrl || ''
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
        name: '',
        price: '',
        categoryId: null,
        description: '',
        imageUrl: ''
      }
    });
  },

  /**
   * 阻止点击表单内部关闭。
   */
  stopPropagation: function () {
    // 不执行额外操作
  },

  inputName: function (event) {
    this.setData({
      'formData.name':
        event.detail.value
    });
  },

  inputPrice: function (event) {
    this.setData({
      'formData.price':
        event.detail.value
    });
  },

  inputDescription: function (
    event
  ) {
    this.setData({
      'formData.description':
        event.detail.value
    });
  },

  inputImageUrl: function (event) {
    this.setData({
      'formData.imageUrl':
        event.detail.value
    });
  },

  /**
   * 修改所属分类。
   */
  changeFormCategory: function (
    event
  ) {
    const index =
      Number(
        event.detail.value
      );

    const category =
      this.data.categories[
        index
      ];

    if (!category) {
      return;
    }

    this.setData({
      formCategoryIndex:
        index,

      'formData.categoryId':
        category.id
    });
  },

  /**
   * 提交新增或修改菜品。
   */
  submitForm: function () {
    const that = this;

    if (that.data.submitting) {
      return;
    }

    const name = String(
      that.data.formData.name ||
      ''
    ).trim();

    const price =
      Number(
        that.data.formData.price
      );

    const categoryId =
      Number(
        that.data
          .formData.categoryId
      );

    const description =
      String(
        that.data
          .formData.description ||
        ''
      ).trim();

    const imageUrl =
      String(
        that.data
          .formData.imageUrl ||
        ''
      ).trim();

    if (!name) {
      wx.showToast({
        title: '请输入菜品名称',
        icon: 'none'
      });

      return;
    }

    if (
      isNaN(price) ||
      price <= 0
    ) {
      wx.showToast({
        title:
          '请输入大于0的菜品价格',
        icon: 'none'
      });

      return;
    }

    if (
      isNaN(categoryId) ||
      categoryId <= 0
    ) {
      wx.showToast({
        title: '请选择所属分类',
        icon: 'none'
      });

      return;
    }

    if (
      description.length > 500
    ) {
      wx.showToast({
        title:
          '菜品描述不能超过500个字符',
        icon: 'none'
      });

      return;
    }

    if (imageUrl.length > 1000) {
      wx.showToast({
        title:
          '图片地址不能超过1000个字符',
        icon: 'none'
      });

      return;
    }

    const requestData = {
      name: name,
      price: price,
      categoryId:
        categoryId,
      description:
        description,
      imageUrl:
        imageUrl
    };

    const editingId =
      that.data.editingId;

    that.setData({
      submitting: true
    });

    const requestPromise =
      editingId === null
        ? dishApi.addDish(
            requestData
          )
        : dishApi.updateDish(
            editingId,
            requestData
          );

    requestPromise
      .then(function (dish) {
        console.log(
          editingId === null
            ? '[菜品新增成功]'
            : '[菜品修改成功]',
          dish
        );

        that.setData({
          submitting: false,
          formVisible: false,
          editingId: null
        });

        wx.showToast({
          title:
            editingId === null
              ? '新增成功'
              : '修改成功',
          icon: 'success'
        });

        that.loadDataOnly(false);
      })
      .catch(function (error) {
        console.error(
          '[菜品保存失败]',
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
   * 点击下架。
   */
  handleDown: function (event) {
    const dishId =
      Number(
        event.currentTarget
          .dataset.id
      );

    const dishName =
      String(
        event.currentTarget
          .dataset.name || ''
      );

    if (isNaN(dishId)) {
      return;
    }

    if (
      this.data.operatingId !==
      null
    ) {
      return;
    }

    const that = this;

    wx.showModal({
      title: '下架菜品',
      content:
        '下架“' +
        dishName +
        '”后，顾客菜单将不能看到该菜品。确定继续吗？',

      success: function (result) {
        if (!result.confirm) {
          return;
        }

        that.changeDishStatus(
          dishId,
          'down'
        );
      }
    });
  },

  /**
   * 点击上架。
   */
  handleUp: function (event) {
    const dishId =
      Number(
        event.currentTarget
          .dataset.id
      );

    const dishName =
      String(
        event.currentTarget
          .dataset.name || ''
      );

    if (isNaN(dishId)) {
      return;
    }

    if (
      this.data.operatingId !==
      null
    ) {
      return;
    }

    const that = this;

    wx.showModal({
      title: '上架菜品',
      content:
        '确定上架“' +
        dishName +
        '”吗？',

      success: function (result) {
        if (!result.confirm) {
          return;
        }

        that.changeDishStatus(
          dishId,
          'up'
        );
      }
    });
  },

  /**
   * 上下架操作。
   */
  changeDishStatus: function (
    dishId,
    operation
  ) {
    const that = this;

    that.setData({
      operatingId:
        dishId,
      operatingType:
        operation
    });

    const requestPromise =
      operation === 'up'
        ? dishApi.upDish(dishId)
        : dishApi.downDish(
            dishId
          );

    requestPromise
      .then(function (dish) {
        console.log(
          operation === 'up'
            ? '[菜品上架成功]'
            : '[菜品下架成功]',
          dish
        );

        that.setData({
          operatingId: null,
          operatingType: ''
        });

        wx.showToast({
          title:
            operation === 'up'
              ? '菜品已上架'
              : '菜品已下架',
          icon: 'success'
        });

        that.loadDataOnly(false);
      })
      .catch(function (error) {
        console.error(
          '[菜品状态修改失败]',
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