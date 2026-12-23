package com.dsh.mdwriter.data

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** 单张生成结果 */
data class GenImage(
    val url: String? = null,
    val b64: String? = null,
    val size: String = "",
    val revisedPrompt: String = "",
    val error: String? = null
)

data class GenOptions(
    val n: Int = 1,
    val aspectRatio: String = "auto",
    val area: String = "2K",
    val size: String? = null,      // 宽x高，优先级最高
    val promptEnhanced: Boolean = false
)

/**
 * MiniMax-H3-Image：文生图 / 图片编辑
 * POST /v1/images/generations
 * POST /v1/images/edits
 */
class MiniMaxImageClient(
    private val apiKey: String,
    private val baseUrl: String = "https://api.minimax.cn"
) {

    suspend fun generate(prompt: String, options: GenOptions): List<GenImage> = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("model", MODEL)
            .put("prompt", prompt)
            .put("n", options.n.coerceIn(1, 10))
            .put("response_format", "url")
            .put("disable_prompt_enhanced", !options.promptEnhanced)
        applySize(body, options)
        parse(post("/v1/images/generations", body))
    }

    suspend fun edit(
        prompt: String,
        imagesBase64: List<String>,
        options: GenOptions
    ): List<GenImage> = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("model", MODEL)
            .put("prompt", prompt)
            .put("n", options.n.coerceIn(1, 10))
            .put("response_format", "url")
        if (imagesBase64.size == 1) {
            body.put(
                "images",
                org.json.JSONArray().put(
                    JSONObject().put("image_url", "data:image/jpeg;base64,${imagesBase64.first()}")
                )
            )
        } else {
            val array = org.json.JSONArray()
            imagesBase64.forEach { b64 ->
                array.put(JSONObject().put("image_url", "data:image/jpeg;base64,$b64"))
            }
            body.put("images", array)
        }
        applySize(body, options)
        parse(post("/v1/images/edits", body))
    }

    private fun applySize(body: JSONObject, options: GenOptions) {
        val size = options.size?.trim().orEmpty()
        if (size.isNotEmpty() && size != "auto") {
            // 指定宽x高时不能再传 aspect_ratio / area
            body.put("size", size)
        } else {
            body.put("size", "auto")
            var ratio = options.aspectRatio.ifBlank { "auto" }
            // 文档：关闭 Prompt 增强时必须给出明确比例，auto 会返回 400
            if (!options.promptEnhanced && ratio == "auto") {
                ratio = "1:1"
            }
            body.put("aspect_ratio", ratio)
            body.put("area", options.area)
        }
    }

    private fun parse(raw: String): List<GenImage> {
        val json = JSONObject(raw)
        val data = json.optJSONArray("data") ?: return emptyList()
        val list = mutableListOf<GenImage>()
        for (i in 0 until data.length()) {
            val item = data.optJSONObject(i) ?: continue
            val error = item.optJSONObject("error")
            list += GenImage(
                url = item.optString("url").takeIf { it.isNotBlank() && it != "null" },
                b64 = item.optString("b64_json").takeIf { it.isNotBlank() && it != "null" },
                size = item.optString("size").takeIf { it != "null" }.orEmpty(),
                revisedPrompt = item.optString("revised_prompt").takeIf { it != "null" }.orEmpty(),
                error = error?.optString("message")
            )
        }
        return list
    }

    private fun post(path: String, body: JSONObject): String {
        val connection = (URL(baseUrl.trimEnd('/') + path).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 30_000
            readTimeout = 600_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer $apiKey")
        }
        try {
            connection.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val message = runCatching {
                    JSONObject(text).optJSONObject("error")?.optString("message")
                }.getOrNull().orEmpty()
                throw IOException(
                    when (code) {
                        401 -> "MiniMax API Key 无效（401）"
                        402 -> "MiniMax 余额不足（402）"
                        422 -> "内容未通过安全检查（422）"
                        429 -> "请求太频繁（429）"
                        else -> "MiniMax 请求失败（$code）${if (message.isNotBlank()) "：$message" else ""}"
                    }
                )
            }
            return text
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        const val MODEL = "MiniMax-H3-Image"
        const val BASE_URL = "https://api.minimax.cn"
    }
}
