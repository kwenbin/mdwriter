package com.dsh.mdwriter.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.StaticLayout
import android.text.TextPaint
import ru.noties.jlatexmath.JLatexMathDrawable

/**
 * 把 Markdown 渲染成一张长图（分享用）。
 * 先测量每块高度，再一次性绘制，短内容有最小高度，长内容自动变长。
 */
object ImageExporter {

    private const val WIDTH = 1080
    private const val PADDING = 56f
    private const val MIN_HEIGHT = 1400
    private const val MAX_HEIGHT = 12000
    private data class Palette(
        val bg: Int,
        val text: Int,
        val muted: Int,
        val codeBg: Int,
        val codeHead: Int,
        val tableHead: Int,
        val line: Int,
        val quoteBar: Int,
        val outline: Int
    )

    private val LightPalette = Palette(
        bg = 0xFFFFFFFF.toInt(),
        text = 0xFF1A1D21.toInt(),
        muted = 0xFF7A828C.toInt(),
        codeBg = 0xFFF4F6F9.toInt(),
        codeHead = 0xFFEAEEF4.toInt(),
        tableHead = 0xFFF4F6F9.toInt(),
        line = 0xFFE2E6EC.toInt(),
        quoteBar = 0xFFC7D6F5.toInt(),
        outline = 0xFFC9CED6.toInt()
    )

    private val DarkPalette = Palette(
        bg = 0xFF14171C.toInt(),
        text = 0xFFE6E9EE.toInt(),
        muted = 0xFF9AA3AF.toInt(),
        codeBg = 0xFF1C222B.toInt(),
        codeHead = 0xFF242B36.toInt(),
        tableHead = 0xFF1C222B.toInt(),
        line = 0xFF2C343F.toInt(),
        quoteBar = 0xFF3F5A86.toInt(),
        outline = 0xFF4A5462.toInt()
    )
    private const val ACCENT = 0xFF1F6FEB.toInt()

    private class Op(val height: Float, val draw: (Canvas, Float) -> Unit)

    private class ListItemDraw(
        val layout: StaticLayout?,
        val marker: String,
        val height: Float,
        val indent: Float,
        val checked: Boolean?
    )

