# Md助手 — Android Markdown 编辑器

一款本地优先的 Android Markdown 写作工具：文件/分组管理、带行号的编辑器、实时预览、多格式导出，以及可读写文档、联网搜索、看图、生图的 AI 助手。

- 版本：2.8.8（versionCode 62）
- 语言：Kotlin
- UI：Jetpack Compose + Material 3（日间 / 夜间 / 跟随系统）
- 架构：MVVM（ViewModel + StateFlow）+ Repository
- 存储：Room v9（迁移链 1→2 … 8→9 完整保留）+ 应用内部存储（Markdown 正文、附件图片、生成图片）
- 渲染：Markwon + 自绘块级渲染（表格、代码高亮、列表、引用、块级公式用 JLatexMath）
- 最低 SDK 24 / target 34 / compileSdk 34
- 构建：AGP 8.5.2、Kotlin 1.9.24、Gradle 8.7、KSP

## 功能概览

### 文档与分组
- 文件列表：大标题 + 文档数、搜索、打开本地文件、设置、分组药丸（彩色小方块）、置顶分区、分组卡片、FAB 新建
- 搜索标题与正文，实时过滤；搜索状态按返回键只退出搜索
- 多选：全选、移动分组、重命名、置顶/取消置顶、删除；系统返回键退出多选
- 相对时间（刚刚 / X 分钟前 / 昨天 / 日期）；只有标题或正文真的变化时才刷新更新时间
- 分组管理：新建、改名、20 色标签、删除（组内文档回默认分组）；删除当前选中的分组后自动回到「全部」
- 删除文档时级联清理：历史版本、AI 会话、思考内容、聊天图片都一并删除

### 编辑器
- 行号栏（图片行显示图片图标，数字继续计数）、行号缓存防闪烁
- 编辑器内容顶部滚动元信息：最后更新时间 · 行数 · 字数 · 分组，随正文滚动
- 顶部栏：返回、物理居中标题（过长省略）、历史版本、预览、更多菜单（新建 / 打开 / 设置 / 导出 / 版本）
- 输入光标在编辑器内时，右下角出现半透明玻璃胶囊：撤销 / 重做（工具栏操作也计入历史，700ms 合并连续输入，最多 120 步）
- 点空白处即可聚焦输入（输入框最小高度铺满编辑区）
- 键盘弹出时自动滚动，最后一行不被工具栏遮挡
- 工具栏：标题 H1–H6、加粗、格式（斜体 / 删除线 / 待办 / 完成）、引用、图片、有序 / 无序列表、分割线、表格（短按选行列，长按可视化表格编辑）、代码（长按代码块）、链接、AI
- 标题 / 格式菜单为页面内浮层：再次点同一按钮可收起，打开时不收起键盘
- 列表模式下回车自动续写 `1.` / `- `
- 图片：内容区图片可点开，同一文档所有图片可左右滑动查看，支持双指缩放、双击复位、下载

### 预览与导出
- 纯预览页：顶部返回 / 标题 / 分享 / 更多，元信息一行，正文渲染；文件名和内容一级标题不再重复
- 继续支持 日 / 夜 主题下的代码块语言标题、表格、公式、列表、引用
- 导出（保存到 Download 或分享）：
  - HTML：带样式网页，图片内嵌 base64，公式转 PNG
  - PDF：按块排版
  - Markdown：原始语法 `.md`
  - TXT：内容与 `.md` 完全一致，只换扩展名
  - 长图：1080px 宽，跟随主题配色（日间纯白底、夜间深色底），图片圆角，可选底部时间戳；内容少时保底高度，超长等比缩小
- 分享预览页：长图预览 + 保存 / 分享（系统分享面板）

