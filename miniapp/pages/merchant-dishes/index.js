const staffLayout = require('../../utils/staff-layout');
/** 菜品管理：基础资料、OCR 辅助录入、图片管理及套餐配置。 */
const logger = require('../../utils/logger');

const auth = require('../../utils/auth');

const dishApi = require('../../utils/dish');

const categoryApi = require('../../utils/category');

const imageUtil = require('../../utils/image');
const buildImageUrl = imageUtil.buildImageUrl;

const MAX_DISH_IMAGES = 6;
const MAX_IMAGE_SIZE = 5 * 1024 * 1024;

const ocrUtil = require('../../utils/ocr');
const normalizeOcrFillText = ocrUtil.normalizeFillText;
// 与 dish-ocr.wxss 的文字框字号保持一致；完整内容由下方预览展示。
const OCR_OVERLAY_FONT_SIZE = 14;

function loadOcrImageSize(filePath, selectedFile) {
  return new Promise(function (resolve) {
    wx.getImageInfo({
      src: filePath,
      success: function (imageInfo) {
        resolve({
          width: Number(imageInfo.width) || 0,
          height: Number(imageInfo.height) || 0
        });
      },
      fail: function () {
        resolve({
          width: Number(selectedFile && selectedFile.width) || 0,
          height: Number(selectedFile && selectedFile.height) || 0
        });
      }
    });
  });
}

let pendingImageSequence = 0;

