/** 套餐选择：加载分组，维护选择数量，计算展示金额并返回购物车搭配。 */
const dishApi = require('../../utils/dish');
const imageUtil = require('../../utils/image');

Component({
  properties: {
    visible: { type: Boolean, value: false },
    dish: { type: Object, value: null },
    initialSelections: { type: Array, value: [] }
  },

  data: {
    text: {
      selectPackage: '\u9009\u62e9\u5957\u9910',
      selectTip: '\u8bf7\u9009\u62e9\u6bcf\u4e00\u7ec4\u4e2d\u7684\u4e00\u9879',
      loading: '\u6b63\u5728\u52a0\u8f7d\u5957\u9910...',
      retry: '\u91cd\u65b0\u52a0\u8f7d',
      noImage: '\u6682\u65e0\u56fe\u7247',
      yuan: '\u5143',
      selected: '\u2713',
      selectedCount: '\u5df2\u9009',
      confirm: '\u9009\u597d\u4e86',
      currency: '\u00a5'
    },
    loading: false,
    errorMessage: '',
    groups: [],
    basePrice: 0,
    totalPrice: '0.00',
    selectedImages: []
  },

  observers: {
    visible: function (visible) {
      if (visible) this.loadPackage();
      else this.packageRequestSequence = (this.packageRequestSequence || 0) + 1;
    }
  },

  lifetimes: {
    detached: function () {
      this.packageRequestSequence = (this.packageRequestSequence || 0) + 1;
    }
  },

  methods: {
    loadPackage: function () {
      const that = this;
      const dish = that.properties.dish;
      if (!dish || !dish.id) return;
      const sequence = (that.packageRequestSequence || 0) + 1;
      that.packageRequestSequence = sequence;
      that.setData({ loading: true, errorMessage: '', groups: [] });
      dishApi
        .getPackageSelection(dish.id)
        .then(function (data) {
          if (sequence !== that.packageRequestSequence) return;
          const initialByGroup = {};
          (that.properties.initialSelections || []).forEach(function (item) {
            const groupId = Number(item.groupId);
            if (!initialByGroup[groupId]) initialByGroup[groupId] = {};
            initialByGroup[groupId][Number(item.optionId)] = Math.max(
              1,
              Math.floor(Number(item.quantity) || 1)
            );
          });
          const groups = (data.groups || []).map(function (group) {
            const requiredQuantity = Math.max(1, Math.floor(Number(group.requiredQuantity) || 1));
            const initialQuantities = initialByGroup[Number(group.id)] || {};
            const options = (group.options || []).map(function (option) {
              return Object.assign({}, option, {
                imageUrl: imageUtil.buildImageUrl(option.imageUrl),
                displayImageUrl: imageUtil.buildImageUrl(option.imageUrl),
                selectedQuantity: initialQuantities[Number(option.id)] || 0
              });
            });
            const initialTotal = options.reduce(function (sum, option) {
              return sum + option.selectedQuantity;
            }, 0);
            if (initialTotal !== requiredQuantity) {
              options.forEach(function (option) {
                option.selectedQuantity = 0;
              });
              const defaultOption = options.find(function (option) {
                return option.defaultSelected;
              });
              const cheapest = defaultOption || options[0];
              if (cheapest) cheapest.selectedQuantity = requiredQuantity;
            }
            const selectedTotal = options.reduce(function (sum, option) {
              return sum + option.selectedQuantity;
            }, 0);
            return Object.assign({}, group, {
              options: options,
              requiredQuantity: requiredQuantity,
              selectedTotal: selectedTotal
            });
          });
          that.setData({
            loading: false,
            basePrice: Number(data.basePrice !== undefined ? data.basePrice : dish.price) || 0,
            groups: groups
          });
          that.refreshSelection();
          groups.forEach(function (group, groupIndex) {
            group.options.forEach(function (option, optionIndex) {
              if (!option.imageUrl) return;
              imageUtil.prepareImageUrl(option.imageUrl).then(function (displayUrl) {
                if (sequence !== that.packageRequestSequence) return;
                const update = {};
                update['groups[' + groupIndex + '].options[' + optionIndex + '].displayImageUrl'] =
                  displayUrl;
                that.setData(update);
                that.refreshSelection();
              });
            });
          });
        })
        .catch(function (error) {
          if (sequence !== that.packageRequestSequence) return;
          that.setData({
            loading: false,
            errorMessage: error && error.message ? error.message : '套餐配置加载失败'
          });
        });
    },

    selectOption: function (event) {
      const groupIndex = Number(event.currentTarget.dataset.groupIndex);
      const optionId = Number(event.currentTarget.dataset.optionId);
      const group = this.data.groups[groupIndex];
      if (!group || group.requiredQuantity !== 1) return;
      const updates = {};
      group.options.forEach(function (option, optionIndex) {
        updates['groups[' + groupIndex + '].options[' + optionIndex + '].selectedQuantity'] =
          Number(option.id) === optionId ? 1 : 0;
      });
      updates['groups[' + groupIndex + '].selectedTotal'] = 1;
      this.setData(updates);
      this.refreshSelection();
    },

    changeOptionQuantity: function (event) {
      const groupIndex = Number(event.currentTarget.dataset.groupIndex);
      const optionIndex = Number(event.currentTarget.dataset.optionIndex);
      const delta = Number(event.currentTarget.dataset.delta);
      const group = this.data.groups[groupIndex];
      const option = group && group.options[optionIndex];
      if (!group || !option || group.requiredQuantity <= 1) return;
      const current = Number(option.selectedQuantity) || 0;
      const total = group.options.reduce(function (sum, item) {
        return sum + (Number(item.selectedQuantity) || 0);
      }, 0);
      if (delta > 0 && total >= group.requiredQuantity) return;
      if (delta < 0 && current <= 0) return;
      const updates = {};
      updates['groups[' + groupIndex + '].options[' + optionIndex + '].selectedQuantity'] =
        current + delta;
      updates['groups[' + groupIndex + '].selectedTotal'] = total + delta;
      this.setData(updates);
      this.refreshSelection();
    },

    getSelections: function () {
      const result = [];
      this.data.groups.forEach(function (group) {
        group.options.forEach(function (option) {
          const quantity = Number(option.selectedQuantity) || 0;
          if (quantity <= 0) return;
          result.push({
            groupId: Number(group.id),
            groupName: group.name,
            optionId: Number(option.id),
            dishId: Number(option.dishId),
            dishName: option.dishName,
            imageUrl: option.imageUrl || '',
            displayImageUrl: option.displayImageUrl || option.imageUrl || '',
            additionalPrice: Number(option.additionalPrice) || 0,
            sortOrder: Number(group.sortOrder) || 0,
            quantity: quantity
          });
        });
      });
      return result;
    },

    refreshSelection: function () {
      const selections = this.getSelections();
      const total = selections.reduce(
        function (sum, item) {
          return sum + item.additionalPrice * item.quantity;
        },
        Number(this.data.basePrice) || 0
      );
      const selectedImages = [];
      selections.forEach(function (item) {
        if (!item.displayImageUrl) return;
        for (let index = 0; index < item.quantity; index += 1) {
          selectedImages.push({
            key: item.groupId + '-' + item.optionId + '-' + index,
            displayImageUrl: item.displayImageUrl
          });
        }
      });
      this.setData({
        totalPrice: total.toFixed(2),
        selectedImages: selectedImages
      });
    },

    confirmSelection: function () {
      const selections = this.getSelections();
      const complete = this.data.groups.every(function (group) {
        return Number(group.selectedTotal) === Number(group.requiredQuantity);
      });
      if (!complete) {
        wx.showToast({ title: '请选择完整套餐', icon: 'none' });
        return;
      }
      this.triggerEvent('confirm', {
        price: Number(this.data.totalPrice),
        selections: selections.map(function (item) {
          const copy = Object.assign({}, item);
          delete copy.displayImageUrl;
          return copy;
        })
      });
    },

    close: function () {
      this.triggerEvent('close');
    },
    stopPropagation: function () {},
    retry: function () {
      this.loadPackage();
    }
  }
});
