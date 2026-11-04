/** 顾客菜单：分类滚动联动、扫码餐桌验证、共享购物车与结算入口。 */
const logger = require('../../utils/logger');

const menuApi = require('../../utils/menu');

const tableApi = require('../../utils/table');

const restaurantConfigApi = require('../../utils/restaurant-config');

const cart = require('../../utils/cart');

const imageUtil = require('../../utils/image');

const categoryNameUtil = require('../../utils/category-name');
const boughtApi = require('../../utils/bought');
const auth = require('../../utils/auth');
const restaurant = require('../../utils/restaurant');
const dining = require('../../utils/dining');

Page({
  goDining: function () {
    const table=this.data.currentTable;
    wx.navigateTo({url:'/pages/dining/index'+(table?'?tableId='+table.id+'&tableCode='+encodeURIComponent(table.tableCode):'')});
  },
  chooseRestaurant: function () { restaurant.choose(); },
  data: {
    // 页面状态
    loading: false,
    errorMessage: '',

    // 后端返回的全部分类
    categories: [],

    // 当前选中的分类下标
    activeIndex: 0,

    // 左右分类联动锚点
    dishScrollIntoView: '',
    categoryNavIntoView: '',

    // 让最后一个分类也能滚动到右侧顶部
    bottomSpacerHeight: 0,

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
    restaurantConfig: null,
    packageSelectorVisible: false,
    currentPackage: null,
    initialPackageSelections: [],
    reorderLoading: false,
    reorderPreview: null,
    reorderConfirming: false,
    reorderMessage: ''
  },

  /**
   * 页面加载
   */
  onLoad: function () {
    this.categorySectionOffsets = [];
    this.latestDishScrollTop = 0;
    this.dishScrollTimer = null;

    // 菜单统一在onShow加载，避免首次进入重复请求。
  },

  onUnload: function () {
    this.orderingSequence = (this.orderingSequence || 0) + 1;
    this.reorderSequence = (this.reorderSequence || 0) + 1;
    this.menuRequestSequence = (this.menuRequestSequence || 0) + 1;
    if (this.dishScrollTimer) {
      clearTimeout(this.dishScrollTimer);
      this.dishScrollTimer = null;
    }
  },

  onHide: function () {
    this.orderingSequence = (this.orderingSequence || 0) + 1;
    this.cancelReorder();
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
    if (this.activeRestaurantId !== restaurant.id()) {
      this.activeRestaurantId = restaurant.id();
      this.setData({categories:[],cartItems:[],totalCount:0,totalPrice:'0.00',currentTable:null,
        cartVisible:false,restaurantConfig:null,configError:'',tableError:'',activeIndex:0,
        packageSelectorVisible:false,currentPackage:null});
    }
    if (!restaurant.id()) { this.setData({categories:[],cartItems:[],totalCount:0,totalPrice:'0.00',currentTable:null}); restaurant.choose(); return; }
    this.setData({restaurantName: (restaurant.current() || {}).name});
    this.reorderSequence = (this.reorderSequence || 0) + 1;
    this.setData({ reorderPreview: null, reorderLoading: false, reorderConfirming: false });
    const shouldClearCart = wx.getStorageSync('clearMenuCart');

    if (shouldClearCart) {
      wx.removeStorageSync('clearMenuCart');

      this.resetCartAfterOrder();
    }

    /*
     * 每次回到菜单都重新读取顾客可见菜品。
     * 这会同步最新价格，并从购物车移除已下架或分类停用菜品。
     */
    this.loadMenu();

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
    const sequence=this.orderingSequence=(this.orderingSequence || 0)+1;
    const scope=JSON.stringify([restaurant.id(),wx.getStorageSync('token'),wx.getStorageSync('user')]);
    const active=()=>sequence===this.orderingSequence && scope===JSON.stringify([restaurant.id(),wx.getStorageSync('token'),wx.getStorageSync('user')]);

    that.setData({
      configLoading: true,
      configError: ''
    });

    return restaurantConfigApi
      .getConfig()
      .then(function (config) {
        if(!active())return;
        const orderMode = Number(config.orderMode);

        if (orderMode !== 0 && orderMode !== 1 && orderMode !== 2) {
          return Promise.reject({
            message: '餐厅订单模式配置无效'
          });
        }

        const normalizedConfig = Object.assign({}, config, {
          orderMode: orderMode
        });

        that.setData({
          configLoading: false,
          configError: '',
          restaurantConfig: normalizedConfig
        });

        logger.log('[餐厅配置加载成功]', normalizedConfig);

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

          logger.log('[当前仅支持到店取餐，不使用扫码餐桌]');

          return;
        }

        /*
         * 模式0和模式2都可能使用桌号，
         * 因此继续验证扫码餐桌。
         */
        if(orderMode===0)return that.syncDiningTable(active);
        return that.syncEntryTable(active);
      })
      .catch(function (error) {
        if(!active())return;
        logger.error('[餐厅配置加载失败]', error);

        const message = error && error.message ? error.message : '餐厅设置加载失败';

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

  /** 后端的成员关系是入桌依据，扫码参数仅用于选择目标桌。 */
  syncDiningTable: function(active) {
    this.setData({tableValidating:true,currentTable:null,tableError:''});
    if(!wx.getStorageSync('token')){
      this.setData({tableValidating:false,tableError:'请先登录，再加入本桌用餐'});return Promise.resolve();
    }
    const entry=wx.getStorageSync('entryContext') || {};
    const target=entry.restaurantId===restaurant.id()?String(entry.tableCode || '').trim():'';
    const local=dining.context();
    return dining.mine().then(history=>{
      if(!active())return;
      const candidates=history.filter(b=>['OPEN','LOCKED','SETTLED'].includes(b.state));
      const chosen=target?candidates.find(b=>b.tableCode===target):
        (local && candidates.find(b=>b.id===local.billId)) || (candidates.length===1?candidates[0]:null);
      if(!chosen){
        dining.forget();
        if(target)return this.syncEntryTable(active);
        this.setData({tableValidating:false,tableError:candidates.length>1?'你有多桌未结束的用餐，请先在本桌账单选择对应餐桌':'请先扫码或在本桌账单加入本次用餐'});
        return;
      }
      return dining.detail(chosen.id,false).then(bill=>{
        if(!active())return;
        return tableApi.getAvailableTable(bill.tableCode).then(table=>{
          if(!active())return;
          if(table.id!==bill.tableId)throw new Error('餐桌信息已变更，请联系店员核对');
          if(!['OPEN','LOCKED','SETTLED'].includes(bill.state))throw new Error('本次用餐已结束，请重新加入本桌');
          dining.remember(bill);
          this.setData({currentTable:table,tableValidating:false,tableError:
            bill.state!=='OPEN'?'本桌正在结账或已收款，暂不能加菜，请联系店员':
            bill.locationVerificationRequired?'到店定位验证已过期，请进入本桌账单重新定位':''});
        });
      });
    }).catch(error=>{
      if(!active())return;
      dining.forget();this.setData({currentTable:null,tableValidating:false,tableError:error.message || '恢复本桌用餐失败，请重试'});
    });
  },

  /**
   * 读取启动入口中的tableCode，
   * 并向后端验证该餐桌。
   */
  syncEntryTable: function (active) {
    const that = this;
    active=active || (()=>true);

    const entryContext = wx.getStorageSync('entryContext') || {};

    const tableCode = entryContext.restaurantId === restaurant.id() ? String(entryContext.tableCode || '').trim() : '';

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

      logger.log('[当前没有扫码餐桌，使用普通取餐入口]');

      return;
    }

    that.setData({
      tableValidating: true,
      currentTable: null,
      tableError: ''
    });

    logger.log('[开始验证扫码餐桌]', tableCode);

    return tableApi
      .getAvailableTable(tableCode)
      .then(function (table) {
        if(!active())return;
        logger.log('[扫码餐桌验证成功]', table);

        that.lastInvalidTableCode = '';

        that.setData({
          tableValidating: false,
          currentTable: table,
          tableError: ''
        });
      })
      .catch(function (error) {
        if(!active())return;
        logger.error('[扫码餐桌验证失败]', error);

        const message = error && error.message ? error.message : '餐桌验证失败';

        that.setData({
          tableValidating: false,
          currentTable: null,
          tableError: message
        });

        /*
         * 同一个无效桌号只弹一次，
         * 防止切换tab时反复弹窗。
         */
        if (that.lastInvalidTableCode !== tableCode) {
          that.lastInvalidTableCode = tableCode;

          const config = that.data.restaurantConfig;

          const orderMode = config ? Number(config.orderMode) : null;

          let extraMessage = '';

          if (orderMode === 0) {
            extraMessage = '。当前餐厅仅支持桌号点餐，请重新扫描有效餐桌二维码。';
          } else {
            extraMessage = '。你仍可以使用到店取餐。';
          }

          wx.showModal({
            title: '餐桌不可用',
            content: message + extraMessage,
            showCancel: false
          });
        }
      });
  },

  /**
   * 下单成功后无确认地清空购物车
   */
  resetCartAfterOrder: function () {
    cart.clearCart();

    const categories = this.data.categories.map(function (category) {
      const dishes = Array.isArray(category.dishes)
        ? category.dishes.map(function (dish) {
            return Object.assign({}, dish, {
              quantity: 0
            });
          })
        : [];

      return Object.assign({}, category, {
        dishes: dishes
      });
    });

    this.setData({
      categories: categories,
      cartItems: [],
      totalCount: 0,
      totalPrice: '0.00',
      cartVisible: false
    });

    logger.log('[下单成功，菜单购物车已清空]');
  },

  /**
   * 从后端加载顾客菜单
   */
  loadMenu: function () {
    const that = this;
    const sequence = (this.menuRequestSequence || 0) + 1;
    this.menuRequestSequence = sequence;

    that.setData({
      loading: true,
      errorMessage: ''
    });

    const token = auth.getToken();
    return Promise.all([menuApi.getMenu(), boughtApi.getHistory()])
      .then(function (result) {
        if (sequence !== that.menuRequestSequence) return;
        if (token !== auth.getToken())
          result[1] = {
            enabled: true,
            latest: null,
            dishes: [],
            message: '登录状态已变化，请重新加载菜单'
          };
        const categories = result[0];
        logger.log('[菜单加载成功]', categories);

        const sourceCategories = Array.isArray(categories) ? categories : [];

        const cartSummary = cart.reconcileMenu(sourceCategories);
        const quantityById = {};

        cartSummary.items.forEach(function (item) {
          quantityById[item.id] = (quantityById[item.id] || 0) + item.quantity;
        });

        /*
         * 用共享购物车给每个菜品回填quantity。
         */
        const normalizedCategories = sourceCategories.map(function (category) {
          const sourceDishes = Array.isArray(category.dishes) ? category.dishes : [];

          const normalizedDishes = sourceDishes.map(function (dish) {
            /*
             * 优先读取 id。
             * 后端使用 dishId 时也能兼容。
             */
            const normalizedId = dish.id !== null && dish.id !== undefined ? dish.id : dish.dishId;

            return Object.assign({}, dish, {
              id: normalizedId,
              imageUrl: imageUtil.buildImageUrl(dish.imageUrl),
              quantity: quantityById[normalizedId] || 0
            });
          });

          return Object.assign({}, category, {
            dishes: normalizedDishes,
            displayNameLines: categoryNameUtil.splitDisplayLines(category.name)
          });
        });
        const boughtCategory = boughtApi.makeCategory(result[1], normalizedCategories);
        if (boughtCategory) normalizedCategories.unshift(boughtCategory);

        logger.log('[菜单分类加载完成]', { count: normalizedCategories.length });
        const previousCategory = that.data.categories[that.data.activeIndex];
        const previousCategoryId = previousCategory ? Number(previousCategory.id) : null;
        let activeIndex = normalizedCategories.findIndex(function (category) {
          return previousCategoryId !== null && Number(category.id) === previousCategoryId;
        });

        if (activeIndex < 0) {
          activeIndex = 0;
        }

        that.setData(
          {
            loading: false,
            errorMessage: '',
            categories: normalizedCategories,
            activeIndex: activeIndex,
            dishScrollIntoView: '',
            categoryNavIntoView: normalizedCategories[activeIndex]
              ? 'nav-category-' + normalizedCategories[activeIndex].id
              : '',
            bottomSpacerHeight: 0,

            cartItems: cartSummary.items,
            totalCount: cartSummary.totalCount,
            totalPrice: cartSummary.totalPrice,
            cartVisible: false
          },
          function () {
            that.applyCartState();
            that.measureCategorySections(function () {
              that.scrollToCategory(activeIndex);
            });
          }
        );

        normalizedCategories.forEach(function (category, categoryIndex) {
          category.dishes.forEach(function (dish, dishIndex) {
            if (!dish.imageUrl) {
              return;
            }

            imageUtil.prepareImageUrl(dish.imageUrl).then(function (displayUrl) {
              if (sequence !== that.menuRequestSequence) return;
              if (!displayUrl || displayUrl === dish.imageUrl) {
                return;
              }

              const updates = {};
              const categoryPath =
                'categories[' + categoryIndex + '].dishes[' + dishIndex + '].imageUrl';

              updates[categoryPath] = displayUrl;

              that.setData(updates);
            });
          });
        });
      })
      .catch(function (error) {
        if (sequence !== that.menuRequestSequence) return;
        logger.error('[菜单加载失败]', error);

        const message = error && error.message ? error.message : '菜单加载失败';

        const cartSummary = cart.getSummary();

        that.setData({
          loading: false,
          errorMessage: message,
          categories: [],
          activeIndex: 0,
          dishScrollIntoView: '',
          categoryNavIntoView: '',
          bottomSpacerHeight: 0,
          cartItems: cartSummary.items,
          totalCount: cartSummary.totalCount,
          totalPrice: cartSummary.totalPrice,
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
    const index = Number(event.currentTarget.dataset.index);

    const categories = this.data.categories;

    if (isNaN(index) || index < 0 || index >= categories.length) {
      logger.error('[分类切换失败] 分类下标无效：', index);

      return;
    }

    this.scrollToCategory(index);
  },

  /**
   * 平滑滚动到指定分类。
   *
   * 先清空锚点，确保连续点击同一个分类时也能重新定位。
   */
  scrollToCategory: function (index) {
    const category = this.data.categories[index];
    if (!category) {
      return;
    }

    const targetId = 'category-section-' + category.id;

    this.setData(
      {
        activeIndex: index,
        categoryNavIntoView: 'nav-category-' + category.id,
        dishScrollIntoView: ''
      },
      function () {
        this.setData({
          dishScrollIntoView: targetId
        });
      }
    );
  },

  /**
   * 测量所有分类在右侧滚动区域中的绝对位置。
   * 同时补足底部空间，让最后一个分类标题也能顶格显示。
   */
  measureCategorySections: function (callback) {
    const that = this;

    wx.nextTick(function () {
      const query = wx.createSelectorQuery();

      query.select('.dish-list').boundingClientRect();
      query.select('.dish-list').scrollOffset();
      query.selectAll('.category-section').boundingClientRect();
      query.exec(function (result) {
        const containerRect = result && result[0];
        const scrollOffset = result && result[1];
        const sectionRects = result && result[2];

        if (!containerRect || !Array.isArray(sectionRects) || sectionRects.length === 0) {
          that.categorySectionOffsets = [];
          if (typeof callback === 'function') {
            callback();
          }
          return;
        }

        const scrollTop =
          scrollOffset && Number(scrollOffset.scrollTop) ? Number(scrollOffset.scrollTop) : 0;

        const absoluteOffsets = sectionRects.map(function (rect) {
          return rect.top - containerRect.top + scrollTop;
        });

        /*
         * dish-list自身有顶部内边距。
         * scroll-into-view会把分类滚到内容区顶部，
         * 因此联动阈值也必须扣除相同的顶部偏移，
         * 否则会把已经顶格的分类误判成前一个分类。
         */
        const contentTopOffset = absoluteOffsets[0] || 0;

        that.categorySectionOffsets = absoluteOffsets.map(function (offset) {
          return Math.max(0, offset - contentTopOffset);
        });

        const lastRect = sectionRects[sectionRects.length - 1];
        const bottomSpacerHeight = Math.max(0, Math.ceil(containerRect.height - lastRect.height));

        that.setData(
          {
            bottomSpacerHeight: bottomSpacerHeight
          },
          function () {
            if (typeof callback === 'function') {
              callback();
            }
          }
        );
      });
    });
  },

  /**
   * 用户手动滚动右侧菜单时，同步左侧分类高亮。
   */
  handleDishScroll: function (event) {
    this.latestDishScrollTop = Number(event.detail && event.detail.scrollTop) || 0;

    if (this.dishScrollTimer) {
      return;
    }

    this.dishScrollTimer = setTimeout(
      function () {
        this.dishScrollTimer = null;

        const offsets = this.categorySectionOffsets || [];
        if (offsets.length === 0) {
          return;
        }

        const position = this.latestDishScrollTop + 2;
        let activeIndex = 0;

        for (let index = 0; index < offsets.length; index += 1) {
          if (position >= offsets[index]) {
            activeIndex = index;
          } else {
            break;
          }
        }

        if (activeIndex === this.data.activeIndex) {
          return;
        }

        const category = this.data.categories[activeIndex];
        if (!category) {
          return;
        }

        this.setData({
          activeIndex: activeIndex,
          categoryNavIntoView: 'nav-category-' + category.id
        });
      }.bind(this),
      50
    );
  },

  /**
   * 增加菜品数量
   */
  addDish: function (event) {
    const categoryIndex = Number(event.currentTarget.dataset.categoryIndex);

    const dishIndex = Number(event.currentTarget.dataset.dishIndex);

    logger.log('[点击加号]', '分类下标：', categoryIndex, '菜品下标：', dishIndex);

    if (isNaN(categoryIndex) || isNaN(dishIndex)) {
      logger.error('[添加失败] 没有取得有效的分类或菜品下标', event.currentTarget.dataset);

      return;
    }

    const dish = this.data.categories[categoryIndex].dishes[dishIndex];
    if (!dish || dish.boughtUnavailable) return;
    if (dish && dish.dishType === 'PACKAGE') {
      this.openPackageSelector(dish);
      return;
    }
    this.changeDishQuantity(categoryIndex, dishIndex, 1);
  },

  /**
   * 减少菜品数量
   */
  subtractDish: function (event) {
    const categoryIndex = Number(event.currentTarget.dataset.categoryIndex);

    const dishIndex = Number(event.currentTarget.dataset.dishIndex);

    logger.log('[点击减号]', '分类下标：', categoryIndex, '菜品下标：', dishIndex);

    if (isNaN(categoryIndex) || isNaN(dishIndex)) {
      logger.error('[减少失败] 没有取得有效的分类或菜品下标', event.currentTarget.dataset);

      return;
    }

    const dish = this.data.categories[categoryIndex].dishes[dishIndex];
    if (dish && dish.dishType === 'PACKAGE') {
      cart.subtractLatestPackage(dish.id);
      this.applyCartState();
      return;
    }
    this.changeDishQuantity(categoryIndex, dishIndex, -1);
  },

  openPackageSelector: function (dish) {
    this.setData({
      currentPackage: dish,
      initialPackageSelections: cart.getLastPackageSelection(dish.id),
      packageSelectorVisible: true
    });
  },

  closePackageSelector: function () {
    this.setData({ packageSelectorVisible: false });
  },

  confirmPackageSelection: function (event) {
    try {
      cart.addPackage(this.data.currentPackage, event.detail);
      this.setData({ packageSelectorVisible: false });
      this.applyCartState();
    } catch (error) {
      wx.showToast({ title: error.message || '加入套餐失败', icon: 'none' });
    }
  },

  changeCartItem: function (event) {
    const cartKey = event.currentTarget.dataset.cartKey;
    const delta = Number(event.currentTarget.dataset.delta);
    const item = this.data.cartItems.find(function (candidate) {
      return candidate.cartKey === cartKey;
    });
    if (!item) return;
    if (item.dishType === 'PACKAGE') {
      if (delta > 0) {
        const packageDish = this.data.categories[item.categoryIndex].dishes[item.dishIndex];
        this.openPackageSelector(packageDish);
        return;
      }
      cart.changePackageItemQuantity(cartKey, delta);
    } else {
      const normalDish = this.data.categories[item.categoryIndex].dishes[item.dishIndex];
      cart.changeQuantity(normalDish, delta);
    }
    this.applyCartState();
  },

  /**
   * 修改指定菜品的数量
   *
   * categoryIndex：分类下标
   * dishIndex：分类内部的菜品下标
   * delta：1 表示增加，-1 表示减少
   */
  changeDishQuantity: function (categoryIndex, dishIndex, delta) {
    const sourceCategories = this.data.categories;

    /*
     * 校验分类下标
     */
    if (categoryIndex < 0 || categoryIndex >= sourceCategories.length) {
      logger.error('[数量修改失败] 分类下标超出范围', {
        categoryIndex: categoryIndex,
        categoryCount: sourceCategories.length
      });

      return;
    }

    const sourceCategory = sourceCategories[categoryIndex];

    const sourceDishes =
      sourceCategory && Array.isArray(sourceCategory.dishes) ? sourceCategory.dishes : [];

    /*
     * 校验菜品下标
     */
    if (dishIndex < 0 || dishIndex >= sourceDishes.length) {
      logger.error('[数量修改失败] 菜品下标超出范围', {
        dishIndex: dishIndex,
        dishCount: sourceDishes.length
      });

      return;
    }

    const dish = sourceDishes[dishIndex];

    try {
      cart.changeQuantity(dish, delta);

      this.applyCartState();
    } catch (error) {
      wx.showToast({
        title: error && error.message ? error.message : '购物车更新失败',
        icon: 'none'
      });
    }
  },

  /**
   * 从共享购物车回填菜单数量和汇总。
   */
  applyCartState: function () {
    const summary = cart.getSummary();
    const quantityById = {};

    summary.items.forEach(function (item) {
      quantityById[item.id] = (quantityById[item.id] || 0) + item.quantity;
    });

    const categories = this.data.categories.map(function (category) {
      const dishes = Array.isArray(category.dishes)
        ? category.dishes.map(function (dish) {
            return Object.assign({}, dish, {
              quantity: quantityById[dish.id] || 0
            });
          })
        : [];

      return Object.assign({}, category, {
        dishes: dishes
      });
    });

    const cartItems = summary.items
      .map(function (item) {
        let categoryIndex = -1;
        let dishIndex = -1;

        categories.some(function (category, currentCategoryIndex) {
          const foundIndex = category.dishes.findIndex(function (dish) {
            return Number(dish.id) === Number(item.id);
          });

          if (foundIndex >= 0) {
            categoryIndex = currentCategoryIndex;
            dishIndex = foundIndex;
            return true;
          }

          return false;
        });

        return Object.assign({}, item, {
          categoryIndex: categoryIndex,
          dishIndex: dishIndex
        });
      })
      .filter(function (item) {
        return item.categoryIndex >= 0 && item.dishIndex >= 0;
      });

    logger.log('[购物车刷新]', {
      cartItems: cartItems,
      totalCount: summary.totalCount,
      totalPrice: summary.totalPrice
    });

    this.setData({
      categories: categories,
      cartItems: cartItems,
      totalCount: summary.totalCount,
      totalPrice: summary.totalPrice,

      /*
       * 最后一份菜品减少到零时，
       * 自动关闭空购物车弹窗。
       */
      cartVisible: summary.totalCount > 0 ? this.data.cartVisible : false
    });
  },

  /**
   * 进入菜品详情页。
   */
  openDishDetail: function (event) {
    if (
      event.currentTarget.dataset.unavailable === true ||
      event.currentTarget.dataset.unavailable === 'true'
    )
      return;
    const dishId = Number(event.currentTarget.dataset.id);

    if (isNaN(dishId) || dishId <= 0) {
      wx.showToast({
        title: '菜品信息无效',
        icon: 'none'
      });
      return;
    }

    wx.navigateTo({
      url: '/pages/dish-detail/index?id=' + dishId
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
        title: this.data.configError || '餐厅设置加载失败',
        icon: 'none',
        duration: 3000
      });

      return;
    }

    const orderMode = Number(this.data.restaurantConfig.orderMode);

    /*
     * 仅桌号点餐：
     * 没有通过后端验证的餐桌时，
     * 不允许进入确认订单。
     */
    const diningContext=orderMode===0?dining.context():null;
    if (orderMode === 0 && (!this.data.currentTable || this.data.tableError || !diningContext || diningContext.tableId!==this.data.currentTable.id)) {
      wx.showModal({
        title: '需要确认本桌用餐',
        content: this.data.tableError || '请先在本桌账单加入本次用餐，再提交菜品。',
        confirmText:'查看本桌',
        success:r=>{if(r.confirm)this.goDining();}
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

    const items = this.data.cartItems.map(function (item) {
      return {
        dishId: item.id,
        name: item.name,
        price: item.price,
        quantity: item.quantity,
        subtotal: item.subtotal,
        cartKey: item.cartKey,
        dishType: item.dishType,
        packageSelections: item.packageSelections
      };
    });

    const hasInvalidDish = items.some(function (item) {
      return item.dishId === null || item.dishId === undefined || isNaN(Number(item.dishId));
    });

    if (hasInvalidDish) {
      logger.error('[进入结算失败] 菜品缺少有效ID', items);

      wx.showToast({
        title: '菜品数据异常，请重新加载菜单',
        icon: 'none',
        duration: 3000
      });

      return;
    }

    const checkoutData = {
      restaurantId: restaurant.id(),
      items: items,
      totalCount: this.data.totalCount,
      totalPrice: this.data.totalPrice,

      /*
       * 只有后端验证成功的餐桌
       * 才能进入结算数据。
       */
      tableInfo: this.data.currentTable
        ? {
            id: this.data.currentTable.id,
            tableCode: this.data.currentTable.tableCode,
            tableName: this.data.currentTable.tableName
          }
        : null
    };

    /*
     * 临时保存结算数据，
     * 确认订单页面会从 Storage 读取。
     */
    wx.setStorageSync('checkoutData', checkoutData);

    logger.log('[进入确认订单]', checkoutData);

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
  openLastReorder: function (event) {
    if (this.data.reorderLoading || this.data.reorderConfirming) return;
    const orderId = Number(event.currentTarget.dataset.orderId);
    if (!Number.isSafeInteger(orderId) || orderId <= 0) return;
    const sequence = (this.reorderSequence = (this.reorderSequence || 0) + 1);
    const token = auth.getToken();
    this.setData({ reorderLoading: true, reorderMessage: '' });
    return boughtApi
      .preview(orderId, event.currentTarget.dataset.sourceType)
      .then((preview) => {
        if (sequence !== this.reorderSequence || token !== auth.getToken()) return;
        this.reorderRaw = preview;
        this.reorderToken = token;
        this.setData({ reorderPreview: boughtApi.formatPreview(preview) });
      })
      .catch((error) => {
        if (sequence === this.reorderSequence)
          wx.showToast({ title: error.message || '暂时无法再来一单', icon: 'none' });
      })
      .finally(() => {
        if (sequence === this.reorderSequence) this.setData({ reorderLoading: false });
      });
  },
  cancelReorder: function () {
    this.reorderSequence = (this.reorderSequence || 0) + 1;
    this.reorderRaw = null;
    this.reorderToken = '';
    this.setData({
      reorderPreview: null,
      reorderLoading: false,
      reorderConfirming: false,
      reorderMessage: ''
    });
  },
  confirmReorder: function () {
    if (!this.reorderRaw || this.data.reorderConfirming || !this.data.reorderPreview.availableCount)
      return;
    const previous = this.reorderRaw;
    const sequence = this.reorderSequence;
    const token = this.reorderToken;
    if (token !== auth.getToken()) {
      this.cancelReorder();
      return;
    }
    this.setData({ reorderConfirming: true, reorderMessage: '' });
    // 确认时再核对一次；弹窗期间价格/可售状态改变时，必须重新确认，不能静默替换。
    return boughtApi
      .preview(previous.orderId, previous.sourceType)
      .then((latest) => {
        if (sequence !== this.reorderSequence || token !== auth.getToken()) return;
        if (boughtApi.signature(previous) !== boughtApi.signature(latest)) {
          this.reorderRaw = latest;
          this.setData({
            reorderPreview: boughtApi.formatPreview(latest),
            reorderMessage: '菜品信息刚刚发生变化，请重新核对后确认。'
          });
          return;
        }
        const lines = boughtApi.cartLines(latest);
        cart.addReorder(lines);
        const normalById = {};
        lines.forEach((line) => {
          if (line.dishType === 'NORMAL') normalById[line.id] = line;
        });
        this.setData({
          categories: this.data.categories.map((category) =>
            Object.assign({}, category, {
              dishes: category.dishes.map((dish) =>
                normalById[dish.id]
                  ? Object.assign({}, dish, {
                      name: normalById[dish.id].name,
                      price: normalById[dish.id].price,
                      imageUrl: normalById[dish.id].imageUrl
                    })
                  : dish
              )
            })
          )
        });
        this.applyCartState();
        this.cancelReorder();
        wx.showToast({ title: '已加入购物车，尚未下单', icon: 'none' });
      })
      .catch((error) => {
        if (sequence === this.reorderSequence)
          this.setData({ reorderMessage: error.message || '回填失败，购物车未变更' });
      })
      .finally(() => {
        if (sequence === this.reorderSequence) this.setData({ reorderConfirming: false });
      });
  },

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

        const categories = that.data.categories.map(function (category) {
          const dishes = category.dishes.map(function (dish) {
            return Object.assign({}, dish, {
              quantity: 0
            });
          });

          return Object.assign({}, category, {
            dishes: dishes
          });
        });

        that.setData({
          categories: categories,
          cartItems: [],
          totalCount: 0,
          totalPrice: '0.00',
          cartVisible: false
        });

        cart.clearCart();

        logger.log('[购物车已清空]');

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
  },

  /**
   * 真机图片加载失败诊断。
   */
  onDishImageError: function (event) {
    const dataset = event.currentTarget.dataset || {};

    logger.error('[菜单菜品图片加载失败]', {
      dishId: dataset.dishId,
      dishName: dataset.dishName,
      imageUrl: dataset.imageUrl,
      detail: event.detail
    });
  }
});
