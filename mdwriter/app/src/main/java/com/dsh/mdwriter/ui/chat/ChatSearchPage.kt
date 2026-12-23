package com.dsh.mdwriter.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.dsh.mdwriter.data.ChatMessageEntity
import com.dsh.mdwriter.ui.components.Fa
import com.dsh.mdwriter.ui.components.FaIcon
import com.dsh.mdwriter.ui.formatDateTime
import com.dsh.mdwriter.ui.i18n.t

/** 聊天记录搜索页 */
@Composable
fun ChatSearchPage(
    messages: List<ChatMessageEntity>,
    onClose: () -> Unit,
    onOpen: (ChatMessageEntity) -> Unit = {}
) {
    var query by remember { mutableStateOf("") }
    val focusRequester = remember { androidx.compose.ui.focus.FocusRequester() }
    androidx.compose.runtime.LaunchedEffect(Unit) { focusRequester.requestFocus() }
    val results = remember(query, messages) {
        val keyword = query.trim()
        if (keyword.isEmpty()) {
            emptyList()
        } else {
            messages.filter {
                it.content.contains(keyword, ignoreCase = true) ||
                    it.attachmentInfo?.contains(keyword, ignoreCase = true) == true
            }.reversed()
        }
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                androidx.compose.foundation.layout.Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clickable(onClick = onClose),
                    contentAlignment = Alignment.Center
                ) {
                    FaIcon(Fa.ArrowLeft, t("返回", "Back"), size = 18.dp)
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FaIcon(
                            Fa.Search,
                            null,
                            size = 13.dp,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.width(8.dp))
                        androidx.compose.foundation.layout.Box(Modifier.weight(1f)) {
                            if (query.isEmpty()) {
                                Text(
                                    t("搜索聊天记录", "Search this chat"),
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            BasicTextField(
                                value = query,
                                onValueChange = { query = it },
                                singleLine = true,
                                textStyle = TextStyle(
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(focusRequester)
                            )
                        }
                    }
                }
            }

            if (query.isBlank()) {
                Text(
                    t("输入关键词搜索本会话的消息", "Type to search messages in this chat"),
                    modifier = Modifier.padding(20.dp),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else if (results.isEmpty()) {
                Text(
                    t("没有找到相关消息", "No messages found"),
                    modifier = Modifier.padding(20.dp),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        start = 16.dp, end = 16.dp, bottom = 24.dp
                    )
                ) {
                    items(results.size) { index ->
                        val message = results[index]
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clickable { onOpen(message) }
                                .padding(vertical = 10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    if (message.role == "assistant") {
                                        t("AI", "AI")
                                    } else {
                                        t("我", "Me")
                                    },
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (message.role == "assistant") {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    formatDateTime(message.createdAt),
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                highlight(snippetAround(message, query), query),
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}


/** 关键词高亮 */
private fun highlight(text: String, query: String): androidx.compose.ui.text.AnnotatedString {
    val keyword = query.trim()
    if (keyword.isEmpty()) return androidx.compose.ui.text.AnnotatedString(text)
    return androidx.compose.ui.text.buildAnnotatedString {
        val lower = text.lowercase()
        val key = keyword.lowercase()
        var start = 0
        while (true) {
            val index = lower.indexOf(key, start)
            if (index < 0) {
                append(text.substring(start))
                break
            }
            append(text.substring(start, index))
            withStyle(
                androidx.compose.ui.text.SpanStyle(
                    background = androidx.compose.ui.graphics.Color(0xFFFFE58A),
                    color = androidx.compose.ui.graphics.Color(0xFF1A1D21),
                    fontWeight = FontWeight.SemiBold
                )
            ) {
                append(text.substring(index, index + keyword.length))
            }
            start = index + keyword.length
        }
    }
}


/** 截取命中关键词前后的一小段内容 */
private fun snippetAround(message: ChatMessageEntity, query: String, radius: Int = 28): String {
    val key = query.trim()
    val source = if (key.isNotEmpty() && !message.content.contains(key, true)) {
        message.attachmentInfo?.takeIf { it.contains(key, true) } ?: message.content
    } else {
        message.content
    }
    if (key.isEmpty()) return source.take(120)
    val index = source.indexOf(key, ignoreCase = true)
    if (index < 0) return source.take(120)
    val start = (index - radius).coerceAtLeast(0)
    val end = (index + key.length + radius).coerceAtMost(source.length)
    return buildString {
        if (start > 0) append("…")
        append(source.substring(start, end).replace("\n", " "))
        if (end < source.length) append("…")
    }
}
