package com.dsh.mdwriter.data

/**
 * 把 Markdown 拆成块渲染：文本 / 图片 / 代码块 / 表格 / 列表 / 引用 / 分割线。
 * 列表和引用自己排版，避免 Markwon 在 PDF 里给出过大的缩进。
 */
sealed class MarkdownBlock {
    data class Text(val markdown: String) : MarkdownBlock()
    data class Image(val alt: String, val src: String) : MarkdownBlock()
    data class Code(val language: String, val code: String) : MarkdownBlock()
    data class Table(val header: List<String>, val rows: List<List<String>>) : MarkdownBlock()
    data class ListBlock(val ordered: Boolean, val items: List<ListItem>) : MarkdownBlock()
    data class QuoteBlock(val text: String) : MarkdownBlock()
    data class Math(val latex: String) : MarkdownBlock()
    object Divider : MarkdownBlock()
}

data class ListItem(
    val marker: String,
    val text: String,
    val checked: Boolean? = null   // null = 普通列表项；true/false = 待办项
)

private val imageLine = Regex("""^\s*!\[([^\]]*)]\(([^)\s]+)(?:\s+"[^"]*")?\)\s*$""")
private val dividerLine = Regex("""^\s*(-{3,}|\*{3,}|_{3,})\s*$""")
private val tableRowLine = Regex("""^\s*\|.*\|\s*$""")
private val tableSeparator = Regex("""^\s*\|?\s*:?-{2,}:?\s*(\|\s*:?-{2,}:?\s*)+\|?\s*$""")
private val bulletItem = Regex("""^\s*[-*+]\s+(\[[ xX]]\s+)?(.*)$""")
private val orderedItem = Regex("""^\s*(\d+)[.)]\s+(.*)$""")
private val quoteLine = Regex("""^\s*>\s?(.*)$""")

fun splitMarkdownBlocks(markdown: String): List<MarkdownBlock> {
    if (markdown.isBlank()) return emptyList()
    val lines = markdown.split('\n')
    val blocks = mutableListOf<MarkdownBlock>()
    val buffer = StringBuilder()

    fun flush() {
        if (buffer.isNotBlank()) blocks.add(MarkdownBlock.Text(buffer.toString().trim()))
        buffer.setLength(0)
    }

    var i = 0
    while (i < lines.size) {
        val raw = lines[i]
        val trimmed = raw.trim()

        if (trimmed.startsWith("```")) {
            flush()
            val language = trimmed.removePrefix("```").trim()
            val code = StringBuilder()
            i++
            while (i < lines.size && !lines[i].trim().startsWith("```")) {
                code.append(lines[i]).append('\n')
                i++
            }
            if (i < lines.size) i++
            blocks.add(MarkdownBlock.Code(language, code.toString().trimEnd('\n')))
            continue
        }

        val imageMatch = imageLine.find(raw)
        if (imageMatch != null) {
            flush()
            blocks.add(MarkdownBlock.Image(imageMatch.groupValues[1], imageMatch.groupValues[2]))
            i++
            continue
        }

        if (trimmed == "\$\$" || (trimmed.startsWith("\$\$") && trimmed.endsWith("\$\$") && trimmed.length > 4)) {
            flush()
            if (trimmed.length > 4) {
                blocks.add(MarkdownBlock.Math(trimmed.removePrefix("\$\$").removeSuffix("\$\$").trim()))
                i++
            } else {
                val formula = StringBuilder()
                i++
                while (i < lines.size && lines[i].trim() != "\$\$") {
                    formula.append(lines[i]).append('\n')
                    i++
                }
                if (i < lines.size) i++
                blocks.add(MarkdownBlock.Math(formula.toString().trimEnd()))
            }
            continue
        }

        if (dividerLine.matches(raw)) {
            flush()
            blocks.add(MarkdownBlock.Divider)
            i++
            continue
        }

        if (tableRowLine.matches(raw) && i + 1 < lines.size && tableSeparator.matches(lines[i + 1])) {
            flush()
            val header = parseTableRow(raw)
            i += 2
            val rows = mutableListOf<List<String>>()
            while (i < lines.size && tableRowLine.matches(lines[i])) {
                rows.add(parseTableRow(lines[i]))
                i++
            }
            blocks.add(MarkdownBlock.Table(header, rows))
            continue
        }

        val orderedMatch = orderedItem.find(raw)
        val bulletMatch = if (orderedMatch == null) bulletItem.find(raw) else null
        if (orderedMatch != null || bulletMatch != null) {
            flush()
            val ordered = orderedMatch != null
            val items = mutableListOf<ListItem>()
            var j = i
            while (j < lines.size) {
                val m = if (ordered) orderedItem.find(lines[j]) else bulletItem.find(lines[j])
                if (m == null) break
                if (ordered) {
                    items.add(ListItem("${m.groupValues[1]}.", m.groupValues[2], null))
                } else {
                    val check = m.groupValues[1]
                    val checked = if (check.isBlank()) null else check.contains("x", ignoreCase = true)
                    items.add(ListItem("•", m.groupValues[2], checked))
                }
                j++
            }
            blocks.add(MarkdownBlock.ListBlock(ordered, items))
            i = j
            continue
        }

        if (quoteLine.matches(raw)) {
            flush()
            val quote = StringBuilder()
            var j = i
            while (j < lines.size && quoteLine.matches(lines[j])) {
                quote.append(quoteLine.find(lines[j])!!.groupValues[1]).append('\n')
                j++
            }
            blocks.add(MarkdownBlock.QuoteBlock(quote.toString().trimEnd()))
            i = j
            continue
        }

        buffer.append(raw).append('\n')
        i++
    }
    flush()
    return blocks
}

private fun parseTableRow(line: String): List<String> =
    line.trim().trim('|').split('|').map { it.trim() }

/** 取出文档里所有图片，用于编辑器缩略图 / 图片预览 */
fun extractImages(markdown: String): List<MarkdownBlock.Image> =
    splitMarkdownBlocks(markdown).filterIsInstance<MarkdownBlock.Image>()

/** 可视化表格编辑器的输出 */
fun buildTableMarkdown(cells: List<List<String>>): String {
    if (cells.isEmpty()) return ""
    val columns = cells.maxOf { it.size }
    if (columns == 0) return ""
    val header = cells.first()
    val sb = StringBuilder()
    sb.append("| ")
    for (c in 0 until columns) {
        val text = header.getOrElse(c) { "" }.ifBlank { "列${c + 1}" }
        sb.append(text.replace("|", "/")).append(if (c == columns - 1) " |" else " | ")
    }
    sb.append('\n')
    sb.append("|")
    repeat(columns) { sb.append(" --- |") }
    sb.append('\n')
    for (r in 1 until cells.size) {
        val row = cells[r]
        sb.append("| ")
        for (c in 0 until columns) {
            val text = row.getOrElse(c) { "" }.replace("|", "/")
            sb.append(text).append(if (c == columns - 1) " |" else " | ")
        }
        sb.append('\n')
    }
    return sb.toString().trimEnd('\n')
}
