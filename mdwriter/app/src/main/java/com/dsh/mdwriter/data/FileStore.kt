package com.dsh.mdwriter.data

import android.content.Context
import java.io.File

/**
 * Markdown 正文保存在手机内部存储：/data/data/<pkg>/files/documents/<id>.md
 * 数据库只存元数据（标题、分组、置顶、时间），符合"Room + 内部存储"的分工。
 */
class FileStore(context: Context) {

    private val dir: File = File(context.filesDir, "documents").apply { mkdirs() }

    fun fileOf(id: Long): File = File(dir, "$id.md")

    fun write(id: Long, content: String) {
        runCatching { fileOf(id).writeText(content) }
    }

    fun read(id: Long): String? = fileOf(id).takeIf { it.exists() }?.readText()

    fun delete(id: Long) {
        runCatching { fileOf(id).delete() }
    }

    private val chatDir: File = File(context.filesDir, "chat").apply { mkdirs() }

    /** 保存一条消息附带的图片，返回绝对路径 */
    fun saveChatImage(docId: Long, bytes: ByteArray): String? = runCatching {
        val dir = File(chatDir, docId.toString()).apply { mkdirs() }
        val file = File(dir, "img_${System.currentTimeMillis()}.jpg")
        file.writeBytes(bytes)
        file.absolutePath
    }.getOrNull()

    fun chatImageFile(docId: Long, id: String): File? {
        if (id.isBlank() || id.contains('/') || id.contains("..")) return null
        val file = File(File(chatDir, docId.toString()), if (id.endsWith(".jpg")) id else "$id.jpg")
        return file.takeIf { it.exists() }
    }

    fun deleteChatImages(docId: Long) {
        runCatching { File(chatDir, docId.toString()).deleteRecursively() }
    }

    /** 文件名安全化 */
    fun safeName(title: String): String {
        val base = title.trim().replace(Regex("[\\\\/:*?\"<>|\\n\\r]"), "_")
        return base.ifBlank { "未命名文档" }
    }
}
