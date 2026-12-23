package com.dsh.mdwriter.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * 极简图片加载：支持 content:// 、file:// 和本地绝对路径，按最大宽度下采样。
 * 网络图片暂不加载（只显示占位），因为这里不做线程池和缓存。
 */
object ImageLoader {

    private val cache = HashMap<String, Bitmap?>()
    private val downloads = HashMap<String, ByteArray?>()

    fun load(context: Context, src: String, maxWidth: Int = 1200): Bitmap? {
        if (src.isBlank()) return null
        // 缓存键带上宽度，避免缩略图的小图被预览复用（会导致模糊）
        val key = "$src@$maxWidth"
        cache[key]?.let { return it }
        val bitmap = runCatching {
            val stream: InputStream? = when {
                src.startsWith("content://") ->
                    context.contentResolver.openInputStream(Uri.parse(src))
                src.startsWith("file://") ->
                    Uri.parse(src).path?.let { File(it).takeIf(File::exists)?.inputStream() }
                src.startsWith("http") -> download(src)?.inputStream()
                else -> File(src).takeIf { it.exists() }?.inputStream()
            }
            stream?.use { decode(it, maxWidth) }
        }.getOrNull()
        cache[key] = bitmap
        return bitmap
    }

    private fun download(url: String): ByteArray? {
        downloads[url]?.let { return it }
        val bytes = runCatching {
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 20_000
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) MdAssistant")
            }
            val code = connection.responseCode
            val data = if (code in 200..299) connection.inputStream.use { it.readBytes() } else null
            connection.disconnect()
            data
        }.getOrNull()
        downloads[url] = bytes
        return bytes
    }

    private fun decode(input: InputStream, maxWidth: Int): Bitmap? {
        val bytes = input.readBytes()
        if (bytes.isEmpty()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        var width = bounds.outWidth
        while (width > maxWidth && sample < 8) {
            sample *= 2
            width /= 2
        }
        return BitmapFactory.decodeByteArray(
            bytes, 0, bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sample }
        )
    }
}
