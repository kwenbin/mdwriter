package com.dsh.mdwriter.ui.components

import androidx.compose.ui.graphics.Color

/** 20 个分组颜色（ARGB）：常规、清新淡色、冷淡灰蓝 */
val GroupPalette: List<Int> = listOf(
    0xFFF44336.toInt(), 0xFFFF9800.toInt(), 0xFFFFC107.toInt(), 0xFF4CAF50.toInt(),
    0xFF009688.toInt(), 0xFF2196F3.toInt(), 0xFF673AB7.toInt(), 0xFFE91E63.toInt(),
    0xFF00BCD4.toInt(), 0xFF8BC34A.toInt(),
    0xFFFFD3B6.toInt(), 0xFFFFAAA5.toInt(), 0xFFB5EAD7.toInt(), 0xFFC7CEEA.toInt(),
    0xFFE2C2FF.toInt(),
    0xFF78909C.toInt(), 0xFF90A4AE.toInt(), 0xFFB0BEC5.toInt(), 0xFFC9D6DF.toInt(),
    0xFF8D9DB6.toInt()
)

fun groupColor(argb: Int): Color = Color(argb)
