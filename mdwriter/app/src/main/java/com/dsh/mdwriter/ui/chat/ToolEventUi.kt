package com.dsh.mdwriter.ui.chat

import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dsh.mdwriter.ui.components.Fa
import com.dsh.mdwriter.ui.components.FaIcon
import com.dsh.mdwriter.ui.i18n.t
import org.json.JSONObject
import org.json.JSONArray

data class ToolEventUi(
    val name: String,
    val detail: String,
    val status: String,
    val extra: Int = 0,
    val result: String = ""
)

data class ToolTrace(
    val events: List<ToolEventUi> = emptyList(),
    val seconds: Int = 0
)

fun parseToolTrace(json: String?): ToolTrace {
    if (json.isNullOrBlank()) return ToolTrace()
    return runCatching {
        val trimmed = json.trim()
        val array = if (trimmed.startsWith("[")) {
            JSONArray(trimmed)
        } else {
            JSONObject(trimmed).optJSONArray("events") ?: JSONArray()
        }
        val seconds = if (trimmed.startsWith("[")) 0
        else JSONObject(trimmed).optInt("seconds", 0)
        val events = (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            ToolEventUi(
                name = item.optString("n", ""),
                detail = item.optString("d", ""),
                status = item.optString("s", "done"),
                extra = item.optInt("c", 0),
                result = item.optString("r", "")
            )
        }
        ToolTrace(events, seconds)
    }.getOrDefault(ToolTrace())
}

fun parseToolEvents(json: String?): List<ToolEventUi> = parseToolTrace(json).events

/** 工具动作的中文/英文短语（不含时态） */
@Composable
private fun actionOf(event: ToolEventUi): String = when (event.name) {
    "get_document_info" -> t("查看文档结构", "document outline")
    "read_lines" -> if (event.detail.isBlank()) t("阅读文档", "read lines")
    else t("阅读第 ${event.detail} 行", "read lines ${event.detail}")
    "replace_lines" -> when {
        event.detail.isBlank() -> t("写入文档", "edit lines")
        event.extra > 0 -> t(
            "写入第 ${event.detail} 行（新内容 ${event.extra} 行）",
            "edit lines ${event.detail} → ${event.extra} new lines"
        )
        else -> t("写入第 ${event.detail} 行", "edit lines ${event.detail}")
    }
    "insert_lines" -> when {
        event.detail.isBlank() -> t("插入内容", "insert lines")
        event.extra > 0 -> t(
            "在第 ${event.detail} 行后插入 ${event.extra} 行",
            "insert ${event.extra} lines after ${event.detail}"
        )
        else -> t("在第 ${event.detail} 行后插入", "insert after line ${event.detail}")
    }
    "delete_lines" -> when {
        event.detail.isBlank() -> t("删除内容", "delete lines")
        event.extra > 0 -> t(
            "删除第 ${event.detail} 行（共 ${event.extra} 行）",
            "delete ${event.extra} lines at ${event.detail}"
        )
        else -> t("删除第 ${event.detail} 行", "delete lines ${event.detail}")
    }
    "search_text" -> t("查找「${event.detail}」", "search \"${event.detail}\"")
    "read_image" -> t("查看图片", "view image")
    "read_history" -> t("翻看历史", "read history")
    "search_history" -> t("搜索历史「${event.detail}」", "search history \"${event.detail}\"")
    "rename_document" -> if (event.detail.isBlank()) t("重命名文档", "rename note")
    else t("重命名文档为「${event.detail}」", "rename to \"${event.detail}\"")
    "images_generations" -> t("生成图片", "generate image")
    "images_edits" -> t("编辑图片", "edit image")
    "web_search" -> t("搜索网页", "web search")
    "web_fetch" -> t("读取网页", "read page")
    else -> event.name
}

@Composable
fun toolEventText(event: ToolEventUi): String {
    val action = actionOf(event)
    return when (event.status) {
        "running" -> t("正在$action…", "Working: $action…")
        "failed" -> t("$action 失败", "Failed: $action")
        else -> t("$action ✓", "$action ✓")
    }
}

private fun toolEventIcon(event: ToolEventUi): String = when (event.name) {
    "web_search", "web_fetch" -> Fa.Globe
    "read_image" -> Fa.Image
    "images_generations", "images_edits" -> Fa.Image
    "rename_document" -> Fa.PenToSquare
    "read_lines", "read_history", "get_document_info" -> Fa.FileLines
    "search_text", "search_history" -> Fa.Search
    else -> Fa.PenToSquare
}

