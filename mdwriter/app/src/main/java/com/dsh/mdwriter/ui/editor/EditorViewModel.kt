package com.dsh.mdwriter.ui.editor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import java.io.ByteArrayOutputStream
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dsh.mdwriter.data.AiRepository
import com.dsh.mdwriter.data.ChatMessageEntity
import com.dsh.mdwriter.data.DocumentEntity
import com.dsh.mdwriter.data.DocumentRepository
import com.dsh.mdwriter.data.FileStore
import com.dsh.mdwriter.data.SettingsRepository
import com.dsh.mdwriter.data.VersionEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch

data class PendingAttachment(
    val name: String,
    val kind: String,
    val text: String? = null,
    val truncated: Boolean = false,
    val imageBase64: String? = null,
    val imageId: String? = null,
    val imagePath: String? = null,
    val pages: List<com.dsh.mdwriter.data.AttachmentPage> = emptyList(),
    val totalPages: Int = 0,
    val size: Long = 0
)

data class PendingEdit(
    val summary: String,
    val preview: String,
    val newText: String,
    val newTitle: String? = null
)

enum class MarkdownAction {
    Heading, Bold, Italic, Quote, OrderedList, UnorderedList, Table, Code, CodeBlock, Link
}

class EditorViewModel(
    private val repo: DocumentRepository,
    private val ai: AiRepository,
    private val fileStore: FileStore,
    private val settings: SettingsRepository,
    private val docId: Long
) : ViewModel() {

    private val _text = MutableStateFlow(TextFieldValue(""))
    val text: StateFlow<TextFieldValue> = _text.asStateFlow()

    private val _title = MutableStateFlow("")
    val title: StateFlow<String> = _title.asStateFlow()

    private val _originalTitle = MutableStateFlow("")
    val originalTitle: StateFlow<String> = _originalTitle.asStateFlow()

    private val _preview = MutableStateFlow(false)
    val preview: StateFlow<Boolean> = _preview.asStateFlow()

    /**
     * AI 面板三段式：0 闭合 → 1 半屏 → 2 全屏 → 3 半屏 → 0 闭合
     */
    private val _aiCycle = MutableStateFlow(0)
    val aiCycle: StateFlow<Int> = _aiCycle.asStateFlow()

    val aiStage: StateFlow<Int> = _aiCycle.map { cycle ->
        when (cycle) {
            0 -> 0
            2 -> 2
            else -> 1
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /** 单击：开 / 关半屏 */
    fun toggleHalfAi() {
        _aiCycle.value = if (_aiCycle.value == 0) 1 else 0
    }

    /** 长按：直接进全屏 */
    fun openFullAi() {
        _aiCycle.value = 2
    }

    /** 全屏返回半屏 */
    fun backToHalfAi() {
        _aiCycle.value = 1
    }

    fun cycleAiStage() {
        _aiCycle.value = (_aiCycle.value + 1) % 4
    }

    fun collapseAiPanel() {
        _aiCycle.value = 0
    }

    fun expandAiPanel() {
        if (_aiCycle.value == 0) _aiCycle.value = 1
    }

    private val _aiThinking = MutableStateFlow(false)
    val aiThinking: StateFlow<Boolean> = _aiThinking.asStateFlow()

    private val _aiInput = MutableStateFlow("")
    val aiInput: StateFlow<String> = _aiInput.asStateFlow()

    /** 流式输出中的回答 / 思考 */
    private val _aiStreamText = MutableStateFlow("")
    val aiStreamText: StateFlow<String> = _aiStreamText.asStateFlow()

    private val _aiReasoning = MutableStateFlow("")
    val aiReasoning: StateFlow<String> = _aiReasoning.asStateFlow()

    private val _aiReasoningSeconds = MutableStateFlow(0)
    val aiReasoningSeconds: StateFlow<Int> = _aiReasoningSeconds.asStateFlow()

    /** 已发送的附件（图片转 base64，文件转文本） */
    private val _attachments = MutableStateFlow<List<PendingAttachment>>(emptyList())

    private val _smartSearch = MutableStateFlow(false)
    val smartSearch: StateFlow<Boolean> = _smartSearch.asStateFlow()

    val webSearchAvailable: StateFlow<Boolean> = settings.webSearchEnabled

    val imageGenAvailable: StateFlow<Boolean> = settings.imageGenEnabled

    /** 输入框「生图」弹窗里的默认参数（持久化在设置里） */
    val genRatio: StateFlow<String> = settings.genRatio
    val genArea: StateFlow<String> = settings.genArea
    val genCount: StateFlow<Int> = settings.genCount
    val genEnhance: StateFlow<Boolean> = settings.genEnhance

    private fun currentGenOptions(): com.dsh.mdwriter.data.GenOptions = com.dsh.mdwriter.data.GenOptions(
        n = settings.genCount.value,
        aspectRatio = settings.genRatio.value,
        area = settings.genArea.value,
        promptEnhanced = settings.genEnhance.value
    )

    fun setGenOptions(ratio: String, area: String, count: Int, enhance: Boolean) {
        settings.setGenOptions(ratio, area, count, enhance)
    }

    /** 直接在聊天里生成图片（不经过大模型） */
    fun generateImages(prompt: String, ratio: String, area: String, count: Int, enhance: Boolean) {
        val key = settings.imageGenKey.value.trim()
        if (!settings.imageGenEnabled.value || key.isEmpty()) {
            _attachmentError.value = "请先在设置中开启图片生成并填写 MiniMax Key"
            return
        }
        if (prompt.isBlank()) {
            _attachmentError.value = "请先输入图片描述"
            return
        }
        _aiInput.value = ""
        viewModelScope.launch {
            repo.addMessage(docId, "user", prompt)
            _aiThinking.value = true
            _aiStreamText.value = ""
            _aiWebHits.value = emptyList()
            _aiToolEvents.value = emptyList()
            try {
                val client = com.dsh.mdwriter.data.MiniMaxImageClient(key)
                val options = com.dsh.mdwriter.data.GenOptions(
                    n = count.coerceIn(1, 10),
                    aspectRatio = ratio,
                    area = area,
                    promptEnhanced = enhance
                )
                val results = withContext(Dispatchers.IO) { client.generate(prompt, options) }
                val saved = mutableListOf<com.dsh.mdwriter.data.ai.GeneratedImage>()
                val failures = mutableListOf<String>()
                results.forEach { image ->
                    if (image.error != null) {
                        failures += image.error
                        return@forEach
                    }
                    val bytes = withContext(Dispatchers.IO) { downloadBytes(image.url) }
                        ?: image.b64?.let { runCatching { Base64.decode(it, Base64.DEFAULT) }.getOrNull() }
                    val path = bytes?.let { fileStore.saveChatImage(docId, it) }
                    if (path == null) {
                        failures += "保存失败"
                    } else {
                        saved += com.dsh.mdwriter.data.ai.GeneratedImage(
                            id = path.substringAfterLast('/').substringBeforeLast('.'),
                            path = path,
                            revisedPrompt = image.revisedPrompt
                        )
                    }
                }
                val json = buildGeneratedImageJson(saved)
                if (saved.isEmpty()) {
                    repo.addMessage(
                        docId,
                        "assistant",
                        "生成失败：${failures.joinToString("; ").ifBlank { "未知错误" }}"
                    )
                } else {
                    repo.addMessage(
                        docId,
                        "assistant",
                        "已生成 ${saved.size} 张图片",
                        attachmentsJson = json
                    )
                }
            } catch (t: Throwable) {
                repo.addMessage(docId, "assistant", "生成失败：${t.message}")
            } finally {
                _aiThinking.value = false
            }
        }
    }

    private fun downloadBytes(url: String?): ByteArray? {
        if (url.isNullOrBlank()) return null
        return runCatching {
            val connection = (java.net.URL(url).openConnection() as java.net.HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 120_000
            }
            try {
                connection.inputStream.use { it.readBytes() }
            } finally {
                connection.disconnect()
            }
        }.getOrNull()
    }

    init {
        // 设置里关掉网页搜索后，输入框的智能搜索也同步关闭
        viewModelScope.launch {
            settings.webSearchEnabled.collect { enabled ->
                if (!enabled) _smartSearch.value = false
            }
        }
    }

    fun toggleSmartSearch() {
        if (!settings.webSearchEnabled.value) {
            _attachmentError.value = if (settings.resolvedLanguage() == "en") {
                "Enable web search in Settings first"
            } else {
                "请先在设置中开启网页搜索（设置 → 网页搜索与抓取）"
            }
            return
        }
        _smartSearch.value = !_smartSearch.value
    }

    private val _aiWebHits = MutableStateFlow<List<com.dsh.mdwriter.data.WebHit>>(emptyList())
    val aiWebHits: StateFlow<List<com.dsh.mdwriter.data.WebHit>> = _aiWebHits.asStateFlow()

    private val _aiToolEvents = MutableStateFlow<List<com.dsh.mdwriter.data.ai.ToolEvent>>(emptyList())
    val aiToolEvents: StateFlow<List<com.dsh.mdwriter.data.ai.ToolEvent>> = _aiToolEvents.asStateFlow()

    private val _aiFetched = MutableStateFlow(0)
    val aiFetched: StateFlow<Int> = _aiFetched.asStateFlow()

    private val _attachmentError = MutableStateFlow<String?>(null)
    val attachmentError: StateFlow<String?> = _attachmentError.asStateFlow()

    fun clearAttachmentError() {
        _attachmentError.value = null
    }
    val attachments: StateFlow<List<PendingAttachment>> = _attachments.asStateFlow()

    /** 列表模式：激活后回车自动续写序号 / 圆点 */
    private val _listMode = MutableStateFlow<MarkdownAction?>(null)
    val listMode: StateFlow<MarkdownAction?> = _listMode.asStateFlow()

    /** AI 正在做什么（读第几行、改第几行…） */
    private val _aiStatus = MutableStateFlow<String?>(null)
    val aiStatus: StateFlow<String?> = _aiStatus.asStateFlow()

    /** AI 生成但还没应用的修改 */
    private val _pendingEdit = MutableStateFlow<PendingEdit?>(null)
    val pendingEdit: StateFlow<PendingEdit?> = _pendingEdit.asStateFlow()

    /** 上下文用量 / 缓存命中，用来验证前缀缓存是否生效 */
    private val _cacheInfo = MutableStateFlow<String?>(null)
    val cacheInfo: StateFlow<String?> = _cacheInfo.asStateFlow()

    /** 导出长图是否带时间戳 */
    val imageTimestamp: StateFlow<Boolean> = settings.imageTimestamp

    /** 编辑器背景（default / warm / green） */
    val editorBackground: StateFlow<String> = settings.editorBackground

    /** 深度思考开关 */
    private val _thinkingEnabled = MutableStateFlow(false)
    val thinkingEnabled: StateFlow<Boolean> = _thinkingEnabled.asStateFlow()

    fun setThinkingEnabled(enabled: Boolean) {
        _thinkingEnabled.value = enabled
    }

    val document: StateFlow<DocumentEntity?> = repo.observeDocument(docId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val messages: StateFlow<List<ChatMessageEntity>> = repo.observeMessages(docId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val versions: StateFlow<List<VersionEntity>> = repo.observeVersions(docId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** 文档创建时间与所属分组名（预览页展示） */
    val documentCreatedAt: StateFlow<Long> = repo.observeDocument(docId)
        .map { it?.createdAt ?: 0L }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

    val documentUpdatedAt: StateFlow<Long> = repo.observeDocument(docId)
        .map { it?.updatedAt ?: 0L }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

    // ---------------- 撤销 / 重做 ----------------
    private val undoStack = ArrayDeque<TextFieldValue>()
    private val redoStack = ArrayDeque<TextFieldValue>()
    private var lastUndoAt = 0L

    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()

    private val _canRedo = MutableStateFlow(false)
    val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()

    private fun recordForUndo(previous: TextFieldValue) {
        val now = System.currentTimeMillis()
        if (now - lastUndoAt > 700 || undoStack.isEmpty()) {
            undoStack.addLast(previous)
            if (undoStack.size > 120) undoStack.removeFirst()
        }
        lastUndoAt = now
        redoStack.clear()
        _canUndo.value = undoStack.isNotEmpty()
        _canRedo.value = redoStack.isNotEmpty()
    }

    fun undo() {
        val previous = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(_text.value)
        _text.value = previous
        _canUndo.value = undoStack.isNotEmpty()
        _canRedo.value = redoStack.isNotEmpty()
        scheduleSave()
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(_text.value)
        _text.value = next
        _canUndo.value = undoStack.isNotEmpty()
        _canRedo.value = redoStack.isNotEmpty()
        scheduleSave()
    }

    val groupName: StateFlow<String> = kotlinx.coroutines.flow.combine(
        repo.observeDocument(docId),
        repo.groups
    ) { doc, groups ->
        groups.firstOrNull { it.id == doc?.groupId }?.name ?: "默认分组"
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "默认分组")

    /** 每条 AI 消息对应的思考内容 */
    val reasoningMap: StateFlow<Map<Long, com.dsh.mdwriter.data.ReasoningEntity>> =
        repo.observeReasoning(docId)
            .map { list -> list.associateBy { it.messageId } }
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5_000),
                emptyMap()
            )

    private var saveJob: Job? = null
    private var loaded = false

    init {
        viewModelScope.launch {
            val doc = repo.getDocument(docId) ?: return@launch
            _title.value = doc.title
            _originalTitle.value = doc.title
            val content = fileStore.read(docId) ?: doc.content
            setText(TextFieldValue(content, TextRange(0)))
            loaded = true
        }
        // 按设置里的间隔自动留历史版本（最低 5 分钟）
        viewModelScope.launch {
            while (isActive) {
                val minutes = settings.versionIntervalMinutes.value.coerceAtLeast(5)
                delay(minutes * 60_000L)
                if (loaded) {
                    repo.saveWithVersion(
                        docId, _title.value, _text.value.text, settings.maxVersions.value
                    )
                }
            }
        }
    }

    // ---------------- 编辑 ----------------

    fun onTextChange(value: TextFieldValue) {
        // 用户自己改过内容后，之前的 AI 修改建议就过期了
        if (_pendingEdit.value != null) _pendingEdit.value = null
        val old = _text.value
        if (value.text != old.text) recordForUndo(old)
        val mode = _listMode.value
        // 回车且处于列表模式：自动补下一行标记
        if (mode != null && value.text.length == old.text.length + 1) {
            val pos = value.selection.min
            if (pos in 1..value.text.length && value.text[pos - 1] == '\n') {
                val marker = if (mode == MarkdownAction.OrderedList) {
                    nextOrderedMarker(value.text, pos - 1)
                } else {
                    "- "
                }
                val newText = value.text.substring(0, pos) + marker + value.text.substring(pos)
                setText(TextFieldValue(newText, TextRange(pos + marker.length)))
                scheduleSave()
                return
            }
        }
        _text.value = value
        scheduleSave()
    }


    /** 所有程序化改文本都走这里，保证撤销/重做可用 */
    private fun setText(value: TextFieldValue) {
        val old = _text.value
        if (value.text != old.text) recordForUndo(old)
        _text.value = value
        scheduleSave()
    }

    private fun nextOrderedMarker(text: String, breakPos: Int): String {
        val searchFrom = if (breakPos == 0) 0 else breakPos - 1
        val lineStart = text.lastIndexOf('\n', searchFrom).let { if (it < 0) 0 else it + 1 }
        val line = text.substring(lineStart, breakPos)
        val number = Regex("^\\s*(\\d+)\\.\\s").find(line)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        return "${number + 1}. "
    }

    fun toggleListMode(action: MarkdownAction) {
        if (_listMode.value == action) {
            _listMode.value = null
        } else {
            _listMode.value = action
            insertLinePrefix(if (action == MarkdownAction.OrderedList) "1. " else "- ")
        }
    }

    fun applyHeading(level: Int) {
        insertLinePrefix("#".repeat(level.coerceIn(1, 6)) + " ")
    }

    fun insertDivider() {
        insertBlock("\n\n---\n\n")
    }

    fun insertStrikethrough() {
        insertAround("~~", "~~", "删除线")
    }

    fun insertTodo() {
        insertLinePrefix("- [ ] ")
    }

    fun insertDoneTodo() {
        insertLinePrefix("- [x] ")
    }

    /** 点空白处时把光标移到末尾 */
    fun moveCursorToEnd() {
        val current = _text.value
        if (current.selection.max != current.text.length) {
            _text.value = current.copy(selection = TextRange(current.text.length))
        }
    }

    fun insertRaw(markdown: String) {
        if (markdown.isBlank()) return
        insertBlock("\n$markdown\n")
    }

    fun onTitleChange(value: String) {
        _title.value = value
        scheduleSave()
    }

    private fun scheduleSave() {
        if (!loaded) return
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(700)
            persist()
        }
    }

    private suspend fun persist() {
        if (!loaded) return
        repo.saveContent(docId, _title.value, _text.value.text)
    }

    /** 离开编辑器时调用：落盘 + 留一个历史版本 */
    fun saveNow() {
        viewModelScope.launch {
            if (!loaded) return@launch
            repo.saveWithVersion(docId, _title.value, _text.value.text, settings.maxVersions.value)
        }
    }

    /** 从版本页恢复后回到编辑器时，把内容同步回来 */
    fun syncFromStorage() {
        if (!loaded) return
        viewModelScope.launch {
            val doc = repo.getDocument(docId) ?: return@launch
            val content = fileStore.read(docId) ?: doc.content
            if (content != _text.value.text) {
                setText(TextFieldValue(content, TextRange(content.length)))
            }
            if (doc.title != _title.value) _title.value = doc.title
        }
    }

    fun togglePreview() {
        _preview.value = !_preview.value
        if (_preview.value) {
            // 纯预览：收起 AI 面板
            _aiCycle.value = 0
        }
    }

    // ---------------- Markdown 语法插入 ----------------

    fun apply(action: MarkdownAction) {
        when (action) {
            MarkdownAction.Heading -> insertLinePrefix("# ")
            MarkdownAction.Quote -> insertLinePrefix("> ")
            MarkdownAction.OrderedList -> insertLinePrefix("1. ")
            MarkdownAction.UnorderedList -> insertLinePrefix("- ")
            MarkdownAction.Bold -> insertAround("**", "**", "加粗文字")
            MarkdownAction.Italic -> insertAround("*", "*", "斜体文字")
            MarkdownAction.Code -> insertAround("`", "`", "code")
            MarkdownAction.CodeBlock -> insertCodeBlock()
            MarkdownAction.Link -> insertAround("[", "](https://)", "链接文字")
            MarkdownAction.Table -> insertTable(2, 2)
        }
    }

    fun insertTable(rows: Int, cols: Int) {
        val rowCount = rows.coerceAtLeast(2)
        val colCount = cols.coerceAtLeast(2)
        val sb = StringBuilder("\n|")
        for (i in 0 until colCount) sb.append(" 列${i + 1} |")
        sb.append("\n|")
        for (i in 0 until colCount) sb.append(" --- |")
        sb.append("\n")
        for (i in 0 until rowCount - 1) {
            sb.append("|")
            for (j in 0 until colCount) sb.append("  |")
            sb.append("\n")
        }
        insertBlock(sb.toString())
    }

    fun insertImage(alt: String, src: String) {
        if (src.isBlank()) return
        insertBlock("\n![${alt.replace("]", "").trim()}](${src.trim()})\n")
    }

    private fun insertCodeBlock() {
        val value = _text.value
        val cursor = value.selection.max
        val block = "\n```\n\n```\n"
        val newText = value.text.substring(0, cursor) + block + value.text.substring(cursor)
        setText(TextFieldValue(newText, TextRange(cursor + 5)))
        scheduleSave()
    }

    private fun insertAround(prefix: String, suffix: String, placeholder: String) {
        val value = _text.value
        val start = value.selection.min
        val end = value.selection.max
        val selected = value.text.substring(start, end)
        val body = if (selected.isEmpty()) placeholder else selected
        val newText = value.text.replaceRange(start, end, prefix + body + suffix)
        val cursor = start + prefix.length + body.length
        setText(TextFieldValue(newText, TextRange(cursor)))
        scheduleSave()
    }

    private fun insertLinePrefix(prefix: String) {
        val value = _text.value
        val cursor = value.selection.min
        val idx = value.text.lastIndexOf('\n', if (cursor == 0) 0 else cursor - 1)
        val lineStart = if (idx < 0) 0 else idx + 1
        val newText = StringBuilder(value.text).insert(lineStart, prefix).toString()
        setText(TextFieldValue(newText, TextRange(cursor + prefix.length)))
        scheduleSave()
    }

    private fun insertBlock(block: String) {
        val value = _text.value
        val cursor = value.selection.max
        val newText = value.text.substring(0, cursor) + block + value.text.substring(cursor)
        setText(TextFieldValue(newText, TextRange(cursor + block.length)))
        scheduleSave()
    }

    // ---------------- AI ----------------

    fun setAiInput(value: String) {
        _aiInput.value = value
    }

    fun sendToAi() {
        val input = _aiInput.value.trim()
        if (input.isEmpty() || _aiThinking.value) return
        _aiInput.value = ""
        val attachmentList = _attachments.value
        _attachments.value = emptyList()
        val extraContext = attachmentList.filter { it.kind == "text" }
            .mapNotNull { it.text }
            .joinToString("\n\n")
            .ifBlank { null }
        val imagePath = attachmentList.firstOrNull { it.kind == "image" }?.imagePath
        val genSettings = buildImageGenSettingsInfo()
        val attachmentInfo = listOfNotNull(
            buildAttachmentInfo(attachmentList),
            genSettings
        ).joinToString("\n").ifBlank { null }
        val attachmentsJson = buildAttachmentsJson(attachmentList)

        viewModelScope.launch {
            val historyEntities = messages.value
            repo.addMessage(
                docId = docId,
                role = "user",
                content = input,
                imagePath = imagePath,
                attachmentInfo = attachmentInfo,
                attachmentsJson = attachmentsJson
            )
            _aiThinking.value = true
            _aiStreamText.value = ""
            _aiReasoning.value = ""
            _aiReasoningSeconds.value = 0
            _aiWebHits.value = emptyList()
            _aiFetched.value = 0
            _aiToolEvents.value = emptyList()
            val reasoningStart = System.currentTimeMillis()
            try {
                val thinkingOn = _thinkingEnabled.value
                val agent = ai.agent(
                    documentText = _text.value.text,
                    documentTitle = _title.value,
                    thinking = thinkingOn,
                    reasoningByMessage = reasoningMap.value
                        .mapValues { entry -> entry.value.reasoning },
                    resolveImage = { id ->
                        runCatching {
                            fileStore.chatImageFile(docId, id)?.readBytes()
                        }.getOrNull()
                    },
                    onWebSearch = { hits, total ->
                        _aiWebHits.value = _aiWebHits.value + hits.filter { hit ->
                            _aiWebHits.value.none { it.url == hit.url }
                        }
                    },
                    onWebFetch = { count -> _aiFetched.value = count },
                    saveImageBytes = { bytes -> fileStore.saveChatImage(docId, bytes) },
                    genDefaults = currentGenOptions(),
                    onToolEvent = { event ->
                        val current = _aiToolEvents.value
                        _aiToolEvents.value = if (event.status == "running") {
                            current + event
                        } else {
                            val index = current.indexOfLast {
                                it.name == event.name && it.status == "running"
                            }
                            if (index >= 0) {
                                current.toMutableList().also { it[index] = event }
                            } else {
                                current + event
                            }
                        }
                    },
                    allowWeb = _smartSearch.value,
                    onDelta = { delta -> _aiStreamText.value = _aiStreamText.value + delta },
                    onReasoning = if (thinkingOn) {
                        { delta ->
                            _aiReasoning.value = _aiReasoning.value + delta
                            _aiReasoningSeconds.value =
                                ((System.currentTimeMillis() - reasoningStart) / 1000)
                                    .toInt().coerceAtLeast(1)
                        }
                    } else {
                        null
                    }
                )
                if (agent == null) {
                    val reply = ai.mockReply(historyEntities, input, _title.value, _text.value.text)
                    repo.addMessage(docId, "assistant", reply)
                } else {
                    val turnStart = System.currentTimeMillis()
                    val result = agent.run(
                        history = historyEntities,
                        input = input,
                        extraContext = extraContext,
                        imageBase64 = null,
                        currentAttachmentInfo = attachmentInfo,
                        reasoningByMessage = reasoningMap.value
                            .mapValues { entry -> entry.value.reasoning }
                    ) { status -> _aiStatus.value = status }
                    _aiStatus.value = null
                    val usageText = if (result.promptTokens > 0) {
                        if (settings.resolvedLanguage() == "en") {
                            "${result.promptTokens} tokens · cache hit ${result.cacheHitTokens}"
                        } else {
                            "上下文 ${result.promptTokens} tokens · 缓存命中 ${result.cacheHitTokens}"
                        }
                    } else null
                    _cacheInfo.value = usageText
                    val assistantId = repo.addMessage(
                        docId,
                        "assistant",
                        result.reply.ifBlank {
                            if (result.editedText != null) "已经按你的要求改好了。" else "（空回复）"
                        },
                        usageInfo = usageText,
                        webJson = buildWebJson(result.webHits, result.fetchedPages, result.fetchedUrls),
                        toolEventsJson = buildToolEventsJson(
                            result.toolEvents,
                            ((System.currentTimeMillis() - turnStart) / 1000).toInt()
                        ),
                        attachmentsJson = buildGeneratedImageJson(result.generatedImages)
                    )
                    if (thinkingOn && result.reasoning.isNotBlank()) {
                        repo.saveReasoning(
                            assistantId,
                            result.reasoning,
                            _aiReasoningSeconds.value.coerceAtLeast(1)
                        )
                    }

                    val hasText = result.editedText != null
                    val hasTitle = result.newTitle != null
                    if (hasText && settings.autoApplyEdits.value) {
                        val previous = _text.value.text
                        _text.value = TextFieldValue(
                            result.editedText!!,
                            TextRange(result.editedText.length)
                        )
                        repo.snapshotVersion(
                            docId, _title.value, previous, settings.maxVersions.value
                        )
                        repo.saveContent(docId, _title.value, result.editedText)
                    }
                    if (hasTitle && settings.autoApplyEdits.value) {
                        repo.rename(docId, result.newTitle!!)
                        _title.value = result.newTitle
                    }
                    if (!settings.autoApplyEdits.value && (hasText || hasTitle)) {
                        val titleNote = result.newTitle?.let {
                            if (settings.resolvedLanguage() == "en") "Rename to \"$it\"" else "改名为「$it」"
                        }
                        _pendingEdit.value = PendingEdit(
                            summary = listOfNotNull(titleNote, result.editSummary)
                                .joinToString(" · ")
                                .ifBlank {
                                    if (settings.resolvedLanguage() == "en") "Changes generated" else "已生成修改"
                                },
                            preview = result.editPreview,
                            newText = result.editedText ?: _text.value.text,
                            newTitle = result.newTitle
                        )
                    }
                }
            } catch (t: Throwable) {
                repo.addMessage(
                        docId,
                        "assistant",
                        if (settings.resolvedLanguage() == "en") "Request failed: ${t.message}" else "调用失败：${t.message}"
                    )
            } finally {
                _aiStatus.value = null
                _aiThinking.value = false
                _aiStreamText.value = ""
            }
        }
    }

    // ---------------- 附件 ----------------

    fun addAttachment(context: Context, uri: Uri) {
        if (!com.dsh.mdwriter.data.AttachmentParser.isSupported(context, uri)) {
            val name = com.dsh.mdwriter.data.AttachmentParser.displayName(context, uri)
            _attachmentError.value = "不支持解析该文件：$name"
            return
        }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                com.dsh.mdwriter.data.AttachmentParser.parse(
                    context = context.applicationContext,
                    uri = uri,
                    docId = docId,
                    pdfPageLimit = settings.pdfPages.value,
                    fileStore = fileStore
                )
            }
            when (result) {
                is com.dsh.mdwriter.data.ParseResult.Ok -> {
                    val parsed = result.attachment
                    _attachments.value = _attachments.value + PendingAttachment(
                        name = parsed.name,
                        kind = parsed.kind,
                        text = parsed.text,
                        truncated = parsed.truncated,
                        imageId = parsed.imageId,
                        imagePath = parsed.imagePath,
                        pages = parsed.pages,
                        totalPages = parsed.totalPages,
                        size = parsed.size
                    )
                }
                is com.dsh.mdwriter.data.ParseResult.Unsupported ->
                    _attachmentError.value = "不支持解析该文件：${result.name}"
                is com.dsh.mdwriter.data.ParseResult.Failed ->
                    _attachmentError.value = "解析失败：${result.name}"
            }
        }
    }

    fun addImageBitmap(bitmap: Bitmap) {
        viewModelScope.launch {
            val path = withContext(Dispatchers.IO) {
                runCatching {
                    val scaled = if (bitmap.width > 1200) {
                        val h = (bitmap.height * 1200f / bitmap.width).toInt().coerceAtLeast(1)
                        Bitmap.createScaledBitmap(bitmap, 1200, h, true)
                    } else {
                        bitmap
                    }
                    val bytes = java.io.ByteArrayOutputStream().use { out ->
                        scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
                        out.toByteArray()
                    }
                    repo.saveChatImage(docId, bytes)
                }.getOrNull()
            }
            if (path != null) {
                val id = path.substringAfterLast('/').substringBeforeLast('.')
                _attachments.value = _attachments.value + PendingAttachment(
                    name = "拍照.jpg",
                    kind = "image",
                    imageId = id,
                    imagePath = path
                )
            }
        }
    }

    fun removeAttachment(index: Int) {
        _attachments.value = _attachments.value.filterIndexed { i, _ -> i != index }
    }

    /** 给模型看的附件描述：只有 id / 名字 / 页数，图片需要时用 read_image 取 */
    private fun buildAttachmentInfo(list: List<PendingAttachment>): String? {
        if (list.isEmpty()) return null
        val lines = list.mapIndexed { index, item ->
            when (item.kind) {
                "image" -> "${index + 1}) 图片 id=${item.imageId}，name=${item.name}，${item.size / 1024}KB"
                "pdf" -> "${index + 1}) PDF「${item.name}」共 ${item.totalPages} 页，已把前 ${item.pages.size} 页转成图片，" +
                    "id ${item.pages.firstOrNull()?.id} 到 ${item.pages.lastOrNull()?.id}"
                else -> "${index + 1}) 文本文件「${item.name}」内容已附在下方附件正文里" +
                    if (item.truncated) "（仅前 ${com.dsh.mdwriter.data.AttachmentParser.MAX_TEXT} 字符）" else ""
            }
        }
        return "〔附件：用户上传了 ${list.size} 个文件\n" + lines.joinToString("\n") +
            "\n需要查看图片或 PDF 页面时调用 read_image，参数 id 传对应值。〕"
    }

    /** 联网搜索结果的持久化 JSON */
    private fun buildWebJson(
        hits: List<com.dsh.mdwriter.data.WebHit>,
        fetchedPages: Int,
        fetchedUrls: List<String> = emptyList()
    ): String? {
        if (hits.isEmpty()) return null
        val array = JSONArray()
        hits.forEach { hit ->
            array.put(
                JSONObject()
                    .put("title", hit.title)
                    .put("url", hit.url)
                    .put("snippet", hit.snippet)
                    .put("site", hit.siteName.orEmpty())
                    .put("icon", hit.siteIcon.orEmpty())
                    .put("date", hit.date.orEmpty())
            )
        }
        return JSONObject()
            .put("results", array)
            .put("fetched", fetchedPages)
            .put("pages", JSONArray().apply { fetchedUrls.forEach { put(it) } })
            .toString()
    }

    /** 让模型知道输入框里的生图参数 */
    private fun buildImageGenSettingsInfo(): String? {
        if (!settings.imageGenEnabled.value) return null
        val ratio = settings.genRatio.value
        val area = settings.genArea.value
        val count = settings.genCount.value
        val enhance = settings.genEnhance.value
        val en = settings.resolvedLanguage() == "en"
        return if (en) {
            "〔Image settings chosen by the user: aspect_ratio=$ratio, area=$area, n=$count, " +
                "prompt_enhancement=${if (enhance) "on" else "off"}. " +
                "Use these when calling images_generations / images_edits unless the user says otherwise.〕"
        } else {
            "〔用户当前生图设置：比例=$ratio，分辨率=$area，数量=$count，" +
                "Prompt增强=${if (enhance) "开启" else "关闭"}。" +
                "调用 images_generations / images_edits 时沿用这些参数，除非用户另有说明。〕"
        }
    }

    /** 生成的图片 → attachmentsJson（聊天里直接展示） */
    private fun buildGeneratedImageJson(
        images: List<com.dsh.mdwriter.data.ai.GeneratedImage>
    ): String? {
        if (images.isEmpty()) return null
        val array = JSONArray()
        images.forEachIndexed { index, image ->
            array.put(
                JSONObject()
                    .put("kind", "image")
                    .put("name", "generated_${index + 1}.jpg")
                    .put("id", image.id)
                    .put("path", image.path)
                    .put("rp", image.revisedPrompt)
                    .put("dim", image.width)
            )
        }
        return array.toString()
    }

    /** 工具调用痕迹 JSON */
    private fun buildToolEventsJson(
        events: List<com.dsh.mdwriter.data.ai.ToolEvent>,
        seconds: Int
    ): String? {
        if (events.isEmpty()) return null
        val array = JSONArray()
        events.forEach { event ->
            array.put(
                JSONObject()
                    .put("n", event.name)
                    .put("d", event.detail)
                    .put("s", event.status)
                    .put("c", event.extra)
                    .put("r", event.result)
            )
        }
        return JSONObject()
            .put("events", array)
            .put("seconds", seconds)
            .toString()
    }

    /** 消息里保存的附件展示 JSON（图片路径、PDF 页、文本正文） */
    private fun buildAttachmentsJson(list: List<PendingAttachment>): String? {
        if (list.isEmpty()) return null
        val array = JSONArray()
        list.forEach { item ->
            val json = JSONObject()
            json.put("kind", item.kind)
            json.put("name", item.name)
            json.put("size", item.size)
            when (item.kind) {
                "image" -> {
                    json.put("id", item.imageId)
                    json.put("path", item.imagePath)
                }
                "pdf" -> {
                    json.put("total", item.totalPages)
                    val pages = JSONArray()
                    item.pages.forEach { page ->
                        pages.put(JSONObject().put("id", page.id).put("path", page.path))
                    }
                    json.put("pages", pages)
                }
                else -> {
                    json.put("text", item.text.orEmpty())
                    json.put("truncated", item.truncated)
                }
            }
            array.put(json)
        }
        return array.toString()
    }

    private fun encodeImage(bitmap: Bitmap, maxWidth: Int = 1000): String? = runCatching {
        val scaled = if (bitmap.width > maxWidth) {
            val height = (bitmap.height * maxWidth.toFloat() / bitmap.width).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(bitmap, maxWidth, height, true)
        } else {
            bitmap
        }
        val output = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 85, output)
        Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
    }.getOrNull()

    fun applyPendingEdit() {
        val pending = _pendingEdit.value ?: return
        val previous = _text.value.text
        _pendingEdit.value = null
        pending.newTitle?.let { title ->
            viewModelScope.launch { repo.rename(docId, title) }
            _title.value = title
        }
        _text.value = TextFieldValue(pending.newText, TextRange(pending.newText.length))
        viewModelScope.launch {
            repo.snapshotVersion(docId, _title.value, previous, settings.maxVersions.value)
            repo.saveContent(docId, _title.value, pending.newText)
        }
    }

    fun discardPendingEdit() {
        _pendingEdit.value = null
    }

    /** AI 续写直接落到正文末尾 */
    private fun appendToBody(reply: String) {
        val current = _text.value.text.trimEnd()
        val sep = if (current.isEmpty()) "" else "\n\n"
        val merged = current + sep + reply.trim() + "\n"
        setText(TextFieldValue(merged, TextRange(merged.length)))
        viewModelScope.launch { persist() }
    }

    fun insertAssistantToBody(content: String) {
        appendToBody(content)
    }

    fun clearAiHistory() {
        viewModelScope.launch { repo.clearMessages(docId) }
    }

    fun renameDocument(title: String) {
        _title.value = title
        viewModelScope.launch {
            val fallback = if (settings.resolvedLanguage() == "en") "Untitled note" else "未命名文档"
            repo.rename(docId, title.ifBlank { fallback })
        }
    }
}
