package com.dsh.mdwriter.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.util.zip.ZipFile

/** 一页 PDF 渲染出来的图片 */
data class AttachmentPage(val id: String, val path: String)

/** 解析好的附件（存进消息 JSON，也用于预览页） */
data class ParsedAttachment(
    val name: String,
    val kind: String,                 // image / pdf / text
    val size: Long = 0,
    val text: String? = null,          // text 类：提取的正文
    val truncated: Boolean = false,
    val imageId: String? = null,
    val imagePath: String? = null,
    val pages: List<AttachmentPage> = emptyList(),
    val totalPages: Int = 0
)

sealed class ParseResult {
    data class Ok(val attachment: ParsedAttachment) : ParseResult()
    data class Unsupported(val name: String) : ParseResult()
    data class Failed(val name: String, val message: String?) : ParseResult()
}

/**
 * 附件解析：
 * - 图片：压缩后存内部存储，返回 id
 * - PDF：PdfRenderer 渲染前 N 页成图片
 * - xlsx：zip + XML 直接解析（零依赖）
 * - xls：jxl 读取（老格式）
 * - csv/txt/md/代码等：按文本读取，最多 12000 字符
 */
object AttachmentParser {

    const val MAX_TEXT = 12_000

    private val textExtensions = setOf(
        "txt", "md", "markdown", "csv", "tsv", "json", "xml", "html", "htm",
        "yaml", "yml", "log", "ini", "conf", "java", "kt", "py", "js", "ts",
        "c", "cpp", "h", "css", "sh", "sql", "tex", "rst"
    )
    private val imageExtensions = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic")

    fun parse(
        context: Context,
        uri: Uri,
        docId: Long,
        pdfPageLimit: Int,
        fileStore: FileStore
    ): ParseResult {
        val name = displayName(context, uri)
        val ext = name.substringAfterLast('.', "").lowercase()
        val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty()

        return try {
            when {
                mime.startsWith("image/") || ext in imageExtensions ->
                    parseImage(context, uri, name, docId, fileStore)

                mime == "application/pdf" || ext == "pdf" ->
                    parsePdf(context, uri, name, docId, pdfPageLimit, fileStore)

                ext == "xlsx" -> parseXlsx(context, uri, name)
                ext == "xls" -> parseXls(context, uri, name)

                ext in textExtensions || mime.startsWith("text/") ->
                    parseText(context, uri, name)

                else -> ParseResult.Unsupported(name)
            }
        } catch (t: Throwable) {
            ParseResult.Failed(name, t.message)
        }
    }

    // ---------------- 图片 ----------------

    private fun parseImage(
        context: Context,
        uri: Uri,
        name: String,
        docId: Long,
        fileStore: FileStore
    ): ParseResult {
        val boundaries = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            android.graphics.BitmapFactory.decodeStream(it, null, boundaries)
        }
        val bitmap = context.contentResolver.openInputStream(uri)?.use {
            android.graphics.BitmapFactory.decodeStream(it)
        } ?: return ParseResult.Failed(name, "图片读取失败")

