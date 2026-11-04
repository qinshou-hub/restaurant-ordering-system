# 餐厅扫码点餐系统

一个基于 Spring Boot、MySQL 和微信原生小程序开发的餐厅扫码点餐项目，覆盖顾客点餐、套餐选择、订单流转以及商家经营管理等场景。

> 当前仓库用于源码展示和本地开发。打开 GitHub 仓库链接只能查看代码，不能直接在线使用小程序；正式体验还需要部署后端、配置 HTTPS 域名，并通过微信小程序平台完成相应配置与发布。

## 主要功能

<p align="right">
  <a href="docs/product-showcase.md"><strong>详细展示文档 →</strong></a>
</p>

### 顾客端

- 微信登录与开发环境模拟登录
- 扫码识别餐桌，支持桌号点餐和到店取餐
- 分类导航、连续滚动菜单和菜品详情
- 顾客专属“买过”分类、购买次数与最近订单再来一单，按当前价格确认回填购物车，详见[规则与验收](docs/bought-reorder.md)
- 多图片展示、购物车与订单确认
- 单人/多人套餐选择，支持单选和多份组合
- 订单提交、订单列表和历史订单快照展示
- 客户端请求编号与后端唯一约束共同防止重复下单

### 商家端

- 商家工作台和基于角色的接口权限控制
- 订单组合查询与 Excel 导出：按创建日期、状态、订单ID及用餐方式筛选，详见[口径与人工验收](docs/order-query-export.md)
- 商家数据看板：最近24小时、7天、30天的菜品与分类销量、销售额汇总，详见[统计口径与验收](docs/merchant-dashboard.md)
- 分类新增、修改、启停、拖动排序
- 菜品新增、修改、上下架和多图片管理
- 可选菜品 OCR 文字识别，商家可手动选择识别结果填入菜品表单
- 套餐分组、选项、加价和选择数量配置
- 餐桌管理、餐厅点餐模式设置
- 订单查询及接单、制作、完成、取消等状态流转

### 后端安全与数据可信

- Spring Security + JWT 身份认证
- CUSTOMER、MERCHANT、ADMIN 角色权限隔离
- 管理员用户授权与管理操作审计，详见[启用及验收说明](docs/management-audit.md)
- DTO/VO 与 Entity 分离，统一业务响应和异常处理
- 下单时重新读取数据库价格与状态，不信任前端金额
- 保存菜品、套餐选项和价格快照
- 事务下单及基于 `(user_id, client_request_id)` 的订单幂等
- 密码、JWT 密钥和微信 AppSecret 仅通过环境变量注入

OCR 默认关闭，使用腾讯云服务时仅允许商家登录后调用；平台管理员不参与商家经营。密钥只配置在后端环境变量中。详细配置和不产生意外付费的人工测试步骤见[OCR 人工测试指南](docs/ocr-manual-test.md)。

## 技术栈

- 后端：Java 21、Spring Boot 4.1、Spring MVC、Spring Data JPA、Spring Security、JWT
- 数据库：MySQL、Hibernate ORM
- 小程序：微信原生小程序、JavaScript、WXML、WXSS、JSON
- 构建与版本管理：Maven、Git
- 接口与数据验证：Apifox、DBeaver、微信开发者工具

## 项目结构

```text
restaurant-ordering-system/
├─ backend/       Spring Boot 后端服务
├─ miniapp/       微信原生小程序（顾客端与商家端页面）
├─ database/      已实施功能对应的增量数据库迁移脚本
├─ docs/          环境变量及项目说明
├─ scripts/       提交前安全检查等辅助脚本
└─ .env.example   环境变量示例（不包含真实密钥）
```

## 本地运行要求

- JDK 21
- MySQL 8 或更高版本
- 微信开发者工具
- Maven（也可以使用项目内的 Maven Wrapper）

## 后端启动

1. 准备名为 `restaurant_ordering` 的本地开发数据库，并完成所需表结构和增量迁移。
2. 参考 [.env.example](.env.example) 和 [环境变量说明](docs/environment-variables.md) 配置本机环境变量。
3. 在 `backend` 目录启动后端：

```powershell
cd backend
.\mvnw.cmd spring-boot:run
```

开发环境默认监听 `http://127.0.0.1:8080`。生产或试运营环境必须显式启用 `prod` Profile，且不能依赖开发环境默认值。

> `database/` 当前保存的是各项功能的增量迁移脚本，不是从空数据库开始的一键建库脚本。执行任何迁移前都应核对现场表结构并备份数据库；不要直接在生产数据库中试运行脚本。

## 小程序启动

1. 使用微信开发者工具导入 `miniapp` 目录。
2. 根据运行环境检查 `miniapp/config.js`：
   - 开发者工具通常访问 `127.0.0.1:8080`；
   - 真机调试需要将地址改为电脑当前局域网 IPv4 地址；
   - 手机与电脑必须处于可互通的同一网络。
3. 本地开发可使用模拟登录；体验版和正式版必须配置真实微信登录、HTTPS 业务域名和线上后端地址。

## 数据库迁移

增量脚本应按功能开发顺序核对和执行：

1. `database/dish-detail-gallery.sql`
2. `database/dish-package.sql`
3. `database/dish-package-multi-quantity.sql`
4. `database/category-sort-order.sql`
5. `database/order-idempotency.sql`

脚本可能已经在现有开发库执行过。再次执行前必须先通过 `SHOW COLUMNS`、`SHOW INDEX` 或 `SHOW CREATE TABLE` 核验，避免重复添加字段或约束。

## 敏感配置

以下内容不得提交到 Git：

- 数据库用户名和密码
- JWT Secret
- 微信小程序 AppSecret
- Token、私钥和证书
- 数据库备份、运行日志及用户上传图片

提交前可以在项目根目录运行只读检查：

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\check-secrets.ps1
```

该脚本只报告可疑文件位置和规则名称，不会修改文件，也不会输出疑似秘密的原文。

## 当前状态

新桌号点餐、开台入桌、多次加菜与线下统一结账见[堂食升级说明](docs/dining-v2.md)。真实支付、退款冲正和出单打印机尚未接入；旧订单不自动合并或送厨。

楼层、餐桌平面图与布局编辑见[餐厅布局说明](docs/dining-layout.md)：店长／经理编辑草稿并发布，前台／服务员查看发布版，保留原有桌台列表及账单操作。正式部署前执行新增表脚本 `database/dining-layout.sql`。

多餐厅隔离、平台分配账号和经营模式的升级步骤见[多餐厅说明](docs/multi-restaurant.md)。已有数据库必须先备份并人工迁移，再启动新版后端；旧商家需要管理员分配所属餐厅。新堂食加菜与餐后结账流程不在这一阶段内。

本次代码整理、安全修复、测试结果与后续建议见[代码审查记录](docs/code-review-2026-10-12.md)。本地模拟支付仅在开发环境允许，真实在线支付尚未接入。

项目核心点餐流程、套餐配置、商家管理和订单幂等已经完成，当前主要用于继续完善本地演示、测试与试运营准备。仓库尚未提供完整的自动化部署方案和从零建库脚本。

## 许可证

当前项目尚未添加开源许可证。在明确选择许可证前，代码默认不授予他人复制、修改或分发的许可。
