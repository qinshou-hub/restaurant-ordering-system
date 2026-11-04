# OCR 配置与人工测试指南

本指南用于在本机验证商家端菜品 OCR。OCR 图片由后端临时读取并发送到腾讯云；本项目不会保存识别图片，也不会自动保存菜品。腾讯云控制台网页登录不是 API 调用凭据，后端请求使用下列环境变量。

## 1. 先检查腾讯云配置

在腾讯云 OCR 控制台确认：

- “文字识别服务”开关已开启。
- “开通后付费”保持关闭。
- 资源包管理中存在 `通用印刷体识别` 的可用免费额度。

免费额度剩余为 0 时不要继续真实调用，也不要购买资源包或打开后付费。腾讯云额度与计费规则以[官方免费额度说明](https://cloud.tencent.com/document/product/866/35945)为准。

## 2. 配置后端环境变量

将以下变量配置到 Windows 用户环境变量或后端启动进程环境中。不要把真实密钥发给他人、截图或提交 Git：

```text
OCR_ENABLED=true
OCR_PROVIDER=tencent
OCR_TENCENT_REGION=ap-guangzhou
TENCENTCLOUD_SECRET_ID=<腾讯云 SecretId>
TENCENTCLOUD_SECRET_KEY=<腾讯云 SecretKey>
```

修改用户环境变量后，关闭旧 PowerShell/Codex 终端并重新打开，使新进程读取到变量。可用以下命令只检查是否存在，不会显示密钥值：

```powershell
foreach ($name in 'OCR_ENABLED','OCR_PROVIDER','OCR_TENCENT_REGION','TENCENTCLOUD_SECRET_ID','TENCENTCLOUD_SECRET_KEY') {
  $value = [Environment]::GetEnvironmentVariable($name, 'Process')
  if ([string]::IsNullOrWhiteSpace($value)) { "$name=missing" } else { "$name=present" }
}
```

## 3. 先检查网络，不消耗 OCR 调用

在普通 Windows PowerShell（不是 Codex 命令沙箱）运行：

```powershell
Resolve-DnsName ocr.tencentcloudapi.com
Test-NetConnection ocr.tencentcloudapi.com -Port 443
```

正常情况下 DNS 命令会解析出地址，`TcpTestSucceeded` 应为 `True`。失败表示当前机器/网络可能无法访问腾讯云 API；先排查 DNS、VPN/代理或网络策略，不要为了测试而打开后付费。OCR API 正式请求域名为 `ocr.tencentcloudapi.com`，见[腾讯云通用印刷体识别 API 文档](https://cloud.tencent.com/document/api/866/33526)。

## 4. 单次真实 provider 冒烟测试（不启动后端、不访问数据库）

该命令使用程序内存生成的“宫保鸡丁”测试图片，向腾讯云发起**一次**真实 OCR 请求：

```powershell
cd C:\Users\cmycy\Desktop\restaurant-ordering-system\backend
.\mvnw.cmd '-Docr.liveTest=true' '-Dtest=TencentOcrProviderLiveSmokeTest' test
```

成功时测试会显示识别到的文字块数量并以 `BUILD SUCCESS` 结束。该测试每执行一次都会发起一次云调用并消耗相应额度；不要反复运行。普通 `mvn test` 不会启用这个测试。

## 5. 小程序端手动验证

真实 OCR 已由用户人工验证通过；这次主要验收新的图片叠框交互。人工测试前仍请确认服务开关和免费额度，不需要为了本次界面验收重复运行独立 API 冒烟测试。

1. 以商家账号登录小程序，在菜品新增或编辑窗口的“图片识别录入”卡片点击“选择图片”或“添加菜品资料图片”。
2. 选择一张清晰、包含菜品名称和描述的 PNG/JPG/JPEG 图片并等待扫描动画结束。
3. 确认图片上方展示识别状态与文字块数量，状态不遮住原图；点选后的文字框为蓝色，再次点击同一框可取消选中（包括无坐标文字列表），不清除图片或已填入表单的内容。框内字体缩小且内容不会撑大识别区域，“已选文字”仍完整保留，长段落可以在预览框中滚动。点击“放大选字”后试用 +/- 缩放和拖动，再尝试填入名称、简述、详细描述；分类文字还应显示“匹配分类”操作。竖屏填入按钮为两列，横屏为三列（有匹配分类时为四列），放大界面的“完成”和填入按钮应始终可见。
4. 准备一张包含跨行段落及独立标题的图片，确认正文多行会合并到同一高亮区域，框内文字不再保留 OCR 的硬换行，而是在高亮区域内自然折行；将正文填入详细描述后，确认内容同样成为连续段落，不会出现“贵\n州”或“鸡\n丁”这类断词换行，标题/导航等独立文字仍为单独区域。英文单词跨行时应以空格连接。
5. 若有文字未显示高亮框，检查它是否出现在图片下方的无坐标备用列表，并仍可选择填入。
6. 确认已有字段不会被静默覆盖；识别结果可继续手工编辑，只有点击原有保存按钮才会保存菜品。
7. 点击“清除图片与识别结果”后确认图片和高亮框消失；用顾客账号确认不能使用 OCR；关闭 OCR 后确认手工新增/编辑仍然可用。

小程序端到端测试需要后端在运行。注意当前 `dev` Profile 的 Hibernate 设置可能自动更新本地数据库结构；如果不希望它触碰数据库，先不要启动应用，优先完成上面的独立 provider 冒烟测试。OCR 本身不需要数据库迁移。

## 6. 失败时怎么记录

- 记录 HTTP 状态、后端返回的 `requestId`、腾讯云 `errorCode`/`requestId`（如果存在）和时间。
- 不要复制 `SecretId`、`SecretKey`、Token、图片 Base64 或完整环境变量输出。
- `errorCode` 和腾讯云 `requestId` 都为空时，优先检查 DNS、HTTPS 出站连接、代理和命令执行环境的网络权限；单凭这一现象不能断定密钥错误。
- 在腾讯云数据报表查看 `GeneralBasicOCR` 调用数，确认失败请求是否计入用量。
- 不要自动重试。再次真实调用前先确认免费额度并明确决定是否消耗一次调用。

## 当前状态

腾讯云真实识别和此前的小程序识别链路已由用户人工确认通过。本次新增的原图文字框、扫描状态及填入操作仍待用户人工验收；通过前，不合并到 `main`、不创建 OCR 发布标签、不推送 OCR 功能。
