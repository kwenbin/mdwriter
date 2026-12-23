package com.dsh.mdwriter.data.ai

/**
 * 按行寻址的文档工作副本。
 * AI 只通过行号读写它，避免每次请求都把全文塞进提示词（那样会让前缀缓存全部失效）。
 */
class TextDocument(source: String, private val initialTitle: String = "") {

    private var title: String = initialTitle
    private var titleDirty = false

    /** 修改文档名（标题），返回给模型看的说明 */
    fun rename(newTitle: String): String {
        val value = newTitle.trim().replace("\n", " ")
        if (value.isEmpty()) return "文档名不能为空"
        if (value.length > 120) return "文档名不能超过 120 个字符"
        if (value == title) return "文档名已经是「$value」"
        title = value
        titleDirty = true
        return "已把文档名改为「$value」"
    }

    fun hasTitleEdit(): Boolean = titleDirty

    fun newTitle(): String? = if (titleDirty) title else null

    fun currentTitle(): String = title

    private val originalLines: List<String> = source.split('\n')
    private val lines: MutableList<String> = originalLines.toMutableList()
    private var dirty = false

    val lineCount: Int get() = lines.size

    fun hasEdits(): Boolean = dirty

    fun text(): String = lines.joinToString("\n")

    fun info(): String {
        val headings = lines.mapIndexedNotNull { index, line ->
            val match = Regex("^(#{1,6})\\s+(.*)$").find(line) ?: return@mapIndexedNotNull null
            "${index + 1} 行  ${match.groupValues[1]} ${match.groupValues[2]}"
        }
        return buildString {
            appendLine("总行数：${lines.size}")
            if (headings.isEmpty()) {
                appendLine("标题结构：无（文档里还没有 # 开头的标题）")
            } else {
                appendLine("标题结构：")
                headings.take(80).forEach { appendLine(it) }
            }
        }.trim()
    }

    fun readLines(start: Int, end: Int): String {
        if (lines.isEmpty()) return "文档为空"
        val s = start.coerceIn(1, lines.size)
        val e = end.coerceIn(s, lines.size)
        return (s..e).joinToString("\n") { "${it}| ${lines[it - 1]}" }
    }

    fun search(query: String): String {
        val q = query.trim()
        if (q.isEmpty()) return "关键词为空"
        val hits = lines.withIndex()
            .filter { it.value.contains(q, ignoreCase = true) }
            .take(40)
        if (hits.isEmpty()) return "没有找到「$q」"
        return hits.joinToString("\n") { "${it.index + 1}| ${it.value.trim().take(90)}" }
    }

    fun replaceLines(start: Int, end: Int, content: String): String {
        if (lines.isEmpty()) return "文档为空"
        val s = start.coerceIn(1, lines.size)
        val e = end.coerceIn(s, lines.size)
        val newLines = if (content.isEmpty()) emptyList() else content.split('\n')
        repeat(e - s + 1) { lines.removeAt(s - 1) }
        lines.addAll(s - 1, newLines)
        dirty = true
        return "已替换第 $s–$e 行，现在共 ${lines.size} 行"
    }

    fun insertLines(afterLine: Int, content: String): String {
        val position = afterLine.coerceIn(0, lines.size)
        val newLines = if (content.isEmpty()) emptyList() else content.split('\n')
        lines.addAll(position, newLines)
        dirty = true
        return "已在第 $position 行后插入 ${newLines.size} 行，现在共 ${lines.size} 行"
    }

    fun deleteLines(start: Int, end: Int): String {
        if (lines.isEmpty()) return "文档为空"
        val s = start.coerceIn(1, lines.size)
        val e = end.coerceIn(s, lines.size)
        repeat(e - s + 1) { lines.removeAt(s - 1) }
        dirty = true
        return "已删除第 $s–$e 行，现在共 ${lines.size} 行"
    }

    /** 改动摘要：第一条不同行到最后一条不同行 */
    fun changeSummary(): String? {
        if (!dirty) return null
        val minSize = minOf(originalLines.size, lines.size)
        var first = 0
        while (first < minSize && originalLines[first] == lines[first]) first++
        var lastOld = originalLines.lastIndex
        var lastNew = lines.lastIndex
        while (lastOld >= first && lastNew >= first && originalLines[lastOld] == lines[lastNew]) {
            lastOld--
            lastNew--
        }
        val from = first + 1
        val to = maxOf(lastNew + 1, from)
        return "第 $from–$to 行有改动（共 ${originalLines.size} → ${lines.size} 行）"
    }

    /** 改动区域的前几行，用于面板预览 */
    fun changePreview(maxLines: Int = 8): String {
        if (!dirty) return ""
        val minSize = minOf(originalLines.size, lines.size)
        var first = 0
        while (first < minSize && originalLines[first] == lines[first]) first++
        val from = first.coerceIn(0, maxOf(lines.lastIndex, 0))
        return lines.drop(from).take(maxLines)
            .joinToString("\n") { line -> if (line.length > 100) line.take(100) + "…" else line }
    }
}
