package com.dsh.mdwriter.ui.components

import android.graphics.Bitmap
import android.widget.ImageView
import android.widget.TextView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dsh.mdwriter.ui.i18n.t
import androidx.compose.ui.viewinterop.AndroidView
import android.widget.Toast
import com.dsh.mdwriter.data.Exporter
import com.dsh.mdwriter.data.ImageLoader
import com.dsh.mdwriter.data.MarkdownBlock
import com.dsh.mdwriter.data.buildMarkwon
import com.dsh.mdwriter.data.renderMarkdown
import com.dsh.mdwriter.data.splitMarkdownBlocks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.noties.jlatexmath.JLatexMathDrawable

@Composable
fun MarkdownText(
    markdown: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val color = MaterialTheme.colorScheme.onSurface.toArgb()
    val linkColor = MaterialTheme.colorScheme.primary.toArgb()
    val markwon = remember(context) { buildMarkwon(context) }
    val scale = LocalFontScale.current
    val bodySp = 15.sp * scale
    val textSizePx = with(LocalDensity.current) { bodySp.toPx() }

    AndroidView(
        modifier = modifier.fillMaxWidth(),
        factory = { ctx ->
            TextView(ctx).apply {
                setTextIsSelectable(true)
                setPadding(0, 0, 0, 0)
                textSize = bodySp.value
                setLineSpacing(6f, 1.15f)
            }
        },
        update = { tv ->
            tv.setTextColor(color)
            tv.setLinkTextColor(linkColor)
            tv.textSize = bodySp.value
            tv.text = renderMarkdown(markwon, markdown, textSizePx, color)
        }
    )
}

/** 单张图片：本地 content:// / file:// / 路径，网络地址会下载后显示 */
@Composable
fun MarkdownImage(
    alt: String,
    src: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var bitmap by remember(src) { mutableStateOf<Bitmap?>(null) }
    var failed by remember(src) { mutableStateOf(false) }

    LaunchedEffect(src) {
        val loaded = withContext(Dispatchers.IO) { ImageLoader.load(context, src, maxWidth = 1000) }
        bitmap = loaded
        if (loaded == null) failed = true
    }

    val bmp = bitmap
    if (bmp != null) {
        Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = alt,
            modifier = modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp)),
            contentScale = ContentScale.FillWidth,
            filterQuality = FilterQuality.High
        )
    } else {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = modifier.fillMaxWidth()
        ) {
            Box(Modifier.height(96.dp), contentAlignment = Alignment.Center) {
                Text(
                    if (failed) (if (alt.isBlank()) t("图片无法加载", "Image failed to load") else t("图片无法加载：$alt", "Image failed: $alt")) else t("图片加载中…", "Loading image…"),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

// ---------------- 块级渲染 ----------------

@Composable
fun MarkdownBlocks(
    markdown: String,
    modifier: Modifier = Modifier
) {
    val blocks = remember(markdown) { splitMarkdownBlocks(markdown) }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.Text -> MarkdownText(block.markdown)
                is MarkdownBlock.Image -> MarkdownImage(block.alt, block.src)
                is MarkdownBlock.Code -> CodeCard(block)
                is MarkdownBlock.Table -> TableCard(block)
                is MarkdownBlock.ListBlock -> ListView(block)
                is MarkdownBlock.QuoteBlock -> QuoteView(block)
                is MarkdownBlock.Math -> MathCard(block.latex)
                MarkdownBlock.Divider -> HorizontalDivider(
                    modifier = Modifier.padding(vertical = 4.dp),
                    color = MaterialTheme.colorScheme.outlineVariant
                )
            }
        }
    }
}

@Composable
fun MarkdownPreview(
    markdown: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 16.dp)
    ) {
        if (markdown.isBlank()) {
            Text("（空文档）", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            MarkdownBlocks(markdown)
        }
        Spacer(Modifier.height(48.dp))
    }
}

