# OCR 阶段二：后端骨架

本阶段只建立供应商无关的 OCR 后端边界，不接入真实 OCR 服务，不修改数据库，也不修改微信小程序。

## 接口

- 地址：`POST /api/ocr/recognize`
- 请求类型：`multipart/form-data`
- 图片字段：`image`
- 权限：仅 `MERCHANT`、`ADMIN`
- 支持格式：PNG、JPG、JPEG
- 大小上限：5 MB

后端会同时核验文件扩展名、请求 Content-Type 和图片文件签名。图片只在当前请求中读取，不保存为菜品图片，也不写入数据库。

## 默认配置

```text
OCR_ENABLED=false
OCR_PROVIDER=disabled
OCR_MAX_FILE_SIZE=5242880
OCR_REQUEST_INTERVAL_MILLIS=1500
```

功能默认关闭。仅进行本地联调时，可临时设置：

```text
OCR_ENABLED=true
OCR_PROVIDER=mock
```

`mock` 返回固定的示例文字块，用于后续开发商家端的“选择文字并填入字段”交互。它不代表真实识别结果，不能用于生产环境。

## 响应语义

- `200`：识别成功
- `400`：文件为空、格式错误或文件内容与类型不一致
- `401`：未登录
- `403`：顾客等无权角色访问
- `413`：图片超过大小限制
- `422`：未识别到文字
- `429`：请求过于频繁
- `503`：功能关闭、供应商未配置或供应商不可用
- `504`：供应商调用超时

成功响应的 `data.requestId` 与 OCR 业务错误的 `X-Request-Id` 响应头可用于后续定位问题。接口沿用项目统一的 `Result<T>` 返回结构。

## 后续接入真实供应商

真实 OCR 接入应新增 `OcrProvider` 实现，供应商密钥只能来自环境变量。不要在 Controller、前端或 Git 仓库中保存密钥，也不要让供应商实现直接修改菜品、分类或数据库数据。
