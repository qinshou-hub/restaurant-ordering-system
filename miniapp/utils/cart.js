/** 共享购物车：按菜品与套餐搭配合并数量，持久化并同步当前菜单。 */
const STORAGE_KEY = 'restaurantSharedCart';

function normalizeId(value) {
  const id = Number(value);
  return !isNaN(id) && id > 0 ? id : null;
}

function normalizeQuantity(value) {
  return Math.max(0, Math.floor(Number(value) || 0));
}

function normalizeSelections(selections) {
  return (Array.isArray(selections) ? selections : [])
    .map(function (selection) {
      return {
        groupId: normalizeId(selection.groupId),
        groupName: String(selection.groupName || ''),
        optionId: normalizeId(selection.optionId),
        dishId: normalizeId(selection.dishId),
        dishName: String(selection.dishName || ''),
        imageUrl: String(selection.imageUrl || ''),
        additionalPrice: Number(selection.additionalPrice) || 0,
        sortOrder: Number(selection.sortOrder) || 0,
        quantity: Math.max(1, Math.floor(Number(selection.quantity) || 1))
      };
    })
    .filter(function (selection) {
      return selection.groupId && selection.optionId;
    })
    .sort(function (left, right) {
      return left.groupId - right.groupId || left.optionId - right.optionId;
    });
}

function packageCartKey(dishId, selections) {
  return (
    'package:' +
    dishId +
    ':' +
    normalizeSelections(selections)
      .map(function (selection) {
        return selection.groupId + '=' + selection.optionId + 'x' + selection.quantity;
      })
      .join(':')
  );
}

function normalizeItem(item) {
  const source = item || {};
  const id = normalizeId(source.id !== undefined ? source.id : source.dishId);
  const quantity = normalizeQuantity(source.quantity);
  if (!id || quantity <= 0) return null;

  const dishType = source.dishType === 'PACKAGE' ? 'PACKAGE' : 'NORMAL';
  const selections = dishType === 'PACKAGE' ? normalizeSelections(source.packageSelections) : [];
  return {
    cartKey: dishType === 'PACKAGE' ? packageCartKey(id, selections) : 'dish:' + id,
    id: id,
    dishType: dishType,
    name: String(source.name || ''),
    price: Number(source.price) || 0,
    imageUrl: String(source.imageUrl || ''),
    quantity: quantity,
    packageSelections: selections,
    updatedAt: Number(source.updatedAt) || Date.now()
  };
}

function readState() {
  const stored = wx.getStorageSync(STORAGE_KEY);
  const source = stored && Array.isArray(stored.items) ? stored.items : [];
  return {
    items: source.map(normalizeItem).filter(Boolean),
    lastPackageSelectionByDishId:
      stored && stored.lastPackageSelectionByDishId ? stored.lastPackageSelectionByDishId : {},
    lastPackageCartKeyByDishId:
      stored && stored.lastPackageCartKeyByDishId ? stored.lastPackageCartKeyByDishId : {}
  };
}

function writeState(items, lastSelections, lastCartKeys) {
  const normalized = items.map(normalizeItem).filter(Boolean);
  const last = lastSelections || {};
  if (normalized.length <= 0 && Object.keys(last).length <= 0) {
    wx.removeStorageSync(STORAGE_KEY);
    return normalized;
  }
  wx.setStorageSync(STORAGE_KEY, {
    items: normalized,
    lastPackageSelectionByDishId: last,
    lastPackageCartKeyByDishId: lastCartKeys || {},
    updateTime: Date.now()
  });
  return normalized;
}

function getSummary() {
  let totalCount = 0;
  let totalPrice = 0;
  const items = readState().items.map(function (item) {
    const subtotal = item.price * item.quantity;
    totalCount += item.quantity;
    totalPrice += subtotal;
    return Object.assign({}, item, {
      subtotal: subtotal.toFixed(2),
      selectionText:
        item.dishType === 'PACKAGE'
          ? item.packageSelections
              .map(function (selection) {
                return (
                  selection.groupName +
                  ': ' +
                  selection.dishName +
                  (selection.quantity > 1 ? ' x' + selection.quantity : '')
                );
              })
              .join('; ')
          : ''
    });
  });
  return {
    items: items,
    totalCount: totalCount,
    totalPrice: totalPrice.toFixed(2)
  };
}

function getQuantity(dishId) {
  const id = normalizeId(dishId);
  return readState().items.reduce(function (sum, item) {
    return item.id === id ? sum + item.quantity : sum;
  }, 0);
}