        val scaled = scaleDown(bitmap, 1200)
        val bytes = java.io.ByteArrayOutputStream().use { out ->
            scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
            out.toByteArray()
        }
        val path = fileStore.saveChatImage(docId, bytes)
            ?: return ParseResult.Failed(name, "图片保存失败")
        val id = path.substringAfterLast('/').substringBeforeLast('.')
        return ParseResult.Ok(
            ParsedAttachment(
                name = name,
                kind = "image",
                size = bytes.size.toLong(),
                imageId = id,
                imagePath = path
            )
        )
    }

    private fun scaleDown(bitmap: Bitmap, maxWidth: Int): Bitmap {
        if (bitmap.width <= maxWidth) return bitmap
        val height = (bitmap.height * (maxWidth.toFloat() / bitmap.width)).toInt()
        return Bitmap.createScaledBitmap(bitmap, maxWidth, height, true)
    }

    // ---------------- PDF ----------------

    private fun parsePdf(
        context: Context,
        uri: Uri,
        name: String,
        docId: Long,
        pageLimit: Int,
        fileStore: FileStore
    ): ParseResult {
        val cache = File(context.cacheDir, "pdf_${System.currentTimeMillis()}.pdf")
        context.contentResolver.openInputStream(uri)?.use { input ->
            cache.outputStream().use { output -> input.copyTo(output) }
        } ?: return ParseResult.Failed(name, "PDF 读取失败")

        var renderer: PdfRenderer? = null
        var descriptor: ParcelFileDescriptor? = null
        return try {
            descriptor = ParcelFileDescriptor.open(cache, ParcelFileDescriptor.MODE_READ_ONLY)
            renderer = PdfRenderer(descriptor)
            val total = renderer.pageCount
            if (total == 0) return ParseResult.Failed(name, "PDF 没有页面")
            val limit = total.coerceAtMost(pageLimit.coerceIn(1, 20))
            val pages = mutableListOf<AttachmentPage>()
            for (index in 0 until limit) {
                val page = renderer.openPage(index)
                val width = 1240
                val height = (page.height * (width.toFloat() / page.width)).toInt().coerceAtLeast(1)
                val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(Color.WHITE)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                page.close()

                val bytes = java.io.ByteArrayOutputStream().use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 80, out)
                    out.toByteArray()
                }
                bitmap.recycle()
                val path = fileStore.saveChatImage(docId, bytes) ?: continue
                val id = path.substringAfterLast('/').substringBeforeLast('.')
                pages += AttachmentPage(id, path)
            }
            ParseResult.Ok(
                ParsedAttachment(
                    name = name,
                    kind = "pdf",
                    size = cache.length(),
                    pages = pages,
                    totalPages = total
                )
            )
        } finally {
            runCatching { renderer?.close() }
            runCatching { descriptor?.close() }
            cache.delete()
        }
    }

    // ---------------- Excel ----------------

    private fun parseXlsx(context: Context, uri: Uri, name: String): ParseResult {
        val cache = File(context.cacheDir, "xlsx_${System.currentTimeMillis()}.xlsx")
        context.contentResolver.openInputStream(uri)?.use { input ->
            cache.outputStream().use { output -> input.copyTo(output) }
        } ?: return ParseResult.Failed(name, "文件读取失败")
        return try {
            val rows = readXlsx(cache)
            val text = buildTableText(rows)
            ParseResult.Ok(textResult(name, cache.length(), text))
        } finally {
            cache.delete()
        }
    }

    private fun parseXls(context: Context, uri: Uri, name: String): ParseResult {
        val cache = File(context.cacheDir, "xls_${System.currentTimeMillis()}.xls")
        context.contentResolver.openInputStream(uri)?.use { input ->
            cache.outputStream().use { output -> input.copyTo(output) }
        } ?: return ParseResult.Failed(name, "文件读取失败")
        return try {
            val workbook = jxl.Workbook.getWorkbook(cache)
            val sheet = workbook.sheets.firstOrNull()
                ?: return ParseResult.Failed(name, "表格里没有工作表")
            val rows = mutableListOf<List<String>>()
            for (r in 0 until sheet.rows) {
                val row = mutableListOf<String>()
                for (c in 0 until sheet.columns) {
                    row += sheet.getCell(c, r).contents.orEmpty()
                }
                rows += row
                if (rows.size >= 500) break
            }
            workbook.close()
            val text = buildTableText(rows)
            ParseResult.Ok(textResult(name, cache.length(), text))
        } finally {
            cache.delete()
        }
    }

    private fun readXlsx(file: File): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        ZipFile(file).use { zip ->
            val shared = mutableListOf<String>()
            zip.getEntry("xl/sharedStrings.xml")?.let { entry ->
                zip.getInputStream(entry).use { input ->
                    val parser = Xml.newPullParser()
                    parser.setInput(input, null)
                    var inText = false
                    while (parser.eventType != XmlPullParser.END_DOCUMENT) {
                        when (parser.eventType) {
                            XmlPullParser.START_TAG ->
                                if (parser.name == "t") inText = true
                            XmlPullParser.TEXT ->
                                if (inText) shared += parser.text.orEmpty()
                            XmlPullParser.END_TAG ->
                                if (parser.name == "t") inText = false
                        }
                        parser.next()
                    }
                }
            }

            val sheetEntry = zip.getEntry("xl/worksheets/sheet1.xml")
                ?: zip.entries().asSequence().firstOrNull {
                    it.name.startsWith("xl/worksheets/sheet") && it.name.endsWith(".xml")
                } ?: return rows

            zip.getInputStream(sheetEntry).use { input ->
                val parser = Xml.newPullParser()
                parser.setInput(input, null)
                var row = mutableListOf<String>()
                var cellType = ""
                var value = StringBuilder()
                var inValue = false
                while (parser.eventType != XmlPullParser.END_DOCUMENT) {
                    when (parser.eventType) {
                        XmlPullParser.START_TAG -> when (parser.name) {
                            "row" -> row = mutableListOf()
                            "c" -> {
                                cellType = parser.getAttributeValue(null, "t") ?: ""
                                value = StringBuilder()
                            }
                            "v", "t" -> inValue = true
                        }

                        XmlPullParser.TEXT -> if (inValue) value.append(parser.text)

                        XmlPullParser.END_TAG -> when (parser.name) {
                            "v", "t" -> inValue = false
                            "c" -> {
                                val raw = value.toString()
                                row += if (cellType == "s") {
                                    shared.getOrNull(raw.toIntOrNull() ?: -1) ?: ""
                                } else {
                                    raw
                                }
                            }
                            "row" -> {
                                rows += row
                                if (rows.size >= 500) return rows
                            }
                        }
                    }
                    parser.next()
                }
            }
        }
        return rows
    }

    private fun buildTableText(rows: List<List<String>>): String {
        if (rows.isEmpty()) return "（表格没有内容）"
        val width = minOf(rows.maxOfOrNull { it.size } ?: 0, 40)
        return rows.joinToString("\n") { row ->
            (0 until width).joinToString("\t") { index -> row.getOrElse(index) { "" } }
        }
    }

    private fun textResult(name: String, size: Long, raw: String): ParsedAttachment {
        val truncated = raw.length > MAX_TEXT
        return ParsedAttachment(
            name = name,
            kind = "text",
            size = size,
            text = raw.take(MAX_TEXT),
            truncated = truncated
        )
    }

    // ---------------- 文本 ----------------

    private fun parseText(context: Context, uri: Uri, name: String): ParseResult {
        val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            ?: return ParseResult.Failed(name, "文件读取失败")
        val size = raw.toByteArray().size.toLong()
        return ParseResult.Ok(textResult(name, size, raw))
    }

    // ---------------- 工具 ----------------

    fun displayName(context: Context, uri: Uri): String {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val name = cursor.getString(0)
                        if (!name.isNullOrBlank()) return name
                    }
                }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "文件"
    }

    fun isSupported(context: Context, uri: Uri): Boolean {
        val name = displayName(context, uri)
        val ext = name.substringAfterLast('.', "").lowercase()
        val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty()
        return mime.startsWith("image/") ||
            mime == "application/pdf" ||
            mime.startsWith("text/") ||
            ext in imageExtensions ||
            ext in textExtensions ||
            ext == "pdf" || ext == "xlsx" || ext == "xls"
    }
}
