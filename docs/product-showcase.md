# 成品详细展示

<p>
  <a href="../README.md">← 返回项目首页</a>
</p>

本文档用于集中展示餐厅扫码点餐系统的主要页面、完整操作流程和交互效果。截图按顾客端与商家端分组，便于在简历、项目介绍或演示过程中快速了解成品。

> 页面截图来自本地演示环境，使用测试账号和演示数据，不代表真实商家或真实订单。
> 菜品 OCR 是新增的可选录入能力，尚未包含在当前截图中；人工测试前请勿将它描述为已完成真机验收。配置与测试说明见 [OCR 人工测试指南](ocr-manual-test.md)。

## 顾客端

### 1. 菜单与分类导航

展示重点：

- 所有分类菜品在同一页面连续滚动展示。
- 左侧分类栏可定位对应分类，并随右侧滚动同步高亮。
- 分类名称支持中英文等宽限制与商家自定义换行。
- 普通菜品可直接加减数量，套餐通过“选套餐”进入配置。

| 菜单首页 | 分类定位与购物车 |
|---|---|
| <img src="images/showcase/customer-menu.png" alt="顾客菜单首页" width="320"> | <img src="images/showcase/customer-category-cart.png" alt="分类定位与购物车" width="320"> |

### 2. 菜品详情与图片展示

展示重点：

- 菜品封面、多图轮播和全屏图片预览。
- 菜品简介与详细描述分层展示。
- 详情页与菜单页共享购物车数量，可直接增加或移出购物车。

| 菜品详情 | 图片预览 |
|---|---|
| <img src="images/showcase/customer-dish-detail.png" alt="菜品详情" width="320"> | <img src="images/showcase/customer-gallery.png" alt="全屏图片预览" width="320"> |

### 3. 套餐选择

展示重点：

- 单选分组使用勾选模式，多份选择分组使用加减数量模式。
- 默认选择最低价组合，相同最低价时选择排序最前的选项。
- 选项按网格展示，实时计算套餐总价并展示已选菜品图片。

| 单人套餐 | 多人套餐 |
|---|---|
| <img src="images/showcase/customer-package-single.png" alt="单人套餐选择" width="320"> | <img src="images/showcase/customer-package-multiple.png" alt="多人套餐选择" width="320"> |

### 4. 确认订单与订单记录

展示重点：

- 支持桌号点餐和到店取餐，并根据餐厅设置限制可选模式。
- 套餐名称、分组、选项数量和价格清晰展示。
- 提交请求使用唯一编号防止双击和网络重试造成重复订单。

| 确认订单 | 我的订单 |
|---|---|
| <img src="images/showcase/customer-confirm-order.png" alt="确认订单" width="320"> | <img src="images/showcase/customer-orders.png" alt="我的订单" width="320"> |

## 商家端

### 5. 商家工作台

展示重点：

- 统一进入订单、餐桌、分类、菜品和餐厅设置。
- 根据 MERCHANT 或 ADMIN 角色控制管理接口访问权限。

| 商家工作台 | 餐厅设置 |
|---|---|
| <img src="images/showcase/merchant-home.png" alt="商家工作台" width="320"> | <img src="images/showcase/merchant-settings.png" alt="餐厅设置" width="320"> |

### 6. 分类与菜品管理

展示重点：

- 分类支持新增、修改、启停和带动画的拖动排序。
- 菜品使用双列紧凑布局，支持筛选、上下架和完整信息编辑。
- 菜品支持多图片上传、删除、排序及封面设置。

| 分类管理 | 菜品管理 |
|---|---|
| <img src="images/showcase/merchant-categories.png" alt="分类管理" width="320"> | <img src="images/showcase/merchant-dishes.png" alt="菜品管理" width="320"> |

### 7. 套餐配置

展示重点：

- 套餐分组和选项可新增、删除、启停及拖动排序。
- 菜品选项支持网格化批量选择。
- 可配置必选数量和单项加价，保存前执行完整性校验。

| 套餐基础配置 | 批量选择菜品 |
|---|---|
| <img src="images/showcase/merchant-package-config.png" alt="套餐基础配置" width="320"> | <img src="images/showcase/merchant-package-picker.png" alt="批量选择菜品" width="320"> |

### 8. 订单与餐桌管理

展示重点：

- 商家可按状态查看订单并执行接单、制作、完成和取消。
- 支持餐桌新增、修改、启停和扫码桌号校验。

| 订单管理 | 餐桌管理 |
|---|---|
| <img src="images/showcase/merchant-orders.png" alt="商家订单管理" width="320"> | <img src="images/showcase/merchant-tables.png" alt="餐桌管理" width="320"> |

## 截图整理规范

- 优先使用真机或微信开发者工具的纯小程序画面，不包含控制台报错和无关桌面区域。
- 所有截图使用测试账号和演示数据，避免出现 Token、手机号、微信号、数据库信息或本地绝对路径。
- 同组截图尽量保持相同尺寸和比例，建议使用 PNG 格式。
- 图片统一存放于 `docs/images/showcase/`，使用小写英文和连字符命名。
