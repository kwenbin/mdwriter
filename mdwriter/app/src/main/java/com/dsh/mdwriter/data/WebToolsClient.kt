package com.dsh.mdwriter.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** 一条搜索结果 */
data class WebHit(
    val title: String,
    val url: String,
    val snippet: String = "",
    val summary: String = "",
    val siteName: String? = null,
    val siteIcon: String? = null,
    val date: String? = null
)

/**
 * DeepSeek 网页搜索与抓取（原始 JSON API，Bearer 鉴权）
 * Search: POST /v1/tools/search
 * Fetch:  POST /v1/tools/fetch
 */
class WebToolsClient(
    private val apiKey: String,
    private val baseUrl: String = "https://api.deepseek.com"
) {

    suspend fun search(query: String, count: Int): List<WebHit> = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("query", query)
            .put("count", count.coerceIn(1, 50))
        val raw = post("/v1/tools/search", body)
        val array = JSONObject(raw).optJSONArray("results") ?: return@withContext emptyList()
        val list = mutableListOf<WebHit>()
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            list += WebHit(
                title = item.str("title"),
                url = item.str("url"),
                snippet = item.str("snippet"),
                summary = item.str("summary"),
                siteName = item.str("site_name").ifBlank { null },
                siteIcon = item.str("site_icon").ifBlank { null },
                date = item.str("date").ifBlank { null }
            )
        }
        list
    }

    suspend fun fetch(url: String): Pair<String, String> = withContext(Dispatchers.IO) {
        val raw = post("/v1/tools/fetch", JSONObject().put("url", url))
        val json = JSONObject(raw)
        json.str("title") to json.str("content")
    }

    private fun post(path: String, body: JSONObject): String {
        val connection = (URL(baseUrl.trimEnd('/') + path).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 60_000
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
                        401 -> "API Key 无效（401）"
                        402 -> "余额不足（402）"
                        403 -> "请求被拒绝（403）"
                        404 -> "未获取到网页内容（404）"
                        429 -> "请求太频繁（429）"
                        else -> "请求失败（$code）${if (message.isNotBlank()) "：$message" else ""}"
                    }
                )
            }
            return text
        } finally {
            connection.disconnect()
        }
    }
}

/** org.json 的 optString 对 null 会返回 "null"，这里统一兜底 */
private fun JSONObject.str(key: String): String {
    val value = opt(key)
    return when {
        value == null || value == JSONObject.NULL -> ""
        value is String -> if (value == "null") "" else value
        else -> value.toString()
    }
}
