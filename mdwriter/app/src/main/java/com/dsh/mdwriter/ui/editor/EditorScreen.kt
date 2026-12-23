package com.dsh.mdwriter.ui.editor

import android.content.Intent
import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.dsh.mdwriter.data.ChatMessageEntity
import com.dsh.mdwriter.data.Exporter
import com.dsh.mdwriter.data.ImageLoader
import com.dsh.mdwriter.data.MarkdownBlock
import com.dsh.mdwriter.data.buildTableMarkdown
import com.dsh.mdwriter.data.extractImages
import com.dsh.mdwriter.ui.components.Fa
import com.dsh.mdwriter.ui.components.FaIcon
import com.dsh.mdwriter.ui.components.ImageViewerDialog
import com.dsh.mdwriter.ui.formatDate
import com.dsh.mdwriter.ui.formatDateTime
import com.dsh.mdwriter.ui.formatTime
import com.dsh.mdwriter.ui.i18n.t
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val gutterImageLine = Regex("""^\s*!\[[^\]]*]\([^)]*\)\s*$""")
private val gutterImageParse = Regex("""^\s*!\[([^\]]*)]\(([^)\s]+)(?:\s+"[^"]*")?\)\s*$""")

private fun parseImageLine(line: String): Pair<String, String>? =
    gutterImageParse.find(line)?.let { it.groupValues[1] to it.groupValues[2] }

/** 行号栏的一行：编号（续行为 -1）、图片信息、行高 */
private data class GutterEntry(
    val number: Int,
    val image: Pair<String, String>?,
    val height: Dp
)

private fun buildGutter(
    layout: TextLayoutResult,
    text: String,
    density: Density
): List<GutterEntry> {
    val entries = ArrayList<GutterEntry>(layout.lineCount)
    var logical = 0
    for (i in 0 until layout.lineCount) {
        val start = layout.getLineStart(i).coerceIn(0, text.length)
        val isLineStart = start == 0 || text[start - 1] == '\n'
        val lineEnd = text.indexOf('\n', start).let { if (it < 0) text.length else it }
        val image = if (isLineStart) parseImageLine(text.substring(start, lineEnd)) else null
        if (isLineStart) logical++
        val height = with(density) { (layout.getLineBottom(i) - layout.getLineTop(i)).toDp() }
        entries.add(GutterEntry(if (isLineStart) logical else -1, image, height))
    }
    return entries
}