    fun render(
        context: Context,
        markdown: String,
        withTimestamp: Boolean = false,
        dark: Boolean = false
    ): Bitmap {
        val palette = if (dark) DarkPalette else LightPalette
        val contentWidth = (WIDTH - PADDING * 2).toInt()
        val textPaint = TextPaint().apply {
            isAntiAlias = true
            textSize = 34f
            color = palette.text
        }
        val codePaint = TextPaint().apply {
            isAntiAlias = true
            textSize = 27f
            typeface = Typeface.MONOSPACE
            color = palette.text
        }
        val cellPaint = TextPaint().apply {
            isAntiAlias = true
            textSize = 27f
            color = palette.text
        }
        val headerPaint = TextPaint(cellPaint).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val labelPaint = TextPaint().apply {
            isAntiAlias = true
            textSize = 24f
            color = palette.muted
        }
        val markwon = buildMarkwon(context)
        val ops = mutableListOf<Op>()

        fun textLayout(markdownText: String, width: Int): StaticLayout? {
            val spanned = renderMarkdown(markwon, markdownText, textPaint.textSize, palette.text)
            if (spanned.isEmpty()) return null
            return StaticLayout.Builder
                .obtain(spanned, 0, spanned.length, textPaint, width)
                .setLineSpacing(8f, 1.12f)
                .setIncludePad(false)
                .build()
        }

        splitMarkdownBlocks(markdown).forEach { block ->
            when (block) {
                is MarkdownBlock.Text -> {
                    val layout = textLayout(block.markdown, contentWidth) ?: return@forEach
                    ops += Op(layout.height + 30f) { canvas, y ->
                        canvas.save()
                        canvas.translate(PADDING, y)
                        layout.draw(canvas)
                        canvas.restore()
                    }
                }

                is MarkdownBlock.Image -> {
                    val bitmap = ImageLoader.load(context, block.src, contentWidth * 2)
                    if (bitmap != null) {
                        val height = bitmap.height * (contentWidth.toFloat() / bitmap.width)
                        ops += Op(height + 30f) { canvas, y ->
                            val rect = RectF(PADDING, y, PADDING + contentWidth, y + height)
                            // 图片圆角
                            val path = android.graphics.Path().apply {
                                addRoundRect(rect, 20f, 20f, android.graphics.Path.Direction.CW)
                            }
                            canvas.save()
                            canvas.clipPath(path)
                            canvas.drawBitmap(bitmap, null, rect, null)
                            canvas.restore()
                        }
                    }
                }

                is MarkdownBlock.Code -> {
                    val layout = StaticLayout.Builder
                        .obtain(block.code, 0, block.code.length, codePaint, contentWidth - 56)
                        .setLineSpacing(6f, 1f)
                        .build()
                    val height = layout.height + 110f
                    ops += Op(height + 24f) { canvas, y ->
                        val bg = Paint().apply { color = palette.codeBg }
                        canvas.drawRoundRect(
                            RectF(PADDING, y, PADDING + contentWidth, y + height),
                            24f, 24f, bg
                        )
                        val head = Paint().apply { color = palette.codeHead }
                        canvas.drawRoundRect(
                            RectF(PADDING, y, PADDING + contentWidth, y + 62f),
                            24f, 24f, head
                        )
                        canvas.drawText(
                            block.language.ifBlank { "code" },
                            PADDING + 24f, y + 40f, labelPaint
                        )
                        canvas.save()
                        canvas.translate(PADDING + 28f, y + 80f)
                        layout.draw(canvas)
                        canvas.restore()
                    }
                }

                is MarkdownBlock.Table -> {
                    val columns = maxOf(block.header.size, block.rows.maxOfOrNull { it.size } ?: 0)
                    if (columns == 0) return@forEach
                    val cellWidth = contentWidth.toFloat() / columns
                    val layouts = mutableListOf<List<StaticLayout>>()
                    layouts += (0 until columns).map { c ->
                        cell(block.header.getOrElse(c) { "" }, headerPaint, cellWidth)
                    }
                    block.rows.forEach { row ->
                        layouts += (0 until columns).map { c ->
                            cell(row.getOrElse(c) { "" }, cellPaint, cellWidth)
                        }
                    }
                    val heights = layouts.map { list -> list.maxOf { it.height }.toFloat() + 32f }
                    val total = heights.sum()
                    ops += Op(total + 30f) { canvas, y ->
                        var cursor = y
                        val linePaint = Paint().apply {
                            color = palette.line
                            strokeWidth = 1.5f
                            style = Paint.Style.STROKE
                        }
                        layouts.forEachIndexed { rowIndex, cells ->
                            if (rowIndex == 0) {
                                canvas.drawRect(
                                    RectF(PADDING, cursor, PADDING + contentWidth, cursor + heights[0]),
                                    Paint().apply { color = palette.codeBg }
                                )
                            }
                            cells.forEachIndexed { c, layout ->
                                canvas.save()
                                canvas.translate(PADDING + cellWidth * c + 16f, cursor + 16f)
                                layout.draw(canvas)
                                canvas.restore()
                            }
                            canvas.drawLine(
                                PADDING, cursor + heights[rowIndex],
                                PADDING + contentWidth, cursor + heights[rowIndex],
                                linePaint
                            )
                            cursor += heights[rowIndex]
                        }
                    }
                }

                is MarkdownBlock.ListBlock -> {
                    val items = block.items.mapIndexed { index, item ->
                        val isTask = item.checked != null
                        val indent = if (isTask) 34f else 46f
                        val layout = textLayout(item.text, (contentWidth - indent).toInt())
                        val marker = when {
                            item.checked == true -> "x"
                            item.checked == false -> "o"
                            block.ordered -> "${index + 1}."
                            else -> "•"
                        }
                        val height = (layout?.height?.toFloat() ?: 0f).coerceAtLeast(34f) + 16f
                        ListItemDraw(layout, marker, height, indent, item.checked)
                    }
                    val height = items.fold(0f) { acc, item -> acc + item.height }
                    ops += Op(height + 20f) { canvas, y ->
                        var cursor = y
                        items.forEach { item ->
                            val layout = item.layout
                            val textTop = cursor + (item.height - 16f - (layout?.height ?: 0)) / 2f
                            val firstLineHeight = if (layout != null && layout.lineCount > 0) {
                                (layout.getLineBottom(0) - layout.getLineTop(0)).toFloat()
                            } else {
                                34f
                            }
                            val centerY = textTop + firstLineHeight / 2f
                            when (item.checked) {
                                true -> {
                                    val cx = PADDING + 11f
                                    canvas.drawCircle(
                                        cx, centerY, 11f,
                                        Paint().apply {
                                            color = 0xFF1F6FEB.toInt()
                                            isAntiAlias = true
                                        }
                                    )
                                    val check = android.graphics.Path().apply {
                                        moveTo(cx - 5f, centerY)
                                        lineTo(cx - 1.5f, centerY + 4.2f)
                                        lineTo(cx + 5.4f, centerY - 4.6f)
                                    }
                                    canvas.drawPath(
                                        check,
                                        Paint().apply {
                                            color = android.graphics.Color.WHITE
                                            style = Paint.Style.STROKE
                                            strokeWidth = 2.6f
                                            strokeCap = Paint.Cap.ROUND
                                            strokeJoin = Paint.Join.ROUND
                                            isAntiAlias = true
                                        }
                                    )
                                }

                                false -> {
                                    canvas.drawCircle(
                                        PADDING + 11f, centerY, 11f,
                                        Paint().apply {
                                            color = palette.outline
                                            style = Paint.Style.STROKE
                                            strokeWidth = 2.4f
                                            isAntiAlias = true
                                        }
                                    )
                                }

                                null -> canvas.drawText(
                                    item.marker,
                                    PADDING,
                                    cursor + 26f,
                                    labelPaint
                                )
                            }
                            if (layout != null) {
                                canvas.save()
                                canvas.translate(PADDING + item.indent, textTop)
                                layout.draw(canvas)
                                canvas.restore()
                            }
                            cursor += item.height
                        }
                    }
                }

                is MarkdownBlock.QuoteBlock -> {
                    val layout = textLayout(block.text, (contentWidth - 36).toInt()) ?: return@forEach
                    val height = layout.height + 12f
                    ops += Op(height + 24f) { canvas, y ->
                        canvas.drawRect(
                            RectF(PADDING, y, PADDING + 6f, y + height),
                            Paint().apply { color = palette.quoteBar }
                        )
                        canvas.save()
                        canvas.translate(PADDING + 36f, y)
                        layout.draw(canvas)
                        canvas.restore()
                    }
                }

                is MarkdownBlock.Math -> {
                    val drawable = runCatching {
                        JLatexMathDrawable.Builder(block.latex).textSize(52f).color(palette.text).padding(10).build()
                    }.getOrNull() ?: return@forEach
                    val w = drawable.intrinsicWidth.toFloat().coerceAtLeast(1f)
                    val h = drawable.intrinsicHeight.toFloat().coerceAtLeast(1f)
                    val scale = if (w > contentWidth) contentWidth / w else 1f
                    ops += Op(h * scale + 30f) { canvas, y ->
                        canvas.save()
                        canvas.translate(PADDING, y)
                        canvas.scale(scale, scale)
                        drawable.setBounds(0, 0, w.toInt(), h.toInt())
                        drawable.draw(canvas)
                        canvas.restore()
                    }
                }

                MarkdownBlock.Divider -> {
                    ops += Op(50f) { canvas, y ->
                        canvas.drawLine(
                            PADDING, y + 20f, PADDING + contentWidth, y + 20f,
                            Paint().apply {
                                color = palette.line
                                strokeWidth = 2f
                            }
                        )
                    }
                }
            }
        }

        val contentHeight = ops.sumOf { it.height.toDouble() }.toFloat()
        val footerHeight = 120f
        val naturalHeight = PADDING + contentHeight + footerHeight + PADDING
        // 太长就整体等比缩小，保证内容完整而不是被截断
        val scale = if (naturalHeight > MAX_HEIGHT) MAX_HEIGHT / naturalHeight else 1f
        val height = (naturalHeight * scale).toInt().coerceAtLeast(MIN_HEIGHT)

        val bitmap = Bitmap.createBitmap(WIDTH, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(palette.bg)

        canvas.save()
        canvas.scale(scale, scale)
        if (scale < 1f) canvas.translate((WIDTH / scale - WIDTH) / 2f, 0f)
        var y = PADDING
        ops.forEach { op ->
            op.draw(canvas, y)
            y += op.height
        }
        canvas.restore()

        // 页脚
        val footerPaint = TextPaint().apply {
            isAntiAlias = true
            textSize = 22f
            color = palette.muted
            textAlign = Paint.Align.CENTER
        }
        val footerText = if (withTimestamp) {
            "Md助手 · " + java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.CHINA)
                .format(java.util.Date())
        } else {
            "Md助手"
        }
        canvas.drawText(footerText, WIDTH / 2f, height - 46f, footerPaint)
        return bitmap
    }

    private fun cell(text: String, paint: TextPaint, width: Float): StaticLayout =
        StaticLayout.Builder
            .obtain(text, 0, text.length, paint, (width - 32).toInt().coerceAtLeast(40))
            .setLineSpacing(4f, 1f)
            .build()
}
