package com.dsh.mdwriter.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.Base64
import org.commonmark.parser.Parser
import org.commonmark.renderer.html.HtmlRenderer
import ru.noties.jlatexmath.JLatexMathDrawable
import java.io.ByteArrayOutputStream

/**
 * 导出「原汁原味」的 HTML：
 * - 文本块交给 commonmark 渲染成标准 HTML
 * - 外链图片保持原链接；本地图片按最大宽 800px 等比缩放后 base64 内嵌
 * - 代码块带语言标题、表格带边框、公式渲染成 PNG
 */
object HtmlExporter {

    private val parser = Parser.builder().build()
    private val renderer = HtmlRenderer.builder().escapeHtml(true).build()

    fun export(context: Context, title: String, markdown: String): String {
        val html = buildHtml(context, title, markdown)
        return Exporter.saveHtml(context, title, html)
    }

    fun buildHtml(context: Context, title: String, markdown: String): String {
        val body = StringBuilder()
        splitMarkdownBlocks(markdown).forEach { block ->
            when (block) {
                is MarkdownBlock.Text -> body.append(renderer.render(parser.parse(block.markdown)))
                is MarkdownBlock.Image -> {
                    val src = imageSrc(context, block.src)
                    body.append("<figure><img src=\"").append(esc(src)).append("\" alt=\"")
                        .append(esc(block.alt)).append("\"></figure>\n")
                }
                is MarkdownBlock.Code -> {
                    body.append("<div class=\"code\"><div class=\"code-head\">")
                        .append(esc(block.language.ifBlank { "code" }))
                        .append("</div><pre><code>")
                        .append(esc(block.code))
                        .append("</code></pre></div>\n")
                }
                is MarkdownBlock.Table -> {
                    body.append("<div class=\"table-wrap\"><table><thead><tr>")
                    block.header.forEach { body.append("<th>").append(esc(it)).append("</th>") }
                    body.append("</tr></thead><tbody>")
                    block.rows.forEach { row ->
                        body.append("<tr>")
                        row.forEach { body.append("<td>").append(esc(it)).append("</td>") }
                        body.append("</tr>")
                    }
                    body.append("</tbody></table></div>\n")
                }
                is MarkdownBlock.ListBlock -> {
                    val tag = if (block.ordered) "ol" else "ul"
                    body.append("<$tag>\n")
                    block.items.forEach { item ->
                        if (item.checked != null) {
                            body.append("<li class=\"task\"><input type=\"checkbox\" disabled")
                                .append(if (item.checked) " checked" else "")
                                .append(">")
                        } else {
                            body.append("<li>")
                        }
                        body.append(renderer.render(parser.parse(item.text)).trim())
                        body.append("</li>\n")
                    }
                    body.append("</$tag>\n")
                }
                is MarkdownBlock.QuoteBlock -> {
                    body.append("<blockquote>")
                        .append(renderer.render(parser.parse(block.text)))
                        .append("</blockquote>\n")
                }
                is MarkdownBlock.Math -> {
                    val img = mathImage(block.latex)
                    if (img != null) {
                        body.append("<p class=\"math\"><img src=\"").append(img).append("\"></p>\n")
                    } else {
                        body.append("<pre class=\"math-raw\">").append(esc(block.latex)).append("</pre>\n")
                    }
                }
                MarkdownBlock.Divider -> body.append("<hr>\n")
            }
        }

        return """<!DOCTYPE html>
<html lang="zh-CN">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>${esc(title)}</title>
<style>
:root { color-scheme: light; }
* { box-sizing: border-box; }
body {
  margin: 0; padding: 28px 18px 64px;
  font: 16px/1.75 -apple-system, "PingFang SC", "HarmonyOS Sans SC", "Microsoft YaHei", system-ui, sans-serif;
  color: #1a1d21; background: #ffffff;
  -webkit-text-size-adjust: 100%;
}
main { max-width: 800px; margin: 0 auto; }
h1,h2,h3,h4,h5,h6 { line-height: 1.35; margin: 1.4em 0 .6em; font-weight: 650; }
h1 { font-size: 1.85em; } h2 { font-size: 1.55em; } h3 { font-size: 1.32em; }
h4 { font-size: 1.18em; } h5 { font-size: 1.08em; } h6 { font-size: 1em; color: #5a6675; }
p { margin: .7em 0; }
a { color: #1f6feb; text-decoration: none; }
a:hover { text-decoration: underline; }
blockquote {
  margin: 1em 0; padding: .2em 0 .2em 14px;
  border-left: 3px solid #c7d6f5; color: #4b5563;
}
hr { border: none; border-top: 1px solid #e6e9ee; margin: 1.6em 0; }
img { max-width: 100%; height: auto; border-radius: 12px; display: block; }
figure { margin: 1em 0; }
.code {
  margin: 1em 0; border-radius: 14px; overflow: hidden;
  background: #f5f6f8; border: 1px solid #e6e9ee;
}
.code-head {
  padding: 8px 14px; font-size: 12px; color: #5a6675;
  border-bottom: 1px solid #e6e9ee; background: #eef1f5;
}
.code pre { margin: 0; padding: 14px; overflow-x: auto; }
.code code {
  font-family: "SFMono-Regular", Menlo, Consolas, "Liberation Mono", monospace;
  font-size: 13px; line-height: 1.6; color: #1f2937; white-space: pre;
}
code { background: #eef1f5; padding: .12em .4em; border-radius: 6px;
  font-family: "SFMono-Regular", Menlo, Consolas, monospace; font-size: .92em; }
.table-wrap { margin: 1em 0; overflow-x: auto; border: 1px solid #e6e9ee; border-radius: 14px; }
table { border-collapse: collapse; width: 100%; font-size: 14px; }
th, td { padding: 10px 14px; text-align: left; border-bottom: 1px solid #eef1f5; }
th { background: #f5f6f8; font-weight: 600; }
tr:last-child td { border-bottom: none; }
ul, ol { padding-left: 1.4em; }
li { margin: .25em 0; }
li.task { list-style: none; margin-left: -1.2em; display: flex; align-items: flex-start; gap: 8px; }
li.task input { margin: 5px 0 0 0; flex: 0 0 auto; }
li.task > p { margin: 0; }
li.task > div { margin: 0; }
.math { text-align: center; }
.math img { display: inline-block; }
.math-raw { background: #f5f6f8; padding: 10px; border-radius: 10px; }
</style>
</head>
<body>
<main>
$body
</main>
</body>
</html>
"""
    }

    private fun imageSrc(context: Context, src: String): String {
        // 外链也下载后内嵌，保证 html 单文件里能看到图；下载失败才回退成原链接
        val bitmap = ImageLoader.load(context, src, maxWidth = 800) ?: return src
        val scaled = if (bitmap.width > 800) {
            val height = (bitmap.height * 800f / bitmap.width).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(bitmap, 800, height, true)
        } else {
            bitmap
        }
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 85, out)
        return "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    private fun mathImage(latex: String): String? = runCatching {
        val drawable = JLatexMathDrawable.Builder(latex)
            .textSize(56f)
            .color(0xFF1A1D21.toInt())
            .padding(10)
            .build()
        val width = drawable.intrinsicWidth.coerceAtLeast(1)
        val height = drawable.intrinsicHeight.coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, width, height)
        drawable.draw(canvas)
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        "data:image/png;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }.getOrNull()

    private fun esc(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
}
