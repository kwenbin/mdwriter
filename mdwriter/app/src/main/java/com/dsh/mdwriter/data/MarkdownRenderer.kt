package com.dsh.mdwriter.data

import android.content.Context
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ImageSpan
import io.noties.markwon.AbstractMarkwonPlugin
import io.noties.markwon.Markwon
import io.noties.markwon.SoftBreakAddsNewLinePlugin
import io.noties.markwon.core.MarkwonTheme
import io.noties.markwon.ext.strikethrough.StrikethroughPlugin
import io.noties.markwon.ext.tables.TablePlugin
import ru.noties.jlatexmath.JLatexMathDrawable

/**
 * 统一的 Markwon 配置：
 * - 表格、删除线
 * - 软换行按真实换行渲染（编辑区的回车在预览/PDF 里保留）
 * - # 到 ###### 六级标题的字号倍率
 * 行内公式不交给插件，由 renderMarkdown 自己替换成图片，避免和美元金额冲突。
 */
fun buildMarkwon(context: Context): Markwon =
    Markwon.builder(context)
        .usePlugin(StrikethroughPlugin.create())
        .usePlugin(TablePlugin.create(context))
        .usePlugin(SoftBreakAddsNewLinePlugin.create())
        .usePlugin(object : AbstractMarkwonPlugin() {
            override fun configureTheme(builder: MarkwonTheme.Builder) {
                builder
                    .headingBreakHeight(0)
                    .headingTextSizeMultipliers(
                        floatArrayOf(1.85f, 1.6f, 1.4f, 1.25f, 1.12f, 1.0f)
                    )
            }
        })
        .build()

/**
 * 公式约定：
 * - 行内：$E = mc^2$（$ 紧贴公式，前后不能有空格）
 * - 块级：独立的 $$ ... $$ 行（由分块解析处理）
 * 形如 "$5.00 x 2 = $10.00" 的金额不会被当成公式（两端有空格且没有公式字符）。
 */
fun renderMarkdown(
    markwon: Markwon,
    markdown: String,
    textSizePx: Float,
    color: Int
): Spanned {
    val spanned = markwon.render(markwon.parse(markdown))
    return applyInlineMath(spanned, textSizePx, color)
}

private val inlineMathRegex = Regex("""\$([^$\n]{1,160})\$""")

private fun applyInlineMath(source: Spanned, textSizePx: Float, color: Int): Spanned {
    val text = source.toString()
    if (text.indexOf('$') < 0) return source
    val matches = inlineMathRegex.findAll(text).toList()
    if (matches.isEmpty()) return source

    val builder = SpannableStringBuilder(source)
    var applied = 0
    // 从后往前替换，避免下标位移
    for (match in matches.asReversed()) {
        if (applied >= 60) break
        val body = match.groupValues[1]
        if (body.isBlank() || body.length > 160) continue
        if (body.first().isWhitespace() || body.last().isWhitespace()) continue
        // 纯数字/货币不当公式
        if (body.none { it.isLetter() || it == '\\' || it in "^_{}=<>" }) continue

        val drawable = runCatching {
            JLatexMathDrawable.Builder(body)
                .textSize(textSizePx * 0.92f)
                .color(color)
                .build()
        }.getOrNull() ?: continue

        val intrinsicWidth = drawable.intrinsicWidth.coerceAtLeast(1)
        val intrinsicHeight = drawable.intrinsicHeight.coerceAtLeast(1)
        val maxHeight = (textSizePx * 1.7f).toInt().coerceAtLeast(1)
        if (intrinsicHeight > maxHeight) {
            val scale = maxHeight.toFloat() / intrinsicHeight
            drawable.setBounds(0, 0, (intrinsicWidth * scale).toInt(), maxHeight)
        } else {
            drawable.setBounds(0, 0, intrinsicWidth, intrinsicHeight)
        }

        builder.replace(match.range.first, match.range.last + 1, "\uFFFC")
        builder.setSpan(
            ImageSpan(drawable, ImageSpan.ALIGN_BASELINE),
            match.range.first,
            match.range.first + 1,
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        applied++
    }
    return builder
}
