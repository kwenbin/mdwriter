# Markdown 读写助手

按原型图实现的 Android Markdown 编辑 / 阅读 / AI 协作 App。

- 语言：Kotlin
- UI：Jetpack Compose + Material 3（跟随系统深浅色）
- 架构：MVVM（ViewModel + StateFlow）+ Repository
- 存储：Room（分组 / 文档元数据 / AI 对话 / 历史版本）+ 内部存储（Markdown 正文）
- 渲染：Markwon（预览、导出 PDF 共用同一套渲染）
- AI：`AiClient` 接口 + `MockAiClient` 假数据，替换实现即可接真实 API

## 页面与实现

| 原型页面 | 实现位置 |
| --- | --- |
| 文件列表（Tab / 置顶 / 分组卡片 / 底部双按钮） | `ui/list/DocumentListScreen.kt` |
| 长按文件 → 勾选 + 移动 / 重命名 / 取消置顶 / 删除 | 同上，`SelectionBar` |
| 编辑器（行号、预览、语法工具栏、设置菜单、导出） | `ui/editor/EditorScreen.kt` |
| AI 面板（收起态 / 展开态 / 同步正文 / 历史版本提示） | 同上，`AiPanel` |
| AI 完整对话页 | `ui/chat/ChatScreen.kt` |
| 分组管理（全部 + 各分组计数） | `ui/groups/GroupScreen.kt` |
| 长按分组 → 重命名 / 删除 | 同上 |
| 设置页（AI 提供商 / 历史版本策略 / 皮肤 / 预览设置） | `ui/settings/SettingsScreen.kt` |
| 历史版本页（查看 / 恢复 / 删除） | `ui/versions/VersionsScreen.kt` |

## 目录

```
app/src/main/java/com/dsh/mdwriter/
  MdApp.kt                  Application，持有 db / repository / ai
  MainActivity.kt           入口（单 Activity + Compose）
  data/
    Entities.kt             GroupEntity / DocumentEntity / ChatMessageEntity / VersionEntity
    Daos.kt                 Room DAO
    AppDatabase.kt          Room 数据库
    DocumentRepository.kt   仓储层（元数据 + 文件读写 + 种子数据）
    FileStore.kt            内部存储：files/documents/<id>.md
    Exporter.kt             导出 md / pdf 到 Download
    AiRepository.kt         AiClient 接口 + Mock 实现
  ui/
    AppNav.kt               Navigation Compose 路由 + ViewModel 工厂
    Format.kt               日期 / 摘要格式化
    theme/Theme.kt          Material 3 配色（浅色 / 深色）
    components/MarkdownText.kt  Markwon 渲染（AndroidView 包 TextView）
    list/ editor/ groups/ chat/
```

## 数据怎么存

- Room：`groups`、`documents`（标题、分组、置顶、时间）、`chat_messages`、`document_versions`
- 正文：`/data/data/com.dsh.mdwriter/files/documents/<id>.md`，每次自动保存（700ms 防抖）并同步写文件
- 历史版本：退出编辑器时若内容有变化则留一版，最多 30 版
- 导出：Android 10+ 走 MediaStore 写 `Download/`（免权限）；9 及以下写公共 Download 目录

## 接真实 AI

改 `data/AiRepository.kt`：

```kotlin
class OpenAiClient(private val apiKey: String) : AiClient {
    override suspend fun chat(...) = /* 用 OkHttp / Ktor 调 /v1/chat/completions */
}
```

然后把 `MdApp.aiRepository` 换成 `AiRepository(OpenAiClient(key))`，UI 与仓储层不用动。

## 在这台手机上重新构建

```bash
cd /root/workspace/mdwriter
/opt/gradle-8.7/bin/gradle assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk
```

依赖与工具链（已在这台 arm64 手机上配好）：

- `/opt/android-sdk`：platform-34、build-tools 34/35、platform-tools
- `/opt/gradle-8.7`
- `/opt/amd64`：qemu 用的 amd64 glibc / libstdc++
- `gradle.properties` 里的 `android.aapt2FromMavenOverride=/opt/android-sdk/aapt2wrap/aapt2`
  —— Google 只发 x86_64 的 aapt2，这里用 qemu-x86_64 包装脚本顶替

## 设置项说明

- **AI 设置**：可增删提供商，类型支持 DeepSeek / OpenAI 兼容；地址、Key、模型可手填，「刷新」会请求 `{baseUrl}/models` 拉取模型列表供选择。当前对话仍走本地 Mock，接真实接口只需实现 `AiClient`。
- **历史版本**：默认每 5 分钟自动存一版（最低 5 分钟），默认最多保留 5 版，均可在设置里调整。
- **皮肤**：日间 / 夜间 / 跟随系统，立即生效并持久化。
- **Markdown 预览设置**：占位，后续提供字号、行距、代码高亮。

## 编辑器能力（1.4）

- 长按标题按钮选 H1~H6；长按斜体出现「斜体 / 删除线 / 待办」
- 有序、无序按钮可激活，回车自动续写 `2.`、`- `
- 表格：点按拖动选行列；长按进入可视化表格页，填完转 Markdown
- 代码：单击行内代码，长按代码块；预览渲染成带语言标题的卡片
- 分割线 `---`，预览按块渲染不会再被解析成 setext 标题
- 图片：行号栏显示图片图标，点它看大图（行号仍连续计数）
- AI：按行读写文档的 6 个工具（结构 / 读行 / 搜索 / 改行 / 插入 / 删除），修改需确认，应用前自动存版本
- 编辑器顶栏：返回 / 标题 / 历史版本 / 设置；AI 面板支持「思考」开关、消息复制、加入正文

## 已知限制

- AI 是本地 Mock（约 900ms 延迟的假回复），未接网络
- 预览与导出开启了 Markwon 的 SoftBreakAddsNewLine，编辑区的回车在预览里会真实换行
- 编辑器现在按宽度自动折行，行号只标在逻辑行首（续行留空）
- 图片：本地上传（content://）的图片可预览、可进 PDF；网络 http(s) 图片目前显示占位
- 未做 Compose 预览 / 真机截图验证（构建环境无法连接设备），首次安装后如有个别布局问题告诉我改
