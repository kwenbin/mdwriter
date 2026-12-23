package com.dsh.mdwriter.ui.chat

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.dsh.mdwriter.ui.components.Fa
import com.dsh.mdwriter.ui.components.FaIcon
import com.dsh.mdwriter.ui.components.LocalFontScale
import com.dsh.mdwriter.ui.i18n.t
import org.json.JSONArray

/** 消息里附件的展示模型 */
data class AttachUi(
    val kind: String,          // image / pdf / text
    val name: String,
    val size: Long = 0,
    val path: String? = null,  // image
    val pages: List<String> = emptyList(), // pdf 页面路径
    val totalPages: Int = 0,
    val text: String? = null,
    val truncated: Boolean = false,
    val revisedPrompt: String = ""
) {
    val meta: String
        get() = when (kind) {
            "pdf" -> if (totalPages > pages.size) {
                "$totalPages 页 · 仅前 ${pages.size} 页"
            } else {
                "$totalPages 页"
            }
            "image" -> sizeText()
            else -> sizeText()
        }

    private fun sizeText(): String = when {
        size <= 0 -> ""
        size < 1024 -> "$size B"
        size < 1024 * 1024 -> "${size / 1024} KB"
        else -> String.format("%.1f MB", size / 1024f / 1024f)
    }
}

fun parseAttachments(json: String?): List<AttachUi> {
    if (json.isNullOrBlank()) return emptyList()
    return runCatching {
        val array = JSONArray(json)
        (0 until array.length()).mapNotNull { index ->
            val obj = array.optJSONObject(index) ?: return@mapNotNull null
            val kind = obj.optString("kind", "text")
            val pages = mutableListOf<String>()
            obj.optJSONArray("pages")?.let { pageArray ->
                for (i in 0 until pageArray.length()) {
                    pageArray.optJSONObject(i)?.optString("path")?.let { pages += it }
                }
            }
            AttachUi(
                kind = kind,
                name = obj.optString("name", ""),
                size = obj.optLong("size", 0L),
                path = obj.optString("path", "").ifBlank { null },
                pages = pages,
                totalPages = obj.optInt("total", 0),
                text = obj.optString("text", ""),
                truncated = obj.optBoolean("truncated", false),
                revisedPrompt = obj.optString("rp", "")
            )
        }
    }.getOrDefault(emptyList())
}

fun attachIcon(kind: String, name: String): String = when {
    kind == "pdf" -> Fa.FilePdf
    kind == "image" -> Fa.Image
    name.endsWith(".xlsx", true) || name.endsWith(".xls", true) -> Fa.FileExcel
    name.endsWith(".csv", true) || name.endsWith(".tsv", true) -> Fa.FileCsv
    else -> Fa.FileLines
}

fun attachColor(kind: String, name: String): Color = when {
    kind == "pdf" -> Color(0xFFE5534B)
    kind == "image" -> Color(0xFF3E8E5A)
    name.endsWith(".xlsx", true) || name.endsWith(".xls", true) -> Color(0xFF2E7D4F)
    name.endsWith(".csv", true) || name.endsWith(".tsv", true) -> Color(0xFF2F6FBF)
    else -> Color(0xFF6B7280)
}

