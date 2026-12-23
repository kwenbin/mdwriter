package com.dsh.mdwriter.ui

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val dateFmt = SimpleDateFormat("yyyy/MM/dd", Locale.CHINA)
private val timeFmt = SimpleDateFormat("HH:mm", Locale.CHINA)
private val dateTimeFmt = SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.CHINA)

fun formatDate(millis: Long): String = dateFmt.format(Date(millis))
fun formatTime(millis: Long): String = timeFmt.format(Date(millis))
fun formatDateTime(millis: Long): String = dateTimeFmt.format(Date(millis))

/** 取正文前若干字符作为列表摘要 */
fun markdownSummary(content: String, limit: Int = 42): String {
    val flat = content.replace("\n", " ").replace(Regex("\\s+"), " ").trim()
    return if (flat.length <= limit) flat else flat.substring(0, limit) + "…"
}

/** 列表里的相对时间：刚刚 / X 分钟前 / X 小时前 / 昨天 / 日期 */
fun relativeTime(millis: Long, english: Boolean = false): String {
    val diff = System.currentTimeMillis() - millis
    return when {
        diff < 60_000L -> if (english) "just now" else "刚刚"
        diff < 3_600_000L -> if (english) "${diff / 60_000} min ago" else "${diff / 60_000} 分钟前"
        diff < 86_400_000L -> if (english) "${diff / 3_600_000} h ago" else "${diff / 3_600_000} 小时前"
        diff < 172_800_000L -> if (english) "yesterday" else "昨天"
        else -> formatDate(millis)
    }
}
