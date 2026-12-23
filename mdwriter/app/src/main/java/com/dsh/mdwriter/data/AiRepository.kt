package com.dsh.mdwriter.data

import com.dsh.mdwriter.data.ai.AiAgent
import com.dsh.mdwriter.data.ai.AiMessage
import com.dsh.mdwriter.data.ai.OpenAiCompletionClient
import com.dsh.mdwriter.data.ai.TextDocument
import kotlinx.coroutines.delay
import org.json.JSONArray

/**
 * AI 入口：
 * - 编辑器里的协作走 agent（按行读写 + 修改确认）
 * - 历史对话页走 plainReply（静态提示词，方便缓存）
 * - 没配置提供商时退回本地 Mock
 */
class AiRepository(private val settings: SettingsRepository) {

    private val mock = MockAiClient()

    fun activeProvider(): AiProvider? {
        val usable = settings.providers.value.filter { it.baseUrl.isNotBlank() && it.model.isNotBlank() }
        if (usable.isEmpty()) return null
        val selected = settings.activeProviderId.value
        return usable.firstOrNull { it.id == selected } ?: usable.first()
    }

    val hasProvider: Boolean
        get() = activeProvider() != null

    fun agent(
        documentText: String,
        documentTitle: String = "",
        thinking: Boolean = false,
        reasoningByMessage: Map<Long, String> = emptyMap(),
        resolveImage: (String) -> ByteArray? = { null },
        onDelta: ((String) -> Unit)? = null,
        onReasoning: ((String) -> Unit)? = null,
        onWebSearch: ((List<WebHit>, Int) -> Unit)? = null,
        onWebFetch: ((Int) -> Unit)? = null,
        onToolEvent: ((com.dsh.mdwriter.data.ai.ToolEvent) -> Unit)? = null,
        allowWeb: Boolean = true,
        saveImageBytes: ((ByteArray) -> String?)? = null,
        genDefaults: GenOptions? = null
    ): AiAgent? = activeProvider()?.let { provider ->
        val imageKey = settings.imageGenKey.value.trim()
        val imageClient = if (settings.imageGenEnabled.value && imageKey.isNotBlank()) {
            com.dsh.mdwriter.data.MiniMaxImageClient(imageKey)
        } else {
            null
        }
        val webKey = settings.resolveWebKey()
        val webClient = if (allowWeb && settings.webSearchEnabled.value && webKey.isNotBlank()) {
            WebToolsClient(webKey)
        } else {
            null
        }
        AiAgent(
            client = OpenAiCompletionClient(provider, thinking),
            document = TextDocument(documentText, documentTitle),
            onDelta = onDelta,
            onReasoning = onReasoning,
            resolveImage = resolveImage,
            answerLanguage = if (settings.resolvedLanguage() == "en") "English" else "中文",
            webClient = webClient,
            webCount = settings.webSearchCount.value,
            onWebSearch = onWebSearch,
            onWebFetch = onWebFetch,
            onToolEvent = onToolEvent,
            imageClient = imageClient,
            saveImageBytes = saveImageBytes ?: { null },
            genDefaults = genDefaults ?: GenOptions()
        )
    }

    suspend fun plainReply(history: List<ChatMessageEntity>, input: String): String {
        val provider = activeProvider() ?: return mock.chat(history, input, "", "")
        return runCatching {
            val client = OpenAiCompletionClient(provider)
            val messages = mutableListOf<AiMessage>()
            messages += AiMessage("system", CHAT_PROMPT)
            history.takeLast(10).forEach { message ->
                if (message.content.isNotBlank()) {
                    messages += AiMessage(
                        if (message.role == "assistant") "assistant" else "user",
                        message.content
                    )
                }
            }
            messages += AiMessage("user", input)
            client.complete(messages, JSONArray()).content.ifBlank { "（空回复）" }
        }.getOrElse { "调用失败：${it.message}" }
    }

    suspend fun mockReply(
        history: List<ChatMessageEntity>,
        input: String,
        docTitle: String,
        docContext: String
    ): String = mock.chat(history, input, docTitle, docContext)

    private companion object {
        val CHAT_PROMPT = """
            你是写作助手。回答简洁、中文优先，给示例时用 Markdown。
            如果需要改动文档，请提示用户到编辑器里的 AI 面板处理。
        """.trimIndent()
    }
}

/** 没有配置提供商时的本地假数据 */
class MockAiClient {

    suspend fun chat(
        history: List<ChatMessageEntity>,
        userInput: String,
        docTitle: String,
        docContext: String
    ): String {
        delay(600L + (userInput.length % 5) * 100L)
        val q = userInput.trim()
        return when {
            q.contains("续写") || q.contains("继续") -> """
                |**续写建议**

                |接着你写到的位置，可以这样往下展开：

                |1. 先补一个具体场景，让抽象的论点落地
                |2. 再给一组对比，制造张力
                |3. 最后收一句短句，留白
            """.trimMargin()

            q.contains("总结") || q.contains("摘要") -> """
                |**文段摘要**

                |- 主题：${docTitle.ifBlank { "当前文档" }}
                |- 结构：开头引入 → 中间论证 → 结尾收束
            """.trimMargin()

            history.size <= 2 -> """
                |我是你的写作搭档。当前没配置 AI 提供商，先用本地示例回复。

                |> 设置 → AI 设置 → 添加提供商（DeepSeek / OpenAI 兼容），
                |> 之后我就能按行读写你的文档了。
            """.trimMargin()

            else -> """
                |关于「$q」，我给三个方向：

                |- 具体化：补一个能看见画面的细节
                |- 对立面：先承认反方最有道理的一点
                |- 收口：用一句不超过十个字的短句结尾
            """.trimMargin()
        }
    }
}
