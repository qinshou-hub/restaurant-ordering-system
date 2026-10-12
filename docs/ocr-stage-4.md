# OCR 阶段四：腾讯云真实识别 provider

后端已增加腾讯云 OCR 通用印刷体识别适配器。该接口支持菜单等场景，返回文字行和置信度。小程序仍只调用项目自己的 `/api/ocr/recognize`，云凭据仅由后端读取。

## 默认状态

```text
OCR_ENABLED=false
OCR_PROVIDER=disabled
```

未显式打开功能时不会调用腾讯云。使用真实识别前，需要在本机后端进程环境变量中配置：

```text
OCR_ENABLED=true
OCR_PROVIDER=tencent
OCR_TENCENT_REGION=ap-guangzhou
TENCENTCLOUD_SECRET_ID=你的腾讯云 SecretId
TENCENTCLOUD_SECRET_KEY=你的腾讯云 SecretKey
```

不要把真实凭据写入 `.env.example`、代码、前端配置或 Git。`OCR_PROVIDER=tencent` 但凭据缺失时，接口返回 503，不会切换到 mock。`OCR_PROVIDER=mock` 仍用于无云调用的界面联调。

## 图片数据流与费用

选择 `tencent` 后，商家上传的临时图片会由本项目后端通过 HTTPS 发送至腾讯云 OCR；图片不会被本项目保存。识别文字会返回到小程序供商家手动选择填入。腾讯云当前计费说明列有每月 1,000 次共享免费调用额度，但额度耗尽后可能按后付费计费，且部分错误调用也可能计费。启用真实 provider 前，应在腾讯云控制台核对账号计费设置与剩余额度。

此阶段代码仍保持默认关闭；真实云调用需要明确配置 `OCR_ENABLED=true`、选择 `tencent` 并提供凭据。
