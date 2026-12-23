package com.dsh.mdwriter.ui.chat

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dsh.mdwriter.data.ImageLoader
import com.dsh.mdwriter.ui.components.Fa
import com.dsh.mdwriter.ui.components.FaIcon
import com.dsh.mdwriter.ui.i18n.t
import org.json.JSONObject

data class WebResultUi(
    val title: String,
    val url: String,
    val snippet: String,
    val site: String,
    val icon: String,
    val date: String
)

/** 解析消息里存的联网结果 */
fun parseWebResults(json: String?): List<WebResultUi> {
    if (json.isNullOrBlank()) return emptyList()
    return runCatching {
        val root = JSONObject(json)
        val array = root.optJSONArray("results") ?: return emptyList()
        (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            WebResultUi(
                title = item.optString("title").takeIf { it != "null" }.orEmpty(),
                url = item.optString("url").takeIf { it != "null" }.orEmpty(),
                snippet = item.optString("snippet").takeIf { it != "null" }.orEmpty(),
                site = item.optString("site").takeIf { it != "null" }.orEmpty(),
                icon = item.optString("icon").takeIf { it != "null" }.orEmpty(),
                date = item.optString("date").takeIf { it != "null" }.orEmpty()
            )
        }
    }.getOrDefault(emptyList())
}

fun parseWebPages(json: String?): List<String> =
    runCatching {
        val array = JSONObject(json.orEmpty()).optJSONArray("pages") ?: return emptyList()
        (0 until array.length()).mapNotNull { array.optString(it).ifBlank { null } }
    }.getOrDefault(emptyList())

fun parseWebFetched(json: String?): Int =
    runCatching { JSONObject(json.orEmpty()).optInt("fetched", 0) }.getOrDefault(0)

/** AI 消息下面的「N 个网页」胶囊 */
@Composable
fun WebSourcesCapsule(results: List<WebResultUi>, onClick: () -> Unit) {
    if (results.isEmpty()) return
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .padding(top = 6.dp)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AvatarStack(results = results, size = 18.dp, step = 12.dp)
            Spacer(Modifier.width(8.dp))
            Text(
                t("${results.size} 个网页", "${results.size} sources"),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

/** 思考过程中出现的「搜索到 N 个网页 / 已浏览 N 个页面」 */
@Composable
fun WebEventRow(glyph: String, text: String, results: List<WebResultUi>) {
    Row(
        modifier = Modifier.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FaIcon(glyph, null, size = 13.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(8.dp))
        Text(text, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
        if (results.isNotEmpty()) {
            Spacer(Modifier.width(6.dp))
            AvatarStack(results = results, size = 16.dp, step = 11.dp)
        }
    }
}

/** 搜索结果面板 */
@Composable
fun WebResultsSheet(
    results: List<WebResultUi>,
    fetched: Int,
    onDismiss: () -> Unit,
    onOpen: (WebResultUi) -> Unit = {}
) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0x66000000))
            .clickable(onClick = onDismiss)
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .heightIn(min = 360.dp, max = 620.dp)
                .clickable(enabled = false) {}
        ) {
            Column(Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp, bottom = 6.dp)
                ) {
                    Text(
                        t("搜索结果", "Search results"),
                        modifier = Modifier.align(Alignment.Center),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 14.dp)
                            .size(30.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center
                    ) {
                        FaIcon(
                            Fa.Xmark,
                            t("关闭", "Close"),
                            size = 12.dp,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (fetched > 0) {
                    Text(
                        t("已浏览 $fetched 个页面", "Visited $fetched pages"),
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        start = 20.dp, end = 20.dp, top = 6.dp, bottom = 28.dp
                    )
                ) {
                    items(results.indices.toList()) { index ->
                        val item = results[index]
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clickable { onOpen(item) }
                                .padding(vertical = 10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                SiteAvatar(
                                    icon = item.icon,
                                    name = item.site.ifBlank { item.title },
                                    size = 20.dp
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    item.site.ifBlank { siteOf(item.url) },
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (item.date.isNotBlank()) {
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        item.date.take(10),
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(Modifier.weight(1f))
                                Box(
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        "${index + 1}",
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                item.title,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (item.snippet.isNotBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    item.snippet,
                                    fontSize = 13.sp,
                                    lineHeight = 19.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
}

private fun siteOf(url: String): String =
    runCatching { java.net.URI(url).host?.removePrefix("www.") }.getOrNull().orEmpty().ifBlank { url }

/** 叠放的站点头像（最多 3 个） */
@Composable
fun AvatarStack(results: List<WebResultUi>, size: Dp, step: Dp) {
    val shown = results.take(3)
    if (shown.isEmpty()) return
    Box(
        modifier = Modifier
            .height(size)
            .width(size + step * (shown.size - 1))
    ) {
        shown.forEachIndexed { index, item ->
            Box(Modifier.offset(x = step * index)) {
                SiteAvatar(
                    icon = item.icon,
                    name = item.site.ifBlank { item.title },
                    size = size
                )
            }
        }
    }
}

@Composable
fun SiteAvatar(
    icon: String,
    name: String,
    size: Dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var bitmap by remember(icon) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(icon) {
        if (icon.isNotBlank()) {
            bitmap = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { ImageLoader.load(context, icon, 96) }.getOrNull()
            }
        }
    }
    val fallbackColor = remember(name) {
        val palette = listOf(0xFF3E63DD, 0xFF2E8B57, 0xFFE5534B, 0xFFB7791F, 0xFF6B46C1)
        Color(palette[(name.hashCode().let { if (it < 0) -it else it }) % palette.size])
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(if (bitmap == null) fallbackColor else Color.White),
        contentAlignment = Alignment.Center
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Text(
                name.trim().take(1).uppercase(),
                fontSize = (size.value * 0.5f).sp,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
