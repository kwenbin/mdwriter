package com.dsh.mdwriter.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.dsh.mdwriter.data.AiProvider
import com.dsh.mdwriter.data.FontScales
import com.dsh.mdwriter.data.ThemeMode
import com.dsh.mdwriter.ui.components.Fa
import com.dsh.mdwriter.ui.components.FaIcon
import com.dsh.mdwriter.ui.i18n.t
import com.dsh.mdwriter.ui.components.MarkdownBlocks
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    vm: SettingsViewModel,
    onBack: () -> Unit
) {
    var page by remember { mutableStateOf(0) }

    val theme by vm.theme.collectAsState()
    val interval by vm.versionInterval.collectAsState()
    val maxVersions by vm.maxVersions.collectAsState()
    val providers by vm.providers.collectAsState()
    val fetching by vm.fetching.collectAsState()
    val editorBg by vm.editorBackground.collectAsState()
    val activeProviderId by vm.activeProviderId.collectAsState()
    val autoApply by vm.autoApplyEdits.collectAsState()
    val imageTimestamp by vm.imageTimestamp.collectAsState()
    val fontIndex by vm.fontScaleIndex.collectAsState()
    val pdfPages by vm.pdfPages.collectAsState()
    val webEnabled by vm.webSearchEnabled.collectAsState()
    val webKey by vm.webSearchKey.collectAsState()
    val webCount by vm.webSearchCount.collectAsState()
    val imageGenOn by vm.imageGenEnabled.collectAsState()
    val imageGenKey by vm.imageGenKey.collectAsState()
    val language by vm.language.collectAsState()

    val darkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    var editingProvider by remember { mutableStateOf<AiProvider?>(null) }

    androidx.activity.compose.BackHandler(enabled = page != 0) { page = 0 }

    val themeLabel = when (theme) {
        ThemeMode.Light -> t("日间", "Light")
        ThemeMode.Dark -> t("夜间", "Dark")
        ThemeMode.System -> t("跟随系统", "System")
    }
    val languageLabel = when (language) {
        "zh" -> t("中文", "Chinese")
        "en" -> "English"
        else -> t("跟随系统", "System")
    }
    val fontLabel = when (fontIndex) {
        0 -> t("小", "Small")
        1 -> t("较小", "Compact")
        2 -> t("标准", "Standard")
        3 -> t("较大", "Large")
        else -> t("大", "Extra large")
    }

    when (page) {
        0 -> Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            SettingsTopBar(t("设置", "Settings"), onBack)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
            ) {
                Spacer(Modifier.height(4.dp))
                SettingsGroup {
                    SettingsRow(Fa.UserAstronaut, t("AI 协作", "AI"), t("${providers.size} 个提供商", "${providers.size} providers")) { page = 4 }
                    RowDivider()
                    SettingsRow(Fa.ClockRotateLeft, t("历史版本", "History"), t("每 $interval 分钟", "every $interval min")) { page = 5 }
                }
                SectionLabel(t("应用", "App"))
                SettingsGroup {
                    SettingsRow(Fa.Globe, t("语言", "Language"), languageLabel) { page = 1 }
                    RowDivider()
                    SettingsRow(Fa.Palette, t("外观", "Appearance"), themeLabel) { page = 2 }
                    RowDivider()
                    SettingsRow(Fa.Heading, t("字体大小", "Font size"), fontLabel) { page = 3 }
                    RowDivider()
                    SettingsRow(
                        Fa.Paperclip,
                        t("附件", "Attachments"),
                        t("PDF 前 $pdfPages 页", "PDF first $pdfPages pages")
                    ) { page = 7 }
                    RowDivider()
                    SettingsRow(
                        Fa.Globe,
                        t("网页搜索与抓取", "Web search & fetch"),
                        if (webEnabled) t("已开启 · 每次 $webCount 个", "On · $webCount per query")
                        else t("已关闭", "Off")
                    ) { page = 8 }
                    RowDivider()
                    SettingsRow(
                        Fa.Image,
                        t("图片生成与编辑", "Image generation"),
                        if (imageGenOn) t("已开启", "On") else t("已关闭", "Off")
                    ) { page = 9 }
                }
                SectionLabel(t("关于", "About"))
                SettingsGroup {
                    SettingsRow(Fa.Info, t("版本", "Version"), appVersion()) { page = 6 }
                }
                Spacer(Modifier.height(40.dp))
            }
        }

        1 -> SubPage(t("语言", "Language"), { page = 0 }) {
            SettingsCard(title = t("界面与回答语言", "Interface & reply language"), icon = Fa.Globe) {
                Text(
                    t("界面文案与 AI 回答都会跟随这里的设置", "Both the interface and AI replies follow this setting"),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeChip(t("中文", "Chinese"), language == "zh") { vm.setLanguage("zh") }
                    ThemeChip("English", language == "en") { vm.setLanguage("en") }
                    ThemeChip(t("跟随系统", "System"), language == "system") { vm.setLanguage("system") }
                }
            }
        }

        2 -> SubPage(t("外观", "Appearance"), { page = 0 }) {
            SettingsCard(title = t("皮肤", "Theme"), icon = Fa.Palette) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeChip(t("日间", "Light"), theme == ThemeMode.Light) { vm.setTheme(ThemeMode.Light) }
                    ThemeChip(t("夜间", "Dark"), theme == ThemeMode.Dark) { vm.setTheme(ThemeMode.Dark) }
                    ThemeChip(t("跟随系统", "System"), theme == ThemeMode.System) { vm.setTheme(ThemeMode.System) }
                }
            }
            SettingsCard(title = t("编辑器背景", "Editor background"), icon = Fa.Palette) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    BgOption(
                        label = t("默认", "Default"),
                        color = MaterialTheme.colorScheme.surface,
                        selected = editorBg == "default"
                    ) { vm.setEditorBackground("default") }
                    BgOption(
                        label = t("护眼", "Warm"),
                        color = if (darkTheme) Color(0xFF1D1913) else Color(0xFFFCF4E4),
                        selected = editorBg == "warm"
                    ) { vm.setEditorBackground("warm") }
                    BgOption(
                        label = t("淡绿", "Green"),
                        color = if (darkTheme) Color(0xFF101A14) else Color(0xFFEAF2EC),
                        selected = editorBg == "green"
                    ) { vm.setEditorBackground("green") }
                }
            }
            SettingsCard(title = t("导出", "Export"), icon = Fa.Download) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(t("导出长图带时间戳", "Timestamp on long image"), fontSize = 13.sp)
                        Text(
                            t("图片底部显示生成时间", "Show capture time at the bottom"),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = imageTimestamp, onCheckedChange = vm::setImageTimestamp)
                }
            }
        }

        3 -> SubPage(t("字体大小", "Font size"), { page = 0 }) {
            SettingsCard(title = t("预览", "Preview"), icon = Fa.Heading) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(12.dp)) {
                        MarkdownBlocks(markdown = SAMPLE_PREVIEW)
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    t("预览文字大小", "Preview text size"),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }
                }
            }
            SettingsCard(title = t("字号", "Size"), icon = Fa.Heading) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("A", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Slider(
                        value = fontIndex.toFloat(),
                        onValueChange = { vm.setFontScaleIndex(it.roundToInt()) },
                        valueRange = 0f..(FontScales.size - 1).toFloat(),
                        steps = FontScales.size - 2,
                        modifier = Modifier.weight(1f)
                    )
                    Text("A", fontSize = 20.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(
                    t("拖动后上方预览会一起变化（五档联动），块级公式也跟随缩放，当前「较小」为原始大小", "Drag the slider — the preview above updates (5 steps); block formulas scale too, \"Compact\" is the original size"),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        9 -> SubPage(t("图片生成与编辑", "Image generation"), { page = 0 }) {
            SettingsCard(title = t("MiniMax-H3-Image", "MiniMax-H3-Image"), icon = Fa.Image) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(t("启用图片生成与编辑", "Enable image generation"), fontSize = 13.sp)
                        Text(
                            t("开启后输入框会出现「生图」按钮，模型也能调用生图工具",
                                "Shows a Generate button and lets the model create images"),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = imageGenOn, onCheckedChange = vm::setImageGenEnabled)
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = imageGenKey,
                    onValueChange = vm::setImageGenKey,
                    singleLine = true,
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    label = { Text(t("MiniMax API Key", "MiniMax API Key")) },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    t(
                        "接口：https://api.minimax.cn/v1/images/generations 与 /v1/images/edits，按生成张数计费。",
                        "Endpoints: api.minimax.cn/v1/images/generations and /v1/images/edits, billed per image."
                    ),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        8 -> SubPage(t("网页搜索与抓取", "Web search & fetch"), { page = 0 }) {
            SettingsCard(title = t("联网工具", "Web tools"), icon = Fa.Globe) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(t("启用 web_search / web_fetch", "Enable web_search / web_fetch"), fontSize = 13.sp)
                        Text(
                            t("开启后模型可以联网搜索并读取网页", "Let the model search and read web pages"),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = webEnabled, onCheckedChange = vm::setWebSearchEnabled)
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = webKey,
                    onValueChange = vm::setWebSearchKey,
                    singleLine = true,
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    label = { Text(t("DeepSeek API Key", "DeepSeek API Key")) },
                    placeholder = { Text(t("留空则复用 DeepSeek 提供商的 Key", "Empty = reuse the DeepSeek provider key")) },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    t(
                        "调用 https://api.deepseek.com/v1/tools/search 与 /v1/tools/fetch，按请求次数计费。",
                        "Calls api.deepseek.com/v1/tools/search and /v1/tools/fetch, billed per request."
                    ),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            SettingsCard(title = t("搜索条数", "Result count"), icon = Fa.Search) {
                StepperRow(
                    title = t("每轮最多返回", "Max results per turn"),
                    valueText = t("$webCount 个", "$webCount"),
                    minusEnabled = webCount > 1,
                    onMinus = { vm.setWebSearchCount(webCount - 1) },
                    onPlus = { vm.setWebSearchCount(webCount + 1) }
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    t("多次搜索共享这个上限；默认 10，最大 50", "Shared across searches; default 10, max 50"),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        7 -> SubPage(t("附件", "Attachments"), { page = 0 }) {
            SettingsCard(title = t("PDF 转图", "PDF rendering"), icon = Fa.Paperclip) {
                StepperRow(
                    title = t("转成图片的页数", "Pages to render"),
                    valueText = t("$pdfPages 页", "$pdfPages pages"),
                    minusEnabled = pdfPages > 1,
                    onMinus = { vm.setPdfPages(pdfPages - 1) },
                    onPlus = { vm.setPdfPages(pdfPages + 1) }
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    t(
                        "PDF 会渲染前 $pdfPages 页成图片发给模型，页数越多越耗 token；文件本身不会上传。",
                        "The first $pdfPages pages of a PDF are rendered and sent as images; more pages cost more tokens. The file itself is never uploaded."
                    ),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        4 -> SubPage(t("AI 协作", "AI"), { page = 0 }) {
            SettingsCard(title = t("提供商", "Providers"), icon = Fa.UserAstronaut) {
                Text(
                    t("对话使用列表里标为「使用中」的提供商；文档通过按行工具读写，不占请求前缀。", "Chats use the provider marked \"In use\"; the note is read/written by line tools, not injected into the prompt."),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                providers.forEachIndexed { index, provider ->
                    if (index > 0) RowDivider()
                    ProviderRow(
                        provider = provider,
                        active = provider.id == activeProviderId,
                        onSelect = { vm.setActiveProvider(provider.id) },
                        onEdit = { editingProvider = provider },
                        onDelete = { vm.deleteProvider(provider.id) }
                    )
                }
                if (providers.isEmpty()) {
                    Text(
                        t("还没有提供商，添加一个 DeepSeek 或 OpenAI 兼容服务", "No provider yet — add a DeepSeek or OpenAI-compatible service"),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 6.dp)
                    )
                }
                RowDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { editingProvider = AiProvider() }
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FaIcon(Fa.CirclePlus, null, size = 13.dp, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text(t("添加提供商", "Add provider"), fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
                }
            }
            SettingsCard(title = t("修改确认", "Confirm edits"), icon = Fa.Check) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(t("AI 修改直接生效", "Apply AI edits directly"), fontSize = 13.sp)
                        Text(
                            t("关闭后每次读写都需要你确认", "Off: every write waits for your confirmation"),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = autoApply, onCheckedChange = vm::setAutoApplyEdits)
                }
            }
        }

        5 -> SubPage(t("历史版本", "Version history"), { page = 0 }) {
            SettingsCard(title = t("保存策略", "Save policy"), icon = Fa.ClockRotateLeft) {
                StepperRow(
                    title = t("保存间隔", "Interval"),
                    valueText = t("$interval 分钟", "$interval min"),
                    minusEnabled = interval > 5,
                    onMinus = { vm.setVersionInterval(interval - 1) },
                    onPlus = { vm.setVersionInterval(interval + 1) }
                )
                RowDivider()
                StepperRow(
                    title = t("最多保存", "Keep at most"),
                    valueText = t("$maxVersions 个", "$maxVersions"),
                    minusEnabled = maxVersions > 1,
                    onMinus = { vm.setMaxVersions(maxVersions - 1) },
                    onPlus = { vm.setMaxVersions(maxVersions + 1) }
                )
            }
        }

        else -> SubPage(t("关于", "About"), { page = 0 }) {
            SettingsCard(title = t("Md助手", "Md助手"), icon = Fa.Info) {
                Text(t("版本 ${appVersion()}", "Version ${appVersion()}"), fontSize = 13.sp)
                Spacer(Modifier.height(6.dp))
                Text(
                    t("本地优先的 Markdown 写作工具：Room + 内部存储，AI 按行读写，长图/HTML/PDF 导出。", "Local-first Markdown writer: Room + internal storage, line-based AI editing, image/HTML/PDF export."),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    editingProvider?.let { provider ->
        ProviderEditorDialog(
            initial = provider,
            fetching = fetching,
            onDismiss = { editingProvider = null },
            onSave = {
                vm.saveProvider(it)
                editingProvider = null
            },
            onFetchModels = { url, key, callback -> vm.fetchModels(url, key, callback) }
        )
    }
}

@Composable
private fun SettingsTopBar(title: String, onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .size(38.dp)
                .clickable(onClick = onBack)
        ) {
            Box(contentAlignment = Alignment.Center) {
                FaIcon(Fa.ArrowLeft, "返回", size = 15.dp)
            }
        }
        Text(
            title,
            modifier = Modifier.weight(1f),
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.size(38.dp))
    }
}

@Composable
private fun SubPage(
    title: String,
    onBack: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        SettingsTopBar(title, onBack)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            content = content
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        modifier = Modifier.padding(start = 4.dp, top = 18.dp, bottom = 8.dp),
        fontSize = 12.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun SettingsGroup(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(horizontal = 14.dp), content = content)
    }
}

@Composable
private fun SettingsRow(
    icon: String,
    title: String,
    value: String = "",
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FaIcon(icon, null, size = 15.dp, tint = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.width(14.dp))
        Text(title, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.weight(1f))
        if (value.isNotBlank()) {
            Text(
                value,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(6.dp))
        }
        FaIcon(
            Fa.ChevronRight,
            null,
            size = 11.dp,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun RowDivider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
}

@Composable
private fun appVersion(): String {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: ""
    }
}

@Composable
private fun SettingsCard(
    title: String,
    icon: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(bottom = 14.dp)) {
        Row(
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FaIcon(icon, null, size = 11.dp, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(6.dp))
            Text(
                title,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), content = content)
        }
    }
}

@Composable
private fun BgOption(
    label: String,
    color: Color,
    selected: Boolean,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(color)
                .border(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outline,
                    shape = RoundedCornerShape(12.dp)
                )
                .clickable(onClick = onClick)
        )
        Spacer(Modifier.height(6.dp))
        Text(
            label,
            fontSize = 11.sp,
            color = if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ProviderRow(
    provider: AiProvider,
    active: Boolean,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    var confirmDelete by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .border(
                    1.5.dp,
                    if (active) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outline,
                    CircleShape
                )
                .clickable(onClick = onSelect),
            contentAlignment = Alignment.Center
        ) {
            if (active) {
                Box(
                    Modifier
                        .size(10.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape)
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                provider.name.ifBlank { t("未命名提供商", "Untitled provider") },
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                "${if (provider.type == "deepseek") "DeepSeek" else "OpenAI 兼容"} · ${provider.model.ifBlank { "未选模型" }}",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (active) {
            Text(
                t("使用中", "In use"),
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(end = 4.dp)
            )
        }
        IconButton(onClick = { confirmDelete = true }) {
            FaIcon(
                Fa.TrashCan,
                "删除",
                size = 14.dp,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(t("删除提供商", "Delete provider")) },
            text = { Text(t("确定删除「${provider.name.ifBlank { "未命名" }}」吗？", "Delete \"${provider.name.ifBlank { "untitled" }}\"?")) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete()
                }) { Text(t("删除", "Delete")) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(t("取消", "Cancel")) }
            }
        )
    }
}

@Composable
private fun StepperRow(
    title: String,
    valueText: String,
    minusEnabled: Boolean,
    onMinus: () -> Unit,
    onPlus: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 14.sp)
            Text(
                valueText,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        StepperButton("−", enabled = minusEnabled, onClick = onMinus)
        Spacer(Modifier.width(8.dp))
        StepperButton(glyph = Fa.Plus, onClick = onPlus)
    }
}

@Composable
private fun StepperButton(
    glyph: String = "",
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .size(30.dp)
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (glyph.isEmpty()) {
                Text(
                    "−",
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                FaIcon(
                    glyph,
                    size = 11.dp,
                    tint = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.outline
                )
            }
        }
    }
}

@Composable
private fun ThemeChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ProviderEditorDialog(
    initial: AiProvider,
    fetching: Boolean,
    onDismiss: () -> Unit,
    onSave: (AiProvider) -> Unit,
    onFetchModels: (String, String, (List<String>?, String?) -> Unit) -> Unit
) {
    val untitledText = t("未命名", "Untitled")
    val fetchFailedText = t("拉取失败", "Failed to fetch")

    var name by remember { mutableStateOf(initial.name) }
    var type by remember { mutableStateOf(initial.type) }
    var baseUrl by remember { mutableStateOf(initial.baseUrl) }
    var apiKey by remember { mutableStateOf(initial.apiKey) }
    var model by remember { mutableStateOf(initial.model) }
    var fetchedModels by remember { mutableStateOf<List<String>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
        ) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) { Text(t("取消", "Cancel")) }
                    Text(
                        if (initial.name.isBlank()) t("添加提供商", "Add provider") else t("编辑提供商", "Edit provider"),
                        modifier = Modifier.weight(1f),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center
                    )
                    TextButton(onClick = {
                        onSave(
                            initial.copy(
                                name = name.ifBlank { untitledText },
                                type = type,
                                baseUrl = baseUrl.trim(),
                                apiKey = apiKey.trim(),
                                model = model.trim()
                            )
                        )
                    }) { Text(t("确认", "Confirm")) }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(t("名称", "Name")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))

                    Text(t("类型", "Type"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeChip("DeepSeek", type == "deepseek") {
                            type = "deepseek"
                            if (baseUrl.isBlank()) baseUrl = "https://api.deepseek.com/v1"
                            if (model.isBlank()) model = "deepseek-chat"
                        }
                        ThemeChip(t("OpenAI 兼容", "OpenAI compatible"), type == "openai") {
                            type = "openai"
                            if (baseUrl.isBlank()) baseUrl = "https://api.openai.com/v1"
                        }
                    }
                    Spacer(Modifier.height(12.dp))

                    OutlinedTextField(
                        value = baseUrl,
                        onValueChange = { baseUrl = it },
                        label = { Text(t("接口地址", "Base URL")) },
                        placeholder = { Text("https://api.deepseek.com/v1") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))

                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        label = { Text("API Key") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = model,
                            onValueChange = { model = it },
                            label = { Text(t("模型", "Model")) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        TextButton(
                            enabled = !fetching,
                            onClick = {
                                error = null
                                onFetchModels(baseUrl, apiKey) { list, err ->
                                    if (list != null) {
                                        fetchedModels = list
                                        if (model.isBlank() && list.isNotEmpty()) model = list.first()
                                    } else {
                                        error = err ?: fetchFailedText
                                    }
                                }
                            }
                        ) {
                            Text(if (fetching) t("拉取中…", "Loading…") else t("刷新", "Refresh"), fontSize = 12.sp)
                        }
                    }

                    if (error != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(error!!, fontSize = 11.sp, color = MaterialTheme.colorScheme.error)
                    }

                    if (fetchedModels.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            t("可用模型（点选）", "Available models (tap to pick)"),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(4.dp))
                        Column(
                            Modifier
                                .heightIn(max = 180.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            fetchedModels.forEach { id ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { model = id }
                                        .padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(id, fontSize = 13.sp, modifier = Modifier.weight(1f))
                                    if (model == id) {
                                        FaIcon(
                                            Fa.Check,
                                            t("已选", "Selected"),
                                            size = 12.dp,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}


private val SAMPLE_PREVIEW = """
# 一级标题

## 二级标题

正文示例：拖动滑块，上面所有内容会一起变大或变小。

${'$'}${'$'}E = mc^2${'$'}${'$'}

${'$'}${'$'}\int_0^1 x^2 dx = \frac{1}{3}${'$'}${'$'}

| 表头 | 表头 |
| --- | --- |
| 内容 | 内容 |
""".trimIndent()