### AI 助手
- 在设置里添加 OpenAI 兼容提供商（默认 DeepSeek）：接口地址、Key、模型、拉取模型列表；选择使用中的提供商；关闭「AI 修改直接生效」后每次修改需确认
- 半屏 / 全屏 AI 对话；输入框「AI」单击开合半屏、长按进全屏；全屏右上角可搜索本会话聊天记录（命中高亮、点击跳转到该消息）
- 流式输出：等待首个 token 时蓝点呼吸；开启思考时自动展开思考窗口（限高滚动、上下渐隐、可全高展开），思考结束收起
- 思考内容与工具调用折叠为一条摘要：`已完成 · 思考 · N 次工具调用 · 用时 Xs`，展开可查看思考、每条工具及其返回结果（如生成图片 id、尺寸、revised_prompt）
- 用量显示在每条 AI 回复左下角：`上下文 xxx tokens · 缓存命中 xxx`，随消息持久化
- 用户消息气泡长按：复制 / 添加到输入框；AI 消息：复制 / 加入正文
- 输入框胶囊：思考、搜索、生图（比例⎮分辨率），开启生图时前两个缩短为「思考」「搜索」；生图设置从底部弹出半屏面板
- 横屏时编辑区与 AI 面板左右分屏
- 中英文界面（设置里可选 中文 / English / 跟随系统），日期、统计、默认名称、欢迎语均跟随语言

### AI 工具
| 分类 | 工具 |
| --- | --- |
| 文档 | `get_document_info`、`read_lines`、`search_text`、`replace_lines`、`insert_lines`、`delete_lines`、`rename_document` |
| 图片与历史 | `read_image`、`read_history`、`search_history` |
| 联网 | `web_search`、`web_fetch`（需在设置里开启，且输入框「搜索」打开） |
| 生图 | `images_generations`、`images_edits`（需在设置里开启并填 Key） |

- 图片不上传 base64 进历史：消息里只存 id/名称/尺寸描述，模型调 `read_image` 按需取图
- 每次工具调用都会留下痕迹：进行中「正在读取第 3–5 行…」，完成后变为「阅读第 3–5 行 ✓」并可折叠查看返回
- 联网搜索结果、生成图片、生成时实际使用的 `revised_prompt` 都随消息入库

### 附件
- 图片：多选相册（最多 9 张）、拍照、压缩后存内部存储
- PDF：`PdfRenderer` 把前 N 页（设置里可调 1–10，默认 3）转成图片发给模型
- Excel：`.xlsx`（zip + XML 自行解析，零依赖）、`.xls`（jxl）、`.csv/.tsv`、文本/代码类；最多 12000 字符，超出截断并提示
- 其它格式（zip、docx 等）选择时直接提示不支持
- 气泡内的文件卡片按格式显示不同图标/颜色，点开可看提取文本或 PDF/图片页

### 联网搜索（DeepSeek）
- 设置 → 网页搜索与抓取：开关、DeepSeek Key（可留空自动复用 DeepSeek 提供商的 Key）、每轮最多返回条数（1–50，默认 10，多次搜索共享上限）
- 接口：`POST https://api.deepseek.com/v1/tools/search`、`/v1/tools/fetch`
- 思考折叠中显示「搜索到 N 个网页 / 已浏览 N 个页面」；已浏览页面可点开列表进入应用内浏览器
- AI 回复下方「N 个网页」胶囊 → 搜索结果面板（站点图标、日期、标题、摘要、序号），点结果在应用内网页页打开，右上角可用系统浏览器打开

### 图片生成与编辑（MiniMax-H3-Image）
- 设置 → 图片生成与编辑：开关、MiniMax Key、接口说明
- 接口：`POST https://api.minimax.cn/v1/images/generations`、`/v1/images/edits`
- 输入框「生图」设置：比例（auto/21:9/16:9/5:4/4:3/3:2/1:1/2:3/3:4/4:5/9:16）、分辨率 1K/2K/4K、数量 1–10、Prompt 增强开关；**参数持久化记住上次**
- 当前参数会随用户消息末尾以隐藏文本告知模型；工具调用时默认沿用
- 关闭 Prompt 增强（默认）时，客户端会自动把 `auto` 比例降级为 `1:1`（接口要求）
- 生成中显示云雾状蓝色渐变动效占位（生成中 / 润色中 / 修改中）；完成后图片直接显示在 AI 回复中，可点击放大、左右滑动、下载；每张图下方有可展开的长按可复制的「使用的 Prompt」
- 图片下载与保存在 IO 线程执行；生成的图片存内部存储并分配唯一 id，后续 `images_edits` 通过 id 引用

