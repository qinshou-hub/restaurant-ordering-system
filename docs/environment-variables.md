# 环境变量配置说明

本文档只说明变量用途，不应记录任何真实密码、JWT 密钥或微信 AppSecret。

## 配置文件与运行环境

后端配置分为：

- `application.yaml`：公共配置，默认 Profile 为 `dev`。
- `application-dev.yaml`：本地开发，允许模拟登录，Hibernate 可自动更新开发库。
- `application-prod.yaml`：试运营和生产，禁用模拟登录，Hibernate 只校验数据库结构。

本地开发可以不显式设置 `SPRING_PROFILES_ACTIVE`。试运营或生产必须设置：

```text
SPRING_PROFILES_ACTIVE=prod
```

不要通过修改 `application-prod.yaml` 写入现场凭据。

## 必需变量

| 变量 | 用途 | 安全要求 |
|---|---|---|
| `DB_URL` | MySQL JDBC 地址 | 生产环境不要包含账号或密码 |
| `DB_USERNAME` | 应用数据库账号 | 不要使用 MySQL `root` |
| `DB_PASSWORD` | 数据库密码 | 使用随机强密码，仅通过环境注入 |
| `JWT_SECRET` | JWT 签名密钥 | Base64 编码，解码后至少 32 字节 |
| `WECHAT_MINIAPP_APP_ID` | 微信小程序 AppID | 可公开识别，但仍统一由后端配置 |
| `WECHAT_MINIAPP_APP_SECRET` | 微信 AppSecret | 绝不能进入小程序或 Git |
| `DISH_IMAGE_UPLOAD_DIR` | 菜品图片持久化目录 | 使用项目外部绝对路径并纳入备份 |

生产 Profile 中以上变量没有开发默认值，缺少变量时应停止启动，而不是使用不安全的回退值。

## 可选变量

| 变量 | 默认值 | 用途 |
|---|---:|---|
| `SERVER_PORT` | `8080` | 后端 HTTP 监听端口 |
| `JWT_EXPIRATION` | `86400000` | JWT 有效期，单位毫秒 |
| `OCR_ENABLED` | `false` | OCR 功能开关；真实联调前显式开启 |
| `OCR_PROVIDER` | `disabled` | `disabled`、`mock` 或 `tencent` |
| `OCR_MAX_FILE_SIZE` | `5242880` | OCR 临时图片最大字节数 |
| `OCR_REQUEST_INTERVAL_MILLIS` | `1500` | 单账号 OCR 最小请求间隔 |
| `OCR_MAX_TEXT_BLOCKS` | `200` | 单次识别最多返回文字块数 |
| `OCR_MAX_TOTAL_TEXT_CHARACTERS` | `20000` | 单次识别最多返回文字字符数 |
| `OCR_TENCENT_REGION` | `ap-guangzhou` | 腾讯云 OCR 请求地域 |
| `TENCENTCLOUD_SECRET_ID` | 无 | 腾讯云 SecretId，仅后端进程读取 |
| `TENCENTCLOUD_SECRET_KEY` | 无 | 腾讯云 SecretKey，仅后端进程读取 |

真实腾讯云 OCR 的开通、计费保护和人工测试步骤见 [OCR 人工测试指南](ocr-manual-test.md)。不要把 SecretId/SecretKey 填入 `.env.example`、小程序或聊天记录。

## Windows PowerShell 临时配置

只在当前 PowerShell 窗口生效：

```powershell
$env:SPRING_PROFILES_ACTIVE = 'dev'
$env:DB_USERNAME = 'your-local-user'
$env:DB_PASSWORD = 'your-local-password'
$env:JWT_SECRET = 'your-base64-random-secret'
$env:WECHAT_MINIAPP_APP_ID = 'your-app-id'
$env:WECHAT_MINIAPP_APP_SECRET = 'your-app-secret'
$env:DISH_IMAGE_UPLOAD_DIR = 'C:\restaurant-data\uploads\dishes'
```

不要截图、复制或提交包含真实值的终端历史。不要把密码直接写入启动命令参数，因为命令行可能被进程列表或历史记录读取。

## JWT 密钥要求

`JWT_SECRET` 必须是 Base64 字符串，解码后至少 32 字节。开发、体验和生产环境应使用不同密钥。密钥一旦怀疑泄露，应立即更换；更换后原有 Token 会失效，这是预期行为。

## 数据库账号原则

应用运行账号只授予业务运行需要的权限。数据库迁移使用单独账号，应用账号不应拥有 `DROP`、`ALTER` 等结构修改权限。

## 提交前检查

在项目根目录运行：

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\check-secrets.ps1
```

脚本只报告可疑文件位置与规则名称，不输出疑似秘密的原文，也不会修改或删除文件。
