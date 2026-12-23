package com.dsh.mdwriter.data.ai

import org.json.JSONArray
import org.json.JSONObject

/** 一次工具调用 */
data class ToolCall(val id: String, val name: String, val arguments: String)

/** 对话消息（tool_calls / tool_call_id 只在一次对话内使用，不落库） */
data class AiMessage(
    val role: String,
    val content: String,
    val toolCalls: List<ToolCall> = emptyList(),
    val toolCallId: String? = null,
    val imageBase64: String? = null,
    /** 带 tools 的请求必须把历史轮次的思考内容回传，否则 DeepSeek 会 400 */
    val reasoningContent: String? = null,
    /** 工具返回的图片（base64），用于 read_image */
    val toolImageBase64: String? = null
)

/** 模型返回：正文 + 工具调用 + 用量（用于显示缓存命中） */
data class AiCompletion(
    val content: String,
    val toolCalls: List<ToolCall>,
    val promptTokens: Int = 0,
    val cacheHitTokens: Int = 0
)

interface AiCompletionClient {
    suspend fun complete(
        messages: List<AiMessage>,
        tools: JSONArray,
        onDelta: ((String) -> Unit)? = null,
        onReasoning: ((String) -> Unit)? = null
    ): AiCompletion
}

/** 工具声明。顺序、文案、字段都固定，保证每次请求的 JSON 完全一致（缓存前缀稳定） */
object AiTools {

    private fun schema(vararg props: Pair<String, JSONObject>): JSONObject {
        val properties = JSONObject()
        props.forEach { (name, value) -> properties.put(name, value) }
        val required = JSONArray()
        props.forEach { (name, _) -> required.put(name) }
        return JSONObject()
            .put("type", "object")
            .put("properties", properties)
            .put("required", required)
    }

    private fun property(type: String, description: String): JSONObject =
        JSONObject().put("type", type).put("description", description)

    val specs: List<AiToolSpec> = listOf(
        AiToolSpec(
            name = "get_document_info",
            description = "获取文档概况：总行数、每一级标题所在的行号。修改前先调用它了解结构。",
            parameters = JSONObject().put("type", "object").put("properties", JSONObject())
                .put("required", JSONArray())
        ),
        AiToolSpec(
            name = "read_lines",
            description = "读取指定行范围（含行号）。行号从 1 开始，与编辑器左侧行号一致。",
            parameters = schema(
                "start" to property("integer", "起始行，从 1 开始"),
                "end" to property("integer", "结束行，含本行；不超过总行数")
            )
        ),
        AiToolSpec(
            name = "search_text",
            description = "全文搜索关键词，返回命中的行号和该行内容。",
            parameters = schema("query" to property("string", "要搜索的文字"))
        ),
        AiToolSpec(
            name = "replace_lines",
            description = "用新内容替换 start 到 end 行（含两端）。新内容可以是多行，用 \\n 分隔。",
            parameters = schema(
                "start" to property("integer", "起始行"),
                "end" to property("integer", "结束行"),
                "content" to property("string", "替换后的内容，多行用换行符分隔")
            )
        ),
        AiToolSpec(
            name = "insert_lines",
            description = "在 after_line 行之后插入内容；after_line 传 0 表示插到文档最前面。",
            parameters = schema(
                "after_line" to property("integer", "插到这一行之后，0 表示文档开头"),
                "content" to property("string", "要插入的内容，多行用换行符分隔")
            )
        ),
        AiToolSpec(
            name = "read_image",
            description = "读取会话里用户上传的图片（按 id）。返回图片本身，你可以直接查看。需要看图时先调用它。",
            parameters = schema("id" to property("string", "附件 id，例如 img_1720000000"))
        ),
        AiToolSpec(
            name = "read_history",
            description = "读取当前会话的历史消息（含附件信息），从早到晚排列。",
            parameters = schema("limit" to property("integer", "读取最近多少条，默认 20，最多 50"))
        ),
        AiToolSpec(
            name = "search_history",
            description = "在当前会话历史里按关键词搜索消息，返回命中的条目。",
            parameters = schema(
                "query" to property("string", "要搜索的关键词"),
                "limit" to property("integer", "最多返回多少条，默认 10")
            )
        ),
        AiToolSpec(
            name = "rename_document",
            description = "修改文档名（文件列表和顶部显示的名字，不是正文里的 # 标题）。用户要求改名时才调用。",
            parameters = schema("title" to property("string", "新的文档名，1-120 个字符"))
        ),
        AiToolSpec(
            name = "delete_lines",
            description = "删除 start 到 end 行（含两端）。",
            parameters = schema(
                "start" to property("integer", "起始行"),
                "end" to property("integer", "结束行")
            )
        )
    )