### 其它
- 设置为主菜单 + 子页面（语言、外观、字体大小、附件、网页搜索与抓取、图片生成与编辑、AI 协作、历史版本、关于）；系统返回键在子页回到设置主页
- 字体大小五档联动（0.85×–1.25×），预览、正文、AI 对话、公式一起缩放
- 编辑器背景三档（默认/护眼/淡绿）；版本保存间隔与保留数量可调
- 导出长图跟随日/夜模式

## 构建

```bash
cd mdwriter
gradle assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk
```

或本仓库开发时的环境（arm64 Ubuntu proot）：

```bash
/opt/gradle-8.7/bin/gradle assembleDebug
```

- 需要 JDK 17、Android SDK（platform 34、build-tools 34+）
- 依赖：Compose BOM 2024.06.00、Room 2.6.1、Navigation Compose 2.7.7、Markwon 4.6.2、jlatexmath-android 0.2.0、jxl 2.6.12
- 手机环境 `gradle.properties` 使用 `android.aapt2FromMavenOverride` 指向 qemu 包装的 aapt2

## 目录结构

```
app/src/main/java/com/dsh/mdwriter/
  MdApp.kt / MainActivity.kt
  data/
    Entities.kt / Daos.kt / AppDatabase.kt (v9，含 1→9 全部迁移)
    DocumentRepository.kt / FileStore.kt
    Exporter.kt / HtmlExporter.kt / ImageExporter.kt / TextExporter.kt
    AttachmentParser.kt / ImageLoader.kt
    SettingsRepository.kt / AiRepository.kt / WebToolsClient.kt / MiniMaxImageClient.kt
    MarkdownBlocks.kt / MarkdownRenderer.kt
    ai/ AiAgent.kt / OpenAiCompletionClient.kt / AiModels.kt / TextDocument.kt
  ui/
    AppNav.kt / Format.kt
    theme/Theme.kt（无涟漪 Indication）
    components/ MarkdownText.kt / ImageViewerDialog.kt / Fa.kt / FontScale.kt / GroupPalette.kt
    i18n/Localization.kt
    list/ editor/ groups/ settings/ versions/ chat/
```

## 数据存储

- Room 表：`groups`、`documents`、`chat_messages`、`document_versions`、`message_reasoning` 等
- `chat_messages` 逐步增加：附件路径、附件描述、用量、附件展示 JSON、联网结果 JSON、工具痕迹 JSON
- 正文与图片：`files/documents/<id>.md`、`files/chat/<docId>/`（聊天图片、PDF 页、生成图片）
- 自动保存 700ms 防抖；内容未变化不刷新 `updatedAt`、不重复写文件
- 历史版本在 AI 修改前 / 定时保存；可恢复、删除

## 密钥与隐私

- 所有 API Key 只保存在 App 的 SharedPreferences 中（设置页输入框为密码样式）
- 仓库中**不包含任何密钥**；`apitest/` 里的测试脚本从环境变量读取 `DEEPSEEK_API_KEY` / `QWEN_API_KEY`
- 请求仅在启用相应功能时发往用户配置的服务地址；文档正文与附件默认不上传，只有模型通过工具读取或用户发送附件时才进入请求

## 已知限制

- 无设备级自动化测试；构建通过后靠真机验证
- PDF 只渲染设置的前 N 页，不解析加密/损坏 PDF
- Excel 最多读 500 行、截断至 12000 字符；不支持 `.docx`、`.zip` 等
- 图片生成单次最多 10 张（MiniMax 接口限制）；编辑最多 16 张参考图
- 生成/编辑接口最长等待 600s，失败会重试并可能重复计费（客户端不自动重试）
- 联网搜索条数是整轮上限
- 长图超过 12000px 会整体等比缩小
- 未适配平板多栏；横屏仅编辑器与 AI 左右分屏