function changeQuantity(dish, delta) {
  const source = dish || {};
  const id = normalizeId(source.id !== undefined ? source.id : source.dishId);
  if (!id) throw new Error('菜品 ID 无效');
  if (source.dishType === 'PACKAGE') throw new Error('请先选择套餐搭配');

  const state = readState();
  const key = 'dish:' + id;
  const index = state.items.findIndex(function (item) {
    return item.cartKey === key;
  });
  const quantity = Math.max(0, (index >= 0 ? state.items[index].quantity : 0) + Number(delta || 0));
  if (quantity <= 0) {
    if (index >= 0) state.items.splice(index, 1);
  } else {
    const next = normalizeItem({
      id: id,
      dishType: 'NORMAL',
      name: source.name,
      price: source.price,
      imageUrl: source.imageUrl,
      quantity: quantity,
      updatedAt: Date.now()
    });
    if (index >= 0) state.items[index] = next;
    else state.items.push(next);
  }
  writeState(state.items, state.lastPackageSelectionByDishId, state.lastPackageCartKeyByDishId);
  return getSummary();
}

function addPackage(dish, packageSelection) {
  const id = normalizeId(dish && dish.id);
  const selections = normalizeSelections(packageSelection && packageSelection.selections);
  if (!id || selections.length <= 0) throw new Error('套餐选择不完整');

  const state = readState();
  const key = packageCartKey(id, selections);
  const index = state.items.findIndex(function (item) {
    return item.cartKey === key;
  });
  const next = normalizeItem({
    id: id,
    dishType: 'PACKAGE',
    name: dish.name,
    price: packageSelection.price,
    imageUrl: dish.imageUrl,
    quantity: index >= 0 ? state.items[index].quantity + 1 : 1,
    packageSelections: selections,
    updatedAt: Date.now()
  });
  if (index >= 0) state.items[index] = next;
  else state.items.push(next);
  state.lastPackageSelectionByDishId[String(id)] = selections;
  state.lastPackageCartKeyByDishId[String(id)] = key;
  writeState(state.items, state.lastPackageSelectionByDishId, state.lastPackageCartKeyByDishId);
  return getSummary();
}

function changePackageItemQuantity(cartKey, delta) {
  const state = readState();
  const index = state.items.findIndex(function (item) {
    return item.cartKey === cartKey && item.dishType === 'PACKAGE';
  });
  if (index < 0) return getSummary();
  state.items[index].quantity = Math.max(0, state.items[index].quantity + Number(delta || 0));
  state.items[index].updatedAt = Date.now();
  if (state.items[index].quantity <= 0) state.items.splice(index, 1);
  writeState(state.items, state.lastPackageSelectionByDishId, state.lastPackageCartKeyByDishId);
  return getSummary();
}

function subtractLatestPackage(dishId) {
  const id = normalizeId(dishId);
  const state = readState();
  const rememberedKey = state.lastPackageCartKeyByDishId[String(id)];
  const remembered = state.items.find(function (item) {
    return item.cartKey === rememberedKey && item.id === id && item.dishType === 'PACKAGE';
  });
  if (remembered) return changePackageItemQuantity(remembered.cartKey, -1);
  const candidates = state.items
    .filter(function (item) {
      return item.id === id && item.dishType === 'PACKAGE';
    })
    .sort(function (left, right) {
      return right.updatedAt - left.updatedAt;
    });
  return candidates.length > 0
    ? changePackageItemQuantity(candidates[0].cartKey, -1)
    : getSummary();
}

function getLastPackageSelection(dishId) {
  const state = readState();
  return normalizeSelections(state.lastPackageSelectionByDishId[String(normalizeId(dishId))]);
}

function reconcileMenu(categories) {
  const state = readState();
  const dishById = {};
  (Array.isArray(categories) ? categories : []).forEach(function (category) {
    (Array.isArray(category.dishes) ? category.dishes : []).forEach(function (dish) {
      dishById[Number(dish.id)] = dish;
    });
  });
  const next = state.items
    .filter(function (item) {
      return Boolean(dishById[item.id]);
    })
    .map(function (item) {
      const latest = dishById[item.id];
      return Object.assign(
        {},
        item,
        item.dishType === 'PACKAGE'
          ? { name: latest.name, imageUrl: latest.imageUrl }
          : {
              name: latest.name,
              price: latest.price,
              imageUrl: latest.imageUrl
            }
      );
    });
  writeState(next, state.lastPackageSelectionByDishId, state.lastPackageCartKeyByDishId);
  return getSummary();
}

function clearCart() {
  wx.removeStorageSync(STORAGE_KEY);
  return getSummary();
}

module.exports = {
  getSummary: getSummary,
  getQuantity: getQuantity,
  changeQuantity: changeQuantity,
  addPackage: addPackage,
  changePackageItemQuantity: changePackageItemQuantity,
  subtractLatestPackage: subtractLatestPackage,
  getLastPackageSelection: getLastPackageSelection,
  reconcileMenu: reconcileMenu,
  clearCart: clearCart
};