    /** 每轮请求都用同一个实例，序列化结果完全一致 */
    /** 联网工具定义 */
    private fun webTools(): List<JSONObject> = listOf(
        JSONObject()
            .put("type", "function")
            .put(
                "function",
                JSONObject()
                    .put("name", "web_search")
                    .put(
                        "description",
                        "联网搜索网页。用户问题涉及实时信息、新闻、天气、价格、最新事件时必须调用。" +
                            "返回条数由用户在设置里配置，多次搜索共享同一上限。"
                    )
                    .put(
                        "parameters",
                        schema(
                            "query" to property(
                                "string",
                                "搜索词，支持 site:、-site:、lang:、after: 等语法"
                            )
                        )
                    )
            ),
        JSONObject()
            .put("type", "function")
            .put(
                "function",
                JSONObject()
                    .put("name", "web_fetch")
                    .put("description", "抓取单个网页正文（Markdown）。先用 web_search 拿到 url，再按需抓取。")
                    .put(
                        "parameters",
                        schema("url" to property("string", "要抓取的网页地址，http/https"))
                    )
            )
    )

    /** MiniMax 图片生成与编辑工具 */
    private fun imageTools(): List<JSONObject> = listOf(
        JSONObject()
            .put("type", "function")
            .put(
                "function",
                JSONObject()
                    .put("name", "images_generations")
                    .put("description", "用文字生成图片（MiniMax-H3-Image）。用户要画图/生成图片时调用。")
                    .put(
                        "parameters",
                        schema(
                            "prompt" to property("string", "图片描述"),
                            "n" to property("integer", "生成张数 1-10，默认 1"),
                            "aspect_ratio" to property("string", "宽高比，如 16:9、1:1、9:16；auto 表示自动"),
                            "area" to property("string", "面积档位：1K / 2K / 4K"),
                            "size" to property("string", "直接指定宽x高，如 1024x1024；传了它就不能传 aspect_ratio")
                        )
                    )
            ),
        JSONObject()
            .put("type", "function")
            .put(
                "function",
                JSONObject()
                    .put("name", "images_edits")
                    .put(
                        "description",
                        "根据参考图和文字描述编辑/重绘图片。参考图用会话里已有图片的 id（附件描述里的 id）。"
                    )
                    .put(
                        "parameters",
                        JSONObject()
                            .put("type", "object")
                            .put(
                                "properties",
                                JSONObject()
                                    .put("prompt", property("string", "编辑要求"))
                                    .put(
                                        "image_ids",
                                        JSONObject()
                                            .put("type", "array")
                                            .put("items", property("string", "图片 id"))
                                            .put("description", "参考图 id 列表，1-16 个")
                                    )
                                    .put("n", property("integer", "生成张数 1-10，默认 1"))
                                    .put("aspect_ratio", property("string", "宽高比"))
                                    .put("area", property("string", "面积档位：1K / 2K / 4K"))
                            )
                            .put("required", JSONArray().put("prompt").put("image_ids"))
                    )
            )
    )

    /** 按是否启用联网/图片返回工具列表 */
    fun build(webEnabled: Boolean, imageEnabled: Boolean = false): JSONArray {
        val list = JSONArray()
        for (index in 0 until json.length()) list.put(json.getJSONObject(index))
        if (webEnabled) webTools().forEach { list.put(it) }
        if (imageEnabled) imageTools().forEach { list.put(it) }
        return list
    }

    val json: JSONArray = JSONArray().apply {
        specs.forEach { spec ->
            put(
                JSONObject()
                    .put("type", "function")
                    .put(
                        "function",
                        JSONObject()
                            .put("name", spec.name)
                            .put("description", spec.description)
                            .put("parameters", spec.parameters)
                    )
            )
        }
    }
}

data class AiToolSpec(
    val name: String,
    val description: String,
    val parameters: JSONObject
)

data class GeneratedImage(
    val id: String,
    val path: String,
    val revisedPrompt: String = "",
    val width: String = ""
)

data class ToolEvent(
    val name: String,
    val detail: String = "",
    val status: String = "done",    // running / done / failed
    /** 附加数量：例如写入/插入的行数 */
    val extra: Int = 0,
    /** 工具返回给模型的文本（持久化，界面上折叠查看） */
    val result: String = ""
)

data class AiAgentResult(
    val reply: String,
    val editedText: String?,
    val editSummary: String?,
    val editPreview: String,
    val promptTokens: Int,
    val cacheHitTokens: Int,
    val reasoning: String,
    val webHits: List<com.dsh.mdwriter.data.WebHit> = emptyList(),
    val fetchedPages: Int = 0,
    val fetchedUrls: List<String> = emptyList(),
    val toolEvents: List<ToolEvent> = emptyList(),
    val newTitle: String? = null,
    val generatedImages: List<GeneratedImage> = emptyList()
)
