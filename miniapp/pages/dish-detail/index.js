const dishApi =
  require('../../utils/dish');

const cart =
  require('../../utils/cart');

const imageUtil =
  require('../../utils/image');

Page({
  data: {
    dishId: null,
    loading: true,
    errorMessage: '',
    dish: null,
    images: [],
    quantity: 0,
    packageSelectorVisible: false,
    initialPackageSelections: []
  },

  onLoad: function (options) {
    const dishId = Number(
      options && options.id
    );

    if (isNaN(dishId) || dishId <= 0) {
      this.setData({
        loading: false,
        errorMessage: '菜品参数无效'
      });

      return;
    }

    this.setData({
      dishId: dishId
    });

    this.loadDetail();
  },

  onShow: function () {
    this.syncCartQuantity();
  },

  loadDetail: function () {
    const that = this;
    const dishId = that.data.dishId;

    if (!dishId) {
      return;
    }

    that.setData({
      loading: true,
      errorMessage: ''
    });

    dishApi
      .getDishDetail(dishId)
      .then(function (dish) {
        const normalizedDish =
          Object.assign({}, dish, {
            imageUrl:
              imageUtil.buildImageUrl(
                dish.imageUrl
              )
          });

        const sourceImages =
          Array.isArray(dish.images)
            ? dish.images
            : [];
        const images = sourceImages.map(
          function (image) {
            return Object.assign(
              {},
              image,
              {
                imageUrl:
                  imageUtil
                    .buildImageUrl(
                      image.imageUrl
                    )
              }
            );
          }
        );

        /*
         * 旧菜品可能只有dish.imageUrl，
         * 图片表为空时构造一个只用于展示的兼容项。
         */
        if (
          images.length <= 0 &&
          normalizedDish.imageUrl
        ) {
          images.push({
            id: 'legacy-cover',
            imageUrl:
              normalizedDish.imageUrl,
            sortOrder: 0,
            cover: true
          });
        }

        that.setData({
          loading: false,
          errorMessage: '',
          dish: normalizedDish,
          images: images,
          quantity:
            cart.getQuantity(dishId)
        });

        images.forEach(
          function (image, imageIndex) {
            imageUtil
              .prepareImageUrl(image.imageUrl)
              .then(function (displayUrl) {
                if (!displayUrl || displayUrl === image.imageUrl) {
                  return;
                }

                const updates = {};
                updates[
                  'images[' + imageIndex + '].imageUrl'
                ] = displayUrl;

                if (imageIndex === 0) {
                  updates['dish.imageUrl'] = displayUrl;
                }

                that.setData(updates);
              });
          }
        );

        wx.setNavigationBarTitle({
          title:
            normalizedDish.name ||
            '菜品详情'
        });
      })
      .catch(function (error) {
        const message =
          error && error.message
            ? error.message
            : '菜品不存在或已下架';

        that.setData({
          loading: false,
          dish: null,
          images: [],
          errorMessage: message
        });
      });
  },

  syncCartQuantity: function () {
    if (!this.data.dishId) {
      return;
    }

    this.setData({
      quantity:
        cart.getQuantity(
          this.data.dishId
        )
    });
  },

  addToCart: function () {
    const dish = this.data.dish;

    if (!dish) {
      return;
    }

    if (dish.dishType === 'PACKAGE') {
      this.setData({
        initialPackageSelections: cart.getLastPackageSelection(dish.id),
        packageSelectorVisible: true
      });
      return;
    }

    try {
      const summary =
        cart.changeQuantity(dish, 1);

      this.setData({
        quantity:
          cart.getQuantity(dish.id)
      });

      wx.showToast({
        title:
          '已加入购物车，共' +
          summary.totalCount +
          '件',
        icon: 'none'
      });
    } catch (error) {
      wx.showToast({
        title:
          error && error.message
            ? error.message
            : '加入购物车失败',
        icon: 'none'
      });
    }
  },

  removeFromCart: function () {
    const dish = this.data.dish;

    if (!dish || this.data.quantity <= 0) {
      return;
    }

    try {
      if (dish.dishType === 'PACKAGE') cart.subtractLatestPackage(dish.id);
      else cart.changeQuantity(dish, -1);

      this.setData({
        quantity:
          cart.getQuantity(dish.id)
      });
    } catch (error) {
      wx.showToast({
        title:
          error && error.message
            ? error.message
            : '购物车更新失败',
        icon: 'none'
      });
    }
  },

  closePackageSelector: function () {
    this.setData({ packageSelectorVisible: false });
  },

  confirmPackageSelection: function (event) {
    try {
      cart.addPackage(this.data.dish, event.detail);
      this.setData({
        packageSelectorVisible: false,
        quantity: cart.getQuantity(this.data.dish.id)
      });
    } catch (error) {
      wx.showToast({ title: error.message || '加入套餐失败', icon: 'none' });
    }
  },

  previewImage: function (event) {
    const current =
      event.currentTarget.dataset.url;
    const urls = this.data.images.map(
      function (image) {
        return image.imageUrl;
      }
    );

    if (current && urls.length > 0) {
      wx.previewImage({
        current: current,
        urls: urls
      });
    }
  },

  /**
   * 真机图片加载失败诊断。
   */
  onDishImageError: function (event) {
    const dataset = event.currentTarget.dataset || {};

    console.error('[菜品详情图片加载失败]', {
      dishId: dataset.dishId,
      dishName: dataset.dishName,
      imageUrl: dataset.url,
      detail: event.detail
    });
  },

  retryLoad: function () {
    this.loadDetail();
  }
});
