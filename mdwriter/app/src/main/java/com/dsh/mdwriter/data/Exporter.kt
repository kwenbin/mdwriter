package com.dsh.mdwriter.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream

/**
 * 导出：.md / .pdf 到手机 Download 目录。
 * PDF 按块绘制（文本 / 图片 / 代码块 / 表格 / 列表 / 引用 / 分割线），尽量和预览一致。
 */
object Exporter {

    private const val PAGE_W = 595
    private const val PAGE_H = 842
    private const val MARGIN = 40f

    fun exportMarkdown(context: Context, title: String, content: String): String =
        saveToDownloads(context, "${safe(title)}.md", "text/markdown") { out ->
            out.write(content.toByteArray(Charsets.UTF_8))
        }

    fun saveHtml(context: Context, title: String, html: String): String =
        saveToDownloads(context, "${safe(title)}.html", "text/html") { out ->
            out.write(html.toByteArray(Charsets.UTF_8))
        }

    fun saveImageBytes(context: Context, fileName: String, bytes: ByteArray): String =
        saveToDownloads(context, "${safe(fileName)}.jpg", "image/jpeg") { out -> out.write(bytes) }

    fun saveBitmap(context: Context, fileName: String, bitmap: android.graphics.Bitmap): String =
        saveToDownloads(context, "${safe(fileName)}.png", "image/png") { out ->
            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
        }