@Composable
fun ToolEventRow(event: ToolEventUi) {
    var expanded by remember { mutableStateOf(false) }
    val running = event.status == "running"
    val tint = if (running) MaterialTheme.colorScheme.primary
    else MaterialTheme.colorScheme.onSurfaceVariant
    Column {
        Row(
            modifier = Modifier
                .padding(vertical = 2.dp)
                .then(
                    if (event.result.isNotBlank()) {
                        Modifier.clickable { expanded = !expanded }
                    } else {
                        Modifier
                    }
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FaIcon(toolEventIcon(event), null, size = 10.dp, tint = tint)
            Spacer(Modifier.width(6.dp))
            Text(
                toolEventText(event),
                fontSize = 11.sp,
                color = tint
            )
            if (event.result.isNotBlank()) {
                Spacer(Modifier.width(3.dp))
                FaIcon(
                    if (expanded) Fa.ChevronDown else Fa.ChevronRight,
                    null,
                    size = 8.dp,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (expanded && event.result.isNotBlank()) {
            Text(
                event.result,
                modifier = Modifier.padding(start = 16.dp, top = 2.dp, bottom = 4.dp, end = 8.dp),
                fontSize = 10.sp,
                lineHeight = 15.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 12,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun ToolEventList(events: List<ToolEventUi>, max: Int = 8) {
    if (events.isEmpty()) return
    Column(Modifier.padding(top = 2.dp)) {
        events.takeLast(max).forEach { event ->
            ToolEventRow(event)
        }
    }
}


/** 完成后的折叠行：思考 + 工具调用，展开可逐条查看 */
@Composable
fun ToolTraceSummary(
    trace: ToolTrace,
    reasoning: String = "",
    reasoningSeconds: Int = 0,
    webResults: List<WebResultUi> = emptyList(),
    fetched: Int = 0,
    pageUrls: List<String> = emptyList(),
    onOpenPages: () -> Unit = {}
) {
    if (trace.events.isEmpty() && reasoning.isBlank()) return
    var expanded by remember { mutableStateOf(false) }
    var showThinking by remember { mutableStateOf(false) }
    val duration = formatDuration(if (trace.seconds > 0) trace.seconds else reasoningSeconds)
    val header = if (trace.events.isNotEmpty()) {
        buildString {
            append(t("已完成", "Done"))
            if (reasoning.isNotBlank()) {
                append(" · ")
                append(t("思考", "Thinking"))
            }
            append(" · ")
            append(t("${trace.events.size} 次工具调用", "${trace.events.size} tool calls"))
            if (duration.isNotBlank()) {
                append(" · ")
                append(t("用时 $duration", "took $duration"))
            }
        }
    } else {
        t("已思考（用时 ${reasoningSeconds.coerceAtLeast(1)} 秒）", "Thought for ${reasoningSeconds.coerceAtLeast(1)}s")
    }
    Column(Modifier.padding(top = 4.dp)) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable { expanded = !expanded }
                .padding(vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                header,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(3.dp))
            FaIcon(
                if (expanded) Fa.ChevronDown else Fa.ChevronRight,
                null,
                size = 9.dp,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (expanded) {
            if (webResults.isNotEmpty()) {
                WebEventRow(
                    glyph = Fa.Globe,
                    text = t("搜索到 ${webResults.size} 个网页", "Searched ${webResults.size} pages"),
                    results = webResults
                )
            }
            if (fetched > 0) {
                val row: @Composable () -> Unit = {
                    WebEventRow(
                        glyph = Fa.FileLines,
                        text = t("已浏览 $fetched 个页面", "$fetched pages read"),
                        results = webResults
                    )
                }
                if (pageUrls.isNotEmpty()) {
                    Box(Modifier.clickable(onClick = onOpenPages)) { row() }
                } else {
                    row()
                }
            }
            if (reasoning.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showThinking = !showThinking }
                        .padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FaIcon(
                        Fa.Lightbulb,
                        null,
                        size = 10.dp,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        t("思考", "Thinking"),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(3.dp))
                    FaIcon(
                        if (showThinking) Fa.ChevronDown else Fa.ChevronRight,
                        null,
                        size = 9.dp,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (showThinking) {
                    Text(
                        reasoning,
                        modifier = Modifier.padding(start = 16.dp, top = 2.dp, bottom = 4.dp, end = 8.dp),
                        fontSize = 11.sp,
                        lineHeight = 17.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            ToolEventList(events = trace.events, max = 30)
        }
    }
}

private fun formatDuration(seconds: Int): String {
    if (seconds <= 0) return ""
    return if (seconds < 60) "${seconds}s" else "${seconds / 60}m${seconds % 60}s"
}
