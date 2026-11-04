/** 工作台入口白名单：本机只保存顺序，不从存储读取名称或跳转地址。 */
const features = [
  ['dishes', '菜品管理', '菜', 'dish-icon', '新增、修改、上架和下架菜品', 'merchant-dishes'],
  [
    'categories',
    '分类管理',
    '类',
    'category-icon',
    '新增、修改、启用和停用分类',
    'merchant-categories'
  ],
  ['tables', '餐桌管理', '桌', 'table-icon', '新增、修改、启用和停用餐桌', 'merchant-tables'],
  ['orders', '订单管理', '单', 'order-icon', '接单、制作和完成订单', 'merchant-orders'],
  [
    'dashboard',
    '商家数据看板',
    '览',
    'order-icon',
    '近一日、一周、一月的销量与分类统计',
    'merchant-dashboard'
  ],
  [
    'report',
    '订单查询与导出',
    '查',
    'order-icon',
    '按条件查询订单，导出 Excel 明细',
    'merchant-order-report'
  ]
].map(function (row) {
  return {
    id: row[0],
    name: row[1],
    icon: row[2],
    color: row[3],
    description: row[4],
    url: '/pages/' + row[5] + '/index'
  };
});

// 取餐入口独立白名单：不显示餐桌管理，首要入口为订单处理。
function available(variant) {
  if(variant==='dining'){
    const config={
      orders:['堂食开台与账单','开台、查看加菜批次、退菜及餐后结账','/pages/merchant-dining/index'],
      dashboard:['堂食数据看板','区分已上菜份数、未结账金额与已收款','/pages/merchant-dining-report/index?section=analytics'],
      report:['堂食账单查询与导出','按用餐总账单查询，导出批次与菜品明细','/pages/merchant-dining-report/index?section=report']
    };
    return ['orders','tables','dishes','categories','dashboard','report'].map(id=>{
      const row=Object.assign({},features.find(f=>f.id===id));
      if(config[id]){row.name=config[id][0];row.description=config[id][1];row.url=config[id][2];}
      return row;
    }).concat([{id:'layout',name:'餐厅布局',icon:'图',color:'table-icon',description:'管理楼层、餐桌位置、墙体及楼梯示意',url:'/pages/merchant-layout/index'}]);
  }
  if (variant !== 'pickup') return features;
  const names = {
    orders: ['取餐订单', '按取餐号接单、制作与完成订单'],
    dashboard: ['取餐经营看板', '查看销售额、菜品销量与分类统计'],
    report: ['取餐订单查询与导出', '按条件查单与导出商品明细']
  };
  return ['orders','dishes','categories','dashboard','report'].map(id => {
    const row=Object.assign({},features.find(item=>item.id===id));
    if(names[id]) { row.name=names[id][0]; row.description=names[id][1]; }
    return row;
  });
}
function normalize(ids, variant) {
  const allowed = available(variant);
  const result = [];
  (Array.isArray(ids) ? ids : [])
    .concat(
      allowed.map(function (item) {
        return item.id;
      })
    )
    .forEach(function (id) {
      if (
        allowed.some(function (item) {
          return item.id === id;
        }) &&
        result.indexOf(id) < 0
      )
        result.push(id);
    });
  return result;
}
function rows(ids, variant) {
  const allowed = available(variant);
  return normalize(ids, variant).map(function (id) {
    return Object.assign(
      {},
      allowed.find(function (item) {
        return item.id === id;
      })
    );
  });
}
function key(userId, variant) {
  if (!Number.isSafeInteger(Number(userId)) || Number(userId) <= 0)
    throw new Error('无效的商家账号');
  const user=wx.getStorageSync('user') || {};
  return 'merchantWorkbenchOrder:v2:' + Number(userId) + ':restaurant:' + (user.restaurantId || 'unassigned') + (variant === 'pickup' ? ':pickup' : variant==='dining'?':dining':'');
}
function move(ids, id, index, variant) {
  const result = normalize(ids, variant);
  const from = result.indexOf(id);
  if (from < 0 || !Number.isFinite(index)) return result;
  result.splice(from, 1);
  result.splice(Math.max(0, Math.min(result.length, Math.round(index))), 0, id);
  return result;
}
module.exports = {
  normalize: normalize,
  rows: rows,
  move: move,
  read: function (userId, variant) {
    return rows(wx.getStorageSync(key(userId, variant)), variant);
  },
  save: function (userId, ids, variant) {
    wx.setStorageSync(key(userId, variant), normalize(ids, variant));
  }
};