/** 气泡里的文件卡片 */
@Composable
fun AttachmentCard(attach: AttachUi, onClick: () -> Unit) {
    val tint = attachColor(attach.kind, attach.name)
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(tint.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                FaIcon(
                    attachIcon(attach.kind, attach.name),
                    null,
                    size = 19.dp,
                    tint = tint
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    attach.name.ifBlank { t("文件", "File") },
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (attach.meta.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        attach.meta,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
            Spacer(Modifier.width(6.dp))
            FaIcon(
                Fa.ChevronRight,
                null,
                size = 11.dp,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** 文本附件预览：显示发给 AI 的那份文本 */
@Composable
fun FileTextPreviewPage(
    attach: AttachUi,
    onDismiss: () -> Unit
) {
    val fontScale = LocalFontScale.current
    Dialog(
        onDismissRequest = onDismiss,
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
                    .padding(start = 12.dp, end = 12.dp, top = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircleButton(Fa.ArrowLeft, t("返回", "Back"), onDismiss)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        attach.name,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "${
                            when {
                                attach.name.endsWith(".xlsx", true) || attach.name.endsWith(".xls", true) ->
                                    t("Excel 表格", "Excel sheet")
                                attach.name.endsWith(".csv", true) || attach.name.endsWith(".tsv", true) ->
                                    "CSV"
                                else -> t("文本文件", "Text file")
                            }
                        } · ${attach.meta}",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(
                text = if (attach.truncated) {
                    t(
                        "仅提取并发送前 12000 字符，超出部分不会给模型",
                        "Only the first 12,000 characters are extracted and sent"
                    )
                } else {
                    t("内容已完整提取（最多 12000 字符）", "Fully extracted (up to 12,000 characters)")
                },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(12.dp)
                ) {
                    Text(
                        attach.text.orEmpty(),
                        fontSize = 12.sp * fontScale,
                        fontFamily = FontFamily.Monospace,
                        lineHeight = 18.sp * fontScale,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

/** 图片 / PDF 页预览：左右滑动、双指缩放 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun ImagePagerPage(
    paths: List<String>,
    startIndex: Int = 0,
    title: String = "",
    onDismiss: () -> Unit,
    onDownload: ((Int) -> Unit)? = null
) {
    if (paths.isEmpty()) return
    val pagerState = rememberPagerState(initialPage = startIndex.coerceIn(0, paths.lastIndex)) { paths.size }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                ZoomableImage(paths[page])
            }

            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (paths.size > 1) "${pagerState.currentPage + 1} / ${paths.size}" else title,
                    fontSize = 12.sp,
                    color = Color.White.copy(alpha = 0.85f)
                )
            }

            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onDownload != null) {
                    CircleButton(Fa.Download, t("下载", "Download")) {
                        onDownload(pagerState.currentPage)
                    }
                    Spacer(Modifier.width(10.dp))
                }
                CircleButton(Fa.Xmark, t("关闭", "Close"), onDismiss)
            }
        }
    }
}

@Composable
private fun ZoomableImage(src: String) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var bitmap by remember(src) { mutableStateOf<Bitmap?>(null) }
    var scale by remember(src) { mutableStateOf(1f) }
    var offset by remember(src) { mutableStateOf(Offset.Zero) }
    androidx.compose.runtime.LaunchedEffect(src) {
        bitmap = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                com.dsh.mdwriter.data.ImageLoader.load(context, src, 2000)
            }.getOrNull()
        }
    }
    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                // 单指在 1x 时不消费事件，交给 Pager 左右滑动；双指或已放大时才接管
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var multiTouch = false
                    do {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.count { it.pressed }
                        if (pressed >= 2) {
                            multiTouch = true
                            val zoom = event.calculateZoom()
                            val pan = event.calculatePan()
                            if (zoom != 1f || pan != Offset.Zero) {
                                scale = (scale * zoom).coerceIn(1f, 6f)
                                offset = if (scale > 1f) offset + pan else Offset.Zero
                                event.changes.forEach { it.consume() }
                            }
                        } else if (pressed == 1 && scale > 1f && !multiTouch) {
                            val pan = event.calculatePan()
                            if (pan != Offset.Zero) {
                                offset += pan
                                event.changes.forEach { it.consume() }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
        contentAlignment = Alignment.Center
    ) {
        bitmap?.let { bmp ->
            androidx.compose.foundation.Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offset.x,
                        translationY = offset.y
                    ),
                contentScale = ContentScale.Fit
            )
        }
    }
}

@Composable
private fun CircleButton(glyph: String, label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(Color(0x33000000))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        FaIcon(glyph, label, size = 16.dp, tint = Color.White)
    }
}
