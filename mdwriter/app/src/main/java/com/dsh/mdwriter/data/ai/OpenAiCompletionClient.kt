package com.dsh.mdwriter.data.ai

import com.dsh.mdwriter.data.AiProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.URL

/**
 * OpenAI 兼容的 /chat/completions（DeepSeek / 通义千问 MaaS 同协议）。
 * 支持流式（SSE）、function calling、推理字段 reasoning_content、图片（base64）。
 *
 * 思考开关：实测 DeepSeek 与 qwen4-max 都默认开启思考，
 * 必须显式关闭。这里同时带上各家方言：
 *   thinking.type / enable_thinking / chat_template_kwargs.enable_thinking / reasoning_effort
 * 遇到不认识这些字段的严格服务，会逐级降级重试（见 STAGES），并记住该服务可用的级别。
 */
class OpenAiCompletionClient(
    private val provider: AiProvider,
    private val thinking: Boolean = false
) : AiCompletionClient {

    private val effectiveModel: String
        get() = provider.model

    override suspend fun complete(
        messages: List<AiMessage>,
        tools: JSONArray,
        onDelta: ((String) -> Unit)?,
        onReasoning: ((String) -> Unit)?
    ): AiCompletion = withContext(Dispatchers.IO) {
        val base = provider.baseUrl.trim().trimEnd('/')
        require(base.isNotBlank()) { "接口地址为空" }
        require(provider.model.isNotBlank()) { "未选择模型" }

        val streaming = onDelta != null || onReasoning != null
        val basePayload = JSONObject()
            .put("model", effectiveModel)
            .put("messages", encodeMessages(messages))
            .put("temperature", 0.3)
            .put("stream", streaming)
        if (streaming) {
            basePayload.put("stream_options", JSONObject().put("include_usage", true))
        }
        if (tools.length() > 0) {
            basePayload.put("tools", tools)
            basePayload.put("tool_choice", "auto")
        }

        var lastError: Throwable? = null
        val startStage = acceptedStage[provider.id] ?: MAX_STAGE
        for (stage in startStage downTo 0) {
            val payload = JSONObject(basePayload.toString())
            applyThinking(payload, stage)
            val result = runCatching { post(base, payload, streaming, onDelta, onReasoning) }
            if (result.isSuccess) {
                acceptedStage[provider.id] = stage
                return@withContext result.getOrThrow()
            }
            val error = result.exceptionOrNull() ?: continue
            lastError = error
            if (!isUnsupportedParamError(error.message.orEmpty())) throw error
            // 否则降一级再试
        }
        throw lastError ?: IllegalStateException("请求失败")
    }

    /** 3=全量方言 2=thinking+effort 1=仅 effort 0=不发 */
    private fun applyThinking(payload: JSONObject, stage: Int) {
        val enabled = thinking
        val effort = if (enabled) "high" else "none"
        val type = if (enabled) "enabled" else "disabled"
        when {
            stage >= 3 -> {
                payload.put("thinking", JSONObject().put("type", type))
                payload.put("enable_thinking", enabled)
                payload.put(
                    "chat_template_kwargs",
                    JSONObject().put("enable_thinking", enabled)
                )
                payload.put("reasoning_effort", effort)
            }
            stage == 2 -> {
                payload.put("thinking", JSONObject().put("type", type))
                payload.put("reasoning_effort", effort)
            }
            stage == 1 -> payload.put("reasoning_effort", effort)
        }
    }

    private fun isUnsupportedParamError(message: String): Boolean {
        val text = message.lowercase()
        val mentionsParam = text.contains("thinking") || text.contains("reasoning_effort") ||
            text.contains("enable_thinking") || text.contains("chat_template_kwargs") ||
            text.contains("unknown") || text.contains("unrecognized") ||
            text.contains("unsupported") || text.contains("not supported") ||
            text.contains("unexpected") || text.contains("extra")
        val is400 = text.contains("400") || text.contains("invalid") || text.contains("bad request")
        return mentionsParam && is400
    }

    private fun post(
        base: String,
        payload: JSONObject,
        streaming: Boolean,
        onDelta: ((String) -> Unit)?,
        onReasoning: ((String) -> Unit)?
    ): AiCompletion {
        val connection = (URL("$base/chat/completions").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 180_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer ${provider.apiKey}")
            setRequestProperty("Accept", if (streaming) "text/event-stream" else "application/json")
        }
        connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }

        val code = connection.responseCode
        if (code !in 200..299) {
            val body = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
            connection.disconnect()
            error("HTTP $code：${body.take(180)}")
        }

        val result = if (streaming) {
            readStream(connection.inputStream.bufferedReader(), onDelta, onReasoning)
        } else {
            readOnce(connection.inputStream.bufferedReader().use { it.readText() })
        }
        connection.disconnect()
        return result
    }

    private fun readOnce(body: String): AiCompletion {
        val root = JSONObject(body)
        val message = root.getJSONArray("choices").getJSONObject(0).getJSONObject("message")
        val content = message.str("content") ?: ""
        val toolCalls = parseToolCalls(message.optJSONArray("tool_calls"))
        val usage = root.optJSONObject("usage")
        return AiCompletion(
            content = content,
            toolCalls = toolCalls,
            promptTokens = usage?.optInt("prompt_tokens", 0) ?: 0,
            cacheHitTokens = cacheHitOf(usage)
        )
    }

    private fun readStream(
        reader: BufferedReader,
        onDelta: ((String) -> Unit)?,
        onReasoning: ((String) -> Unit)?
    ): AiCompletion {
        val content = StringBuilder()
        val reasoning = StringBuilder()
        val toolAcc = LinkedHashMap<Int, MutableToolCall>()
        var promptTokens = 0
        var cacheHit = 0

        reader.useLines { lines ->
            for (line in lines) {
                if (!line.startsWith("data:")) continue
                val payload = line.removePrefix("data:").trim()
                if (payload.isEmpty()) continue
                if (payload == "[DONE]") return@useLines
                val json = runCatching { JSONObject(payload) }.getOrNull() ?: continue

                json.optJSONObject("usage")?.let { usage ->
                    promptTokens = usage.optInt("prompt_tokens", promptTokens)
                    cacheHit = maxOf(cacheHit, cacheHitOf(usage))
                }

                val choice = json.optJSONArray("choices")?.optJSONObject(0) ?: continue
                val delta = choice.optJSONObject("delta")
                if (delta != null) {
                    val answer = delta.str("content")
                    if (!answer.isNullOrEmpty()) {
                        content.append(answer)
                        onDelta?.invoke(answer)
                    }
                    val think = delta.str("reasoning_content") ?: delta.str("reasoning")
                    if (!think.isNullOrEmpty()) {
                        reasoning.append(think)
                        onReasoning?.invoke(think)
                    }
                    delta.optJSONArray("tool_calls")?.let { array ->
                        for (i in 0 until array.length()) {
                            val call = array.getJSONObject(i)
                            val index = call.optInt("index", i)
                            val acc = toolAcc.getOrPut(index) { MutableToolCall() }
                            call.str("id")?.takeIf { it.isNotEmpty() }?.let { acc.id = it }
                            val function = call.optJSONObject("function")
                            function?.str("name")
                                ?.takeIf { it.isNotEmpty() }
                                ?.let { acc.name = it }
                            function?.str("arguments")
                                ?.takeIf { it.isNotEmpty() }
                                ?.let { acc.arguments.append(it) }
                        }
                    }
                }
            }
        }

        return AiCompletion(
            content = content.toString(),
            toolCalls = toolAcc.entries.sortedBy { it.key }.map { entry ->
                ToolCall(
                    id = entry.value.id.ifBlank { "call_${entry.key}" },
                    name = entry.value.name,
                    arguments = entry.value.arguments.toString().ifBlank { "{}" }
                )
            },
            promptTokens = promptTokens,
            cacheHitTokens = cacheHit
        )
    }

    /** org.json 的 optString 遇到 JSON null 会返回 "null"，这里统一返回 null */
    private fun JSONObject.str(key: String): String? {
        if (!has(key) || isNull(key)) return null
        return optString(key, null)
    }

    private class MutableToolCall {
        var id: String = ""
        var name: String = ""
        val arguments = StringBuilder()
    }

    private fun parseToolCalls(array: JSONArray?): List<ToolCall> {
        if (array == null) return emptyList()
        return (0 until array.length()).map { index ->
            val call = array.getJSONObject(index)
            val function = call.getJSONObject("function")
            ToolCall(
                id = call.str("id") ?: "call_$index",
                name = function.str("name") ?: "",
                arguments = function.str("arguments") ?: "{}"
            )
        }
    }

    private fun cacheHitOf(usage: JSONObject?): Int {
        if (usage == null) return 0
        val deepSeekHit = usage.optInt("prompt_cache_hit_tokens", 0)
        val openAiHit = usage.optJSONObject("prompt_tokens_details")
            ?.optInt("cached_tokens", 0) ?: 0
        return maxOf(deepSeekHit, openAiHit)
    }

    private fun encodeMessages(messages: List<AiMessage>): JSONArray {
        val array = JSONArray()
        messages.forEach { message ->
            val json = JSONObject().put("role", message.role)
            val inlineImage = message.imageBase64 ?: message.toolImageBase64
            if (inlineImage != null) {
                json.put(
                    "content",
                    JSONArray()
                        .put(JSONObject().put("type", "text").put("text", message.content))
                        .put(
                            JSONObject()
                                .put("type", "image_url")
                                .put(
                                    "image_url",
                                    JSONObject().put(
                                        "url",
                                        "data:image/jpeg;base64,$inlineImage"
                                    )
                                )
                        )
                )
            } else {
                json.put("content", message.content)
            }
            if (message.toolCallId != null) {
                json.put("tool_call_id", message.toolCallId)
            }
            if (!message.reasoningContent.isNullOrBlank()) {
                json.put("reasoning_content", message.reasoningContent)
            }
            if (message.toolCalls.isNotEmpty()) {
                val calls = JSONArray()
                message.toolCalls.forEach { call ->
                    calls.put(
                        JSONObject()
                            .put("id", call.id)
                            .put("type", "function")
                            .put(
                                "function",
                                JSONObject()
                                    .put("name", call.name)
                                    .put("arguments", call.arguments)
                            )
                    )
                }
                json.put("tool_calls", calls)
            }
            array.put(json)
        }
        return array
    }

    private companion object {
        const val MAX_STAGE = 3

        /** 每个提供商实测可用到哪一级，避免每次都先失败一次 */
        val acceptedStage = mutableMapOf<String, Int>()
    }
}