@Composable
fun EditorScreen(
    vm: EditorViewModel,
    onBack: () -> Unit,
    onOpenChat: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenVersions: () -> Unit,
    onNewDocument: () -> Unit,
    onImportDocument: (android.net.Uri) -> Unit
) {
    val text by vm.text.collectAsState()
    val title by vm.title.collectAsState()
    val preview by vm.preview.collectAsState()
    val stage by vm.aiStage.collectAsState()
    val streamText by vm.aiStreamText.collectAsState()
    val reasoning by vm.aiReasoning.collectAsState()
    val reasoningSeconds by vm.aiReasoningSeconds.collectAsState()
    val reasoningMap by vm.reasoningMap.collectAsState()
    val createdAt by vm.documentCreatedAt.collectAsState()
    val groupName by vm.groupName.collectAsState()
    val imageTimestamp by vm.imageTimestamp.collectAsState()
    val darkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val attachmentError by vm.attachmentError.collectAsState()

    val savedPrefix = t("已保存到", "Saved to")
    val saveFailedText = t("保存失败", "Save failed")
    val exportFailedText = t("导出失败", "Export failed")
    val shareFailedText = t("分享失败", "Share failed")
    val attachments by vm.attachments.collectAsState()
    val messages by vm.messages.collectAsState()
    val thinking by vm.aiThinking.collectAsState()
    val aiInput by vm.aiInput.collectAsState()
    val thinkingEnabled by vm.thinkingEnabled.collectAsState()
    val bgKey by vm.editorBackground.collectAsState()
    val editorBg = when (bgKey) {
        "warm" -> if (darkTheme) Color(0xFF1D1913) else Color(0xFFFCF4E4)
        "green" -> if (darkTheme) Color(0xFF101A14) else Color(0xFFEAF2EC)
        else -> MaterialTheme.colorScheme.background
    }
    val listMode by vm.listMode.collectAsState()
    val aiStatus by vm.aiStatus.collectAsState()
    val aiWebHits by vm.aiWebHits.collectAsState()
    val smartSearch by vm.smartSearch.collectAsState()
    val aiToolEvents by vm.aiToolEvents.collectAsState()
    val webSearchAvailable by vm.webSearchAvailable.collectAsState()
    val imageGenAvailable by vm.imageGenAvailable.collectAsState()
    val genRatio by vm.genRatio.collectAsState()
    val genArea by vm.genArea.collectAsState()
    val genCount by vm.genCount.collectAsState()
    val genEnhance by vm.genEnhance.collectAsState()
    val aiFetched by vm.aiFetched.collectAsState()
    val pendingEdit by vm.pendingEdit.collectAsState()
    val cacheInfo by vm.cacheInfo.collectAsState()

    val context = LocalContext.current

    LaunchedEffect(attachmentError) {
        val message = attachmentError
        if (message != null) {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            vm.clearAttachmentError()
        }
    }
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    var menuOpen by remember { mutableStateOf(false) }
    var showExport by remember { mutableStateOf(false) }
    var showTablePicker by remember { mutableStateOf(false) }
    var showTableEditor by remember { mutableStateOf(false) }
    var showImageDialog by remember { mutableStateOf(false) }
    var showSharePreview by remember { mutableStateOf(false) }
    var shareBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var chatSearchOpen by remember { mutableStateOf(false) }
    var jumpMessageId by remember { mutableStateOf<Long?>(null) }
    var toolbarMenu by remember { mutableStateOf<ToolbarMenu?>(null) }
    val editorFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    var editorFocused by remember { mutableStateOf(false) }
    var aiInputFocused by remember { mutableStateOf(false) }
    val updatedAt by vm.documentUpdatedAt.collectAsState()
    val canUndo by vm.canUndo.collectAsState()
    val canRedo by vm.canRedo.collectAsState()
    var generatingImage by remember { mutableStateOf(false) }
    var imagePreview by remember { mutableStateOf<Pair<String, String>?>(null) }
    var pagerPaths by remember { mutableStateOf<List<String>>(emptyList()) }
    var pagerIndex by remember { mutableStateOf(0) }
    // 文档里的所有图片，用于左右滑动查看
    val docImages = remember(text.text) {
        runCatching {
            com.dsh.mdwriter.data.splitMarkdownBlocks(text.text)
                .filterIsInstance<com.dsh.mdwriter.data.MarkdownBlock.Image>()
                .map { it.src }
                .distinct()
        }.getOrDefault(emptyList())
    }

    val openLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(onImportDocument) }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicturePreview()
    ) { bitmap -> if (bitmap != null) vm.addImageBitmap(bitmap) }

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(9)
    ) { uris -> uris.forEach { uri -> vm.addAttachment(context, uri) } }

    val fileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) vm.addAttachment(context, uri) }


    // 从版本页恢复后回到这里，把内容同步回来
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) vm.syncFromStorage()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun leave() {
        if (preview) {
            vm.togglePreview()
        } else {
            vm.saveNow()
            onBack()
        }
    }

    BackHandler {
        when {
            showSharePreview -> {
                showSharePreview = false
                shareBitmap = null
            }
            stage == 2 -> vm.backToHalfAi()
            preview -> vm.togglePreview()
            else -> {
                vm.saveNow()
                onBack()
            }
        }
    }

    fun doExport(kind: String) {
        val content = text.text
        val docTitle = title
        showExport = false
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    when (kind) {
                        "pdf" -> Exporter.exportPdf(context, docTitle, content)
                        "html" -> com.dsh.mdwriter.data.HtmlExporter.export(context, docTitle, content)
                        "txt" -> com.dsh.mdwriter.data.TextExporter.export(context, docTitle, content)
                        else -> Exporter.exportMarkdown(context, docTitle, content)
                    }
                }
            }
            val msg = result.getOrElse { "$exportFailedText: ${it.message}" }
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
        }
    }

    fun startImageExport() {
        showExport = false
        showSharePreview = true
        generatingImage = true
        shareBitmap = null
        val content = text.text
        scope.launch {
            val bmp = withContext(Dispatchers.IO) {
                runCatching {
                    com.dsh.mdwriter.data.ImageExporter.render(
                        context,
                        content,
                        withTimestamp = vm.imageTimestamp.value,
                        dark = darkTheme
                    )
                }.getOrNull()
            }
            shareBitmap = bmp
            generatingImage = false
        }
    }

    Box(Modifier.fillMaxSize()) {
        if (preview) {
            PreviewPage(
                title = title,
                content = text.text,
                createdAt = createdAt,
                groupName = groupName,
                onBack = { vm.togglePreview() },
                onShare = { showExport = true },
                onEdit = { vm.togglePreview() },
                onNew = { vm.saveNow(); onNewDocument() },
                onOpen = { openLauncher.launch(arrayOf("text/*", "application/octet-stream")) },
                onVersions = { vm.saveNow(); onOpenVersions() },
                onSettings = { onOpenSettings() }
            )
        } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
        // ---------------- 顶部栏（标题物理居中） ----------------
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp)
        ) {
            BasicTextField(
                value = title,
                onValueChange = vm::onTitleChange,
                singleLine = true,
                textStyle = TextStyle(
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.Center)
                    .padding(horizontal = 96.dp)
            )
            IconButton(
                onClick = { leave() },
                modifier = Modifier.align(Alignment.CenterStart)
            ) {
                FaIcon(
                    Fa.ArrowLeft,
                    if (preview) t("返回编辑区", "Back to editor") else t("返回", "Back"),
                    size = 18.dp,
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            Row(
                modifier = Modifier.align(Alignment.CenterEnd),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { vm.togglePreview() }) {
                    FaIcon(
                        Fa.Eye,
                        t("预览", "Preview"),
                        size = 17.dp,
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        FaIcon(
                            Fa.Ellipsis,
                            t("更多", "More"),
                            size = 17.dp,
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(t("版本", "History")) },
                            onClick = { menuOpen = false; vm.saveNow(); onOpenVersions() }
                        )
                        DropdownMenuItem(
                            text = { Text(t("新建", "New")) },
                            onClick = { menuOpen = false; vm.saveNow(); onNewDocument() }
                        )
                        DropdownMenuItem(
                            text = { Text(t("打开", "Open")) },
                            onClick = {
                                menuOpen = false
                                openLauncher.launch(arrayOf("text/*", "application/octet-stream"))
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(t("设置", "Settings")) },
                            onClick = { menuOpen = false; vm.saveNow(); onOpenSettings() }
                        )
                        DropdownMenuItem(
                            text = { Text(t("导出", "Export")) },
                            onClick = { menuOpen = false; showExport = true }
                        )
                    }
                }
            }
        }

        val landscape = androidx.compose.ui.platform.LocalConfiguration.current.orientation ==
            android.content.res.Configuration.ORIENTATION_LANDSCAPE

        Row(Modifier.weight(1f)) {
        Column(Modifier.weight(1f)) {

        // ---------------- 正文 ----------------
        androidx.compose.foundation.layout.BoxWithConstraints(
            Modifier
                .weight(1f)
                .background(editorBg)
        ) {
            val viewportHeight = maxHeight
            val styleTime = (if (updatedAt > 0) updatedAt else createdAt)
            LineNumberedEditor(
                value = text,
                onValueChange = vm::onTextChange,
                onImageClick = { _, src ->
                    val index = docImages.indexOf(src).let { if (it < 0) 0 else it }
                    pagerPaths = docImages.ifEmpty { listOf(src) }
                    pagerIndex = index
                },
                modifier = Modifier.fillMaxSize(),
                metaText = if (styleTime > 0) {
                    "${formatDate(styleTime)} ${formatTime(styleTime)} · " +
                        "${text.text.count { it == '\n' } + 1} 行 · " +
                        "${text.text.count { !it.isWhitespace() }} 字 · $groupName"
                } else {
                    ""
                },
                onFocusChanged = { editorFocused = it },
                focusRequester = editorFocus,
                minHeight = (viewportHeight - 24.dp).coerceAtLeast(200.dp)
            )

            if (editorFocused && !aiInputFocused) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f)
                    ),
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 14.dp, bottom = 16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clickable(enabled = canUndo) { vm.undo() },
                            contentAlignment = Alignment.Center
                        ) {
                            FaIcon(
                                Fa.RotateLeft,
                                t("撤销", "Undo"),
                                size = 14.dp,
                                tint = if (canUndo) MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clickable(enabled = canRedo) { vm.redo() },
                            contentAlignment = Alignment.Center
                        ) {
                            FaIcon(
                                Fa.RotateRight,
                                t("重做", "Redo"),
                                size = 14.dp,
                                tint = if (canRedo) MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                            )
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // ---------------- 工具栏 ----------------
        if (!preview) MarkdownToolbar(
            aiExpanded = stage > 0,
            listMode = listMode,
            onToggleAi = vm::toggleHalfAi,
            onLongPressAi = vm::openFullAi,
            onHeading = vm::applyHeading,
            onAction = vm::apply,
            onToggleList = vm::toggleListMode,
            onDivider = vm::insertDivider,
            onStrikethrough = vm::insertStrikethrough,
            onTodo = vm::insertTodo,
            onTable = { showTablePicker = true },
            onTableEditor = { showTableEditor = true },
            onImage = { showImageDialog = true },
            openMenu = toolbarMenu,
            onMenuChange = { toolbarMenu = it }
        )

            }
            if (stage == 1 && landscape) {
                VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                AiChatPanel(
                    messages = messages,
                    streaming = thinking,
                    streamText = streamText,
                    streamReasoning = reasoning,
                    streamReasoningSeconds = reasoningSeconds,
                    reasoningMap = reasoningMap,
                    status = aiStatus,
                    webHits = aiWebHits,
                    webFetched = aiFetched,
                    smartSearch = smartSearch,
                    smartSearchAvailable = webSearchAvailable,
                    onToggleSmartSearch = vm::toggleSmartSearch,
                    toolEvents = aiToolEvents,
                imageGenEnabled = imageGenAvailable,
                genRatio = genRatio,
                genArea = genArea,
                genCount = genCount,
                genEnhance = genEnhance,
                onSaveGenOptions = { ratio, area, count, enhance ->
                    vm.setGenOptions(ratio, area, count, enhance)
                },
                    onFillInput = { vm.setAiInput(it) },
                onInputFocusChanged = { aiInputFocused = it },
                jumpToMessageId = jumpMessageId,
                onJumpHandled = { jumpMessageId = null },
                    cacheInfo = cacheInfo,
                    pendingEdit = pendingEdit,
                    input = aiInput,
                    thinkingEnabled = thinkingEnabled,
                    attachments = attachments,
                    onInputChange = vm::setAiInput,
                    onSend = vm::sendToAi,
                    onToggleThinking = vm::setThinkingEnabled,
                    onApplyEdit = vm::applyPendingEdit,
                    onDiscardEdit = vm::discardPendingEdit,
                    onInsertToBody = vm::insertAssistantToBody,
                    onPickCamera = { cameraLauncher.launch(null) },
                    onPickGallery = {
                        galleryLauncher.launch(
                            androidx.activity.result.PickVisualMediaRequest(
                                ActivityResultContracts.PickVisualMedia.ImageOnly
                            )
                        )
                    },
                    onPickFile = { fileLauncher.launch(arrayOf("*/*")) },
                    onRemoveAttachment = vm::removeAttachment,
                    modifier = Modifier
                        .fillMaxHeight()
                        .weight(1f)
                )
            }
        }

        // ---------------- AI 面板（竖屏：半屏） ----------------
        if (stage == 1 && !landscape) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        AiChatPanel(
            messages = messages,
            streaming = thinking,
            streamText = streamText,
            streamReasoning = reasoning,
            streamReasoningSeconds = reasoningSeconds,
            reasoningMap = reasoningMap,
            status = aiStatus,
            webHits = aiWebHits,
            webFetched = aiFetched,
            smartSearch = smartSearch,
            smartSearchAvailable = webSearchAvailable,
            onToggleSmartSearch = vm::toggleSmartSearch,
            toolEvents = aiToolEvents,
            imageGenEnabled = imageGenAvailable,
            genRatio = genRatio,
            genArea = genArea,
            genCount = genCount,
            genEnhance = genEnhance,
            onSaveGenOptions = { ratio, area, count, enhance ->
                vm.setGenOptions(ratio, area, count, enhance)
            },
            onFillInput = { vm.setAiInput(it) },
            onInputFocusChanged = { aiInputFocused = it },
            jumpToMessageId = jumpMessageId,
            onJumpHandled = { jumpMessageId = null },
            cacheInfo = cacheInfo,
            pendingEdit = pendingEdit,
            input = aiInput,
            thinkingEnabled = thinkingEnabled,
            attachments = attachments,
            onInputChange = vm::setAiInput,
            onSend = vm::sendToAi,
            onToggleThinking = vm::setThinkingEnabled,
            onApplyEdit = vm::applyPendingEdit,
            onDiscardEdit = vm::discardPendingEdit,
            onInsertToBody = vm::insertAssistantToBody,
            onPickCamera = { cameraLauncher.launch(null) },
            onPickGallery = {
                galleryLauncher.launch(
                    androidx.activity.result.PickVisualMediaRequest(
                        ActivityResultContracts.PickVisualMedia.ImageOnly
                    )
                )
            },
            onPickFile = { fileLauncher.launch(arrayOf("*/*")) },
            onRemoveAttachment = vm::removeAttachment,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        )
        }
    }

        }

        if (toolbarMenu != null && !preview) {
            Box(
                Modifier
                    .fillMaxSize()
                    .clickable { toolbarMenu = null }
            )
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 12.dp,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 12.dp, bottom = 64.dp)
            ) {
                Column(Modifier.padding(vertical = 6.dp)) {
                    when (toolbarMenu) {
                        ToolbarMenu.Heading -> {
                            for (level in 1..6) {
                                Text(
                                    text = t(
                                        "${"#".repeat(level)}   $level 级标题",
                                        "${"#".repeat(level)}   Level $level heading"
                                    ),
                                    modifier = Modifier
                                        .clickable {
                                            toolbarMenu = null
                                            vm.applyHeading(level)
                                        }
                                        .padding(horizontal = 18.dp, vertical = 10.dp),
                                    fontSize = 14.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        ToolbarMenu.Format -> {
                            val items = listOf(
                                t("斜体  *文字*", "Italic  *text*") to {
                                    toolbarMenu = null
                                    vm.apply(MarkdownAction.Italic)
                                },
                                t("删除线  ~~文字~~", "Strikethrough  ~~text~~") to {
                                    toolbarMenu = null
                                    vm.insertStrikethrough()
                                },
                                t("待办事项  - [ ] ", "To-do  - [ ] ") to {
                                    toolbarMenu = null
                                    vm.insertTodo()
                                },
                                t("完成事项  - [x] ", "Done  - [x] ") to {
                                    toolbarMenu = null
                                    vm.insertDoneTodo()
                                }
                            )
                            items.forEach { (label, action) ->
                                Text(
                                    text = label,
                                    modifier = Modifier
                                        .clickable { action() }
                                        .padding(horizontal = 18.dp, vertical = 10.dp),
                                    fontSize = 14.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        null -> Unit
                    }
                }
            }
        }

        if (stage == 2) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background
            ) {
                Column(Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { vm.backToHalfAi() }) {
                            FaIcon(Fa.ArrowLeft, "返回", size = 18.dp)
                        }
                        Text(
                            t("AI 助手", "AI assistant"),
                            modifier = Modifier.weight(1f),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        )
                        IconButton(onClick = { chatSearchOpen = true }) {
                            FaIcon(
                                Fa.Search,
                                t("搜索聊天记录", "Search chat"),
                                size = 16.dp,
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    AiChatPanel(
                        messages = messages,
                        streaming = thinking,
                        streamText = streamText,
                        streamReasoning = reasoning,
                        streamReasoningSeconds = reasoningSeconds,
                        reasoningMap = reasoningMap,
                        status = aiStatus,
                        webHits = aiWebHits,
                        webFetched = aiFetched,
                        smartSearch = smartSearch,
                        smartSearchAvailable = webSearchAvailable,
                        onToggleSmartSearch = vm::toggleSmartSearch,
                        toolEvents = aiToolEvents,
                        imageGenEnabled = imageGenAvailable,
                        genRatio = genRatio,
                        genArea = genArea,
                        genCount = genCount,
                        genEnhance = genEnhance,
                        onSaveGenOptions = { ratio, area, count, enhance ->
                            vm.setGenOptions(ratio, area, count, enhance)
                        },
                        onFillInput = { vm.setAiInput(it) },
                        onInputFocusChanged = { aiInputFocused = it },
                        jumpToMessageId = jumpMessageId,
                        onJumpHandled = { jumpMessageId = null },
                        cacheInfo = cacheInfo,
                        pendingEdit = pendingEdit,
                        input = aiInput,
                        thinkingEnabled = thinkingEnabled,
                        attachments = attachments,
                        onInputChange = vm::setAiInput,
                        onSend = vm::sendToAi,
                        onToggleThinking = vm::setThinkingEnabled,
                        onApplyEdit = vm::applyPendingEdit,
                        onDiscardEdit = vm::discardPendingEdit,
                        onInsertToBody = vm::insertAssistantToBody,
                        onPickCamera = { cameraLauncher.launch(null) },
                        onPickGallery = {
                        galleryLauncher.launch(
                            androidx.activity.result.PickVisualMediaRequest(
                                ActivityResultContracts.PickVisualMedia.ImageOnly
                            )
                        )
                    },
                        onPickFile = { fileLauncher.launch(arrayOf("*/*")) },
                        onRemoveAttachment = vm::removeAttachment,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )
                }
            }
        }
    }

    if (showTablePicker) {
        TablePickerDialog(
            onDismiss = { showTablePicker = false },
            onConfirm = { rows, cols ->
                vm.insertTable(rows, cols)
                showTablePicker = false
            }
        )
    }

    if (showTableEditor) {
        TableEditorDialog(
            onDismiss = { showTableEditor = false },
            onConfirm = { markdownTable ->
                vm.insertRaw(markdownTable)
                showTableEditor = false
            }
        )
    }

    if (showImageDialog) {
        ImageInsertDialog(
            onDismiss = { showImageDialog = false },
            onInsert = { alt, src ->
                vm.insertImage(alt, src)
                showImageDialog = false
            }
        )
    }

    if (chatSearchOpen) {
        com.dsh.mdwriter.ui.chat.ChatSearchPage(
            messages = messages,
            onClose = { chatSearchOpen = false },
            onOpen = { message ->
                chatSearchOpen = false
                jumpMessageId = message.id
            }
        )
    }

    if (showSharePreview) {
        SharePreviewPage(
            bitmap = shareBitmap,
            generating = generatingImage,
            onBack = {
                showSharePreview = false
                shareBitmap = null
            },
            onSave = {
                shareBitmap?.let { bmp ->
                    scope.launch {
                        val path = withContext(Dispatchers.IO) {
                            runCatching { Exporter.saveBitmap(context, title, bmp) }.getOrNull()
                        }
                        Toast.makeText(
                            context,
                            path?.let { "$savedPrefix $it" } ?: saveFailedText,
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            },
            onShare = {
                shareBitmap?.let { bmp ->
                    runCatching { Exporter.shareBitmap(context, title, bmp) }
                        .onFailure {
                            Toast.makeText(context, "$shareFailedText: ${it.message}", Toast.LENGTH_SHORT).show()
                        }
                }
            }
        )
    }

    // ---------------- 图片预览 ----------------

    if (pagerPaths.isNotEmpty()) {
        com.dsh.mdwriter.ui.chat.ImagePagerPage(
            paths = pagerPaths,
            startIndex = pagerIndex,
            onDismiss = { pagerPaths = emptyList() },
            onDownload = { page ->
                val src = pagerPaths.getOrNull(page)
                if (src != null) {
                    scope.launch {
                        val saved = withContext(Dispatchers.IO) {
                            runCatching {
                                val bitmap = ImageLoader.load(context, src, 2000)
                                    ?: return@runCatching null
                                Exporter.saveBitmap(context, "image_${System.currentTimeMillis()}", bitmap)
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

    // ---------------- 导出 ----------------
    if (showExport) {
        AlertDialog(
            onDismissRequest = { showExport = false },
            title = { Text(t("导出", "Export")) },
            text = {
                Column {
                    Text(
                        t("文件会保存到手机的 Download 文件夹", "Files are saved to the Download folder"),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    ExportOption("HTML", t("带样式网页，图片已内嵌", "Styled page, images embedded")) { doExport("html") }
                    ExportOption("PDF", t("排版后适合打印、分享", "Ready for print & sharing")) { doExport("pdf") }
                    ExportOption("Markdown", t("保留原始语法 .md", "Raw markdown .md")) { doExport("md") }
                    ExportOption("TXT", t("纯文本，内容与 .md 完全一致", "Plain text, same as .md")) { doExport("txt") }
                    ExportOption(t("长图 · 图片", "Long image"), t("生成图片，可保存或分享", "Save or share as an image")) { startImageExport() }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showExport = false }) { Text(t("取消", "Cancel")) }
            }
        )
    }
}

// ---------------- 行号编辑器 ----------------

enum class ToolbarMenu { Heading, Format }

@Composable
private fun LineNumberedEditor(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    onImageClick: (String, String) -> Unit,
    modifier: Modifier = Modifier,
    metaText: String = "",
    onFocusChanged: (Boolean) -> Unit = {},
    focusRequester: androidx.compose.ui.focus.FocusRequester? = null,
    minHeight: androidx.compose.ui.unit.Dp = 0.dp
) {
    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    var layoutText by remember { mutableStateOf("") }
    val gutterColor = MaterialTheme.colorScheme.onSurfaceVariant
    val textColor = MaterialTheme.colorScheme.onSurface
    val imeVisible = WindowInsets.ime.getBottom(density) > 0

    // 只在排版结果和当前文本一致时才用它算行号，避免删字符时索引越界
    val safeLayout = layout.takeIf { layoutText == value.text }

    // 行号缓存：排版结果没更新前保持旧行号，避免增删行时数字跳动闪烁
    var gutter by remember { mutableStateOf<List<GutterEntry>>(emptyList()) }
    var headerHeight by remember { mutableIntStateOf(0) }
    LaunchedEffect(safeLayout, value.text) {
        val lr = safeLayout ?: return@LaunchedEffect
        gutter = buildGutter(lr, value.text, density)
    }

    // 键盘弹起 / 光标移动 / 排版变化时，把光标所在行滚进可视区
    LaunchedEffect(value.selection, safeLayout, imeVisible, scrollState.viewportSize, headerHeight) {
        val lr = safeLayout ?: return@LaunchedEffect
        if (!imeVisible) return@LaunchedEffect
        val viewport = scrollState.viewportSize
        if (viewport <= 0) return@LaunchedEffect
        val cursor = value.selection.max.coerceIn(0, value.text.length)
        val line = lr.getLineForOffset(cursor).coerceIn(0, lr.lineCount - 1)
        val top = lr.getLineTop(line)
        val bottom = lr.getLineBottom(line)
        val margin = (bottom - top) * 2f
        val offset = headerHeight.toFloat()
        val cursorBottom = offset + bottom
        val cursorTop = offset + top
        when {
            cursorBottom + margin > scrollState.value + viewport ->
                scrollState.animateScrollTo((cursorBottom + margin - viewport).toInt())
            cursorTop - margin < scrollState.value ->
                scrollState.animateScrollTo((cursorTop - margin).coerceAtLeast(0f).toInt())
        }
    }

    Column(modifier = modifier.verticalScroll(scrollState)) {
        if (metaText.isNotBlank()) {
            Text(
                text = metaText,
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { headerHeight = it.size.height }
                    .padding(start = 22.dp, end = 16.dp, top = 6.dp),
                fontSize = 11.sp,
                lineHeight = 22.sp,
                color = gutterColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Row {
        Column(
            Modifier
                .width(40.dp)
                .padding(end = 8.dp, top = 10.dp)
        ) {
            if (gutter.isEmpty()) {
                val count = value.text.count { it == '\n' } + 1
                for (i in 1..count) {
                    Text(
                        text = "$i",
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.End,
                        fontSize = 12.sp,
                        lineHeight = 22.sp,
                        color = gutterColor
                    )
                }
            } else {
                gutter.forEach { entry ->
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(entry.height)
                            .clickable(enabled = entry.image != null) {
                                entry.image?.let { onImageClick(it.first, it.second) }
                            },
                        contentAlignment = Alignment.TopEnd
                    ) {
                        when {
                            entry.image != null -> FaIcon(
                                Fa.Image,
                                t("查看图片", "View image"),
                                size = 10.dp,
                                tint = MaterialTheme.colorScheme.primary
                            )

                            entry.number > 0 -> Text(
                                text = "${entry.number}",
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.End,
                                fontSize = 12.sp,
                                lineHeight = 22.sp,
                                color = gutterColor
                            )
                        }
                    }
                }
            }
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = minHeight)
                .padding(top = 10.dp, end = 12.dp)
                .then(
                    if (focusRequester != null) Modifier.focusRequester(focusRequester)
                    else Modifier
                )
                .onFocusChanged { onFocusChanged(it.isFocused) },
            textStyle = TextStyle(
                fontSize = 14.sp,
                lineHeight = 22.sp,
                color = textColor
            ),
            onTextLayout = {
                layout = it
                layoutText = value.text
            },
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary)
        )
        }
    }
}

// ---------------- 图片缩略图 ----------------

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MarkdownToolbar(
    aiExpanded: Boolean,
    listMode: MarkdownAction?,
    onToggleAi: () -> Unit,
    onLongPressAi: () -> Unit,
    onHeading: (Int) -> Unit,
    onAction: (MarkdownAction) -> Unit,
    onToggleList: (MarkdownAction) -> Unit,
    onDivider: () -> Unit,
    onStrikethrough: () -> Unit,
    onTodo: () -> Unit,
    onTable: () -> Unit,
    onTableEditor: () -> Unit,
    onImage: () -> Unit,
    openMenu: ToolbarMenu?,
    onMenuChange: (ToolbarMenu?) -> Unit
) {

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState())
                .padding(start = 6.dp, top = 4.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ToolButton(
                glyph = Fa.Heading,
                label = "标题（长按选级别）",
                active = openMenu == ToolbarMenu.Heading,
                onClick = {
                    onMenuChange(
                        if (openMenu == ToolbarMenu.Heading) null else ToolbarMenu.Heading
                    )
                }
            )
            ToolButton(Fa.Bold, "加粗") { onAction(MarkdownAction.Bold) }
            ToolButton(
                glyph = Fa.Wand,
                label = "格式",
                active = openMenu == ToolbarMenu.Format,
                onClick = {
                    onMenuChange(
                        if (openMenu == ToolbarMenu.Format) null else ToolbarMenu.Format
                    )
                }
            )
            ToolButton(Fa.QuoteLeft, "引用") { onAction(MarkdownAction.Quote) }
            ToolButton(Fa.Image, "图片") { onImage() }
            ToolButton(
                glyph = Fa.ListOl,
                label = "有序列表",
                active = listMode == MarkdownAction.OrderedList
            ) { onToggleList(MarkdownAction.OrderedList) }
            ToolButton(
                glyph = Fa.ListUl,
                label = "无序列表",
                active = listMode == MarkdownAction.UnorderedList
            ) { onToggleList(MarkdownAction.UnorderedList) }
            ToolButton(Fa.Minus, "分割线") { onDivider() }
            ToolButton(
                glyph = Fa.Table,
                label = t("表格（长按可视化填写）", "Table (long-press to edit)"),
                onLongClick = onTableEditor,
                onClick = onTable
            )
            ToolButton(
                glyph = Fa.Code,
                label = "代码（长按插代码块）",
                onLongClick = { onAction(MarkdownAction.CodeBlock) },
                onClick = { onAction(MarkdownAction.Code) }
            )
            ToolButton(Fa.Link, "链接") { onAction(MarkdownAction.Link) }
        }
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = if (aiExpanded) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .padding(end = 8.dp)
                .combinedClickable(
                    onClick = onToggleAi,
                    onLongClick = onLongPressAi
                )
        ) {
            Text(
                text = "AI",
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (aiExpanded) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ToolButton(
    glyph: String,
    label: String,
    active: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(
                if (active) MaterialTheme.colorScheme.primaryContainer
                else androidx.compose.ui.graphics.Color.Transparent
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 11.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        FaIcon(
            glyph,
            label,
            size = 14.dp,
            tint = if (active) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSurface
        )
    }
}

// ---------------- 表格选择（可拖动） ----------------

@Composable
private fun TablePickerDialog(
    onDismiss: () -> Unit,
    onConfirm: (Int, Int) -> Unit
) {
    val maxRows = 8
    val maxCols = 8
    var rows by remember { mutableStateOf(2) }
    var cols by remember { mutableStateOf(2) }
    val density = LocalDensity.current
    val cell = 26.dp
    val gap = 3.dp
    val pitchPx = with(density) { (cell + gap).toPx() }

    fun updateFrom(offset: Offset) {
        val c = (offset.x / pitchPx).toInt().coerceIn(0, maxCols - 1)
        val r = (offset.y / pitchPx).toInt().coerceIn(0, maxRows - 1)
        cols = (c + 1).coerceAtLeast(2)
        rows = (r + 1).coerceAtLeast(2)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(t("插入表格", "Insert table")) },
        text = {
            Column {
                Text(
                    t("$rows 行 × $cols 列（按住拖动选择）", "$rows rows × $cols cols (drag to select)"),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Box(
                    modifier = Modifier.pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            updateFrom(down.position)
                            down.consume()
                            var pressed = true
                            while (pressed) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull() ?: break
                                if (!change.pressed) break
                                updateFrom(change.position)
                                change.consume()
                                pressed = change.pressed
                            }
                        }
                    }
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                        for (r in 0 until maxRows) {
                            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                                for (c in 0 until maxCols) {
                                    val selected = r < rows && c < cols
                                    Box(
                                        Modifier
                                            .size(cell)
                                            .background(
                                                if (selected) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.surfaceVariant,
                                                RoundedCornerShape(4.dp)
                                            )
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(rows, cols) }) { Text(t("确定", "OK")) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(t("取消", "Cancel")) }
        }
    )
}

// ---------------- 可视化表格编辑 ----------------

@Composable
private fun TableEditorDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var cells by remember {
        mutableStateOf(
            List(3) { List(3) { "" } }
        )
    }
    var confirmRemoveRow by remember { mutableStateOf(false) }
    var confirmRemoveColumn by remember { mutableStateOf(false) }

    fun setCell(r: Int, c: Int, value: String) {
        cells = cells.mapIndexed { ri, row ->
            if (ri == r) row.mapIndexed { ci, v -> if (ci == c) value else v } else row
        }
    }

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
                        t("表格", "Table"),
                        modifier = Modifier.weight(1f),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center
                    )
                    TextButton(onClick = { onConfirm(buildTableMarkdown(cells)) }) {
                        Text(t("确定", "OK"))
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        t("${cells.size} 行 × ${cells.first().size} 列", "${cells.size} rows × ${cells.first().size} cols"),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = {
                        if (cells.size < 20) cells = cells + listOf(List(cells.first().size) { "" })
                    }) { Text(t("+行", "+Row"), fontSize = 12.sp) }
                    TextButton(onClick = {
                        if (cells.size <= 2) return@TextButton
                        val lastRowHasData = cells.last().any { it.isNotBlank() }
                        if (lastRowHasData) {
                            confirmRemoveRow = true
                        } else {
                            cells = cells.dropLast(1)
                        }
                    }) { Text(t("-行", "-Row"), fontSize = 12.sp) }
                    TextButton(onClick = {
                        if (cells.first().size < 8) cells = cells.map { it + "" }
                    }) { Text(t("+列", "+Col"), fontSize = 12.sp) }
                    TextButton(onClick = {
                        if (cells.first().size <= 2) return@TextButton
                        val lastColumn = cells.first().size - 1
                        val lastColHasData = cells.any { it.getOrNull(lastColumn)?.isNotBlank() == true }
                        if (lastColHasData) {
                            confirmRemoveColumn = true
                        } else {
                            cells = cells.map { it.dropLast(1) }
                        }
                    }) { Text(t("-列", "-Col"), fontSize = 12.sp) }
                }

                val sharedScroll = rememberScrollState()
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp)
                ) {
                    cells.indices.forEach { r ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(sharedScroll),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            cells[r].indices.forEach { c ->
                                OutlinedTextField(
                                    value = cells[r][c],
                                    onValueChange = { setCell(r, c, it) },
                                    modifier = Modifier.width(132.dp),
                                    singleLine = true,
                                    textStyle = TextStyle(fontSize = 13.sp),
                                    label = {
                                        Text(
                                            if (r == 0) t("表头${c + 1}", "H${c + 1}") else "R${r + 1}C${c + 1}",
                                            fontSize = 10.sp
                                        )
                                    }
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                }
                Text(
                    t("第一行作为表头，确定后转成 Markdown 表格插入编辑器", "First row becomes the header; converted to a Markdown table."),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )

                if (confirmRemoveRow) {
                    AlertDialog(
                        onDismissRequest = { confirmRemoveRow = false },
                        title = { Text(t("删除最后一行？", "Delete last row?")) },
                        text = { Text(t("这一行已经有内容，删除后无法恢复。", "This row has content and cannot be recovered.")) },
                        confirmButton = {
                            TextButton(onClick = {
                                cells = cells.dropLast(1)
                                confirmRemoveRow = false
                            }) { Text(t("删除", "Delete")) }
                        },
                        dismissButton = {
                            TextButton(onClick = { confirmRemoveRow = false }) { Text(t("取消", "Cancel")) }
                        }
                    )
                }

                if (confirmRemoveColumn) {
                    AlertDialog(
                        onDismissRequest = { confirmRemoveColumn = false },
                        title = { Text(t("删除最后一列？", "Delete last column?")) },
                        text = { Text(t("这一列已经有内容，删除后无法恢复。", "This column has content and cannot be recovered.")) },
                        confirmButton = {
                            TextButton(onClick = {
                                cells = cells.map { it.dropLast(1) }
                                confirmRemoveColumn = false
                            }) { Text(t("删除", "Delete")) }
                        },
                        dismissButton = {
                            TextButton(onClick = { confirmRemoveColumn = false }) { Text(t("取消", "Cancel")) }
                        }
                    )
                }
            }
        }
    }
}

// ---------------- 插入图片 ----------------

@Composable
private fun ImageInsertDialog(
    onDismiss: () -> Unit,
    onInsert: (String, String) -> Unit
) {
    val context = LocalContext.current
    var alt by remember { mutableStateOf("") }
    var src by remember { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            src = uri.toString()
            if (alt.isBlank()) alt = "图片"
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(t("插入图片", "Insert image")) },
        text = {
            Column {
                OutlinedButton(
                    onClick = { picker.launch(arrayOf("image/*")) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    FaIcon(Fa.Image, null, size = 14.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(t("上传图片", "Upload image"))
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (src.isBlank()) t("未选择图片", "No image selected") else t("已选择：${src.takeLast(30)}", "Selected: ${src.takeLast(30)}"),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = alt,
                    onValueChange = { alt = it },
                    label = { Text(t("标题", "Title")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = src,
                    onValueChange = { src = it },
                    label = { Text(t("链接", "Link")) },
                    placeholder = { Text(t("https://… 或 content://…", "https://… or content://…")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = src.isNotBlank(),
                onClick = { onInsert(alt, src) }
            ) { Text(t("插入", "Insert")) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(t("取消", "Cancel")) }
        }
    )
}

// ---------------- AI 面板 ----------------



@Composable
private fun ExportOption(title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        FaIcon(
            Fa.ChevronRight,
            null,
            size = 11.dp,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
