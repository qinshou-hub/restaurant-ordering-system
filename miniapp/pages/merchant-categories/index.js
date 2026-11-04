const staffLayout = require('../../utils/staff-layout');
/** 分类管理：名称宽度校验、启停与拖动排序。 */
const logger = require('../../utils/logger');

const auth = require('../../utils/auth');

const categoryApi = require('../../utils/category');

const categoryNameUtil = require('../../utils/category-name');

Page({
  onLoad: function () { staffLayout.update(this); },
  onResize: function (event) { this.cancelCategoryDrag(); staffLayout.resize(this, event); },
  onHide: function () { this.cancelCategoryDrag(); },
  onUnload: function () { this.cancelCategoryDrag(); },
  data: {
    staffUnit: 0.5,
    staffWide: false,
    staffColumns: 2,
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
    categoryNameWidth: 0,

    submitting: false,

    operatingId: null,
    operatingType: '',

    categoryDrag: null,
    categoryDragMirror: null,
    sorting: false
  },

  /**
   * 每次进入页面时验证身份并加载分类。
   */
  onShow: function () {
    this.checkMerchantAndLoad();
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
        return categoryApi.getManageCategories();
      })
      .then(function (categories) {
        that.handleCategoriesLoaded(categories);
      })
      .catch(function (error) {
        logger.error('[分类列表加载失败]', error);

        const message = error && error.message ? error.message : '分类列表加载失败';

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
  handleCategoriesLoaded: function (categories) {
    this.cancelCategoryDrag();
    const sourceCategories = Array.isArray(categories) ? categories : [];

    const normalizedCategories = sourceCategories.map(function (category) {
      const status = Number(category.status);

      return Object.assign({}, category, {
        status: status,

        dragX: 0,
        dragY: 0,

        statusName: category.statusName || (status === 1 ? '启用' : '停用')
      });
    });

    const enabledCount = normalizedCategories.filter(function (category) {
      return category.status === 1;
    }).length;

    this.setData({
      loading: false,
      errorMessage: '',
      categories: normalizedCategories,
      totalCount: normalizedCategories.length,
      enabledCount: enabledCount,
      disabledCount: normalizedCategories.length - enabledCount
    });

    logger.log('[分类列表加载成功]', normalizedCategories);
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
      },
      categoryNameWidth: 0
    });
  },

  /**
   * 打开修改表单。
   */
  openEditForm: function (event) {
    const categoryId = Number(event.currentTarget.dataset.id);

    if (isNaN(categoryId)) {
      wx.showToast({
        title: '分类ID无效',
        icon: 'none'
      });

      return;
    }

    const category = this.data.categories.find(function (item) {
      return Number(item.id) === categoryId;
    });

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
      },
      categoryNameWidth: categoryNameUtil.measureWidth(category.name)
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
      },
      categoryNameWidth: 0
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
    const inputValue = String(event.detail.value || '');
    const limitedValue = categoryNameUtil.limitInput(inputValue);

    this.setData({
      'formData.name': limitedValue,
      categoryNameWidth: categoryNameUtil.measureWidth(limitedValue)
    });

    return limitedValue;
  },

  /**
   * 保存新增或修改。
   */
  submitForm: function () {
    const that = this;

    if (that.data.submitting) {
      return;
    }

    const name = String(that.data.formData.name || '').trim();

    if (!name) {
      wx.showToast({
        title: '请输入分类名称',
        icon: 'none'
      });

      return;
    }

    if (categoryNameUtil.measureWidth(name) > categoryNameUtil.MAX_WIDTH_UNITS) {
      wx.showToast({
        title: '名称最多相当于8个汉字',
        icon: 'none'
      });

      return;
    }

    if (!categoryNameUtil.hasValidManualLines(name)) {
      wx.showToast({
        title: '手动换行最多两行且每行不能为空',
        icon: 'none'
      });

      return;
    }

    const requestData = {
      name: name
    };

    const editingId = that.data.editingId;

    that.setData({
      submitting: true
    });

    const requestPromise =
      editingId === null
        ? categoryApi.addCategory(requestData)
        : categoryApi.updateCategory(editingId, requestData);

    requestPromise
      .then(function (category) {
        logger.log(editingId === null ? '[分类新增成功]' : '[分类修改成功]', category);

        that.setData({
          submitting: false,
          formVisible: false,
          editingId: null,

          formData: {
            name: ''
          },
          categoryNameWidth: 0
        });

        wx.showToast({
          title: editingId === null ? '新增成功' : '修改成功',
          icon: 'success'
        });

        that.loadCategoriesOnly();
      })
      .catch(function (error) {
        logger.error('[分类保存失败]', error);

        that.setData({
          submitting: false
        });

        wx.showToast({
          title: error && error.message ? error.message : '保存失败',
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
        that.handleCategoriesLoaded(categories);
      })
      .catch(function (error) {
        const message = error && error.message ? error.message : '分类列表刷新失败';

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
    const categoryId = Number(event.currentTarget.dataset.id);

    const categoryName = String(event.currentTarget.dataset.name || '');

    if (isNaN(categoryId)) {
      wx.showToast({
        title: '分类ID无效',
        icon: 'none'
      });

      return;
    }

    if (this.data.operatingId !== null) {
      return;
    }

    const that = this;

    wx.showModal({
      title: '停用分类',
      content: '停用“' + categoryName + '”后，该分类及其菜品将从顾客菜单隐藏。确定继续吗？',

      success: function (result) {
        if (!result.confirm) {
          return;
        }

        that.changeCategoryStatus(categoryId, 'down');
      }
    });
  },

  /**
   * 点击启用。
   */
  handleUp: function (event) {
    const categoryId = Number(event.currentTarget.dataset.id);

    const categoryName = String(event.currentTarget.dataset.name || '');

    if (isNaN(categoryId)) {
      wx.showToast({
        title: '分类ID无效',
        icon: 'none'
      });

      return;
    }

    if (this.data.operatingId !== null) {
      return;
    }

    const that = this;

    wx.showModal({
      title: '启用分类',
      content: '确定重新启用“' + categoryName + '”吗？',

      success: function (result) {
        if (!result.confirm) {
          return;
        }

        that.changeCategoryStatus(categoryId, 'up');
      }
    });
  },

  /**
   * 调用启用或停用接口。
   */
  changeCategoryStatus: function (categoryId, operation) {
    const that = this;

    that.setData({
      operatingId: categoryId,
      operatingType: operation
    });

    const requestPromise =
      operation === 'up'
        ? categoryApi.upCategory(categoryId)
        : categoryApi.downCategory(categoryId);

    requestPromise
      .then(function (category) {
        logger.log(operation === 'up' ? '[分类启用成功]' : '[分类停用成功]', category);

        that.setData({
          operatingId: null,
          operatingType: ''
        });

        wx.showToast({
          title: operation === 'up' ? '分类已启用' : '分类已停用',
          icon: 'success'
        });

        that.loadCategoriesOnly();
      })
      .catch(function (error) {
        logger.error('[分类状态修改失败]', error);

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

  /**
   * 从拖动手柄开始调整分类顺序。
   */
  startCategoryDrag: function (event) {
    if (this.data.loading || this.data.formVisible || this.data.sorting ||
        this.data.operatingId !== null || this.data.categoryDrag || this._categoryDragPending) {
      return;
    }

    const sourceIndex = Number(event.currentTarget.dataset.index);
    const touch = event.touches && event.touches[0];
    const category = this.data.categories[sourceIndex];
    if (!touch || !category) return;

    const that = this;
    const sourceCategories = this.data.categories;
    const sequence = (this._categoryDragSequence || 0) + 1;
    this._categoryDragSequence = sequence;
    this._categoryDragPending = true;
    this._categoryDragTouch = touch;
    wx.createSelectorQuery()
      .selectAll('.category-card')
      .boundingClientRect(function (rects) {
        // 测量返回前可能已经松手、离开页面或刷新列表，旧回调不能重新开启拖动。
        if (sequence !== that._categoryDragSequence || !that._categoryDragPending) return;
        that._categoryDragPending = false;
        if (that.data.categories !== sourceCategories) return;
        const orderedRects = (rects || []).sort(function (left, right) {
          return Number(left.dataset.index) - Number(right.dataset.index);
        });
        const sourceRect = orderedRects[sourceIndex];
        if (!sourceRect || orderedRects.length !== sourceCategories.length) return;

        that.setData({
          categoryDrag: {
            sourceIndex: sourceIndex,
            targetIndex: sourceIndex,
            offsetX: touch.clientX - sourceRect.left,
            offsetY: touch.clientY - sourceRect.top,
            rects: orderedRects,
            originalCategories: sourceCategories.map(function (item) {
              return Object.assign({}, item, { dragX: 0, dragY: 0 });
            })
          },
          categoryDragMirror: {
            category: category,
            left: sourceRect.left,
            top: sourceRect.top,
            width: sourceRect.width,
            height: sourceRect.height,
            dropping: false
          }
        });
        // 使用测量期间最新的位置，快速开始拖动时也不回跳到最初按下的位置。
        if (that._categoryDragTouch) that.moveCategoryDrag({ touches: [that._categoryDragTouch] });
        that._categoryDragTouch = null;
      })
      .exec();
  },

  moveCategoryDrag: function (event) {
    const drag = this.data.categoryDrag;
    const touch = event.touches && event.touches[0];
    if (!touch) return;
    if (this._categoryDragPending) this._categoryDragTouch = touch;
    if (!drag || !this.data.categoryDragMirror || this.data.categoryDragMirror.dropping) return;

    let targetIndex = drag.targetIndex;
    let shortest = Number.MAX_VALUE;
    const left = touch.clientX - drag.offsetX;
    const top = touch.clientY - drag.offsetY;
    const sourceRect = drag.rects[drag.sourceIndex];
    // 以卡片中心判断落点，避免抓住右上角手柄时误判成相邻分类。
    const centerX = left + sourceRect.width / 2;
    const centerY = top + sourceRect.height / 2;
    drag.rects.forEach(function (rect) {
      const x = centerX - (rect.left + rect.width / 2);
      const y = centerY - (rect.top + rect.height / 2);
      const distance = x * x + y * y;
      if (distance < shortest) {
        shortest = distance;
        targetIndex = Number(rect.dataset.index);
      }
    });

    const updates = {
      'categoryDragMirror.left': left,
      'categoryDragMirror.top': top
    };
    // 必须在 setData 前比较目标，并在同一批更新中移动邻卡。
    // setData 会同步更新 data；之后再比较 drag.targetIndex 会永远相等。
    if (targetIndex !== drag.targetIndex) {
      updates['categoryDrag.targetIndex'] = targetIndex;
      Object.assign(updates, this.getCategoryDragOffsets(drag.sourceIndex, targetIndex, drag.rects));
    }
    this.setData(updates);
  },

  getCategoryDragOffsets: function (sourceIndex, targetIndex, rects) {
    const updates = {};
    rects.forEach(function (rect, index) {
      let destinationIndex = index;
      if (sourceIndex < targetIndex && index > sourceIndex && index <= targetIndex) {
        destinationIndex = index - 1;
      } else if (sourceIndex > targetIndex && index >= targetIndex && index < sourceIndex) {
        destinationIndex = index + 1;
      }
      const destination = rects[destinationIndex] || rect;
      updates['categories[' + index + '].dragX'] = destination.left - rect.left;
      updates['categories[' + index + '].dragY'] = destination.top - rect.top;
    });
    return updates;
  },

  finishCategoryDrag: function (event) {
    if (this._categoryDragPending) return this.cancelCategoryDrag();
    if (this.data.categoryDragMirror && this.data.categoryDragMirror.dropping) return;
    if (event && event.changedTouches && event.changedTouches[0]) {
      this.moveCategoryDrag({ touches: event.changedTouches });
    }
    const drag = this.data.categoryDrag;
    if (!drag || !this.data.categoryDragMirror) return;
    if (drag.sourceIndex === drag.targetIndex) return this.cancelCategoryDrag();
    const targetRect = drag.rects[drag.targetIndex];
    if (!targetRect) return this.cancelCategoryDrag();

    this.setData({
      'categoryDragMirror.left': targetRect.left,
      'categoryDragMirror.top': targetRect.top,
      'categoryDragMirror.dropping': true
    });

    const that = this;
    this._categoryDropTimer = setTimeout(function () {
      that._categoryDropTimer = null;
      if (that.data.categoryDrag !== drag) return;
      const categories = drag.originalCategories.map(function (item) {
        return Object.assign({}, item, { dragX: 0, dragY: 0 });
      });
      const moved = categories.splice(drag.sourceIndex, 1)[0];
      categories.splice(drag.targetIndex, 0, moved);

      that.setData({
        categories: categories,
        categoryDrag: null,
        categoryDragMirror: null
      });

      that.saveCategoryOrder(categories, drag.originalCategories);
    }, 240);
  },

  cancelCategoryDrag: function () {
    this._categoryDragSequence = (this._categoryDragSequence || 0) + 1;
    this._categoryDragPending = false;
    this._categoryDragTouch = null;
    if (this._categoryDropTimer != null) {
      clearTimeout(this._categoryDropTimer);
      this._categoryDropTimer = null;
    }
    const drag = this.data.categoryDrag;
    if (!drag && !this.data.categoryDragMirror) return;
    this.setData({
      categories:
        drag && drag.originalCategories
          ? drag.originalCategories
          : this.data.categories.map(function (item) {
              return Object.assign({}, item, { dragX: 0, dragY: 0 });
            }),
      categoryDrag: null,
      categoryDragMirror: null
    });
  },

  saveCategoryOrder: function (categories, originalCategories) {
    const that = this;
    that.setData({ sorting: true });

    categoryApi
      .sortCategories(
        categories.map(function (category) {
          return Number(category.id);
        })
      )
      .then(function (savedCategories) {
        that.setData({ sorting: false });
        that.handleCategoriesLoaded(savedCategories);
        wx.showToast({ title: '顺序已保存', icon: 'success' });
      })
      .catch(function (error) {
        logger.error('[分类排序保存失败]', error);
        that.setData({
          sorting: false,
          categories: originalCategories
        });
        wx.showToast({
          title: error && error.message ? error.message : '排序保存失败，已恢复原顺序',
          icon: 'none',
          duration: 3000
        });
      });
  },

  retryLoad: function () {
    this.checkMerchantAndLoad();
  }
});
