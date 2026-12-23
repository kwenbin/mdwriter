package com.dsh.mdwriter.ui.editor

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.dsh.mdwriter.data.ChatMessageEntity
import com.dsh.mdwriter.ui.components.Fa
import com.dsh.mdwriter.ui.components.FaIcon
import com.dsh.mdwriter.ui.components.LocalFontScale
import com.dsh.mdwriter.ui.i18n.t
import com.dsh.mdwriter.ui.components.MarkdownBlocks
import com.dsh.mdwriter.ui.components.MarkdownText
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * DeepSeek 风格的 AI 对话面板：半屏 / 全屏共用。
 */
@Composable
fun AiChatPanel(
    messages: List<ChatMessageEntity>,
    streaming: Boolean,
    streamText: String,
    streamReasoning: String,
    streamReasoningSeconds: Int,
    reasoningMap: Map<Long, com.dsh.mdwriter.data.ReasoningEntity>,
    status: String?,
    webHits: List<com.dsh.mdwriter.data.WebHit>,
    webFetched: Int,
    smartSearch: Boolean,
    smartSearchAvailable: Boolean,
    onToggleSmartSearch: () -> Unit,
    toolEvents: List<com.dsh.mdwriter.data.ai.ToolEvent>,
    imageGenEnabled: Boolean = false,
    genRatio: String = "auto",
    genArea: String = "2K",
    genCount: Int = 1,
    genEnhance: Boolean = false,
    onSaveGenOptions: (String, String, Int, Boolean) -> Unit = { _, _, _, _ -> },
    onFillInput: (String) -> Unit,
    onInputFocusChanged: (Boolean) -> Unit = {},
    jumpToMessageId: Long? = null,
    onJumpHandled: () -> Unit = {},
    cacheInfo: String?,
    pendingEdit: PendingEdit?,
    input: String,
    thinkingEnabled: Boolean,
    attachments: List<PendingAttachment>,
    onInputChange: (String) -> Unit,
    onSend: () -> Unit,
    onToggleThinking: (Boolean) -> Unit,
    onApplyEdit: () -> Unit,
    onDiscardEdit: () -> Unit,
    onInsertToBody: (String) -> Unit,
    onPickCamera: () -> Unit,
    onPickGallery: () -> Unit,
    onPickFile: () -> Unit,
    onRemoveAttachment: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val fontScale = LocalFontScale.current
    val typing = WindowInsets.ime.getBottom(density) > 0

    // 从搜索页跳转到某条消息
    LaunchedEffect(jumpToMessageId) {
        val id = jumpToMessageId ?: return@LaunchedEffect
        val reversed = messages.asReversed()
        val index = reversed.indexOfFirst { it.id == id }
        if (index >= 0) {
            val offset = if (streaming) 1 else 0
            listState.animateScrollToItem(index + offset)
        }
        onJumpHandled()
    }

    // 反向列表：index 0 是最新的内容，天然贴在输入框上方
    val atBottom by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex == 0 &&
                listState.firstVisibleItemScrollOffset < 10
        }
    }
    // 发送 / 收到新消息：回到最新
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.scrollToItem(0)
    }
    // 开始流式（蓝点出现）：确保占位在可视范围
    LaunchedEffect(streaming) {
        if (streaming) {
            listState.scrollToItem(0)
        }
    }
    // 键盘弹起：列表被压缩后重新贴底
    LaunchedEffect(typing) {
        if (typing && messages.isNotEmpty()) {
            delay(120)
            listState.scrollToItem(0)
        }
    }

    var showSheet by remember { mutableStateOf(false) }
    var viewerPath by remember { mutableStateOf<String?>(null) }
    var filePreview by remember { mutableStateOf<com.dsh.mdwriter.ui.chat.AttachUi?>(null) }
    var pdfPreview by remember { mutableStateOf<com.dsh.mdwriter.ui.chat.AttachUi?>(null) }
    var pagerPaths by remember { mutableStateOf<List<String>>(emptyList()) }
    var pagerIndex by remember { mutableStateOf(0) }
    var webSheet by remember { mutableStateOf<List<com.dsh.mdwriter.ui.chat.WebResultUi>>(emptyList()) }
    var webSheetFetched by remember { mutableStateOf(0) }
    var pagesSheet by remember { mutableStateOf<List<String>>(emptyList()) }
    var showGenDialog by remember { mutableStateOf(false) }
    var browserUrl by remember { mutableStateOf<String?>(null) }
    var browserTitle by remember { mutableStateOf("") }

    // 搜索面板打开时，返回键先收起面板
    androidx.activity.compose.BackHandler(enabled = webSheet.isNotEmpty()) {
        webSheet = emptyList()
    }
    val liveToolEvents = remember(toolEvents) {
        toolEvents.map {
            com.dsh.mdwriter.ui.chat.ToolEventUi(it.name, it.detail, it.status)
        }
    }
    val liveWebResults = remember(webHits) {
        webHits.map {
            com.dsh.mdwriter.ui.chat.WebResultUi(
                title = it.title,
                url = it.url,
                snippet = it.snippet,
                site = it.siteName.orEmpty(),
                icon = it.siteIcon.orEmpty(),
                date = it.date.orEmpty()
            )
        }
    }

    // 会话里所有图片（含旧消息的单图），用于左右滑动查看
    val allImages = remember(messages) {
        messages.flatMap { message ->
            val list = com.dsh.mdwriter.ui.chat.parseAttachments(message.attachmentsJson)
                .filter { it.kind == "image" && it.path != null }
                .mapNotNull { it.path }
            if (list.isEmpty() && message.imagePath != null) listOf(message.imagePath) else list
        }
    }
    val savedPrefix = t("已保存到", "Saved to")
    val saveFailedText = t("保存失败", "Save failed")

    Column(modifier = modifier.fillMaxWidth()) {
        // 状态 / 缓存提示
        // 消息区
        Box(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(
                state = listState,
                reverseLayout = true,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp)
            ) {
                if (streaming) {
                    item(key = "streaming") {
                        StreamingItem(
                            content = streamText,
                            reasoning = streamReasoning,
                            seconds = streamReasoningSeconds,
                            webResults = liveWebResults,
                            fetched = webFetched,
                            toolEvents = liveToolEvents
                        )
                    }
                }

                items(messages.asReversed(), key = { it.id }) { message ->
                    val stored = reasoningMap[message.id]
                    ChatItem(
                        message = message,
                        reasoning = stored?.reasoning.orEmpty(),
                        reasoningSeconds = stored?.seconds ?: 0,
                        onInsert = onInsertToBody,
                        onFillInput = onFillInput,
                        onOpenPages = { pagesSheet = it },
                        onImageClick = { path ->
                            pagerPaths = allImages
                            pagerIndex = allImages.indexOf(path).coerceAtLeast(0)
                        },
                        attachments = attachmentsOf(message),
                        onFileClick = { filePreview = it },
                        onPdfClick = { pdfPreview = it },
                        webResults = com.dsh.mdwriter.ui.chat.parseWebResults(message.webJson),
                        onWebClick = { list, fetchedCount ->
                            webSheet = list
                            webSheetFetched = fetchedCount
                        }
                    )
                }

                if (messages.isEmpty() && !streaming) {
                    item(key = "empty") {
                        val englishUi = com.dsh.mdwriter.ui.i18n.LocalIsEnglish.current
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 24.dp, bottom = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            FaIcon(
                                Fa.UserAstronaut,
                                null,
                                size = 30.dp,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                remember(englishUi) {
                                    val greetings = listOf(
                                        "欢迎回来，随时开始吧。",
                                        "你好，想创作点什么？",
                                        "你好，我能帮你什么忙吗？",
                                        "今天想写点什么？",
                                        "开始新的想法吧。"
                                    )
                                    val english = listOf(
                                        "Welcome back. Ready when you are.",
                                        "Hi, what shall we make?",
                                        "Hello, how can I help?",
                                        "What are we writing today?",
                                        "Let's start something new."
                                    )
                                    if (englishUi) english.random() else greetings.random()
                                },
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = !atBottom && messages.isNotEmpty(),
                enter = fadeIn(animationSpec = tween(150)),
                exit = fadeOut(animationSpec = tween(120)),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shadowElevation = 3.dp,
                    modifier = Modifier.clickable {
                        scope.launch { listState.animateScrollToItem(0) }
                    }
                ) {
                    Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) {
                        FaIcon(
                            Fa.ArrowDown,
                            t("回到底部", "Back to bottom"),
                            size = 12.dp,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = pendingEdit != null,
            enter = expandVertically(animationSpec = tween(180)) + fadeIn(animationSpec = tween(150)),
            exit = shrinkVertically(animationSpec = tween(150)) + fadeOut(animationSpec = tween(100))
        ) {
            pendingEdit?.let { edit ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FaIcon(
                                Fa.PenToSquare,
                                null,
                                size = 12.dp,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                t("AI 修改建议", "AI suggestion"),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = onDiscardEdit) { Text(t("放弃", "Discard"), fontSize = 12.sp) }
                            TextButton(onClick = onApplyEdit) { Text(t("应用", "Apply"), fontSize = 12.sp) }
                        }
                        Text(
                            edit.summary,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (edit.preview.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                edit.preview,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 6
                            )
                        }
                    }
                }
            }
        }

        // 输入卡片
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Column(Modifier.padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 6.dp)) {
                if (attachments.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        attachments.forEachIndexed { index, attachment ->
                            AttachmentChip(attachment) { onRemoveAttachment(index) }
                        }
                    }
                }

                var localInput by remember(input) { mutableStateOf(input) }
                BasicTextField(
                    value = localInput,
                    onValueChange = {
                        localInput = it
                        onInputChange(it)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { onInputFocusChanged(it.isFocused) },
                    textStyle = TextStyle(
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    minLines = 1,
                    maxLines = 4,
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    decorationBox = { innerTextField ->
                        Box {
                            if (localInput.isEmpty()) {
                                Text(
                                    t("发消息…", "Message…"),
                                    fontSize = 15.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            innerTextField()
                        }
                    }
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.height(32.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ThinkingPill(
                        enabled = thinkingEnabled,
                        short = imageGenEnabled,
                        onToggle = onToggleThinking
                    )
                    Spacer(Modifier.width(6.dp))
                    SmartSearchPill(
                        enabled = smartSearch && smartSearchAvailable,
                        available = smartSearchAvailable,
                        short = imageGenEnabled,
                        onToggle = onToggleSmartSearch
                    )
                    if (imageGenEnabled) {
                        Spacer(Modifier.width(6.dp))
                        GenImagePill(
                            label = "$genRatio⎮$genArea",
                            onClick = { showGenDialog = true }
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    IconCircle(
                        glyph = Fa.Plus,
                        tint = MaterialTheme.colorScheme.onSurface,
                        background = MaterialTheme.colorScheme.surfaceVariant
                    ) { showSheet = true }
                    Spacer(Modifier.width(10.dp))
                    IconCircle(
                        glyph = Fa.ArrowUp,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        background = MaterialTheme.colorScheme.primary
                    ) { onSend() }
                }
            }
        }

    }

    if (webSheet.isNotEmpty()) {
        com.dsh.mdwriter.ui.chat.WebResultsSheet(
            results = webSheet,
            fetched = webSheetFetched,
            onDismiss = { webSheet = emptyList() },
            onOpen = { item ->
                browserUrl = item.url
                browserTitle = item.title.ifBlank { item.site }
            }
        )
    }

    androidx.activity.compose.BackHandler(enabled = pagesSheet.isNotEmpty()) {
        pagesSheet = emptyList()
    }

    if (pagesSheet.isNotEmpty()) {
        com.dsh.mdwriter.ui.chat.WebResultsSheet(
            results = pagesSheet.map { url ->
                com.dsh.mdwriter.ui.chat.WebResultUi(
                    title = url,
                    url = url,
                    snippet = "",
                    site = runCatching { java.net.URI(url).host?.removePrefix("www.") }
                        .getOrNull().orEmpty(),
                    icon = "",
                    date = ""
                )
            },
            fetched = pagesSheet.size,
            onDismiss = { pagesSheet = emptyList() },
            onOpen = { item ->
                browserUrl = item.url
                browserTitle = item.site.ifBlank { item.url }
            }
        )
    }

    browserUrl?.let { url ->
        com.dsh.mdwriter.ui.chat.WebBrowserPage(
            url = url,
            title = browserTitle,
            onClose = { browserUrl = null }
        )
    }

    if (showGenDialog) {
        GenImageDialog(
            initialRatio = genRatio,
            initialArea = genArea,
            initialCount = genCount,
            initialEnhance = genEnhance,
            onDismiss = { showGenDialog = false },
            onConfirm = { ratio, area, count, enhance ->
                showGenDialog = false
                onSaveGenOptions(ratio, area, count, enhance)
            }
        )
    }

    filePreview?.let { attach ->
        com.dsh.mdwriter.ui.chat.FileTextPreviewPage(
            attach = attach,
            onDismiss = { filePreview = null }
        )
    }

    pdfPreview?.let { attach ->
        com.dsh.mdwriter.ui.chat.ImagePagerPage(
            paths = attach.pages,
            title = attach.name,
            onDismiss = { pdfPreview = null },
            onDownload = { page ->
                val path = attach.pages.getOrNull(page)
                if (path != null) {
                    scope.launch {
                        val saved = withContext(kotlinx.coroutines.Dispatchers.IO) {
                            runCatching {
                                com.dsh.mdwriter.data.Exporter.saveImageBytes(
                                    context,
                                    "pdf_page_${System.currentTimeMillis()}",
                                    java.io.File(path).readBytes()
                                )
                            }.getOrNull()
                        }
                        Toast.makeText(
                            context,
                            saved?.let { "$savedPrefix $it" } ?: saveFailedText,
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        )
    }

    if (pagerPaths.isNotEmpty()) {
        com.dsh.mdwriter.ui.chat.ImagePagerPage(
            paths = pagerPaths,
            startIndex = pagerIndex,
            onDismiss = { pagerPaths = emptyList() },
            onDownload = { page ->
                val path = pagerPaths.getOrNull(page)
                if (path != null) {
                    scope.launch {
                        val saved = withContext(kotlinx.coroutines.Dispatchers.IO) {
                            runCatching {
                                com.dsh.mdwriter.data.Exporter.saveImageBytes(
                                    context,
                                    "image_${System.currentTimeMillis()}",
                                    java.io.File(path).readBytes()
                                )
                            }.getOrNull()
                        }
                        Toast.makeText(
                            context,
                            saved?.let { "$savedPrefix $it" } ?: saveFailedText,
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        )
    }

    viewerPath?.let { path ->
        var viewerBitmap by remember(path) {
            mutableStateOf<android.graphics.Bitmap?>(null)
        }
        LaunchedEffect(path) {
            viewerBitmap = withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { android.graphics.BitmapFactory.decodeFile(path) }.getOrNull()
            }
        }
        com.dsh.mdwriter.ui.components.ImageViewerDialog(
            bitmap = viewerBitmap,
            onDismiss = { viewerPath = null },
            onDownload = {
                scope.launch {
                    val saved = withContext(kotlinx.coroutines.Dispatchers.IO) {
                        runCatching {
                            com.dsh.mdwriter.data.Exporter.saveImageBytes(
                                context,
                                "image_${System.currentTimeMillis()}",
                                java.io.File(path).readBytes()
                            )
                        }.getOrNull()
                    }
                    Toast.makeText(
                        context,
                        saved?.let { "$savedPrefix $it" } ?: saveFailedText,
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        )
    }

    if (showSheet) {
        AttachmentSheet(
            onDismiss = { showSheet = false },
            onCamera = {
                showSheet = false
                onPickCamera()
            },
            onGallery = {
                showSheet = false
                onPickGallery()
            },
            onFile = {
                showSheet = false
                onPickFile()
            }
        )
    }
}

private fun attachmentsOf(message: ChatMessageEntity): List<com.dsh.mdwriter.ui.chat.AttachUi> {
    val list = com.dsh.mdwriter.ui.chat.parseAttachments(message.attachmentsJson)
    if (list.isNotEmpty()) return list
    val legacy = message.imagePath ?: return emptyList()
    return listOf(
        com.dsh.mdwriter.ui.chat.AttachUi(
            kind = "image",
            name = "图片",
            path = legacy
        )
    )
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun ChatItem(
    message: ChatMessageEntity,
    reasoning: String,
    reasoningSeconds: Int,
    onInsert: (String) -> Unit,
    onImageClick: (String) -> Unit,
    onFillInput: (String) -> Unit,
    onOpenPages: (List<String>) -> Unit,
    attachments: List<com.dsh.mdwriter.ui.chat.AttachUi>,
    onFileClick: (com.dsh.mdwriter.ui.chat.AttachUi) -> Unit,
    onPdfClick: (com.dsh.mdwriter.ui.chat.AttachUi) -> Unit,
    webResults: List<com.dsh.mdwriter.ui.chat.WebResultUi> = emptyList(),
    onWebClick: (List<com.dsh.mdwriter.ui.chat.WebResultUi>, Int) -> Unit = { _, _ -> }
) {
    val copiedMessage = t("已复制", "Copied")
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    if (message.role == "user") {
        var menuOpen by remember(message.id) { mutableStateOf(false) }
        val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
        val bubble = if (dark) androidx.compose.ui.graphics.Color(0xFF1E2A44)
        else androidx.compose.ui.graphics.Color(0xFFE4EEFF)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            horizontalAlignment = Alignment.End
        ) {
            Box {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = bubble,
                modifier = Modifier.combinedClickable(
                    onClick = {},
                    onLongClick = { menuOpen = true }
                )
            ) {
                Column(Modifier.padding(if (attachments.isNotEmpty()) 5.dp else 0.dp)) {
                    attachments.forEach { attach ->
                        val imagePath = attach.path
                        if (attach.kind == "image" && imagePath != null) {
                            var bitmap by remember(imagePath) {
                                mutableStateOf<android.graphics.Bitmap?>(null)
                            }
                            LaunchedEffect(imagePath) {
                                bitmap = withContext(kotlinx.coroutines.Dispatchers.IO) {
                                    runCatching { android.graphics.BitmapFactory.decodeFile(imagePath) }
                                        .getOrNull()
                                }
                            }
                            bitmap?.let { bmp ->
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = t("图片", "Image"),
                                    modifier = Modifier
                                        .widthIn(max = 200.dp)
                                        .heightIn(max = 200.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onImageClick(imagePath) },
                                    contentScale = ContentScale.Fit
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                        } else {
                            com.dsh.mdwriter.ui.chat.AttachmentCard(
                                attach = attach,
                                onClick = {
                                    if (attach.kind == "pdf") onPdfClick(attach) else onFileClick(attach)
                                }
                            )
                            Spacer(Modifier.height(6.dp))
                        }
                    }
                    if (message.content.isNotBlank()) {
                        Text(
                            message.content,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
            androidx.compose.material3.DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false }
            ) {
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text(t("复制", "Copy")) },
                    onClick = {
                        clipboard.setText(AnnotatedString(message.content))
                        Toast.makeText(context, copiedMessage, Toast.LENGTH_SHORT).show()
                        menuOpen = false
                    }
                )
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text(t("添加到输入框", "Add to input")) },
                    onClick = {
                        onFillInput(message.content)
                        menuOpen = false
                    }
                )
            }
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp)
        ) {
            val generatedImages = attachments.filter { it.kind == "image" && it.path != null }
            if (generatedImages.isNotEmpty()) {
                generatedImages.forEach { attach ->
                    val imagePath = attach.path
                    var bitmap by remember(imagePath) {
                        mutableStateOf<android.graphics.Bitmap?>(null)
                    }
                    LaunchedEffect(imagePath) {
                        bitmap = withContext(kotlinx.coroutines.Dispatchers.IO) {
                            runCatching { android.graphics.BitmapFactory.decodeFile(imagePath) }
                                .getOrNull()
                        }
                    }
                    bitmap?.let { bmp ->
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = t("图片", "Image"),
                            modifier = Modifier
                                .widthIn(max = 240.dp)
                                .heightIn(max = 240.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { imagePath?.let(onImageClick) },
                            contentScale = ContentScale.Fit
                        )
                    }
                    if (attach.revisedPrompt.isNotBlank()) {
                        var showPrompt by remember(imagePath) { mutableStateOf(false) }
                        Row(
                            modifier = Modifier
                                .clickable { showPrompt = !showPrompt }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                t("使用的 Prompt", "Prompt used"),
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.width(3.dp))
                            FaIcon(
                                if (showPrompt) Fa.ChevronDown else Fa.ChevronRight,
                                null,
                                size = 8.dp,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (showPrompt) {
                            Text(
                                attach.revisedPrompt,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .padding(bottom = 4.dp)
                                    .combinedClickable(
                                        onClick = {},
                                        onLongClick = {
                                            clipboard.setText(
                                                AnnotatedString(attach.revisedPrompt)
                                            )
                                            Toast.makeText(
                                                context,
                                                copiedMessage,
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    )
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }

            val pageUrls = com.dsh.mdwriter.ui.chat.parseWebPages(message.webJson)
            val toolTrace = com.dsh.mdwriter.ui.chat.parseToolTrace(message.toolEventsJson)
            if (reasoning.isNotBlank() || toolTrace.events.isNotEmpty()) {
                com.dsh.mdwriter.ui.chat.ToolTraceSummary(
                    trace = toolTrace,
                    reasoning = reasoning,
                    reasoningSeconds = reasoningSeconds,
                    webResults = webResults,
                    fetched = com.dsh.mdwriter.ui.chat.parseWebFetched(message.webJson),
                    pageUrls = pageUrls,
                    onOpenPages = { onOpenPages(pageUrls) }
                )
                Spacer(Modifier.height(8.dp))
            }
            MarkdownBlocks(markdown = message.content)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.weight(1f))
                ActionIcon(Fa.Copy, t("复制", "Copy")) {
                    clipboard.setText(AnnotatedString(message.content))
                    Toast.makeText(context, copiedMessage, Toast.LENGTH_SHORT).show()
                }
                ActionIcon(Fa.FileLines, t("加入正文", "Insert into note")) { onInsert(message.content) }
            }
            if (webResults.isNotEmpty()) {
                com.dsh.mdwriter.ui.chat.WebSourcesCapsule(
                    results = webResults,
                    onClick = {
                        onWebClick(
                            webResults,
                            com.dsh.mdwriter.ui.chat.parseWebFetched(message.webJson)
                        )
                    }
                )
            }
            if (!message.usageInfo.isNullOrBlank()) {
                Text(
                    message.usageInfo,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, top = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun StreamingItem(
    content: String,
    reasoning: String,
    seconds: Int,
    webResults: List<com.dsh.mdwriter.ui.chat.WebResultUi> = emptyList(),
    fetched: Int = 0,
    toolEvents: List<com.dsh.mdwriter.ui.chat.ToolEventUi> = emptyList()
) {
    // 流式期间节流，避免每个 token 都重排 Markwon
    var rendered by remember { mutableStateOf("") }
    LaunchedEffect(content) {
        delay(120)
        rendered = content
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
    ) {
        if (reasoning.isNotBlank()) {
            ThinkingWindow(
                text = reasoning,
                seconds = seconds,
                streaming = content.isBlank(),
                webResults = webResults,
                fetched = fetched
            )
            Spacer(Modifier.height(8.dp))
        }
        val generating = toolEvents.lastOrNull()?.let {
            it.name.startsWith("images_") && it.status == "running"
        } == true
        if (generating) {
            ImageGenPlaceholder()
            Spacer(Modifier.height(8.dp))
        }
        if (toolEvents.isNotEmpty()) {
            com.dsh.mdwriter.ui.chat.ToolEventList(events = toolEvents)
            Spacer(Modifier.height(4.dp))
        }
        if (rendered.isBlank()) {
            if (reasoning.isBlank() && toolEvents.isEmpty()) PulsingDot()
        } else {
            MarkdownBlocks(markdown = rendered)
        }
    }
}

/** 等待首个 token：蓝色圆点呼吸 */
@Composable
private fun PulsingDot() {
    val transition = rememberInfiniteTransition(label = "thinking")
    val alpha by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(700),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot"
    )
    Box(
        modifier = Modifier
            .padding(vertical = 10.dp)
            .size(10.dp)
            .background(
                MaterialTheme.colorScheme.primary.copy(alpha = alpha),
                CircleShape
            )
    )
}

/** 思考窗口：默认展开、限高内部滚动、上下渐变，可点开成全高 */
@Composable
private fun ThinkingWindow(
    text: String,
    seconds: Int,
    streaming: Boolean,
    webResults: List<com.dsh.mdwriter.ui.chat.WebResultUi> = emptyList(),
    fetched: Int = 0
) {
    var expanded by remember { mutableStateOf(true) }
    var fullHeight by remember { mutableStateOf(false) }
    LaunchedEffect(streaming) {
        if (!streaming) expanded = false
    }
    val background = MaterialTheme.colorScheme.surface
    val maxHeight = if (fullHeight) 560.dp else 220.dp

    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable { expanded = !expanded }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                if (streaming) t("正在思考…", "Thinking…") else t("已思考（用时 ${seconds.coerceAtLeast(1)} 秒）", "Thought for ${seconds.coerceAtLeast(1)}s"),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(4.dp))
            FaIcon(
                if (expanded) Fa.ChevronDown else Fa.ChevronRight,
                null,
                size = 9.dp,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        AnimatedVisibility(visible = expanded) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxHeight)
            ) {
                Row(Modifier.fillMaxSize()) {
                    Box(
                        Modifier
                            .width(2.dp)
                            .fillMaxHeight()
                            .background(MaterialTheme.colorScheme.outlineVariant)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(
                        Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = text,
                            fontSize = 12.sp,
                            lineHeight = 19.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (webResults.isNotEmpty()) {
                            com.dsh.mdwriter.ui.chat.WebEventRow(
                                glyph = Fa.Search,
                                text = t(
                                    "搜索到 ${webResults.size} 个网页",
                                    "Searched ${webResults.size} pages"
                                ),
                                results = webResults
                            )
                        }
                        if (fetched > 0) {
                            com.dsh.mdwriter.ui.chat.WebEventRow(
                                glyph = Fa.FileLines,
                                text = t("已浏览 $fetched 个页面", "Opened $fetched pages"),
                                results = webResults
                            )
                        }
                    }
                }
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(18.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(background, background.copy(alpha = 0f))
                            )
                        )
                )
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(18.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(background.copy(alpha = 0f), background)
                            )
                        )
                )
                if (!fullHeight) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .clip(CircleShape)
                            .clickable { fullHeight = true }
                            .padding(6.dp)
                    ) {
                        FaIcon(
                            Fa.ArrowDown,
                            t("展开", "Expand"),
                            size = 11.dp,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ThinkingBlock(
    text: String,
    seconds: Int,
    live: Boolean = false,
    webResults: List<com.dsh.mdwriter.ui.chat.WebResultUi> = emptyList(),
    fetched: Int = 0,
    pageUrls: List<String> = emptyList(),
    onOpenPages: () -> Unit = {}
) {
    var expanded by remember(live) { mutableStateOf(live) }

    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable { expanded = !expanded }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                if (live) t("正在思考…", "Thinking…") else t("已思考（用时 ${seconds.coerceAtLeast(1)} 秒）", "Thought for ${seconds.coerceAtLeast(1)}s"),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(4.dp))
            FaIcon(
                if (expanded) Fa.ChevronDown else Fa.ChevronRight,
                null,
                size = 9.dp,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        // 已思考：保留联网小字（搜索到 N 个网页 / 已浏览 N 个页面）
        if (webResults.isNotEmpty() || fetched > 0) {
            Row(
                modifier = Modifier.padding(start = 2.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (webResults.isNotEmpty()) {
                    FaIcon(
                        Fa.Search,
                        null,
                        size = 10.dp,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        t("${webResults.size} 个网页", "${webResults.size} sources"),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (fetched > 0) {
                    if (webResults.isNotEmpty()) {
                        Text(
                            " · ",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FaIcon(
                        Fa.FileLines,
                        null,
                        size = 10.dp,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        t("已浏览 $fetched 个页面", "$fetched pages read"),
                        fontSize = 11.sp,
                        color = if (pageUrls.isNotEmpty()) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = if (pageUrls.isNotEmpty()) {
                            Modifier.clickable(onClick = onOpenPages)
                        } else {
                            Modifier
                        }
                    )
                }
            }
        }
        AnimatedVisibility(visible = expanded) {
            Row(Modifier.fillMaxWidth()) {
                Box(
                    Modifier
                        .width(2.dp)
                        .heightIn(min = 24.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = text,
                    fontSize = 12.sp,
                    lineHeight = 19.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun ActionIcon(glyph: String, label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 4.dp)
    ) {
        FaIcon(glyph, label, size = 12.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun IconCircle(
    glyph: String,
    tint: androidx.compose.ui.graphics.Color,
    background: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .background(background, CircleShape)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        FaIcon(glyph, null, size = 14.dp, tint = tint)
    }
}

@Composable
private fun GenImagePill(label: String, onClick: () -> Unit) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(
            label,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SmartSearchPill(enabled: Boolean, available: Boolean, short: Boolean, onToggle: () -> Unit) {
    val tint = when {
        enabled -> MaterialTheme.colorScheme.primary
        available -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.outline
    }
    Surface(
        shape = CircleShape,
        color = if (enabled) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (enabled) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.outline
        ),
        modifier = Modifier.clickable(onClick = onToggle)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FaIcon(Fa.Globe, t("智能搜索", "Web search"), size = 10.dp, tint = tint)
            Spacer(Modifier.width(5.dp))
            Text(
                if (short) t("搜索", "Search") else t("智能搜索", "Web search"),
                fontSize = 12.sp,
                color = tint
            )
        }
    }
}

@Composable
private fun ThinkingPill(enabled: Boolean, short: Boolean = false, onToggle: (Boolean) -> Unit) {
    Surface(
        shape = CircleShape,
        color = if (enabled) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (enabled) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.outline
        ),
        modifier = Modifier.clickable { onToggle(!enabled) }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FaIcon(
                Fa.Lightbulb,
                t("深度思考", "Deep thinking"),
                size = 11.dp,
                tint = if (enabled) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(5.dp))
            Text(
                if (short) t("思考", "Think") else t("深度思考", "Deep thinking"),
                fontSize = 12.sp,
                color = if (enabled) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AttachmentChip(attachment: PendingAttachment, onRemove: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.widthIn(max = 200.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FaIcon(
                if (attachment.imageBase64 != null) Fa.Image else Fa.FileLines,
                null,
                size = 11.dp,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(6.dp))
            Text(
                attachment.name,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Spacer(Modifier.width(6.dp))
            FaIcon(
                Fa.Xmark,
                t("移除", "Remove"),
                size = 10.dp,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onRemove)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AttachmentSheet(
    onDismiss: () -> Unit,
    onCamera: () -> Unit,
    onGallery: () -> Unit,
    onFile: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SheetAction(Fa.Camera, t("拍照", "Camera"), onCamera, Modifier.weight(1f))
            SheetAction(Fa.Image, t("相册", "Gallery"), onGallery, Modifier.weight(1f))
            SheetAction(Fa.Paperclip, t("文件", "File"), onFile, Modifier.weight(1f))
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SheetAction(
    glyph: String,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier
            .height(88.dp)
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            FaIcon(glyph, label, size = 20.dp, tint = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(8.dp))
            Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}


@Composable
private fun ViewerAction(glyph: String, label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(androidx.compose.ui.graphics.Color(0x33000000))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        FaIcon(glyph, label, size = 16.dp, tint = androidx.compose.ui.graphics.Color.White)
    }
}


/** 生图设置弹窗 */
@Composable
private fun GenImageDialog(
    initialRatio: String,
    initialArea: String,
    initialCount: Int,
    initialEnhance: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String, String, Int, Boolean) -> Unit
) {
    var ratio by remember { mutableStateOf(initialRatio) }
    var area by remember { mutableStateOf(initialArea) }
    var count by remember { mutableStateOf(initialCount.coerceIn(1, 10).toFloat()) }
    var enhance by remember { mutableStateOf(initialEnhance) }
    val ratios = listOf("auto", "21:9", "16:9", "5:4", "4:3", "3:2", "1:1", "2:3", "3:4", "4:5", "9:16")
    val areas = listOf("1K", "2K", "4K")

    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(androidx.compose.ui.graphics.Color(0x66000000))
                .clickable(onClick = onDismiss)
        ) {
            Surface(
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .clickable(enabled = false) {}
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                        .padding(top = 16.dp, bottom = 20.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        t("生图设置", "Image settings"),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        t("比例", "Aspect ratio"),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    ratios.chunked(4).forEach { rowItems ->
                        Row(
                            modifier = Modifier.padding(bottom = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            rowItems.forEach { item ->
                                ChoiceChip(item, ratio == item) { ratio = item }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        t("分辨率", "Resolution"),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        areas.forEach { item ->
                            ChoiceChip(item, area == item) { area = item }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        t("数量 ${count.toInt()} 张", "${count.toInt()} images"),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    androidx.compose.material3.Slider(
                        value = count,
                        onValueChange = { count = it },
                        valueRange = 1f..10f,
                        steps = 8
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(t("Prompt 增强", "Prompt enhancement"), fontSize = 13.sp)
                            Text(
                                t(
                                    "开启后模型会改写描述，实际使用的 prompt 会折叠显示",
                                    "Rewrites your prompt; the final prompt is shown under each image"
                                ),
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        androidx.compose.material3.Switch(
                            checked = enhance,
                            onCheckedChange = { enhance = it }
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = onDismiss) { Text(t("取消", "Cancel")) }
                        TextButton(
                            onClick = { onConfirm(ratio, area, count.toInt(), enhance) }
                        ) { Text(t("确定", "OK")) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChoiceChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        shape = CircleShape,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            fontSize = 12.sp,
            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSurface
        )
    }
}


/** 生图进行中的动态占位缩略图：蓝色渐变 + 缓慢飘动的云雾 */
@Composable
private fun ImageGenPlaceholder() {
    val transition = rememberInfiniteTransition(label = "gen")
    val t by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(5200),
            repeatMode = RepeatMode.Reverse
        ),
        label = "clouds"
    )
    val words = listOf("生成中…", "润色中…", "修改中…")
    val wordsEn = listOf("Generating…", "Refining…", "Editing…")
    var index by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1800)
            index = (index + 1) % 3
        }
    }
    val english = com.dsh.mdwriter.ui.i18n.LocalIsEnglish.current
    val label = if (english) wordsEn[index] else words[index]
    val base = listOf(
        androidx.compose.ui.graphics.Color(0xFF4E8DF5),
        androidx.compose.ui.graphics.Color(0xFF6FB4F5),
        androidx.compose.ui.graphics.Color(0xFF3F6FD8)
    )
    val white = androidx.compose.ui.graphics.Color.White
    Box(
        modifier = Modifier
            .width(150.dp)
            .height(200.dp)
            .clip(RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center
    ) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.linearGradient(
                    colors = base,
                    start = androidx.compose.ui.geometry.Offset.Zero,
                    end = androidx.compose.ui.geometry.Offset(size.width, size.height)
                )
            )
            // 云雾：几个低透明度白色径向渐变，缓慢漂移
            val w = size.width
            val h = size.height
            val p = t
            val blobs = listOf(
                Triple(0.15f + p * 0.25f, 0.28f + p * 0.12f, 0.55f),
                Triple(0.80f - p * 0.22f, 0.20f + p * 0.15f, 0.50f),
                Triple(0.30f + p * 0.18f, 0.78f - p * 0.10f, 0.60f),
                Triple(0.72f - p * 0.15f, 0.68f + p * 0.12f, 0.45f),
                Triple(0.50f + p * 0.10f, 0.45f + p * 0.18f, 0.40f)
            )
            blobs.forEachIndexed { i, (fx, fy, fr) ->
                val radius = fr * w * (1.1f + (i % 2) * 0.15f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            white.copy(alpha = 0.30f),
                            white.copy(alpha = 0.10f),
                            white.copy(alpha = 0f)
                        ),
                        center = androidx.compose.ui.geometry.Offset(fx * w, fy * h),
                        radius = radius
                    ),
                    radius = radius,
                    center = androidx.compose.ui.geometry.Offset(fx * w, fy * h)
                )
            }
        }
        Text(
            text = label,
            color = white,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium
        )
    }
}
