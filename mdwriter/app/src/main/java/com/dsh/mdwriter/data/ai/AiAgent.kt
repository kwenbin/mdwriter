package com.dsh.mdwriter.data.ai

import android.util.Base64
import com.dsh.mdwriter.data.ChatMessageEntity
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 协作式 AI：模型通过工具读写文档、按需查看图片、检索历史。
 * 图片不进上下文（只留 id 和描述），需要时用 read_image 取，避免请求体膨胀。
 */
class AiAgent(
    private val client: AiCompletionClient,
    private val document: TextDocument,
    private val onDelta: ((String) -> Unit)? = null,
    private val onReasoning: ((String) -> Unit)? = null,
    /** 按图片 id 取原始字节（由 ViewModel 提供，知道当前文档 id） */
    private val resolveImage: (String) -> ByteArray? = { null },
    /** 回答语言：中文 / English */
    private val answerLanguage: String = "中文",
    /** 联网搜索与抓取（未配置时为 null，工具不暴露给模型） */
    private val webClient: com.dsh.mdwriter.data.WebToolsClient? = null,
    private val webCount: Int = 10,
    private val onWebSearch: ((List<com.dsh.mdwriter.data.WebHit>, Int) -> Unit)? = null,
    private val onWebFetch: ((Int) -> Unit)? = null,
    /** 工具调用痕迹回调（running / done） */
    private val onToolEvent: ((ToolEvent) -> Unit)? = null,
    /** MiniMax 图片客户端（未启用为 null） */
    private val imageClient: com.dsh.mdwriter.data.MiniMaxImageClient? = null,
    /** 下载远程图片并保存，返回内部路径 */
    private val saveRemoteImage: ((String) -> String?) = { null },
    /** 用字节保存图片，返回内部路径 */
    private val saveImageBytes: ((ByteArray) -> String?) = { null },
    /** 生图默认参数（来自输入框的“生图”设置） */
    private val genDefaults: com.dsh.mdwriter.data.GenOptions =
        com.dsh.mdwriter.data.GenOptions()
) {

    private val webHits = mutableListOf<com.dsh.mdwriter.data.WebHit>()
    private val generatedImages = mutableListOf<GeneratedImage>()
    private var fetchedPages = 0
    private val fetchedUrls = mutableListOf<String>()
    private val toolEvents = mutableListOf<ToolEvent>()

    private val reasoningBuffer = StringBuilder()

    private class ToolOutput(
        val text: String,
        val imageBase64: String? = null,
        val label: String = ""
    )

    suspend fun run(
        history: List<ChatMessageEntity>,
        input: String,
        extraContext: String? = null,
        imageBase64: String? = null,
        currentAttachmentInfo: String? = null,
        reasoningByMessage: Map<Long, String> = emptyMap(),
        onStatus: (String) -> Unit = {}
    ): AiAgentResult {
        val messages = mutableListOf<AiMessage>()
        messages += AiMessage("system", SYSTEM_PROMPT + "\n\n回答语言：$answerLanguage。")
        history.takeLast(12).forEach { message ->
            val base = if (message.role == "user") {
                withTime(message.content, message.createdAt)
            } else {
                message.content
            }
            val content = if (message.role == "user" && !message.attachmentInfo.isNullOrBlank()) {
                "$base\n\n${message.attachmentInfo}"
            } else {
                base
            }
            if (content.isNotBlank()) {
                messages += AiMessage(
                    role = if (message.role == "assistant") "assistant" else "user",
                    content = content,
                    reasoningContent = if (message.role == "assistant") {
                        reasoningByMessage[message.id]
                    } else {
                        null
                    }
                )
                // 历史里的工具调用结果（含生成图片 id / revised_prompt）作为系统消息给模型，不进入界面文本
                if (message.role == "assistant") {
                    describeToolHistory(message.toolEventsJson)?.let { note ->
                        messages += AiMessage("system", note)
                    }
                }
            }
        }

        val userContent = buildString {
            append(input)
            if (!extraContext.isNullOrBlank()) {
                append("\n\n[附件内容，供你参考，不需要复述]\n")
                append(extraContext.take(12_000))
            }
            if (!currentAttachmentInfo.isNullOrBlank()) {
                append("\n\n").append(currentAttachmentInfo)
            }
        }
        messages += AiMessage(
            role = "user",
            content = withTime(userContent, System.currentTimeMillis()),
            imageBase64 = imageBase64
        )

        webHits.clear()
        fetchedPages = 0
        fetchedUrls.clear()
        toolEvents.clear()
        generatedImages.clear()
        var promptTokens = 0
        var cacheHit = 0
        var reply = ""
        var rounds = 0

        while (rounds < MAX_ROUNDS) {
            onStatus(if (rounds == 0) "思考中…" else "继续处理…")
            val roundReasoning = StringBuilder()
            val completion = client.complete(
                messages,
                AiTools.build(webClient != null, imageClient != null),
                onDelta = onDelta,
                onReasoning = { delta ->
                    roundReasoning.append(delta)
                    reasoningBuffer.append(delta)
                    onReasoning?.invoke(delta)
                }
            )
            promptTokens += completion.promptTokens
            cacheHit += completion.cacheHitTokens

            if (completion.toolCalls.isEmpty()) {
                reply = completion.content.trim().ifBlank { "（AI 没有返回内容）" }
                break
            }

            messages += AiMessage(
                role = "assistant",
                content = completion.content,
                toolCalls = completion.toolCalls,
                reasoningContent = roundReasoning.toString().ifBlank { null }
            )
            completion.toolCalls.forEach { call ->
                onStatus(statusText(call))
                val detail = detailOf(call)
                val extra = extraOf(call)
                emitToolEvent(ToolEvent(call.name, detail, "running", extra))
                val output = executeTool(call, history)
                emitToolEvent(
                    ToolEvent(call.name, detail, "done", extra, output.text.take(2000))
                )
                messages += AiMessage(
                    role = "tool",
                    content = output.text,
                    toolCallId = call.id
                )
                // 工具角色只能放文本，图片作为紧随其后的一条用户消息注入
                output.imageBase64?.let { encoded ->
                    messages += AiMessage(
                        role = "user",
                        content = "（系统：这是附件图片 ${output.label} 的实际内容，请据此回答用户）",
                        imageBase64 = encoded
                    )
                }
            }
            rounds++
            if (rounds >= MAX_ROUNDS) {
                reply = completion.content.trim().ifBlank {
                    "我读完了文档，但还没得出结论（已达到工具调用上限）。可以再问一次，我会接着处理。"
                }
            }
        }

        if (reply.isBlank()) reply = "（AI 没有返回内容）"

        return AiAgentResult(
            reply = reply,
            editedText = if (document.hasEdits()) document.text() else null,
            editSummary = document.changeSummary(),
            editPreview = document.changePreview(),
            promptTokens = promptTokens,
            cacheHitTokens = cacheHit,
            reasoning = reasoningBuffer.toString(),
            webHits = webHits.toList(),
            fetchedPages = fetchedPages,
            fetchedUrls = fetchedUrls.toList(),
            toolEvents = toolEvents.toList(),
            newTitle = document.newTitle(),
            generatedImages = generatedImages.toList()
        )
    }

    /** 历史工具结果（含生成图片 id / 尺寸 / revised_prompt），以系统消息给模型，不显示在界面 */
    private fun describeToolHistory(json: String?): String? {
        if (json.isNullOrBlank()) return null
        return runCatching {
            val obj = org.json.JSONObject(json)
            val array = obj.optJSONArray("events") ?: return null
            val lines = mutableListOf<String>()
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val name = item.optString("n")
                val result = item.optString("r")
                if (result.isBlank() || result == "null") continue
                lines += "[$name] ${result.take(1200)}"
            }
            if (lines.isEmpty()) null
            else "〔历史工具调用结果（供继续编辑/改图参考，不要直接复述给用户）〕\n" +
                lines.joinToString("\n")
        }.getOrNull()
    }

    private fun withTime(content: String, millis: Long): String =
        "$content\n\n〔发送时间：${timeFormat.format(Date(millis))}〕"

    private suspend fun executeTool(call: ToolCall, history: List<ChatMessageEntity>): ToolOutput {
        val args = runCatching { JSONObject(call.arguments.ifBlank { "{}" }) }
            .getOrElse { JSONObject() }
        return runCatching {
            when (call.name) {
                "get_document_info" -> ToolOutput(document.info())
                "read_lines" -> ToolOutput(
                    document.readLines(
                        args.optInt("start", 1),
                        args.optInt("end", document.lineCount)
                    )
                )
                "search_text" -> ToolOutput(document.search(args.optString("query", "")))
                "replace_lines" -> ToolOutput(
                    document.replaceLines(
                        args.optInt("start", 1),
                        args.optInt("end", 1),
                        args.optString("content", "")
                    )
                )
                "insert_lines" -> ToolOutput(
                    document.insertLines(
                        args.optInt("after_line", document.lineCount),
                        args.optString("content", "")
                    )
                )
                "delete_lines" -> ToolOutput(
                    document.deleteLines(args.optInt("start", 1), args.optInt("end", 1))
                )
                "web_search" -> {
                    val query = args.optString("query", "").trim()
                    val client = webClient
                    if (client == null) {
                        ToolOutput("联网搜索未启用")
                    } else if (query.isBlank()) {
                        ToolOutput("搜索词为空")
                    } else {
                        // 用户设置的条数是「本轮上限」，多次搜索共享额度
                        val remaining = (webCount - webHits.size).coerceAtLeast(0)
                        if (remaining == 0) {
                            return@runCatching ToolOutput(
                                "本轮已达到设置的搜索上限（$webCount 条）。请直接使用已有结果，" +
                                    "需要细节可调用 web_fetch 阅读网页。"
                            )
                        }
                        val hits = client.search(query, remaining)
                        hits.forEach { hit ->
                            if (webHits.size < webCount && webHits.none { it.url == hit.url }) {
                                webHits += hit
                            }
                        }
                        onWebSearch?.invoke(hits, webHits.size)
                        if (hits.isEmpty()) {
                            ToolOutput("没有搜索到结果")
                        } else {
                            ToolOutput(
                                buildString {
                                    appendLine("搜索「$query」返回 ${hits.size} 条结果：")
                                    hits.forEachIndexed { index, hit ->
                                        appendLine("${index + 1}. ${hit.title}")
                                        appendLine("   ${hit.url}")
                                        if (!hit.date.isNullOrBlank()) appendLine("   时间：${hit.date}")
                                        if (hit.summary.isNotBlank()) {
                                            appendLine("   摘要：${hit.summary.take(600)}")
                                        }
                                    }
                                    appendLine("需要正文时调用 web_fetch(url)。")
                                }
                            )
                        }
                    }
                }
                "web_fetch" -> {
                    val url = args.optString("url", "").trim()
                    val client = webClient
                    when {
                        client == null -> ToolOutput("网页抓取未启用")
                        !url.startsWith("http") -> ToolOutput("url 必须是 http/https 地址")
                        else -> {
                            val (title, content) = client.fetch(url)
                            fetchedPages++
                            if (fetchedUrls.none { it == url }) fetchedUrls += url
                            onWebFetch?.invoke(fetchedPages)
                            ToolOutput("标题：$title\n\n" + content.take(8000))
                        }
                    }
                }
                "images_generations" -> run {
                    val client = imageClient
                    if (client == null) {
                        ToolOutput("图片生成未启用")
                    } else {
                        val prompt = args.optString("prompt").trim()
                        if (prompt.isEmpty()) {
                            ToolOutput("prompt 为空")
                        } else {
                            val ratioArg = args.optString("aspect_ratio").ifBlank { null }
                            val options = com.dsh.mdwriter.data.GenOptions(
                                n = args.optInt("n", genDefaults.n),
                                aspectRatio = ratioArg ?: genDefaults.aspectRatio,
                                area = args.optString("area").ifBlank { genDefaults.area },
                                size = args.optString("size").ifBlank { null },
                                promptEnhanced = genDefaults.promptEnhanced
                            )
                            val results = client.generate(prompt, options)
                            collectGenerated(results)
                        }
                    }
                }
                "images_edits" -> run {
                    val client = imageClient
                    if (client == null) {
                        ToolOutput("图片编辑未启用")
                    } else {
                        val prompt = args.optString("prompt").trim()
                        val ids = args.optJSONArray("image_ids")
                        val base64s = mutableListOf<String>()
                        if (ids != null) {
                            for (i in 0 until ids.length()) {
                                val bytes = resolveImage(ids.optString(i))
                                if (bytes != null) {
                                    base64s += Base64.encodeToString(bytes, Base64.NO_WRAP)
                                }
                            }
                        }
                        if (prompt.isEmpty()) {
                            ToolOutput("prompt 为空")
                        } else if (base64s.isEmpty()) {
                            ToolOutput("找不到参考图（image_ids 的图片不存在）")
                        } else {
                            val ratioArg = args.optString("aspect_ratio").ifBlank { null }
                            val options = com.dsh.mdwriter.data.GenOptions(
                                n = args.optInt("n", genDefaults.n),
                                aspectRatio = ratioArg ?: genDefaults.aspectRatio,
                                area = args.optString("area").ifBlank { genDefaults.area },
                                size = args.optString("size").ifBlank { null },
                                promptEnhanced = true
                            )
                            val results = client.edit(prompt, base64s, options)
                            collectGenerated(results)
                        }
                    }
                }
                "rename_document" -> ToolOutput(
                    document.rename(args.optString("title", ""))
                )
                "read_image" -> {
                    val id = args.optString("id", "")
                    val bytes = resolveImage(id)
                    if (bytes == null) {
                        ToolOutput("找不到图片：$id（可能已被删除）")
                    } else {
                        ToolOutput(
                            "已加载附件图片 $id，图片内容见下一条消息。",
                            Base64.encodeToString(bytes, Base64.NO_WRAP),
                            label = id
                        )
                    }
                }
                "read_history" -> {
                    val limit = args.optInt("limit", 20).coerceIn(1, 50)
                    ToolOutput(formatHistory(history.takeLast(limit)))
                }
                "search_history" -> {
                    val query = args.optString("query", "").trim()
                    val limit = args.optInt("limit", 10).coerceIn(1, 30)
                    if (query.isEmpty()) {
                        ToolOutput("搜索关键词为空")
                    } else {
                        val hits = history.filter {
                            it.content.contains(query, ignoreCase = true) ||
                                it.attachmentInfo?.contains(query, ignoreCase = true) == true
                        }.takeLast(limit)
                        if (hits.isEmpty()) ToolOutput("历史里没有找到「$query」")
                        else ToolOutput(formatHistory(hits))
                    }
                }
                else -> ToolOutput("未知工具：${call.name}")
            }
        }.getOrElse { ToolOutput("工具执行失败：${it.message}") }
    }

    private fun formatHistory(items: List<ChatMessageEntity>): String {
        if (items.isEmpty()) return "暂无历史消息"
        return items.joinToString("\n") { message ->
            val role = if (message.role == "assistant") "AI" else "用户"
            val attach = message.attachmentInfo?.let { "\n    $it" } ?: ""
            val text = if (message.content.length > 400) {
                message.content.take(400) + "…"
            } else {
                message.content
            }
            "[${message.id}] $role：$text$attach"
        }
    }

    private fun downloadBytes(url: String): ByteArray? = runCatching {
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

    /** 保存生成的图片并记录结果 */
    private suspend fun collectGenerated(images: List<com.dsh.mdwriter.data.GenImage>): ToolOutput {
        val ok = mutableListOf<String>()
        val fail = mutableListOf<String>()
        images.forEach { image ->
            if (image.error != null) {
                fail += image.error
                return@forEach
            }
            val bytes = when {
                // 下载必须在 IO 线程，否则 Android 会抛 NetworkOnMainThreadException
                image.url != null -> kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    downloadBytes(image.url)
                }
                image.b64 != null -> runCatching {
                    Base64.decode(image.b64, Base64.DEFAULT)
                }.getOrNull()
                else -> null
            }
            val path = bytes?.let { blob ->
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    saveImageBytes(blob)
                }
            }
            if (path == null) {
                fail += "图片下载/保存失败"
            } else {
                val id = path.substringAfterLast('/').substringBeforeLast('.')
                generatedImages += GeneratedImage(
                    id = id,
                    path = path,
                    revisedPrompt = image.revisedPrompt,
                    width = image.size
                )
                ok += id
            }
        }
        return if (ok.isEmpty()) {
            ToolOutput("图片生成失败：${fail.joinToString("; ").ifBlank { "未知错误" }}")
        } else {
            ToolOutput(
                buildString {
                    appendLine("已生成 ${ok.size} 张图片，id：${ok.joinToString(", ")}")
                    if (fail.isNotEmpty()) appendLine("失败 ${fail.size} 张：${fail.joinToString("; ")}")
                    generatedImages.takeLast(ok.size).forEach { image ->
                        appendLine("id=${image.id} 尺寸=${image.width.ifBlank { "未知" }}")
                        if (image.revisedPrompt.isNotBlank()) {
                            appendLine("  revised_prompt: ${image.revisedPrompt.take(300)}")
                        }
                    }
                    append("用户可在聊天里直接看到这些图片。")
                }
            )
        }
    }

    private fun emitToolEvent(event: ToolEvent) {
        if (event.status == "running") {
            toolEvents += event
        } else {
            // 完成时覆盖对应的「进行中」记录，不留重复
            val index = toolEvents.indexOfLast { it.name == event.name && it.status == "running" }
            if (index >= 0) {
                toolEvents[index] = event
            } else {
                toolEvents += event
            }
        }
        onToolEvent?.invoke(event)
    }

    /** 工具参数里的关键信息（行号 / 关键词 / 图片 id） */
    private fun detailOf(call: ToolCall): String {
        val args = runCatching { JSONObject(call.arguments.ifBlank { "{}" }) }
            .getOrElse { JSONObject() }
        return when (call.name) {
            "read_lines", "replace_lines", "delete_lines" ->
                "${args.optInt("start", 0)}–${args.optInt("end", 0)}"
            "insert_lines" -> "${args.optInt("after_line", 0)}"
            "search_text", "search_history", "web_search" ->
                args.optString("query").take(24)
            "rename_document" -> args.optString("title").take(30)
            "web_fetch", "read_image" -> args.optString("url").ifBlank {
                args.optString("id")
            }.take(40)
            else -> ""
        }
    }

    /** 附带数量：写入/插入的新行数，删除的行数 */
    private fun extraOf(call: ToolCall): Int {
        val args = runCatching { JSONObject(call.arguments.ifBlank { "{}" }) }
            .getOrElse { JSONObject() }
        return when (call.name) {
            "replace_lines", "insert_lines" ->
                args.optString("content").let { if (it.isEmpty()) 0 else it.count { c -> c == '\n' } + 1 }
            "delete_lines" -> (args.optInt("end", 0) - args.optInt("start", 0) + 1).coerceAtLeast(0)
            else -> 0
        }
    }

    private fun statusText(call: ToolCall): String {
        val args = runCatching { JSONObject(call.arguments.ifBlank { "{}" }) }
            .getOrElse { JSONObject() }
        return when (call.name) {
            "get_document_info" -> "查看文档结构…"
            "read_lines" -> "读取第 ${args.optInt("start", 0)}–${args.optInt("end", 0)} 行…"
            "search_text" -> "搜索「${args.optString("query").take(12)}」…"
            "replace_lines" -> "修改第 ${args.optInt("start", 0)}–${args.optInt("end", 0)} 行…"
            "insert_lines" -> "写入第 ${args.optInt("after_line", 0)} 行后…"
            "delete_lines" -> "删除第 ${args.optInt("start", 0)}–${args.optInt("end", 0)} 行…"
            "read_image" -> "查看图片 ${args.optString("id").take(24)}…"
            "read_history" -> "翻看历史对话…"
            "search_history" -> "搜索历史「${args.optString("query").take(10)}」…"
            else -> "调用 ${call.name}…"
        }
    }

    private companion object {
        const val MAX_ROUNDS = 10

        val timeFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss EEEE", Locale.CHINA)

        /**
         * 固定不变的系统提示词（不要拼接文档、时间、标题等易变内容），
         * 保证每次请求的前缀完全一致，供应商的提示词缓存才能命中。
         */
        val SYSTEM_PROMPT = """
            你是嵌在手机 Markdown 编辑器里的写作助手。
            你可以用工具按行读写当前文档：行号从 1 开始，和编辑器左侧显示的行号一致。

            规则：
            1. 需要了解文档时先调用 get_document_info，再按需用 read_lines 读取局部，不要要求整篇内容。
            2. 修改文档必须使用 replace_lines / insert_lines / delete_lines 工具，不要输出整篇新文档。
            3. 只是解释、建议、评价时直接回答，不要调用编辑工具。
            4. 回答简洁、中文优先；给出示例时用 Markdown 片段，不要冗长铺垫。
            5. 多处修改时按行号从后往前改，避免行号漂移。
            6. 数学公式：行内写 ${'$'}...${'$'}（美元符号紧贴公式，两侧不留空格，例如 ${'$'}E=mc^2${'$'}），
               块级公式单独成段并用 ${'$'}${'$'} 行包裹；金额和价格不要写成公式。
            7. 用户消息末尾的时间戳是发送时间，可用来理解「今天」「刚才」这类相对时间。
            8. 用户消息里出现「〔附件：…id=…〕」时，说明有一张图片没有直接放进上下文。
               需要看图就调用 read_image（参数传这个 id），不要凭空猜测图片内容。
            9. 需要更早的对话细节时，用 read_history / search_history 检索，不要要求用户重复。
            10. 用户要求修改文档名时，调用 rename_document（只改文件名，正文不用动）。
            11. 用户要求画图、生成图片时调用 images_generations；要求修改/重绘已有图片时调用 images_edits
                （参考图 id 取自附件描述）。成功后把图片的 id 告诉用户，失败时说明原因。
            12. 需要实时信息（新闻、天气、价格、版本发布、近期事件）时先调用 web_search；
                结果摘要不够时再用 web_fetch 读取原文。引用网页时用 [1][2] 这样的角标对应搜索结果序号。
        """.trimIndent()
    }
}
