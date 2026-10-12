# OCR 阶段六：安全与回归验收

## 本阶段范围

- 不调用真实 OCR，不启动会连接开发数据库的 Spring Boot 应用。
- 通过本地单元测试覆盖权限、文件校验、关闭状态、mock provider、异常映射和限流。
- 对供应商响应设置文字块数量和总字符数上限，避免异常响应过大。
- 云端连通性与小程序真机验收由用户后续手动执行，未完成前不将该功能发布到 `main`。

## 自动化验收

从 `backend` 目录运行下列命令。它只选取 OCR 单元测试，不运行会启动 Spring Boot、连接数据库的 `BackendApplicationTests`，也不启用真实云冒烟测试：

```powershell
.\mvnw.cmd '-Dtest=OcrControllerAccessTest,OcrImageValidatorTest,OcrRecognitionServiceTest,OcrRequestRateLimiterTest,TencentOcrProviderTest,TencentOcrProviderBoundsTest' test
```

覆盖项目：

- 未登录 `401`、顾客 `403`，商家与管理员的 mock 识别成功。
- OCR 默认关闭、mock 返回、未知 provider、空识别结果和 provider 超时。
- 空文件、伪造图片签名、超大图片、文字块数量或总字符过多。
- 每账号限流以及失败重试不延长限流窗口。
- 腾讯云凭据缺失时 fail-closed，不触发供应商调用。
- 同段落跨行文字合并、分段隔离和原图坐标包围框计算。

本轮自动化回归结果：23 个测试通过，0 失败、0 错误、0 跳过，`BUILD SUCCESS`。测试只编译并执行所选 OCR 测试类，不启动 Spring Boot 应用或访问数据库。小程序 OCR 相关 JavaScript 语法检查通过，仓库敏感信息扫描通过。本次跨行合并调整已重新执行 OCR 回归测试。

## 尚待人工验收

以下内容不能由纯单元测试替代：

- 当前机器是否能解析并连接腾讯云 OCR HTTPS 接口。
- 腾讯云密钥/服务权限与真实识别结果。
- Apifox 或小程序新增/编辑菜品的完整交互、真机显示和错误提示。
- 菜品其余功能及订单流程的回归。

人工测试步骤和安全注意事项见 [OCR 人工测试指南](ocr-manual-test.md)。手动验收通过后，才进入合并、打标签和推送 `main` 的发布动作。数据库迁移不属于 OCR 首版范围。