    /** 分享长图：先写到应用私有目录，再用 FileProvider 给其它 App */
    fun shareBitmap(context: Context, fileName: String, bitmap: android.graphics.Bitmap) {
        val dir = java.io.File(context.getExternalFilesDir(null), "share").apply { mkdirs() }
        val file = java.io.File(dir, "${safe(fileName)}.png")
        java.io.FileOutputStream(file).use { out ->
            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
        }
        val uri = androidx.core.content.FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(android.content.Intent.EXTRA_STREAM, uri)
            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(
            android.content.Intent.createChooser(intent, "分享长图").apply {
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
    }

    fun saveTxt(context: Context, title: String, text: String): String =
        saveToDownloads(context, "${safe(title)}.txt", "text/plain") { out ->
            out.write(text.toByteArray(Charsets.UTF_8))
        }

    fun exportCsv(context: Context, fileName: String, csv: String): String =
        saveToDownloads(context, "${safe(fileName)}.csv", "text/csv") { out ->
            out.write(("﻿" + csv).toByteArray(Charsets.UTF_8))
        }

    fun exportPdf(context: Context, title: String, markdown: String): String {
        val document = PdfDocument()
        val contentWidth = (PAGE_W - MARGIN * 2).toInt()
        val bottom = PAGE_H - MARGIN

        val markwon = buildMarkwon(context)
        val textPaint = TextPaint().apply {
            isAntiAlias = true
            textSize = 12f
            color = Color.parseColor("#1A1D21")
        }
        val codePaint = TextPaint().apply {
            isAntiAlias = true
            textSize = 9.5f
            typeface = Typeface.MONOSPACE
            color = Color.parseColor("#1F2937")
        }
        val cellPaint = TextPaint().apply {
            isAntiAlias = true
            textSize = 9f
            color = Color.parseColor("#1A1D21")
        }
        val cellHeaderPaint = TextPaint(cellPaint).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val labelPaint = TextPaint().apply {
            isAntiAlias = true
            textSize = 9f
            color = Color.parseColor("#1F6FEB")
        }
        val markerPaint = TextPaint().apply {
            isAntiAlias = true
            textSize = 11f
            color = Color.parseColor("#5A6675")
        }
        val bgPaint = Paint().apply { color = Color.parseColor("#F1F3F6") }
        val headerBgPaint = Paint().apply { color = Color.parseColor("#E4E8EE") }
        val linePaint = Paint().apply {
            color = Color.parseColor("#D5D9E0")
            strokeWidth = 0.8f
            style = Paint.Style.STROKE
        }
        val quoteBarPaint = Paint().apply { color = Color.parseColor("#C7D6F5") }
        val circleFillPaint = Paint().apply {
            color = Color.parseColor("#1F6FEB")
            style = Paint.Style.FILL
            isAntiAlias = true
        }
        val circleStrokePaint = Paint().apply {
            color = Color.parseColor("#8A93A0")
            strokeWidth = 1.2f
            style = Paint.Style.STROKE
            isAntiAlias = true
        }
        val checkPaint = Paint().apply {
            color = Color.WHITE
            strokeWidth = 1.2f
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            isAntiAlias = true
        }

        var pageIndex = 1
        var page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageIndex).create())
        var canvas: Canvas = page.canvas
        var cursorY = MARGIN

        fun newPage() {
            document.finishPage(page)
            pageIndex++
            page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageIndex).create())
            canvas = page.canvas
            cursorY = MARGIN
        }

        /** 通用：把富文本画到当前页，必要时分页 */
        fun drawSpanned(spanned: Spanned, left: Float, width: Int) {
            if (TextUtils.isEmpty(spanned) || width <= 0) return
            val layout = StaticLayout.Builder
                .obtain(spanned, 0, spanned.length, textPaint, width)
                .setLineSpacing(5f, 1.1f)
                .setIncludePad(false)
                .build()
            var line = 0
            while (line < layout.lineCount) {
                val remaining = bottom - cursorY
                if (remaining < textPaint.textSize * 2) {
                    newPage()
                    continue
                }
                val startTop = layout.getLineTop(line)
                val limit = startTop + remaining
                var next = line
                while (next < layout.lineCount && layout.getLineTop(next) < limit) next++
                if (next == line) next = line + 1
                canvas.save()
                canvas.translate(left, cursorY)
                canvas.clipRect(0f, 0f, width.toFloat(), remaining)
                canvas.translate(0f, -startTop.toFloat())
                layout.draw(canvas)
                canvas.restore()
                cursorY += (layout.getLineBottom(next - 1) - startTop).toFloat()
                line = next
                if (line < layout.lineCount) newPage()
            }
        }

        fun drawTextBlock(markdownText: String) {
            val spanned = renderMarkdown(markwon, markdownText, 11f, Color.BLACK)
            if (TextUtils.isEmpty(spanned)) return
            drawSpanned(spanned, MARGIN, contentWidth)
            cursorY += 6f
        }

        fun drawImageBlock(src: String) {
            val bitmap = ImageLoader.load(context, src, contentWidth * 2) ?: return
            // 等比缩放：宽度和高度都由同一个 scale 推导，不能只压高度
            var scale = contentWidth.toFloat() / bitmap.width
            val maxHeight = PAGE_H - MARGIN * 2
            if (bitmap.height * scale > maxHeight) {
                scale = maxHeight / bitmap.height
            }
            val drawWidth = bitmap.width * scale
            val drawHeight = bitmap.height * scale
            if (cursorY + drawHeight > bottom) newPage()
            val left = MARGIN + (contentWidth - drawWidth) / 2f
            val rect = RectF(left, cursorY, left + drawWidth, cursorY + drawHeight)
            canvas.drawBitmap(bitmap, null, rect, null)
            cursorY += drawHeight + 14f
        }

        fun drawMathBlock(latex: String) {
            val drawable = runCatching {
                ru.noties.jlatexmath.JLatexMathDrawable.Builder(latex)
                    .textSize(40f)
                    .color(Color.BLACK)
                    .padding(8)
                    .build()
            }.getOrNull()
            if (drawable == null) {
                drawTextBlock("$" + "$" + latex + "$" + "$")
                return
            }
            val width = drawable.intrinsicWidth.toFloat().coerceAtLeast(1f)
            val height = drawable.intrinsicHeight.toFloat().coerceAtLeast(1f)
            val scale = if (width > contentWidth) contentWidth / width else 1f
            val drawHeight = height * scale
            if (cursorY + drawHeight > bottom) newPage()
            canvas.save()
            canvas.translate(MARGIN, cursorY)
            canvas.scale(scale, scale)
            drawable.setBounds(0, 0, width.toInt(), height.toInt())
            drawable.draw(canvas)
            canvas.restore()
            cursorY += drawHeight + 12f
        }

        fun drawCodeBlock(block: MarkdownBlock.Code) {
            val layout = StaticLayout.Builder
                .obtain(block.code, 0, block.code.length, codePaint, contentWidth - 24)
                .setLineSpacing(4f, 1f)
                .setIncludePad(false)
                .build()
            var line = 0
            var first = true
            while (line < layout.lineCount || first) {
                val headerHeight = if (first) 20f else 0f
                val remaining = bottom - cursorY - headerHeight
                if (remaining < codePaint.textSize * 2.5f) {
                    newPage()
                    continue
                }
                if (first) {
                    val headerRect = RectF(MARGIN, cursorY, MARGIN + contentWidth, cursorY + 20f)
                    canvas.drawRoundRect(headerRect, 6f, 6f, headerBgPaint)
                    canvas.drawText(
                        block.language.ifBlank { "code" },
                        MARGIN + 12f,
                        cursorY + 14f,
                        labelPaint
                    )
                    cursorY += 20f
                }
                val startTop = layout.getLineTop(line)
                val limit = startTop + remaining
                var next = line
                while (next < layout.lineCount && layout.getLineTop(next) < limit) next++
                if (next == line) next = line + 1
                val segmentTop = cursorY
                val segmentHeight = (layout.getLineBottom(next - 1) - startTop).toFloat() + 16f
                canvas.drawRect(
                    MARGIN, segmentTop,
                    MARGIN + contentWidth, segmentTop + segmentHeight,
                    bgPaint
                )
                canvas.save()
                canvas.translate(MARGIN + 12f, segmentTop + 8f)
                canvas.clipRect(0f, 0f, (contentWidth - 24).toFloat(), remaining)
                canvas.translate(0f, -startTop.toFloat())
                layout.draw(canvas)
                canvas.restore()
                cursorY = segmentTop + segmentHeight
                line = next
                first = false
                if (line < layout.lineCount) newPage()
            }
            cursorY += 10f
        }

        fun drawTableBlock(block: MarkdownBlock.Table) {
            val columns = maxOf(block.header.size, block.rows.maxOfOrNull { it.size } ?: 0)
            if (columns == 0) return
            val colWidth = contentWidth.toFloat() / columns

            fun cellLayout(text: String, paint: TextPaint): StaticLayout =
                StaticLayout.Builder
                    .obtain(text, 0, text.length, paint, (colWidth - 12).toInt())
                    .setLineSpacing(2f, 1f)
                    .build()

            fun drawRow(cells: List<String>, header: Boolean) {
                val layouts = (0 until columns).map {
                    cellLayout(cells.getOrElse(it) { "" }, if (header) cellHeaderPaint else cellPaint)
                }
                val rowHeight = layouts.maxOf { it.height }.toFloat() + 12f
                if (cursorY + rowHeight > bottom) newPage()
                if (header) {
                    canvas.drawRect(
                        MARGIN, cursorY, MARGIN + contentWidth, cursorY + rowHeight, headerBgPaint
                    )
                }
                layouts.forEachIndexed { index, layout ->
                    canvas.save()
                    canvas.translate(MARGIN + colWidth * index + 6f, cursorY + 6f)
                    layout.draw(canvas)
                    canvas.restore()
                }
                canvas.drawRect(
                    MARGIN, cursorY, MARGIN + contentWidth, cursorY + rowHeight, linePaint
                )
                cursorY += rowHeight
            }

            if (cursorY + 30f > bottom) newPage()
            drawRow(block.header, true)
            block.rows.forEach { row ->
                if (cursorY + 24f > bottom) {
                    newPage()
                    drawRow(block.header, true)
                }
                drawRow(row, false)
            }
            cursorY += 10f
        }

        fun drawListBlock(block: MarkdownBlock.ListBlock) {
            val indent = 20f
            block.items.forEach { item ->
                if (cursorY + 18f > bottom) newPage()
                val checked = item.checked
                if (checked != null) {
                    val cy = cursorY + 6f
                    if (checked) {
                        canvas.drawCircle(MARGIN + 5.5f, cy, 5f, circleFillPaint)
                        canvas.drawLine(MARGIN + 3f, cy, MARGIN + 5f, cy + 2.4f, checkPaint)
                        canvas.drawLine(MARGIN + 5f, cy + 2.4f, MARGIN + 8.4f, cy - 2.6f, checkPaint)
                    } else {
                        canvas.drawCircle(MARGIN + 5.5f, cy, 5f, circleStrokePaint)
                    }
                } else {
                    canvas.drawText(item.marker, MARGIN + 1f, cursorY + 10f, markerPaint)
                }
                val spanned = renderMarkdown(markwon, item.text, 11f, Color.BLACK)
                drawSpanned(spanned, MARGIN + indent, (contentWidth - indent).toInt())
                cursorY += 3f
            }
            cursorY += 6f
        }

        fun drawQuoteBlock(block: MarkdownBlock.QuoteBlock) {
            val startY = cursorY
            val startPage = pageIndex
            val spanned = renderMarkdown(markwon, block.text, 11f, Color.BLACK)
            drawSpanned(spanned, MARGIN + 14f, (contentWidth - 14).toInt())
            if (pageIndex == startPage) {
                canvas.drawRect(MARGIN, startY, MARGIN + 3f, cursorY - 4f, quoteBarPaint)
            }
            cursorY += 8f
        }

        fun drawDivider() {
            if (cursorY + 20f > bottom) newPage()
            val y = cursorY + 8f
            canvas.drawLine(MARGIN, y, MARGIN + contentWidth, y, linePaint)
            cursorY += 20f
        }

        val blocks = splitMarkdownBlocks(markdown).ifEmpty {
            listOf(MarkdownBlock.Text("（空文档）"))
        }
        for (block in blocks) {
            when (block) {
                is MarkdownBlock.Text -> drawTextBlock(block.markdown)
                is MarkdownBlock.Image -> drawImageBlock(block.src)
                is MarkdownBlock.Code -> drawCodeBlock(block)
                is MarkdownBlock.Table -> drawTableBlock(block)
                is MarkdownBlock.ListBlock -> drawListBlock(block)
                is MarkdownBlock.QuoteBlock -> drawQuoteBlock(block)
                is MarkdownBlock.Math -> drawMathBlock(block.latex)
                MarkdownBlock.Divider -> drawDivider()
            }
        }

        document.finishPage(page)
        val path = saveToDownloads(context, "${safe(title)}.pdf", "application/pdf") { out ->
            document.writeTo(out)
        }
        document.close()
        return path
    }

    private fun safe(title: String): String =
        title.trim().replace(Regex("[\\\\/:*?\"<>|\\n\\r]"), "_").ifBlank { "未命名文档" }

    private fun saveToDownloads(
        context: Context,
        fileName: String,
        mime: String,
        write: (OutputStream) -> Unit
    ): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("无法在 Download 目录创建文件")
            resolver.openOutputStream(uri)?.use(write) ?: error("无法写入文件")
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } else {
            @Suppress("DEPRECATION")
            val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            if (!dir.exists()) dir.mkdirs()
            FileOutputStream(File(dir, fileName)).use(write)
        }
        return "Download/$fileName"
    }
}
