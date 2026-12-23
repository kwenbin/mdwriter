package com.dsh.mdwriter.data

import android.content.Context

/** 导出纯文本：内容和 .md 完全一致，只是扩展名是 .txt */
object TextExporter {

    fun export(context: Context, title: String, markdown: String): String =
        Exporter.saveTxt(context, title, markdown)
}
