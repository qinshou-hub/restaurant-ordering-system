const menuApi =
  require('../../utils/menu');

const tableApi =
  require('../../utils/table');

const restaurantConfigApi =
  require(
    '../../utils/restaurant-config'
  );

Page({
  data: {
    // 页面状态
    loading: false,
    errorMessage: '',

    // 后端返回的全部分类
    categories: [],

    // 当前选中的分类下标
    activeIndex: 0,

    // 当前分类显示的菜品
    activeDishes: [],

    // 购物车数据
    cartItems: [],
    totalCount: 0,
    totalPrice: '0.00',

    // 是否显示购物车弹窗
    cartVisible: false,

    // 是否正在验证扫码餐桌
    tableValidating: false,

    // 后端验证成功的餐桌
    currentTable: null,

    // 餐桌验证错误
    tableError: '',

    // 是否正在读取餐厅设置
    configLoading: false,

    // 餐厅设置加载错误
    configError: '',

    // 当前餐厅配置
    restaurantConfig: null
  },

  /**
   * 页面加载
   */
  onLoad: function () {
    this.loadMenu();
  },

  /**
 * 从确认订单页面返回时执行
 */
  /**
   * 每次进入菜单页面。
   *
   * 1. 处理下单成功后的购物车清空
   * 2. 重新读取餐厅订单模式
   * 3. 根据模式决定是否验证扫码餐桌
   */
  onShow: function () {
    const shouldClearCart =
      wx.getStorageSync(
        'clearMenuCart'
      );

    if (shouldClearCart) {
      wx.removeStorageSync(
        'clearMenuCart'
      );

      this.resetCartAfterOrder();
    }

    /*
     * 每次重新显示菜单页都读取最新配置。
     *
     * 这样商家修改餐厅设置后，
     * 顾客重新进入菜单即可取得最新状态。
     */
    this.refreshOrderingContext();
  },

  /**
 * 刷新当前下单环境。
 *
 * 先取得餐厅配置，
 * 再决定是否需要验证餐桌。
 */
  refreshOrderingContext: function () {
    const that = this;

    that.setData({
      configLoading: true,
      configError: ''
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
            normalizedConfig
        });

        console.log(
          '[餐厅配置加载成功]',
          normalizedConfig
        );

        /*
         * 仅到店取餐模式。
         *
         * 即使用户是通过餐桌二维码进入，
         * 当前也不使用餐桌。
         */
        if (orderMode === 1) {
          that.setData({
            tableValidating: false,
            currentTable: null,
            tableError: ''
          });

          console.log(
            '[当前仅支持到店取餐，不使用扫码餐桌]'
          );

          return;
        }

        /*
         * 模式0和模式2都可能使用桌号，
         * 因此继续验证扫码餐桌。
         */
        that.syncEntryTable();
      })
      .catch(function (error) {
        console.error(
          '[餐厅配置加载失败]',
          error
        );

        const message =
          error && error.message
            ? error.message
            : '餐厅设置加载失败';

        /*
         * 配置不知道时，
         * 不允许继续结算。
         */
        that.setData({
          configLoading: false,
          configError: message,
          restaurantConfig: null,

          tableValidating: false,
          currentTable: null
        });
      });
  },

  /**
 * 读取启动入口中的tableCode，
 * 并向后端验证该餐桌。
 */
  syncEntryTable: function () {
    const that = this;

    const entryContext =
      wx.getStorageSync(
        'entryContext'
      ) || {};

    const tableCode = String(
      entryContext.tableCode || ''
    ).trim();

    /*
     * 没有扫码桌号：
     * 当前按普通取餐入口处理。
     */
    if (!tableCode) {
      that.setData({
        tableValidating: false,
        currentTable: null,
        tableError: ''
      });

      console.log(
        '[当前没有扫码餐桌，使用普通取餐入口]'
      );

      return;
    }

    that.setData({
      tableValidating: true,
      currentTable: null,
      tableError: ''
    });

    console.log(
      '[开始验证扫码餐桌]',
      tableCode
    );

    tableApi
      .getAvailableTable(tableCode)
      .then(function (table) {
        console.log(
          '[扫码餐桌验证成功]',
          table
        );

        that.lastInvalidTableCode = '';

        that.setData({
          tableValidating: false,
          currentTable: table,
          tableError: ''
        });
      })
      .catch(function (error) {
        console.error(
          '[扫码餐桌验证失败]',
          error
        );

        const message =
          error && error.message
            ? error.message
            : '餐桌验证失败';

        that.setData({
          tableValidating: false,
          currentTable: null,
          tableError: message
        });

        /*
         * 同一个无效桌号只弹一次，
         * 防止切换tab时反复弹窗。
         */
        if (
          that.lastInvalidTableCode
          !== tableCode
        ) {
          that.lastInvalidTableCode =
            tableCode;

          const config =
            that.data.restaurantConfig;

          const orderMode =
            config
              ? Number(config.orderMode)
              : null;

          let extraMessage = '';

          if (orderMode === 0) {
            extraMessage =
              '。当前餐厅仅支持桌号点餐，请重新扫描有效餐桌二维码。';
          } else {
            extraMessage =
              '。你仍可以使用到店取餐。';
          }

          wx.showModal({
            title: '餐桌不可用',
            content:
              message +
              extraMessage,
            showCancel: false
          });
        }
      });
  },

  /**
 * 下单成功后无确认地清空购物车
 */
  resetCartAfterOrder: function () {
    const categories =
      this.data.categories.map(
        function (category) {
          const dishes =
            Array.isArray(category.dishes)
              ? category.dishes.map(
                function (dish) {
                  return Object.assign(
                    {},
                    dish,
                    {
                      quantity: 0
                    }
                  );
                }
              )
              : [];

          return Object.assign(
            {},
            category,
            {
              dishes: dishes
            }
          );
        }
      );

    const activeCategory =
      categories[this.data.activeIndex];

    const activeDishes =
      activeCategory &&
        Array.isArray(activeCategory.dishes)
        ? activeCategory.dishes
        : [];

    this.setData({
      categories: categories,
      activeDishes: activeDishes,
      cartItems: [],
      totalCount: 0,
      totalPrice: '0.00',
      cartVisible: false
    });

    console.log(
      '[下单成功，菜单购物车已清空]'
    );
  },

  /**
   * 从后端加载顾客菜单
   */
  loadMenu: function () {
    const that = this;

    that.setData({
      loading: true,
      errorMessage: ''
    });

    menuApi
      .getMenu()
      .then(function (categories) {
        console.log('[菜单加载成功]', categories);

        const sourceCategories = Array.isArray(categories)
          ? categories
          : [];

        /*
         * 给每个菜品增加 quantity 字段。
         *
         * quantity 是小程序前端临时购物车数据，
         * 不会写入后端或数据库。
         */
        const normalizedCategories = sourceCategories.map(
          function (category) {
            const sourceDishes = Array.isArray(category.dishes)
              ? category.dishes
              : [];

            const normalizedDishes = sourceDishes.map(
              function (dish) {
                /*
                 * 优先读取 id。
                 * 后端使用 dishId 时也能兼容。
                 */
                const normalizedId =
                  dish.id !== null &&
                    dish.id !== undefined
                    ? dish.id
                    : dish.dishId;

                return Object.assign({}, dish, {
                  id: normalizedId,
                  quantity: 0
                });
              }
            );

            return Object.assign({}, category, {
              dishes: normalizedDishes
            });
          }
        );

        console.log(
          '[规范化后的菜单数据]',
          normalizedCategories
        );
        const firstCategory =
          normalizedCategories.length > 0
            ? normalizedCategories[0]
            : null;

        const firstDishes =
          firstCategory &&
            Array.isArray(firstCategory.dishes)
            ? firstCategory.dishes
            : [];

        that.setData({
          loading: false,
          errorMessage: '',
          categories: normalizedCategories,
          activeIndex: 0,
          activeDishes: firstDishes,

          // 重新加载菜单时清空购物车
          cartItems: [],
          totalCount: 0,
          totalPrice: '0.00',
          cartVisible: false
        });
      })
      .catch(function (error) {
        console.error('[菜单加载失败]', error);

        const message =
          error && error.message
            ? error.message
            : '菜单加载失败';

        that.setData({
          loading: false,
          errorMessage: message,
          categories: [],
          activeIndex: 0,
          activeDishes: [],
          cartItems: [],
          totalCount: 0,
          totalPrice: '0.00',
          cartVisible: false
        });

        wx.showToast({
          title: message,
          icon: 'none',
          duration: 3000
        });
      });
  },

  /**
   * 点击左侧分类
   */
  selectCategory: function (event) {
    const index = Number(
      event.currentTarget.dataset.index
    );

    const categories = this.data.categories;

    if (
      isNaN(index) ||
      index < 0 ||
      index >= categories.length
    ) {
      console.error(
        '[分类切换失败] 分类下标无效：',
        index
      );

      return;
    }

    const selectedCategory = categories[index];

    const dishes =
      selectedCategory &&
        Array.isArray(selectedCategory.dishes)
        ? selectedCategory.dishes
        : [];

    this.setData({
      activeIndex: index,
      activeDishes: dishes
    });
  },

  /**
   * 增加菜品数量
   */
  addDish: function (event) {
    const categoryIndex = Number(
      event.currentTarget.dataset.categoryIndex
    );

    const dishIndex = Number(
      event.currentTarget.dataset.dishIndex
    );

    console.log(
      '[点击加号]',
      '分类下标：',
      categoryIndex,
      '菜品下标：',
      dishIndex
    );

    if (
      isNaN(categoryIndex) ||
      isNaN(dishIndex)
    ) {
      console.error(
        '[添加失败] 没有取得有效的分类或菜品下标',
        event.currentTarget.dataset
      );

      return;
    }

    this.changeDishQuantity(
      categoryIndex,
      dishIndex,
      1
    );
  },

  /**
   * 减少菜品数量
   */
  subtractDish: function (event) {
    const categoryIndex = Number(
      event.currentTarget.dataset.categoryIndex
    );

    const dishIndex = Number(
      event.currentTarget.dataset.dishIndex
    );

    console.log(
      '[点击减号]',
      '分类下标：',
      categoryIndex,
      '菜品下标：',
      dishIndex
    );

    if (
      isNaN(categoryIndex) ||
      isNaN(dishIndex)
    ) {
      console.error(
        '[减少失败] 没有取得有效的分类或菜品下标',
        event.currentTarget.dataset
      );

      return;
    }

    this.changeDishQuantity(
      categoryIndex,
      dishIndex,
      -1
    );
  },

  /**
   * 修改指定菜品的数量
   *
   * categoryIndex：分类下标
   * dishIndex：分类内部的菜品下标
   * delta：1 表示增加，-1 表示减少
   */
  changeDishQuantity: function (
    categoryIndex,
    dishIndex,
    delta
  ) {
    const sourceCategories = this.data.categories;

    /*
     * 校验分类下标
     */
    if (
      categoryIndex < 0 ||
      categoryIndex >= sourceCategories.length
    ) {
      console.error(
        '[数量修改失败] 分类下标超出范围',
        {
          categoryIndex: categoryIndex,
          categoryCount: sourceCategories.length
        }
      );

      return;
    }

    const sourceCategory =
      sourceCategories[categoryIndex];

    const sourceDishes =
      sourceCategory &&
        Array.isArray(sourceCategory.dishes)
        ? sourceCategory.dishes
        : [];

    /*
     * 校验菜品下标
     */
    if (
      dishIndex < 0 ||
      dishIndex >= sourceDishes.length
    ) {
      console.error(
        '[数量修改失败] 菜品下标超出范围',
        {
          dishIndex: dishIndex,
          dishCount: sourceDishes.length
        }
      );

      return;
    }

    /*
     * 重新生成分类和菜品数组。
     *
     * 不直接修改原数组，
     * 可以让微信小程序正确检测到数据变化。
     */
    const categories = sourceCategories.map(
      function (
        category,
        currentCategoryIndex
      ) {
        if (
          currentCategoryIndex !== categoryIndex
        ) {
          return category;
        }

        const dishes = category.dishes.map(
          function (
            dish,
            currentDishIndex
          ) {
            if (
              currentDishIndex !== dishIndex
            ) {
              return dish;
            }

            const oldQuantity =
              Number(dish.quantity) || 0;

            const newQuantity = Math.max(
              0,
              oldQuantity + delta
            );

            console.log(
              '[数量修改]',
              dish.name,
              oldQuantity,
              '→',
              newQuantity
            );

            return Object.assign({}, dish, {
              quantity: newQuantity
            });
          }
        );

        return Object.assign({}, category, {
          dishes: dishes
        });
      }
    );

    /*
     * 更新当前分类显示的菜品
     */
    const activeCategory =
      categories[this.data.activeIndex];

    const activeDishes =
      activeCategory &&
        Array.isArray(activeCategory.dishes)
        ? activeCategory.dishes
        : [];

    this.setData({
      categories: categories,
      activeDishes: activeDishes
    });

    /*
     * 重新统计购物车
     */
    this.refreshCart(categories);
  },

  /**
   * 根据全部分类中的菜品数量重新计算购物车
   */
  refreshCart: function (categories) {
    const cartItems = [];

    let totalCount = 0;
    let totalPriceNumber = 0;

    categories.forEach(
      function (
        category,
        categoryIndex
      ) {
        const dishes =
          category &&
            Array.isArray(category.dishes)
            ? category.dishes
            : [];

        dishes.forEach(
          function (
            dish,
            dishIndex
          ) {
            const quantity =
              Number(dish.quantity) || 0;

            if (quantity <= 0) {
              return;
            }

            const price =
              Number(dish.price) || 0;

            const subtotal =
              price * quantity;

            cartItems.push({
              id: dish.id,
              name: dish.name,
              price: price,
              quantity: quantity,

              /*
               * 弹窗中的加减按钮使用这两个下标，
               * 找回原分类和原菜品。
               */
              categoryIndex: categoryIndex,
              dishIndex: dishIndex,

              subtotal: subtotal.toFixed(2)
            });

            totalCount += quantity;
            totalPriceNumber += subtotal;
          }
        );
      }
    );

    console.log('[购物车刷新]', {
      cartItems: cartItems,
      totalCount: totalCount,
      totalPrice: totalPriceNumber.toFixed(2)
    });

    this.setData({
      cartItems: cartItems,
      totalCount: totalCount,
      totalPrice:
        totalPriceNumber.toFixed(2),

      /*
       * 最后一份菜品减少到零时，
       * 自动关闭空购物车弹窗。
       */
      cartVisible:
        totalCount > 0
          ? this.data.cartVisible
          : false
    });
  },

  /**
   * 显示购物车弹窗
   */
  showCart: function () {
    if (this.data.totalCount <= 0) {
      wx.showToast({
        title: '购物车还是空的',
        icon: 'none'
      });

      return;
    }

    this.setData({
      cartVisible: true
    });
  },

  /**
   * 隐藏购物车弹窗
   */
  hideCart: function () {
    this.setData({
      cartVisible: false
    });
  },

  /**
 * 进入确认订单页面
 */
  goCheckout: function () {
    if (this.data.totalCount <= 0) {
      wx.showToast({
        title: '请先选择菜品',
        icon: 'none'
      });

      return;
    }
    if (this.data.tableValidating) {
      wx.showToast({
        title: '正在验证餐桌，请稍候',
        icon: 'none'
      });

      return;
    }

    /*
 * 餐厅配置仍在加载。
 */
    if (this.data.configLoading) {
      wx.showToast({
        title: '正在读取餐厅设置，请稍候',
        icon: 'none'
      });

      return;
    }

    /*
     * 配置加载失败时不允许结算。
     *
     * 不应该自行假设某种订单模式。
     */
    if (!this.data.restaurantConfig) {
      wx.showToast({
        title:
          this.data.configError ||
          '餐厅设置加载失败',
        icon: 'none',
        duration: 3000
      });

      return;
    }

    const orderMode =
      Number(
        this.data
          .restaurantConfig
          .orderMode
      );

    /*
     * 仅桌号点餐：
     * 没有通过后端验证的餐桌时，
     * 不允许进入确认订单。
     */
    if (
      orderMode === 0 &&
      !this.data.currentTable
    ) {
      wx.showModal({
        title: '需要扫描餐桌',
        content:
          '当前餐厅仅支持桌号点餐，请扫描餐桌二维码后再结算。',
        showCancel: false
      });

      return;
    }

    const token = wx.getStorageSync('token');

    if (!token) {
      wx.showToast({
        title: '请先登录',
        icon: 'none'
      });

      return;
    }

    const items = this.data.cartItems.map(
      function (item) {
        return {
          dishId: item.id,
          name: item.name,
          price: item.price,
          quantity: item.quantity,
          subtotal: item.subtotal
        };
      }
    );

    const hasInvalidDish = items.some(
      function (item) {
        return (
          item.dishId === null ||
          item.dishId === undefined ||
          isNaN(Number(item.dishId))
        );
      }
    );

    if (hasInvalidDish) {
      console.error(
        '[进入结算失败] 菜品缺少有效ID',
        items
      );

      wx.showToast({
        title: '菜品数据异常，请重新加载菜单',
        icon: 'none',
        duration: 3000
      });

      return;
    }

    const checkoutData = {
      items: items,
      totalCount: this.data.totalCount,
      totalPrice: this.data.totalPrice,

      /*
       * 只有后端验证成功的餐桌
       * 才能进入结算数据。
       */
      tableInfo:
        this.data.currentTable
          ? {
            id:
              this.data.currentTable.id,
            tableCode:
              this.data.currentTable
                .tableCode,
            tableName:
              this.data.currentTable
                .tableName
          }
          : null
    };

    /*
     * 临时保存结算数据，
     * 确认订单页面会从 Storage 读取。
     */
    wx.setStorageSync(
      'checkoutData',
      checkoutData
    );

    console.log(
      '[进入确认订单]',
      checkoutData
    );

    wx.navigateTo({
      url: '/pages/confirm/index'
    });
  },

  /**
   * 阻止点击购物车面板内部时关闭弹窗
   *
   * WXML 中使用 catchtap。
   */
  stopPropagation: function () {
    // 不需要执行其他代码
  },

  /**
   * 清空购物车
   */
  clearCart: function () {
    const that = this;

    if (that.data.totalCount <= 0) {
      return;
    }

    wx.showModal({
      title: '清空购物车',
      content: '确定要清空所有已选菜品吗？',

      success: function (result) {
        if (!result.confirm) {
          return;
        }

        const categories =
          that.data.categories.map(
            function (category) {
              const dishes =
                category.dishes.map(
                  function (dish) {
                    return Object.assign(
                      {},
                      dish,
                      {
                        quantity: 0
                      }
                    );
                  }
                );

              return Object.assign(
                {},
                category,
                {
                  dishes: dishes
                }
              );
            }
          );

        const activeCategory =
          categories[that.data.activeIndex];

        const activeDishes =
          activeCategory &&
            Array.isArray(activeCategory.dishes)
            ? activeCategory.dishes
            : [];

        that.setData({
          categories: categories,
          activeDishes: activeDishes,
          cartItems: [],
          totalCount: 0,
          totalPrice: '0.00',
          cartVisible: false
        });

        console.log('[购物车已清空]');

        wx.showToast({
          title: '购物车已清空',
          icon: 'success'
        });
      }
    });
  },

  /**
   * 菜单加载失败后重新加载
   */
  retryLoad: function () {
    this.loadMenu();
  }
});