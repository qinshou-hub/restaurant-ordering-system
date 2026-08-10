const STORAGE_KEY =
  'restaurantSharedCart';

function normalizeId(value) {
  const id = Number(value);

  return !isNaN(id) && id > 0
    ? id
    : null;
}

function normalizeQuantity(value) {
  const quantity = Math.floor(
    Number(value) || 0
  );

  return Math.max(0, quantity);
}

function normalizeItem(item) {
  const source = item || {};
  const id = normalizeId(
    source.id !== undefined
      ? source.id
      : source.dishId
  );
  const quantity = normalizeQuantity(
    source.quantity
  );

  if (!id || quantity <= 0) {
    return null;
  }

  return {
    id: id,
    name: String(source.name || ''),
    price: Number(source.price) || 0,
    imageUrl: String(
      source.imageUrl || ''
    ),
    quantity: quantity
  };
}

function readItems() {
  const stored = wx.getStorageSync(
    STORAGE_KEY
  );
  const source =
    stored && Array.isArray(stored.items)
      ? stored.items
      : [];

  return source
    .map(normalizeItem)
    .filter(function (item) {
      return item !== null;
    });
}

function writeItems(items) {
  const normalized = items
    .map(normalizeItem)
    .filter(function (item) {
      return item !== null;
    });

  if (normalized.length <= 0) {
    wx.removeStorageSync(STORAGE_KEY);
    return [];
  }

  wx.setStorageSync(STORAGE_KEY, {
    items: normalized,
    updateTime: Date.now()
  });

  return normalized;
}

function getSummary() {
  const items = readItems();
  let totalCount = 0;
  let totalPrice = 0;

  const summaryItems = items.map(
    function (item) {
      const subtotal =
        item.price * item.quantity;

      totalCount += item.quantity;
      totalPrice += subtotal;

      return Object.assign({}, item, {
        subtotal: subtotal.toFixed(2)
      });
    }
  );

  return {
    items: summaryItems,
    totalCount: totalCount,
    totalPrice: totalPrice.toFixed(2)
  };
}

function getQuantity(dishId) {
  const id = normalizeId(dishId);
  const item = readItems().find(
    function (current) {
      return current.id === id;
    }
  );

  return item ? item.quantity : 0;
}

function changeQuantity(dish, delta) {
  const source = dish || {};
  const id = normalizeId(
    source.id !== undefined
      ? source.id
      : source.dishId
  );

  if (!id) {
    throw new Error('菜品ID无效');
  }

  const items = readItems();
  const index = items.findIndex(
    function (item) {
      return item.id === id;
    }
  );
  const oldQuantity =
    index >= 0 ? items[index].quantity : 0;
  const quantity = Math.max(
    0,
    oldQuantity + Number(delta || 0)
  );

  if (quantity <= 0) {
    if (index >= 0) {
      items.splice(index, 1);
    }
  } else {
    const next = {
      id: id,
      name: String(source.name || ''),
      price: Number(source.price) || 0,
      imageUrl: String(
        source.imageUrl || ''
      ),
      quantity: quantity
    };

    if (index >= 0) {
      items[index] = next;
    } else {
      items.push(next);
    }
  }

  writeItems(items);
  return getSummary();
}

/**
 * 用最新顾客菜单校准购物车。
 *
 * 已下架或分类停用的菜品不会出现在菜单中，因此会从购物车移除；
 * 仍可见菜品使用后端最新名称、价格和封面。
 */
function reconcileMenu(categories) {
  const current = readItems();
  const quantityById = {};

  current.forEach(function (item) {
    quantityById[item.id] = item.quantity;
  });

  const next = [];

  (Array.isArray(categories)
    ? categories
    : []
  ).forEach(function (category) {
    const dishes =
      category &&
      Array.isArray(category.dishes)
        ? category.dishes
        : [];

    dishes.forEach(function (dish) {
      const id = normalizeId(
        dish.id !== undefined
          ? dish.id
          : dish.dishId
      );
      const quantity =
        id ? quantityById[id] : 0;

      if (quantity > 0) {
        next.push({
          id: id,
          name: dish.name,
          price: dish.price,
          imageUrl: dish.imageUrl,
          quantity: quantity
        });
      }
    });
  });

  writeItems(next);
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
  reconcileMenu: reconcileMenu,
  clearCart: clearCart
};