Page({
  onLoad: function () { staffLayout.update(this); },
  onResize: function (event) { staffLayout.resize(this, event); },
  data: {
    staffUnit: 0.5,
    staffWide: false,
    staffColumns: 2,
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
    categoryFilterText: '',
    nameFilterText: '',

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
    statusFilterText: '',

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
      dishType: 'NORMAL',
      name: '',
      price: '',
      categoryId: null,
      description: '',
      detailDescription: '',
      imageUrl: ''
    },

    dishTypeOptions: [
      { value: 'NORMAL', label: '普通菜品' },
      { value: 'PACKAGE', label: '套餐' }
    ],
    dishTypeIndex: 0,
    normalDishOptions: [],
    packageGroups: [],
    packageSaving: false,
    packageDishPickerVisible: false,
    packageDishPickerGroupIndex: null,
    packageDishPickerOptions: [],
    packageDishPickerSelectedIds: [],
    packageOptionDrag: null,
    packageOptionDragMirror: null,

    // 表单中的已上传图片
    formImages: [],
    legacyCoverDisplayUrl: '',

    // 新增菜品保存前或上传失败的临时图片
    pendingImages: [],

    formLoading: false,
    uploadingImages: false,
    imageOperation: '',

    ocrLoading: false,
    ocrBlocks: [],
    ocrFallbackBlocks: [],
    ocrImagePath: '',
    ocrImageWidth: 0,
    ocrImageHeight: 0,
    ocrScanCompleted: false,
    ocrSelectedBlockIndex: null,
    ocrSelectedText: '',
    ocrSelectedCategoryIndex: -1,
    ocrZoomVisible: false,
    ocrZoomWidth: 0,
    ocrZoomScale: 1.8,
    ocrZoomScaleText: '180%',
    ocrZoomFontSize: 12.6,

    formCategoryIndex: 0,

    submitting: false,

    // 上下架状态
    operatingId: null,
    operatingType: '',

    // 批量导入
    dishImportVisible: false,
    dishImportDownloading: false,
    dishImportLoading: false,
    dishImportError: '',
    dishImportResult: null
  },

  /**
   * 每次进入页面：
   * 检查身份并加载数据。
   */
  onShow: function () {
    this.checkMerchantAndLoad();
  },

  onUnload: function () {
    this.ocrRequestSequence = (this.ocrRequestSequence || 0) + 1;
    this.dishImportRequestSequence = (this.dishImportRequestSequence || 0) + 1;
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
        return Promise.all([dishApi.getManageDishes(), categoryApi.getManageCategories()]);
      })
      .then(function (result) {
        that.handleDataLoaded(result[0], result[1]);
      })
      .catch(function (error) {
        logger.error('[菜品管理加载失败]', error);

        const message = error && error.message ? error.message : '菜品管理加载失败';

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
  loadDataOnly: function (pullDown) {
    const that = this;

    that.setData({
      loading: true,
      errorMessage: ''
    });

    Promise.all([dishApi.getManageDishes(), categoryApi.getManageCategories()])
      .then(function (result) {
        that.handleDataLoaded(result[0], result[1]);

        if (pullDown) {
          wx.stopPullDownRefresh();
        }
      })
      .catch(function (error) {
        if (pullDown) {
          wx.stopPullDownRefresh();
        }

        const message = error && error.message ? error.message : '菜品数据刷新失败';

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
  handleDataLoaded: function (dishes, categories) {
    const sourceDishes = Array.isArray(dishes) ? dishes : [];

    const sourceCategories = Array.isArray(categories) ? categories : [];

    const normalizedDishes = sourceDishes.map(function (dish) {
      const status = Number(dish.status);

      const categoryStatus = Number(dish.categoryStatus);

      return Object.assign({}, dish, {
        status: status,

        categoryStatus: categoryStatus,

        priceText: (Number(dish.price) || 0).toFixed(2),

        statusName: dish.statusName || (status === 1 ? '上架' : '下架'),

        categoryStatusName: dish.categoryStatusName || (categoryStatus === 1 ? '启用' : '停用'),

        customerVisible: dish.customerVisible === true,

        displayImageUrl: buildImageUrl(dish.imageUrl)
      });
    });

    const normalizedCategories = sourceCategories.map(function (category) {
      const status = Number(category.status);

      return Object.assign({}, category, {
        status: status,

        pickerLabel: category.name + (status === 1 ? '' : '（已停用）')
      });
    });

    const categoryFilterOptions = [
      {
        id: null,
        label: '全部分类'
      }
    ].concat(
      normalizedCategories.map(function (category) {
        return {
          id: category.id,
          label: category.pickerLabel
        };
      })
    );

    const upCount = normalizedDishes.filter(function (dish) {
      return dish.status === 1;
    }).length;

    const downCount = normalizedDishes.filter(function (dish) {
      return dish.status === 0;
    }).length;

    const customerVisibleCount = normalizedDishes.filter(function (dish) {
      return dish.customerVisible === true;
    }).length;

    this.setData(
      {
        loading: false,
        errorMessage: '',

        allDishes: normalizedDishes,

        normalDishOptions: normalizedDishes.filter(function (dish) {
          return dish.dishType !== 'PACKAGE';
        }),

        categories: normalizedCategories,

        categoryFilterOptions: categoryFilterOptions,

        totalCount: normalizedDishes.length,

        upCount: upCount,

        downCount: downCount,

        customerVisibleCount: customerVisibleCount
      },

      function () {
        this.applyFilters();
      }
    );

    logger.log('[菜品管理数据加载成功]', {
      dishes: normalizedDishes,
      categories: normalizedCategories
    });
  },

  /**
   * 分类筛选改变。
   */
  changeCategoryFilter: function (event) {
    const index = Number(event.detail.value);
    const option = this.data.categoryFilterOptions[index];
    if (!option) return;

    this.setData(
      {
        categoryFilterIndex: index,
        categoryFilterText: index === 0 ? '' : option.label
      },

      function () {
        this.applyFilters();
      }
    );
  },

  /**
   * 状态筛选改变。
   */
  changeStatusFilter: function (event) {
    const index = Number(event.detail.value);
    const option = this.data.statusFilterOptions[index];
    if (!option) return;

    this.setData(
      {
        statusFilterIndex: index,
        statusFilterText: index === 0 ? '' : option.label
      },

      function () {
        this.applyFilters();
      }
    );
  },

  inputCategoryFilter: function (event) {
    this.setData({ categoryFilterText: event.detail.value, categoryFilterIndex: 0 }, () => this.applyFilters());
  },

  /** 名称只支持手动输入，和分类、状态同时匹配，不额外请求接口。 */
  inputNameFilter: function (event) {
    this.setData({ nameFilterText: event.detail.value }, () => this.applyFilters());
  },

  clearNameFilter: function () {
    this.setData({ nameFilterText: '' }, () => this.applyFilters());
  },

  inputStatusFilter: function (event) {
    this.setData({ statusFilterText: event.detail.value, statusFilterIndex: 0 }, () => this.applyFilters());
  },

  /**
   * 应用筛选条件。
   */
  applyFilters: function () {
    const categoryOption = this.data.categoryFilterOptions[this.data.categoryFilterIndex];

    const statusOption = this.data.statusFilterOptions[this.data.statusFilterIndex];

    const categoryId = categoryOption ? categoryOption.id : null;

    const statusValue = statusOption ? statusOption.value : 'all';
    const categoryText = this.data.categoryFilterText.trim().toLowerCase();
    const statusText = this.data.statusFilterText.trim();
    const nameText = this.data.nameFilterText.trim().toLowerCase();

    const visibleDishes = this.data.allDishes.filter(function (dish) {
      const categoryMatched = categoryId !== null
        ? Number(dish.categoryId) === Number(categoryId)
        : (!categoryText || categoryText === '全部分类' || String(dish.categoryName || '未分类').toLowerCase().includes(categoryText));

      const statusMatched = statusValue !== 'all'
        ? Number(dish.status) === Number(statusValue)
        : (!statusText || statusText === '全部状态' || (Number(dish.status) === 1 ? '已上架' : '已下架').includes(statusText));

      const nameMatched = !nameText || String(dish.name || '').toLowerCase().includes(nameText);
      return nameMatched && categoryMatched && statusMatched;
    });

    this.setData({
      visibleDishes: visibleDishes
    });
  },

  /**
   * 清除筛选。
   */
  clearFilters: function () {
    this.setData(
      {
        categoryFilterIndex: 0,
        statusFilterIndex: 0,
        categoryFilterText: '',
        nameFilterText: '',
        statusFilterText: ''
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
    const categories = this.data.categories;

    if (categories.length <= 0) {
      wx.showModal({
        title: '无法新增菜品',
        content: '当前还没有分类，请先到分类管理中新增分类。',
        showCancel: false
      });

      return;
    }

    /*
     * 优先选择第一个启用分类。
     */
    let defaultIndex = categories.findIndex(function (category) {
      return category.status === 1;
    });

    if (defaultIndex < 0) {
      defaultIndex = 0;
    }

    const defaultCategory = categories[defaultIndex];

    this.setData({
      formVisible: true,
      editingId: null,
      formTitle: '新增菜品',

      formCategoryIndex: defaultIndex,

      formData: {
        dishType: 'NORMAL',
        name: '',
        price: '',
        categoryId: defaultCategory.id,
        description: '',
        detailDescription: '',
        imageUrl: ''
      },

      dishTypeIndex: 0,
      packageGroups: [],
      packageSaving: false,

      formImages: [],
      legacyCoverDisplayUrl: '',
      pendingImages: [],
      formLoading: false,
      uploadingImages: false,
      imageOperation: '',
      ocrLoading: false,
      ocrBlocks: [],
      ocrFallbackBlocks: [],
      ocrImagePath: '',
      ocrImageWidth: 0,
      ocrImageHeight: 0,
      ocrScanCompleted: false,
      ocrSelectedBlockIndex: null,
      ocrSelectedText: '',
      ocrSelectedCategoryIndex: -1,
      ocrZoomVisible: false
    });
  },

  /**
   * 打开修改菜品表单。
   */
  openEditForm: function (event) {
    const dishId = Number(event.currentTarget.dataset.id);

    if (isNaN(dishId)) {
      wx.showToast({
        title: '菜品ID无效',
        icon: 'none'
      });

      return;
    }

    const summaryDish = this.data.allDishes.find(function (item) {
      return Number(item.id) === dishId;
    });

    if (!summaryDish) {
      wx.showToast({
        title: '没有找到菜品',
        icon: 'none'
      });

      return;
    }

    this.setData({
      formVisible: true,
      editingId: dishId,
      formTitle: '修改菜品',
      formLoading: true,
      formImages: [],
      legacyCoverDisplayUrl: buildImageUrl(summaryDish.imageUrl),
      pendingImages: [],
      uploadingImages: false,
      imageOperation: '',
      ocrLoading: false,
      ocrBlocks: [],
      ocrFallbackBlocks: [],
      ocrImagePath: '',
      ocrImageWidth: 0,
      ocrImageHeight: 0,
      ocrScanCompleted: false,
      ocrSelectedBlockIndex: null,
      ocrSelectedText: '',
      ocrSelectedCategoryIndex: -1,
      ocrZoomVisible: false,
      formData: {
        dishType: summaryDish.dishType || 'NORMAL',
        name: summaryDish.name || '',

        price: String(
          summaryDish.price !== null && summaryDish.price !== undefined ? summaryDish.price : ''
        ),

        categoryId: summaryDish.categoryId,

        description: summaryDish.description || '',

        detailDescription: '',

        imageUrl: summaryDish.imageUrl || ''
      },
      dishTypeIndex: summaryDish.dishType === 'PACKAGE' ? 1 : 0,
      packageGroups: [],
      packageSaving: false
    });

    const that = this;

    Promise.all([
      dishApi.getManageDishDetail(dishId),
      summaryDish.dishType === 'PACKAGE'
        ? dishApi.getManagePackageConfig(dishId)
        : Promise.resolve({ groups: [] })
    ])
      .then(function (results) {
        const dish = results[0];
        const packageConfig = results[1] || {};
        let categoryIndex = that.data.categories.findIndex(function (category) {
          return Number(category.id) === Number(dish.categoryId);
        });

        if (categoryIndex < 0) {
          categoryIndex = 0;
        }

        that.setData({
          formLoading: false,
          formCategoryIndex: categoryIndex,
          formData: {
            dishType: dish.dishType || 'NORMAL',
            name: dish.name || '',
            price: String(dish.price !== null && dish.price !== undefined ? dish.price : ''),
            categoryId: dish.categoryId,
            description: dish.description || '',
            detailDescription: dish.detailDescription || '',
            imageUrl: dish.imageUrl || ''
          },
          dishTypeIndex: dish.dishType === 'PACKAGE' ? 1 : 0,
          packageGroups: normalizePackageGroups(packageConfig.groups, that.data.normalDishOptions),
          formImages: normalizeImages(dish.images),
          legacyCoverDisplayUrl: buildImageUrl(dish.imageUrl)
        });
      })
      .catch(function (error) {
        that.setData({
          formVisible: false,
          editingId: null,
          formLoading: false
        });

        wx.showToast({
          title: error && error.message ? error.message : '菜品详情加载失败',
          icon: 'none',
          duration: 3000
        });
      });
  },

  /**
   * 关闭表单。
   */
  closeForm: function () {
    if (
      this.data.submitting ||
      this.data.formLoading ||
      this.data.uploadingImages ||
      this.data.imageOperation ||
      this.data.ocrLoading ||
      this.data.packageSaving
    ) {
      return;
    }

    if (this.data.pendingImages.length > 0) {
      const that = this;

      wx.showModal({
        title: '放弃未上传图片',
        content: '关闭后，尚未上传的临时图片将被移除。确定关闭吗？',

        success: function (result) {
          if (result.confirm) {
            that.resetForm();
          }
        }
      });

      return;
    }

    this.resetForm();
  },

  /**
   * 无确认地重置表单状态。
   */
  resetForm: function () {
    this.setData({
      formVisible: false,
      editingId: null,
      formLoading: false,
      uploadingImages: false,
      imageOperation: '',
      formImages: [],
      legacyCoverDisplayUrl: '',
      pendingImages: [],
      ocrLoading: false,
      ocrBlocks: [],
      ocrFallbackBlocks: [],
      ocrImagePath: '',
      ocrImageWidth: 0,
      ocrImageHeight: 0,
      ocrScanCompleted: false,
      ocrSelectedBlockIndex: null,
      ocrSelectedText: '',
      ocrSelectedCategoryIndex: -1,
      ocrZoomVisible: false,

      formData: {
        dishType: 'NORMAL',
        name: '',
        price: '',
        categoryId: null,
        description: '',
        detailDescription: '',
        imageUrl: ''
      },
      dishTypeIndex: 0,
      packageGroups: [],
      packageSaving: false,
      packageDishPickerVisible: false,
      packageDishPickerGroupIndex: null,
      packageDishPickerOptions: [],
      packageDishPickerSelectedIds: [],
      packageOptionDrag: null,
      packageOptionDragMirror: null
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
      'formData.name': event.detail.value
    });
  },

  inputPrice: function (event) {
    this.setData({
      'formData.price': event.detail.value
    });
  },

  inputDescription: function (event) {
    this.setData({
      'formData.description': event.detail.value
    });
  },

  /** 选择临时图片并识别其中的文字。 */
  chooseOcrImage: function () {
    if (this.data.ocrLoading || this.data.submitting || this.data.formLoading) {
      return;
    }

    const that = this;
    wx.chooseMedia({
      count: 1,
      mediaType: ['image'],
      sourceType: ['album', 'camera'],
      sizeType: ['compressed'],
      success: function (result) {
        const file = result && result.tempFiles && result.tempFiles[0];
        if (!file || !file.tempFilePath) {
          wx.showToast({ title: '没有选择有效图片', icon: 'none' });
          return;
        }
        if (Number(file.size) > MAX_IMAGE_SIZE) {
          wx.showToast({ title: '图片大小不能超过5MB', icon: 'none' });
          return;
        }

        const sequence = (that.ocrRequestSequence || 0) + 1;
        that.ocrRequestSequence = sequence;
        that.setData({
          ocrLoading: true,
          ocrBlocks: [],
          ocrFallbackBlocks: [],
          ocrImagePath: file.tempFilePath,
          ocrImageWidth: 0,
          ocrImageHeight: 0,
          ocrScanCompleted: false,
          ocrSelectedBlockIndex: null,
          ocrSelectedText: '',
          ocrSelectedCategoryIndex: -1,
          ocrZoomVisible: false
        });
        Promise.all([
          loadOcrImageSize(file.tempFilePath, file),
          dishApi.recognizeDishText(file.tempFilePath)
        ])
          .then(function (results) {
            if (sequence !== that.ocrRequestSequence) return;
            const imageSize = results[0];
            const resultData = results[1];
            const blocks = Array.isArray(resultData.blocks) ? resultData.blocks : [];
            const categories = that.data.categories || [];
            const normalizedBlocks = ocrUtil.normalizeBlocks(blocks, imageSize, categories);
            const fallbackBlocks = normalizedBlocks.filter(function (block) {
              return !block.hasBounds;
            });
            const positionedBlocks = normalizedBlocks.filter(function (block) {
              return block.hasBounds;
            });

            that.setData({
              ocrLoading: false,
              ocrBlocks: positionedBlocks,
              ocrFallbackBlocks: fallbackBlocks,
              ocrImageWidth: imageSize.width,
              ocrImageHeight: imageSize.height,
              ocrScanCompleted: true
            });
            if (!normalizedBlocks.length) {
              wx.showToast({ title: '图片中没有识别到文字', icon: 'none' });
            }
          })
          .catch(function (error) {
            if (sequence !== that.ocrRequestSequence) return;
            that.setData({ ocrLoading: false });
            wx.showToast({
              title: error && error.message ? error.message : '文字识别失败',
              icon: 'none',
              duration: 3000
            });
          });
      }
    });
  },

  openOcrZoom: function () {
    if (!this.data.ocrScanCompleted || !this.data.ocrImagePath) {
      return;
    }
    const systemInfo = wx.getSystemInfoSync();
    const screenWidth = Number(systemInfo.windowWidth) || 375;
    const scale = this.data.staffWide ? 1.4 : 1.8;
    const imageWidth = this.data.staffWide ? screenWidth - Math.min(360, Math.max(240, screenWidth * 0.32)) : screenWidth;
    this.setData({
      ocrZoomVisible: true,
      ocrZoomScale: scale,
      ocrZoomScaleText: Math.round(scale * 100) + '%',
      ocrZoomWidth: Math.round(imageWidth * scale),
      ocrZoomFontSize: Math.round((this.data.staffWide ? 12 : OCR_OVERLAY_FONT_SIZE * (this.data.staffUnit || 0.5)) * scale * 10) / 10
    });
  },

  closeOcrZoom: function () {
    this.setData({ ocrZoomVisible: false });
  },

  changeOcrZoom: function (event) {
    const delta = Number(event.currentTarget.dataset.delta);
    const scale = Math.max(1, Math.min(3, Math.round((this.data.ocrZoomScale + delta) * 10) / 10));
    const systemInfo = wx.getSystemInfoSync();
    const screenWidth = Number(systemInfo.windowWidth) || 375;
    const imageWidth = this.data.staffWide ? screenWidth - Math.min(360, Math.max(240, screenWidth * 0.32)) : screenWidth;
    this.setData({
      ocrZoomScale: scale,
      ocrZoomScaleText: Math.round(scale * 100) + '%',
      ocrZoomWidth: Math.round(imageWidth * scale),
      ocrZoomFontSize: Math.round((this.data.staffWide ? 12 : OCR_OVERLAY_FONT_SIZE * (this.data.staffUnit || 0.5)) * scale * 10) / 10
    });
  },

  clearOcrBlocks: function () {
    this.ocrRequestSequence = (this.ocrRequestSequence || 0) + 1;
    this.setData({
      ocrLoading: false,
      ocrBlocks: [],
      ocrFallbackBlocks: [],
      ocrImagePath: '',
      ocrImageWidth: 0,
      ocrImageHeight: 0,
      ocrScanCompleted: false,
      ocrSelectedBlockIndex: null,
      ocrSelectedText: '',
      ocrSelectedCategoryIndex: -1,
      ocrZoomVisible: false
    });
  },

  selectOcrBlock: function (event) {
    const blockIndex = Number(event.currentTarget.dataset.blockIndex);
    const block = this.data.ocrBlocks.concat(this.data.ocrFallbackBlocks).find(function (item) {
      return Number(item.index) === blockIndex;
    });
    if (!block) {
      return;
    }
    // 注意 null 与数字 0 必须区分，首次点击第一个文字框也应正常选中。
    if (this.data.ocrSelectedBlockIndex !== null &&
        Number(this.data.ocrSelectedBlockIndex) === Number(block.index)) {
      this.setData({
        ocrSelectedBlockIndex: null,
        ocrSelectedText: '',
        ocrSelectedCategoryIndex: -1
      });
      return;
    }
    this.setData({
      ocrSelectedBlockIndex: block.index,
      ocrSelectedText: block.text,
      ocrSelectedCategoryIndex: block.matchedCategoryIndex
    });
  },

  fillOcrField: function (event) {
    const blockIndex = Number(event.currentTarget.dataset.blockIndex);
    const field = String(event.currentTarget.dataset.field || '');
    const block = this.data.ocrBlocks.concat(this.data.ocrFallbackBlocks).find(function (item) {
      return Number(item.index) === blockIndex;
    });
    if (!block || !block.text) {
      return;
    }
    const fillText = String(block.fillText || normalizeOcrFillText(block.text)).trim();

    if (field === 'name') {
      this.setData({ 'formData.name': fillText });
    } else if (field === 'description') {
      const current = String(this.data.formData.description || '').trim();
      const next = current ? current + '\n' + fillText : fillText;
      this.setData({ 'formData.description': next.slice(0, 500) });
    } else if (field === 'detailDescription') {
      const current = String(this.data.formData.detailDescription || '').trim();
      const next = current ? current + '\n' + fillText : fillText;
      this.setData({ 'formData.detailDescription': next.slice(0, 10000) });
    } else if (field === 'category' && block.matchedCategoryIndex >= 0) {
      this.setData({
        formCategoryIndex: block.matchedCategoryIndex,
        'formData.categoryId': this.data.categories[block.matchedCategoryIndex].id
      });
    } else {
      return;
    }

    this.setData({ ocrZoomVisible: false });
    wx.showToast({ title: '已填入表单', icon: 'success', duration: 1000 });
  },

  changeDishType: function (event) {
    const index = Number(event.detail.value);
    const option = this.data.dishTypeOptions[index];

    if (!option) {
      return;
    }

    this.setData({
      dishTypeIndex: index,
      'formData.dishType': option.value
    });
  },

  addPackageGroup: function () {
    if (this.data.packageGroups.length >= 10) {
      wx.showToast({ title: '套餐最多10个分组', icon: 'none' });
      return;
    }

    const groups = this.data.packageGroups.slice();
    groups.push({
      id: null,
      name: '',
      status: 1,
      sortOrder: groups.length,
      requiredQuantity: 1,
      options: []
    });
    this.setData({ packageGroups: groups });
  },

  inputPackageGroupName: function (event) {
    const groupIndex = Number(event.currentTarget.dataset.groupIndex);
    this.setData({
      ['packageGroups[' + groupIndex + '].name']: event.detail.value
    });
  },

  inputPackageRequiredQuantity: function (event) {
    const groupIndex = Number(event.currentTarget.dataset.groupIndex);
    this.setData({
      ['packageGroups[' + groupIndex + '].requiredQuantity']: event.detail.value
    });
  },

  togglePackageGroup: function (event) {
    const groupIndex = Number(event.currentTarget.dataset.groupIndex);
    this.setData({
      ['packageGroups[' + groupIndex + '].status']: event.detail.value ? 1 : 0
    });
  },

  removePackageGroup: function (event) {
    const groupIndex = Number(event.currentTarget.dataset.groupIndex);
    const group = this.data.packageGroups[groupIndex];
    const that = this;
    const remove = function () {
      const groups = that.data.packageGroups.slice();
      groups.splice(groupIndex, 1);
      renumberPackageGroups(groups);
      that.setData({ packageGroups: groups });
    };

    if (!group || !group.id) {
      remove();
      return;
    }

    wx.showModal({
      title: '确认移除分组',
      content: '保存后将永久删除该分组及其中全部选项，历史订单不受影响。',
      confirmText: '移除',
      confirmColor: '#e64340',
      success: function (result) {
        if (result.confirm) remove();
      }
    });
  },

  movePackageGroup: function (event) {
    const index = Number(event.currentTarget.dataset.groupIndex);
    const direction = Number(event.currentTarget.dataset.direction);
    const target = index + direction;
    const groups = this.data.packageGroups.slice();
    if (target < 0 || target >= groups.length) {
      return;
    }
    const current = groups[index];
    groups[index] = groups[target];
    groups[target] = current;
    renumberPackageGroups(groups);
    this.setData({ packageGroups: groups });
  },

  addPackageOption: function (event) {
    const groupIndex = Number(event.currentTarget.dataset.groupIndex);
    const group = this.data.packageGroups[groupIndex];
    const candidates = this.data.normalDishOptions;

    if (!group || candidates.length <= 0) {
      wx.showToast({ title: '暂无普通菜品可作为选项', icon: 'none' });
      return;
    }
    if (group.options.length >= 30) {
      wx.showToast({ title: '每组最多30个选项', icon: 'none' });
      return;
    }

    const used = {};
    group.options.forEach(function (option) {
      used[Number(option.dishId)] = true;
    });
    const available = candidates.filter(function (dish) {
      return !used[Number(dish.id)];
    });
    if (available.length <= 0) {
      wx.showToast({ title: '可选普通菜品已全部加入', icon: 'none' });
      return;
    }

    this.setData({
      packageDishPickerVisible: true,
      packageDishPickerGroupIndex: groupIndex,
      packageDishPickerOptions: available.map(function (dish) {
        return Object.assign({}, dish, { selected: false });
      }),
      packageDishPickerSelectedIds: []
    });
  },

  togglePackageOptionDish: function (event) {
    const dishId = Number(event.currentTarget.dataset.dishId);
    const selectedIds = this.data.packageDishPickerSelectedIds.slice();
    const selectedIndex = selectedIds.indexOf(dishId);
    if (selectedIndex >= 0) {
      selectedIds.splice(selectedIndex, 1);
    } else {
      selectedIds.push(dishId);
    }
    const options = this.data.packageDishPickerOptions.map(function (dish) {
      return Object.assign({}, dish, {
        selected: selectedIds.indexOf(Number(dish.id)) >= 0
      });
    });
    this.setData({
      packageDishPickerOptions: options,
      packageDishPickerSelectedIds: selectedIds
    });
  },

  confirmPackageOptionDishes: function () {
    const groups = this.data.packageGroups.slice();
    const groupIndex = Number(this.data.packageDishPickerGroupIndex);
    const group = groups[groupIndex];
    const selectedIds = this.data.packageDishPickerSelectedIds;
    if (!group || selectedIds.length <= 0) {
      wx.showToast({ title: '请至少勾选一个菜品', icon: 'none' });
      return;
    }
    if (group.options.length + selectedIds.length > 30) {
      wx.showToast({ title: '每组最多30个选项', icon: 'none' });
      return;
    }
    const selectedDishes = this.data.normalDishOptions.filter(function (dish) {
      return selectedIds.indexOf(Number(dish.id)) >= 0;
    });
    if (selectedDishes.length !== selectedIds.length) {
      this.closePackageDishPicker();
      return;
    }
    const candidates = this.data.normalDishOptions;
    selectedDishes.forEach(function (candidate) {
      group.options.push({
        id: null,
        dishId: candidate.id,
        dishName: candidate.name,
        imageUrl: candidate.imageUrl || '',
        displayImageUrl: candidate.displayImageUrl || '',
        dishPickerIndex: candidates.findIndex(function (dish) {
          return Number(dish.id) === Number(candidate.id);
        }),
        additionalPrice: '0.00',
        status: 1,
        sortOrder: group.options.length,
        dragX: 0,
        dragY: 0
      });
    });
    this.setData({ packageGroups: groups });
    this.closePackageDishPicker();
  },

  closePackageDishPicker: function () {
    this.setData({
      packageDishPickerVisible: false,
      packageDishPickerGroupIndex: null,
      packageDishPickerOptions: [],
      packageDishPickerSelectedIds: []
    });
  },

  startPackageOptionDrag: function (event) {
    const groupIndex = Number(event.currentTarget.dataset.groupIndex);
    const sourceIndex = Number(event.currentTarget.dataset.optionIndex);
    const touch = event.touches && event.touches[0];
    const option =
      this.data.packageGroups[groupIndex] &&
      this.data.packageGroups[groupIndex].options[sourceIndex];
    if (!touch || !option) return;
    const that = this;
    wx.createSelectorQuery()
      .selectAll('.package-option')
      .boundingClientRect(function (allRects) {
        const rects = (allRects || [])
          .filter(function (rect) {
            return Number(rect.dataset.groupIndex) === groupIndex;
          })
          .sort(function (left, right) {
            return Number(left.dataset.optionIndex) - Number(right.dataset.optionIndex);
          });
        const sourceRect = rects[sourceIndex];
        if (!sourceRect) return;
        that.setData({
          packageOptionDrag: {
            groupIndex: groupIndex,
            sourceIndex: sourceIndex,
            targetIndex: sourceIndex,
            offsetX: touch.clientX - sourceRect.left,
            offsetY: touch.clientY - sourceRect.top,
            rects: rects
          },
          packageOptionDragMirror: {
            option: option,
            left: sourceRect.left,
            top: sourceRect.top,
            width: sourceRect.width,
            height: sourceRect.height,
            dropping: false
          }
        });
        that.updatePackageOptionDragOffsets(groupIndex, sourceIndex, sourceIndex, rects);
      })
      .exec();
  },

  movePackageOptionDrag: function (event) {
    const drag = this.data.packageOptionDrag;
    const touch = event.touches && event.touches[0];
    if (!drag || !touch) return;
    let targetIndex = drag.targetIndex;
    let shortest = Number.MAX_VALUE;
    drag.rects.forEach(function (rect) {
      const x = touch.clientX - (rect.left + rect.width / 2);
      const y = touch.clientY - (rect.top + rect.height / 2);
      const distance = x * x + y * y;
      if (distance < shortest) {
        shortest = distance;
        targetIndex = Number(rect.dataset.optionIndex);
      }
    });
    const updates = {
      'packageOptionDragMirror.left': touch.clientX - drag.offsetX,
      'packageOptionDragMirror.top': touch.clientY - drag.offsetY
    };
    if (targetIndex !== drag.targetIndex) {
      updates['packageOptionDrag.targetIndex'] = targetIndex;
    }
    this.setData(updates);
    if (targetIndex !== drag.targetIndex) {
      this.updatePackageOptionDragOffsets(
        drag.groupIndex,
        drag.sourceIndex,
        targetIndex,
        drag.rects
      );
    }
  },

  updatePackageOptionDragOffsets: function (groupIndex, sourceIndex, targetIndex, rects) {
    const updates = {};
    rects.forEach(function (rect, index) {
      let destinationIndex = index;
      if (sourceIndex < targetIndex && index > sourceIndex && index <= targetIndex) {
        destinationIndex = index - 1;
      } else if (sourceIndex > targetIndex && index >= targetIndex && index < sourceIndex) {
        destinationIndex = index + 1;
      }
      const destination = rects[destinationIndex] || rect;
      updates['packageGroups[' + groupIndex + '].options[' + index + '].dragX'] =
        destination.left - rect.left;
      updates['packageGroups[' + groupIndex + '].options[' + index + '].dragY'] =
        destination.top - rect.top;
    });
    this.setData(updates);
  },

  finishPackageOptionDrag: function () {
    const drag = this.data.packageOptionDrag;
    if (!drag || !this.data.packageOptionDragMirror) return;
    const targetRect = drag.rects[drag.targetIndex];
    if (!targetRect) return this.cancelPackageOptionDrag();
    this.setData({
      'packageOptionDragMirror.left': targetRect.left,
      'packageOptionDragMirror.top': targetRect.top,
      'packageOptionDragMirror.dropping': true
    });
    const that = this;
    setTimeout(function () {
      const groups = that.data.packageGroups.slice();
      const options = groups[drag.groupIndex] && groups[drag.groupIndex].options;
      if (!options) return that.cancelPackageOptionDrag();
      const moved = options.splice(drag.sourceIndex, 1)[0];
      options.splice(drag.targetIndex, 0, moved);
      renumberPackageOptions(options);
      options.forEach(function (option) {
        option.dragX = 0;
        option.dragY = 0;
      });
      that.setData({
        packageGroups: groups,
        packageOptionDrag: null,
        packageOptionDragMirror: null
      });
    }, 180);
  },

  cancelPackageOptionDrag: function () {
    const groups = this.data.packageGroups.slice();
    groups.forEach(function (group) {
      group.options.forEach(function (option) {
        option.dragX = 0;
        option.dragY = 0;
      });
    });
    this.setData({
      packageGroups: groups,
      packageOptionDrag: null,
      packageOptionDragMirror: null
    });
  },

  changePackageOptionDish: function (event) {
    const groupIndex = Number(event.currentTarget.dataset.groupIndex);
    const optionIndex = Number(event.currentTarget.dataset.optionIndex);
    const dishIndex = Number(event.detail.value);
    const candidate = this.data.normalDishOptions[dishIndex];

    if (!candidate) {
      return;
    }

    this.setData({
      ['packageGroups[' + groupIndex + '].options[' + optionIndex + '].dishId']: candidate.id,
      ['packageGroups[' + groupIndex + '].options[' + optionIndex + '].dishName']: candidate.name,
      ['packageGroups[' + groupIndex + '].options[' + optionIndex + '].dishPickerIndex']: dishIndex
    });
  },

  inputPackageOptionPrice: function (event) {
    const groupIndex = Number(event.currentTarget.dataset.groupIndex);
    const optionIndex = Number(event.currentTarget.dataset.optionIndex);
    this.setData({
      ['packageGroups[' + groupIndex + '].options[' + optionIndex + '].additionalPrice']:
        event.detail.value
    });
  },

  togglePackageOption: function (event) {
    const groupIndex = Number(event.currentTarget.dataset.groupIndex);
    const optionIndex = Number(event.currentTarget.dataset.optionIndex);
    this.setData({
      ['packageGroups[' + groupIndex + '].options[' + optionIndex + '].status']: event.detail.value
        ? 1
        : 0
    });
  },

  removePackageOption: function (event) {
    const groupIndex = Number(event.currentTarget.dataset.groupIndex);
    const optionIndex = Number(event.currentTarget.dataset.optionIndex);
    const group = this.data.packageGroups[groupIndex];
    const option = group && group.options[optionIndex];
    const that = this;
    const remove = function () {
      const groups = that.data.packageGroups.slice();
      groups[groupIndex].options.splice(optionIndex, 1);
      renumberPackageOptions(groups[groupIndex].options);
      that.setData({ packageGroups: groups });
    };

    if (!option || !option.id) {
      remove();
      return;
    }

    wx.showModal({
      title: '确认移除选项',
      content: '保存后将永久删除该套餐选项，历史订单不受影响。',
      confirmText: '移除',
      confirmColor: '#e64340',
      success: function (result) {
        if (result.confirm) remove();
      }
    });
  },

  movePackageOption: function (event) {
    const groupIndex = Number(event.currentTarget.dataset.groupIndex);
    const index = Number(event.currentTarget.dataset.optionIndex);
    const direction = Number(event.currentTarget.dataset.direction);
    const groups = this.data.packageGroups.slice();
    const options = groups[groupIndex].options;
    const target = index + direction;
    if (target < 0 || target >= options.length) {
      return;
    }
    const current = options[index];
    options[index] = options[target];
    options[target] = current;
    renumberPackageOptions(options);
    this.setData({ packageGroups: groups });
  },

  inputDetailDescription: function (event) {
    this.setData({
      'formData.detailDescription': event.detail.value
    });
  },

  /**
   * 修改所属分类。
   */
  changeFormCategory: function (event) {
    const index = Number(event.detail.value);

    const category = this.data.categories[index];

    if (!category) {
      return;
    }

    this.setData({
      formCategoryIndex: index,

      'formData.categoryId': category.id
    });
  },

  /**
   * 提交新增或修改菜品。
   */
  submitForm: function () {
    const that = this;

    if (
      that.data.submitting ||
      that.data.formLoading ||
      that.data.uploadingImages ||
      that.data.imageOperation ||
      that.data.ocrLoading ||
      that.data.packageSaving
    ) {
      return;
    }

    const name = String(that.data.formData.name || '').trim();

    const price = Number(that.data.formData.price);

    const categoryId = Number(that.data.formData.categoryId);

    const description = String(that.data.formData.description || '').trim();

    const detailDescription = String(that.data.formData.detailDescription || '').trim();

    const imageUrl =
      that.data.formImages.length > 0
        ? that.data.formImages[0].imageUrl
        : String(that.data.formData.imageUrl || '').trim();

    if (!name) {
      wx.showToast({
        title: '请输入菜品名称',
        icon: 'none'
      });

      return;
    }

    if (isNaN(price) || price <= 0) {
      wx.showToast({
        title: '请输入大于0的菜品价格',
        icon: 'none'
      });

      return;
    }

    if (isNaN(categoryId) || categoryId <= 0) {
      wx.showToast({
        title: '请选择所属分类',
        icon: 'none'
      });

      return;
    }

    if (description.length > 500) {
      wx.showToast({
        title: '菜品描述不能超过500个字符',
        icon: 'none'
      });

      return;
    }

    if (imageUrl.length > 1000) {
      wx.showToast({
        title: '图片地址不能超过1000个字符',
        icon: 'none'
      });

      return;
    }

    if (detailDescription.length > 10000) {
      wx.showToast({
        title: '详细描述不能超过10000个字符',
        icon: 'none'
      });

      return;
    }

    const requestData = {
      dishType: that.data.formData.dishType || 'NORMAL',
      name: name,
      price: price,
      categoryId: categoryId,
      description: description,
      detailDescription: detailDescription,
      imageUrl: imageUrl
    };

    let packageRequest = null;

    if (requestData.dishType === 'PACKAGE') {
      try {
        packageRequest = buildPackageRequest(that.data.packageGroups);
      } catch (error) {
        wx.showToast({
          title: error.message,
          icon: 'none',
          duration: 3000
        });
        return;
      }
    }

    const editingId = that.data.editingId;

    that.setData({
      submitting: true
    });

    const requestPromise =
      editingId === null
        ? dishApi.addDish(requestData)
        : dishApi.updateDish(editingId, requestData);

    requestPromise
      .then(function (dish) {
        logger.log(editingId === null ? '[菜品新增成功]' : '[菜品修改成功]', dish);

        const savedDishId = Number(editingId === null ? dish.id : editingId);

        if (isNaN(savedDishId) || savedDishId <= 0) {
          return Promise.reject({
            message: '菜品已保存，但没有取得有效菜品ID'
          });
        }

        that.setData({
          editingId: savedDishId,
          formTitle: '修改菜品'
        });

        return that.uploadPendingImages(savedDishId, false).then(function (summary) {
          if (packageRequest && summary.failCount <= 0) {
            that.setData({
              packageSaving: true
            });

            return dishApi
              .saveManagePackageConfig(savedDishId, packageRequest)
              .then(function (packageConfig) {
                that.setData({
                  packageSaving: false,
                  packageGroups: normalizePackageGroups(
                    packageConfig.groups,
                    that.data.normalDishOptions
                  )
                });

                return {
                  dish: dish,
                  summary: summary
                };
              });
          }

          return {
            dish: dish,
            summary: summary
          };
        });
      })
      .then(function (result) {
        const summary = result.summary;

        that.setData({
          submitting: false,
          packageSaving: false
        });

        if (summary.failCount > 0) {
          wx.showModal({
            title: '菜品已保存',
            content:
              '菜品资料已经保存，但有 ' +
              summary.failCount +
              ' 张图片上传失败。可在当前表单中重试或移除。',
            showCancel: false
          });

          return;
        }

        that.resetForm();

        wx.showToast({
          title: editingId === null ? '新增成功' : '修改成功',
          icon: 'success'
        });

        that.loadDataOnly(false);
      })
      .catch(function (error) {
        logger.error('[菜品保存失败]', error);

        that.setData({
          submitting: false,
          packageSaving: false
        });

        wx.showToast({
          title: error && error.message ? error.message : '保存失败',
          icon: 'none',
          duration: 3000
        });
      });
  },

  /**
   * 从相册或相机选择菜品图片。
   */
  chooseDishImages: function () {
    const formImages = Array.isArray(this.data.formImages) ? this.data.formImages : [];
    const pendingImages = Array.isArray(this.data.pendingImages) ? this.data.pendingImages : [];
    if (
      this.data.formLoading ||
      this.data.submitting ||
      this.data.uploadingImages ||
      this.data.imageOperation
    ) {
      return;
    }

    const currentCount = formImages.length + pendingImages.length;

    const remaining = MAX_DISH_IMAGES - currentCount;

    if (remaining <= 0) {
      wx.showToast({
        title: '每个菜品最多6张图片',
        icon: 'none'
      });

      return;
    }

    const that = this;

    wx.chooseMedia({
      count: remaining,
      mediaType: ['image'],
      sourceType: ['album', 'camera'],
      sizeType: ['compressed'],

      success: function (result) {
        const tempFiles = Array.isArray(result.tempFiles) ? result.tempFiles : [];

        const accepted = [];
        let rejectedCount = 0;

        tempFiles.forEach(function (file) {
          const fileSize = Number(file.size) || 0;

          if (!file.tempFilePath || fileSize <= 0 || fileSize > MAX_IMAGE_SIZE) {
            rejectedCount += 1;
            return;
          }

          pendingImageSequence += 1;

          accepted.push({
            localId: 'pending-' + Date.now() + '-' + pendingImageSequence,
            tempFilePath: file.tempFilePath,
            fileSize: fileSize,
            status: 'pending',
            errorMessage: ''
          });
        });

        that.setData({
          pendingImages: (Array.isArray(that.data.pendingImages)
            ? that.data.pendingImages
            : []
          ).concat(accepted)
        });

        if (rejectedCount > 0) {
          wx.showToast({
            title: rejectedCount + '张图片无效或超过5MB',
            icon: 'none',
            duration: 3000
          });
        }

        if (accepted.length > 0 && that.data.editingId !== null) {
          that.uploadPendingImages(that.data.editingId, true);
        }
      }
    });
  },

  /**
   * 顺序上传当前所有待处理或失败图片。
   */
  uploadPendingImages: function (dishId, showResult) {
    const that = this;

    if (that.data.uploadingImages) {
      return Promise.resolve({
        successCount: 0,
        failCount: 0
      });
    }

    const queue = (Array.isArray(that.data.pendingImages) ? that.data.pendingImages : []).filter(
      function (image) {
        return image.status === 'pending' || image.status === 'failed';
      }
    );

    if (queue.length <= 0) {
      return Promise.resolve({
        successCount: 0,
        failCount: 0
      });
    }

    that.setData({
      uploadingImages: true
    });

    let successCount = 0;
    let failCount = 0;

    function uploadNext(index) {
      if (index >= queue.length) {
        that.setData({
          uploadingImages: false
        });

        if (showResult) {
          if (failCount > 0) {
            wx.showToast({
              title: failCount + '张图片上传失败，可重试',
              icon: 'none',
              duration: 3000
            });
          } else {
            wx.showToast({
              title: '图片上传成功',
              icon: 'success'
            });
          }
        }

        return Promise.resolve({
          successCount: successCount,
          failCount: failCount
        });
      }

      const pending = queue[index];

      that.updatePendingImage(pending.localId, {
        status: 'uploading',
        errorMessage: ''
      });

      return dishApi
        .uploadDishImage(dishId, pending.tempFilePath)
        .then(function (image) {
          successCount += 1;

          const remainingPending = (
            Array.isArray(that.data.pendingImages) ? that.data.pendingImages : []
          ).filter(function (item) {
            return item.localId !== pending.localId;
          });

          const formImages = normalizeImages(
            (Array.isArray(that.data.formImages) ? that.data.formImages : []).concat([image])
          );

          that.setData({
            pendingImages: remainingPending,
            formImages: formImages,
            'formData.imageUrl': formImages.length > 0 ? formImages[0].imageUrl : ''
          });
        })
        .catch(function (error) {
          failCount += 1;

          that.updatePendingImage(pending.localId, {
            status: 'failed',
            errorMessage: error && error.message ? error.message : '上传失败'
          });
        })
        .then(function () {
          return uploadNext(index + 1);
        });
    }

    return uploadNext(0);
  },

  updatePendingImage: function (localId, changes) {
    this.setData({
      pendingImages: (Array.isArray(this.data.pendingImages) ? this.data.pendingImages : []).map(
        function (image) {
          if (image.localId !== localId) {
            return image;
          }

          return Object.assign({}, image, changes);
        }
      )
    });
  },

  retryPendingImage: function () {
    if (this.data.editingId === null) {
      wx.showToast({
        title: '请先保存菜品资料',
        icon: 'none'
      });

      return;
    }

    this.uploadPendingImages(this.data.editingId, true);
  },

  removePendingImage: function (event) {
    if (this.data.uploadingImages) {
      return;
    }

    const localId = event.currentTarget.dataset.id;

    this.setData({
      pendingImages: this.data.pendingImages.filter(function (image) {
        return image.localId !== localId;
      })
    });
  },

  deleteFormImage: function (event) {
    if (this.data.uploadingImages || this.data.imageOperation) {
      return;
    }

    const imageId = Number(event.currentTarget.dataset.id);

    if (isNaN(imageId)) {
      return;
    }

    const that = this;

    wx.showModal({
      title: '删除图片',
      content: '删除后无法从系统恢复，确定继续吗？',

      success: function (result) {
        if (!result.confirm) {
          return;
        }

        that.setData({
          imageOperation: 'delete-' + imageId
        });

        dishApi
          .deleteDishImage(that.data.editingId, imageId)
          .then(function (images) {
            const normalized = normalizeImages(images);

            that.setData({
              imageOperation: '',
              formImages: normalized,
              'formData.imageUrl': normalized.length > 0 ? normalized[0].imageUrl : ''
            });

            wx.showToast({
              title: '图片已删除',
              icon: 'success'
            });
          })
          .catch(function (error) {
            that.setData({
              imageOperation: ''
            });

            wx.showToast({
              title: error && error.message ? error.message : '图片删除失败',
              icon: 'none'
            });
          });
      }
    });
  },

  moveFormImage: function (event) {
    const index = Number(event.currentTarget.dataset.index);
    const direction = Number(event.currentTarget.dataset.direction);

    const targetIndex = index + direction;

    if (
      isNaN(index) ||
      isNaN(direction) ||
      targetIndex < 0 ||
      targetIndex >= this.data.formImages.length
    ) {
      return;
    }

    const reordered = this.data.formImages.slice();

    const temporary = reordered[index];
    reordered[index] = reordered[targetIndex];
    reordered[targetIndex] = temporary;

    this.submitImageOrder(reordered, '图片顺序已更新');
  },

  setImageCover: function (event) {
    const index = Number(event.currentTarget.dataset.index);

    if (isNaN(index) || index <= 0 || index >= this.data.formImages.length) {
      return;
    }

    const reordered = this.data.formImages.slice();
    const selected = reordered.splice(index, 1)[0];

    reordered.unshift(selected);

    this.submitImageOrder(reordered, '封面已更新');
  },

  submitImageOrder: function (reordered, successTitle) {
    if (this.data.editingId === null || this.data.uploadingImages || this.data.imageOperation) {
      return;
    }

    const that = this;

    that.setData({
      imageOperation: 'order'
    });

    dishApi
      .reorderDishImages(
        that.data.editingId,
        reordered.map(function (image) {
          return image.id;
        })
      )
      .then(function (images) {
        const normalized = normalizeImages(images);

        that.setData({
          imageOperation: '',
          formImages: normalized,
          'formData.imageUrl': normalized.length > 0 ? normalized[0].imageUrl : ''
        });

        wx.showToast({
          title: successTitle,
          icon: 'success'
        });
      })
      .catch(function (error) {
        that.setData({
          imageOperation: ''
        });

        wx.showToast({
          title: error && error.message ? error.message : '图片顺序更新失败',
          icon: 'none'
        });
      });
  },

  clearLegacyCover: function () {
    if (this.data.formImages.length > 0 || this.data.uploadingImages) {
      return;
    }

    this.setData({
      'formData.imageUrl': '',
      legacyCoverDisplayUrl: ''
    });
  },

  previewFormImage: function (event) {
    const current = event.currentTarget.dataset.url;
    const urls = this.data.formImages.map(function (image) {
      return image.displayUrl;
    });

    if (current && urls.length > 0) {
      wx.previewImage({
        current: current,
        urls: urls
      });
    }
  },

  previewPendingImage: function (event) {
    const current = event.currentTarget.dataset.url;
    const urls = this.data.pendingImages.map(function (image) {
      return image.tempFilePath;
    });

    if (current && urls.length > 0) {
      wx.previewImage({
        current: current,
        urls: urls
      });
    }
  },

  previewLegacyCover: function () {
    const url = buildImageUrl(this.data.formData.imageUrl);

    if (url) {
      wx.previewImage({
        current: url,
        urls: [url]
      });
    }
  },

  /**
   * 点击下架。
   */
  handleDown: function (event) {
    const dishId = Number(event.currentTarget.dataset.id);

    const dishName = String(event.currentTarget.dataset.name || '');

    if (isNaN(dishId)) {
      return;
    }

    if (this.data.operatingId !== null) {
      return;
    }

    const that = this;

    wx.showModal({
      title: '下架菜品',
      content: '下架“' + dishName + '”后，顾客菜单将不能看到该菜品。确定继续吗？',

      success: function (result) {
        if (!result.confirm) {
          return;
        }

        that.changeDishStatus(dishId, 'down');
      }
    });
  },

  /**
   * 点击上架。
   */
  handleUp: function (event) {
    const dishId = Number(event.currentTarget.dataset.id);

    const dishName = String(event.currentTarget.dataset.name || '');

    if (isNaN(dishId)) {
      return;
    }

    if (this.data.operatingId !== null) {
      return;
    }

    const that = this;

    wx.showModal({
      title: '上架菜品',
      content: '确定上架“' + dishName + '”吗？',

      success: function (result) {
        if (!result.confirm) {
          return;
        }

        that.changeDishStatus(dishId, 'up');
      }
    });
  },

  /**
   * 上下架操作。
   */
  changeDishStatus: function (dishId, operation) {
    const that = this;

    that.setData({
      operatingId: dishId,
      operatingType: operation
    });

    const requestPromise = operation === 'up' ? dishApi.upDish(dishId) : dishApi.downDish(dishId);

    requestPromise
      .then(function (dish) {
        logger.log(operation === 'up' ? '[菜品上架成功]' : '[菜品下架成功]', dish);

        that.setData({
          operatingId: null,
          operatingType: ''
        });

        wx.showToast({
          title: operation === 'up' ? '菜品已上架' : '菜品已下架',
          icon: 'success'
        });

        that.loadDataOnly(false);
      })
      .catch(function (error) {
        logger.error('[菜品状态修改失败]', error);

        that.setData({
          operatingId: null,
          operatingType: ''
        });

        wx.showToast({
          title: error && error.message ? error.message : '操作失败',
          icon: 'none',
          duration: 3000
        });
      });
  },

  openDishImport: function () {
    if (this.data.loading || this.data.dishImportLoading) {
      return;
    }
    this.setData({
      dishImportVisible: true,
      dishImportError: '',
      dishImportResult: null
    });
  },

  closeDishImport: function () {
    if (this.data.dishImportDownloading || this.data.dishImportLoading) {
      return;
    }
    this.setData({ dishImportVisible: false });
  },

  downloadDishImportTemplate: function () {
    if (this.data.dishImportDownloading || this.data.dishImportLoading) {
      return Promise.resolve();
    }
    const that = this;
    that.setData({ dishImportDownloading: true, dishImportError: '' });
    return dishApi
      .downloadImportTemplate()
      .then(function (file) {
        that.setData({ dishImportDownloading: false });
        if (typeof wx.openDocument === 'function') {
          wx.openDocument({
            filePath: file.filePath,
            fileType: 'xlsx',
            showMenu: true,
            fail: function () {
              that.setData({
                dishImportError: '模板已下载，但当前微信版本无法预览，请重试'
              });
            }
          });
        }
      })
      .catch(function (error) {
        that.setData({
          dishImportDownloading: false,
          dishImportError:
            error && error.message ? error.message : '模板下载失败，请稍后重试'
        });
      });
  },

  chooseDishImportFile: function () {
    if (this.data.dishImportLoading) {
      return Promise.resolve();
    }
    const that = this;
    return new Promise(function (resolve) {
      wx.chooseMessageFile({
        count: 1,
        type: 'file',
        extension: ['xlsx'],
        success: function (result) {
          const file =
            result && Array.isArray(result.tempFiles) ? result.tempFiles[0] : null;
          if (!file || !file.path) {
            that.setData({ dishImportError: '没有选择有效的导入文件' });
            resolve();
            return;
          }
          const name = String(file.name || '');
          if (!/\.xlsx$/i.test(name)) {
            that.setData({ dishImportError: '请选择.xlsx格式的Excel文件' });
            resolve();
            return;
          }
          if (Number(file.size) > 5 * 1024 * 1024) {
            that.setData({ dishImportError: '导入文件不能超过5MB' });
            resolve();
            return;
          }
          that.uploadDishImportFile(file.path).then(resolve);
        },
        fail: function (error) {
          if (!error || !/cancel/i.test(String(error.errMsg || ''))) {
            that.setData({ dishImportError: '选择导入文件失败，请重试' });
          }
          resolve();
        }
      });
    });
  },

  uploadDishImportFile: function (filePath) {
    const that = this;
    const sequence =
      (that.dishImportRequestSequence = (that.dishImportRequestSequence || 0) + 1);
    that.setData({
      dishImportLoading: true,
      dishImportError: '',
      dishImportResult: null
    });
    return dishApi
      .importDishesFile(filePath)
      .then(function (result) {
        if (sequence !== that.dishImportRequestSequence) {
          return;
        }
        const normalizedResult = result
          ? Object.assign({}, result, {
              errors: Array.isArray(result.errors)
                ? result.errors.map(function (error, index) {
                    return Object.assign({ key: index }, error);
                  })
                : []
            })
          : null;
        that.setData({
          dishImportLoading: false,
          dishImportResult: normalizedResult
        });
        if (normalizedResult && normalizedResult.success) {
          wx.showToast({ title: '导入成功', icon: 'success' });
          that.loadDataOnly(false);
        }
      })
      .catch(function (error) {
        if (sequence !== that.dishImportRequestSequence) {
          return;
        }
        that.setData({
          dishImportLoading: false,
          dishImportError:
            error && error.message ? error.message : '菜品导入失败，请稍后重试'
        });
      });
  },

  retryLoad: function () {
    this.checkMerchantAndLoad();
  }
});

/**
 * 将后端相对图片地址转换为小程序可访问地址。
 */

/**
 * 统一图片顺序、封面标记和展示URL。
 */
function normalizeImages(images) {
  const source = Array.isArray(images) ? images.slice() : [];

  source.sort(function (left, right) {
    const sortDifference = Number(left.sortOrder) - Number(right.sortOrder);

    if (sortDifference !== 0) {
      return sortDifference;
    }

    return Number(left.id) - Number(right.id);
  });

  return source.map(function (image, index) {
    return Object.assign({}, image, {
      sortOrder: index,
      cover: index === 0,
      displayUrl: buildImageUrl(image.imageUrl)
    });
  });
}

function normalizePackageGroups(groups, normalDishes) {
  const source = Array.isArray(groups) ? groups : [];
  const candidates = Array.isArray(normalDishes) ? normalDishes : [];

  return source.map(function (group, groupIndex) {
    const options = Array.isArray(group.options) ? group.options : [];

    return {
      id: group.id || null,
      name: group.name || '',
      status: Number(group.status) === 0 ? 0 : 1,
      sortOrder: groupIndex,
      requiredQuantity: String(
        group.requiredQuantity === null || group.requiredQuantity === undefined
          ? 1
          : group.requiredQuantity
      ),
      options: options.map(function (option, optionIndex) {
        let dishPickerIndex = candidates.findIndex(function (dish) {
          return Number(dish.id) === Number(option.dishId);
        });
        if (dishPickerIndex < 0) {
          dishPickerIndex = 0;
        }
        return {
          id: option.id || null,
          dishId: Number(option.dishId),
          dishName: option.dishName || '',
          imageUrl: option.imageUrl || '',
          displayImageUrl: buildImageUrl(option.imageUrl),
          dishPickerIndex: dishPickerIndex,
          additionalPrice: Number(option.additionalPrice || 0).toFixed(2),
          status: Number(option.status) === 0 ? 0 : 1,
          sortOrder: optionIndex,
          dragX: 0,
          dragY: 0
        };
      })
    };
  });
}

function renumberPackageGroups(groups) {
  groups.forEach(function (group, index) {
    group.sortOrder = index;
    renumberPackageOptions(group.options);
  });
}

function renumberPackageOptions(options) {
  options.forEach(function (option, index) {
    option.sortOrder = index;
  });
}

function buildPackageRequest(groups) {
  if (!Array.isArray(groups) || groups.length <= 0) {
    throw new Error('套餐至少需要一个分组');
  }

  const result = groups.map(function (group, groupIndex) {
    const name = String(group.name || '').trim();
    const options = Array.isArray(group.options) ? group.options : [];

    if (!name) {
      throw new Error('第' + (groupIndex + 1) + '个分组名称不能为空');
    }
    if (options.length <= 0) {
      throw new Error('分组“' + name + '”至少需要一个选项');
    }

    const requiredQuantityText = String(
      group.requiredQuantity === null || group.requiredQuantity === undefined
        ? 1
        : group.requiredQuantity
    ).trim();
    const requiredQuantity = Number(requiredQuantityText);
    if (!/^\d+$/.test(requiredQuantityText) || requiredQuantity < 1 || requiredQuantity > 10) {
      throw new Error('分组“' + name + '”需要选择的份数必须是1至10的整数');
    }

    const usedDishIds = {};
    let hasEnabledOption = false;
    let hasZeroPrice = false;
    const normalizedOptions = options.map(function (option, optionIndex) {
      const dishId = Number(option.dishId);
      const priceText = String(option.additionalPrice).trim();
      const additionalPrice = Number(priceText);
      const enabled = Number(option.status) === 0 ? 0 : 1;

      if (isNaN(dishId) || dishId <= 0) {
        throw new Error('分组“' + name + '”存在无效菜品');
      }
      if (usedDishIds[dishId]) {
        throw new Error('分组“' + name + '”不能重复选择同一菜品');
      }
      usedDishIds[dishId] = true;
      if (!/^\d+(\.\d{1,2})?$/.test(priceText) || isNaN(additionalPrice)) {
        throw new Error('选项加价必须是非负两位小数');
      }
      if (enabled === 1) {
        hasEnabledOption = true;
        if (additionalPrice === 0) {
          hasZeroPrice = true;
        }
      }

      return {
        id: option.id || null,
        dishId: dishId,
        additionalPrice: additionalPrice.toFixed(2),
        sortOrder: optionIndex,
        status: enabled
      };
    });

    const enabledGroup = Number(group.status) === 0 ? 0 : 1;
    if (enabledGroup === 1 && (!hasEnabledOption || !hasZeroPrice)) {
      throw new Error('启用分组“' + name + '”至少需要一个启用的+0元选项');
    }

    return {
      id: group.id || null,
      name: name,
      sortOrder: groupIndex,
      requiredQuantity: requiredQuantity,
      status: enabledGroup,
      options: normalizedOptions
    };
  });

  return { groups: result };
}