/** 代码块：语言标题 + 复制 + 轻量高亮 */
@Composable
private fun CodeCard(block: MarkdownBlock.Code) {
    val copiedCodeText = t("代码已复制", "Code copied")
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val code = remember(block.code, dark) { highlightCode(block.code, dark) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = block.language.ifBlank { "code" },
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable {
                            clipboard.setText(AnnotatedString(block.code))
                            Toast.makeText(context, copiedCodeText, Toast.LENGTH_SHORT).show()
                        }
                        .padding(6.dp)
                ) {
                    FaIcon(
                        Fa.Copy,
                        t("复制代码", "Copy code"),
                        size = 12.dp,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Text(
                    text = code,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.5.sp,
                    lineHeight = 19.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

/** 表格：圆角卡片 + 复制 / 下载 CSV，列宽自适应 */
@Composable
private fun TableCard(block: MarkdownBlock.Table) {
    val copiedTableText = t("表格已复制", "Table copied")
    val savedPrefix = t("已保存到", "Saved to")
    val saveFailedText = t("保存失败", "Save failed")
    val csvPrefix = t("表格_", "table_")
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val columns = maxOf(block.header.size, block.rows.maxOfOrNull { it.size } ?: 0)
    if (columns == 0) return

    fun csv(): String {
        fun row(cells: List<String>) = cells.joinToString(",") { cell ->
            val escaped = cell.replace("\"", "\"\"")
            if (escaped.contains(',') || escaped.contains('\n')) "\"$escaped\"" else escaped
        }
        return (listOf(row(block.header)) + block.rows.map { row(it) }).joinToString("\n")
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    t("表格", "Table"),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                TableAction(Fa.Copy, t("复制", "Copy")) {
                    clipboard.setText(AnnotatedString(csv()))
                    Toast.makeText(context, copiedTableText, Toast.LENGTH_SHORT).show()
                }
                TableAction(Fa.Download, t("下载 CSV", "Download CSV")) {
                    val content = csv()
                    scope.launch {
                        val path = withContext(Dispatchers.IO) {
                            runCatching {
                                Exporter.exportCsv(
                                    context,
                                    csvPrefix + System.currentTimeMillis(),
                                    content
                                )
                            }.getOrNull()
                        }
                        Toast.makeText(
                            context,
                            if (path != null) "$savedPrefix $path" else saveFailedText,
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val available = maxWidth
                val minCell = 108.dp
                val cellWidth = maxOf(minCell, available / columns)
                val needScroll = cellWidth * columns > available
                Column(
                    modifier = if (needScroll) {
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    } else {
                        Modifier.fillMaxWidth()
                    }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        for (c in 0 until columns) {
                            Text(
                                text = block.header.getOrElse(c) { "" },
                                modifier = Modifier
                                    .width(cellWidth)
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    block.rows.forEach { row ->
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    if (needScroll) Color.Transparent
                                    else MaterialTheme.colorScheme.surface
                                )
                        ) {
                            for (c in 0 until columns) {
                                Text(
                                    text = row.getOrElse(c) { "" },
                                    modifier = Modifier
                                        .width(cellWidth)
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    fontSize = 12.5.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TableAction(glyph: String, label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .padding(6.dp)
    ) {
        FaIcon(glyph, label, size = 12.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** 列表：序号 / 圆点自绘，待办渲染成圆形勾选框 */
@Composable
private fun ListView(block: MarkdownBlock.ListBlock) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        block.items.forEach { item ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                if (item.checked != null) {
                    TaskCircle(item.checked)
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.weight(1f)) { MarkdownText(item.text) }
                } else {
                    Text(
                        text = item.marker,
                        modifier = Modifier
                            .width(24.dp)
                            .padding(top = 1.dp),
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Box(Modifier.weight(1f)) { MarkdownText(item.text) }
                }
            }
        }
    }
}

@Composable
private fun TaskCircle(checked: Boolean) {
    Box(
        modifier = Modifier
            .size(17.dp)
            .clip(CircleShape)
            .then(
                if (checked) Modifier.background(MaterialTheme.colorScheme.primary)
                else Modifier.border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape)
            ),
        contentAlignment = Alignment.Center
    ) {
        if (checked) {
            val checkColor = MaterialTheme.colorScheme.onPrimary
            androidx.compose.foundation.Canvas(Modifier.size(9.dp)) {
                val w = size.width
                val h = size.height
                val path = androidx.compose.ui.graphics.Path().apply {
                    moveTo(w * 0.12f, h * 0.52f)
                    lineTo(w * 0.40f, h * 0.80f)
                    lineTo(w * 0.90f, h * 0.20f)
                }
                drawPath(
                    path = path,
                    color = checkColor,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = w * 0.18f,
                        cap = androidx.compose.ui.graphics.StrokeCap.Round,
                        join = androidx.compose.ui.graphics.StrokeJoin.Round
                    )
                )
            }
        }
    }
}

/** 引用：左侧竖条 + 内容 */
@Composable
private fun QuoteView(block: MarkdownBlock.QuoteBlock) {
    val barColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                val barWidth = 3.dp.toPx()
                drawRoundRect(
                    color = barColor,
                    topLeft = androidx.compose.ui.geometry.Offset(0f, 0f),
                    size = androidx.compose.ui.geometry.Size(barWidth, size.height),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(barWidth / 2)
                )
            }
            .padding(start = 14.dp)
    ) {
        Box(Modifier.weight(1f)) { MarkdownText(block.text) }
    }
}

/** 块级公式：按固有尺寸居中显示，不拉伸 */
@Composable
private fun MathCard(latex: String) {
    val color = MaterialTheme.colorScheme.onSurface.toArgb()
    val density = LocalDensity.current
    // 公式随字号档位一起放大：0.95（较小）时保持原来的大小
    val fontScale = LocalFontScale.current
    val formulaSp = 11.sp * (fontScale / 0.95f)
    val sizePx = with(density) { formulaSp.toPx() }
    val drawable = remember(latex, color, sizePx) {
        runCatching {
            JLatexMathDrawable.Builder(latex).textSize(sizePx).color(color).padding(0).build()
        }.getOrNull()
    }
    if (drawable == null) {
        Text(
            "$$latex$$",
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }
    val intrinsicWidth = with(density) { drawable.intrinsicWidth.toDp() }.coerceAtLeast(1.dp)
    val intrinsicHeight = with(density) { drawable.intrinsicHeight.toDp() }.coerceAtLeast(1.dp)
    val maxWidth = 300.dp
    val scale = if (intrinsicWidth > maxWidth) maxWidth / intrinsicWidth else 1f
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.CenterStart
    ) {
        AndroidView(
            modifier = Modifier.size(intrinsicWidth * scale, intrinsicHeight * scale),
            factory = { ctx ->
                ImageView(ctx).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
            },
            update = { it.setImageDrawable(drawable) }
        )
    }
}

// ---------------- 轻量代码高亮 ----------------

private val tokenRegex = Regex(
    """(//[^\n]*|#[^\n]*)|("(?:[^"\\]|\\.)*"|'(?:[^'\\]|\\.)*')|(\b\d+(?:\.\d+)?\b)|""" +
        """\b(fun|val|var|if|else|for|while|when|return|class|object|interface|import|package|from|def|async|await|""" +
        """new|public|private|static|void|int|long|float|double|String|boolean|true|false|null|None|True|False|""" +
        """try|catch|finally|throw|switch|case|break|continue|let|const|function|export|default|struct|impl|fn|pub|use)\b"""
)

private fun highlightCode(code: String, dark: Boolean): AnnotatedString {
    val keyword = Color(if (dark) 0xFFC792EA else 0xFF7C3AED)
    val string = Color(if (dark) 0xFF7EC699 else 0xFF0A7A45)
    val comment = Color(if (dark) 0xFF6B7280 else 0xFF8A94A0)
    val number = Color(if (dark) 0xFFF0B37E else 0xFFB45309)

    return buildAnnotatedString {
        var index = 0
        tokenRegex.findAll(code).forEach { match ->
            if (match.range.first > index) append(code.substring(index, match.range.first))
            val color = when {
                match.groups[1] != null -> comment
                match.groups[2] != null -> string
                match.groups[3] != null -> number
                else -> keyword
            }
            withStyle(SpanStyle(color = color)) { append(match.value) }
            index = match.range.last + 1
        }
        if (index < code.length) append(code.substring(index))
    }
}
