package com.dsh.mdwriter.ui.components

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dsh.mdwriter.R

/** FontAwesome 6 Free Solid，随 App 打包 */
val FaSolid = FontFamily(Font(R.font.fa_solid))

/** 常用图标（FontAwesome 码位） */
object Fa {
    const val ArrowLeft = "\uF060"
    const val ArrowUp = "\uF062"
    const val Gear = "\uF013"
    const val Heading = "\uF1DC"
    const val Bold = "\uF032"
    const val Italic = "\uF033"
    const val QuoteLeft = "\uF10D"
    const val ListOl = "\uF0CB"
    const val ListUl = "\uF0CA"
    const val Table = "\uF0CE"
    const val Code = "\uF121"
    const val Link = "\uF0C1"
    const val Image = "\uF03E"
    const val ClockRotateLeft = "\uF1DA"
    const val Clock = "\uF017"
    const val Paperclip = "\uF0C6"
    const val Plus = "\uF067"
    const val Xmark = "\uF00D"
    const val Check = "\uF00C"
    const val ChevronRight = "\uF054"
    const val ChevronDown = "\uF0D7"
    const val PenToSquare = "\uF044"
    const val TrashCan = "\uF2ED"
    const val FolderOpen = "\uF07C"
    const val Eye = "\uF06E"
    const val Download = "\uF019"
    const val RotateLeft = "\uF2EA"
    const val RotateRight = "\uF2F9"
    const val FileLines = "\uF15C"
    const val FilePdf = "\uF1C1"
    const val FileExcel = "\uF1C3"
    const val FileCsv = "\uF65F"
    const val Ellipsis = "\uF141"
    const val CirclePlus = "\uF055"
    const val Bars = "\uF0C9"
    const val Minus = "\uF068"
    const val GripLines = "\uF7A4"
    const val SquareCheck = "\uF14A"
    const val Copy = "\uF0C5"
    const val Camera = "\uF030"
    const val Search = "\uF002"
    const val Globe = "\uF0AC"
    const val Info = "\uF05A"
    const val Share = "\uF064"
    const val Lightbulb = "\uF0EB"
    const val ArrowDown = "\uF063"
    const val ArrowUpRight = "\uF35D"
    const val Palette = "\uF53F"
    const val Sliders = "\uF1DE"
    const val Robot = "\uF544"
    const val UserAstronaut = "\uF4FB"
    const val Wand = "\uF72B"
}

@Composable
fun FaIcon(
    glyph: String,
    contentDescription: String? = null,
    modifier: Modifier = Modifier,
    size: Dp = 18.dp,
    tint: Color = LocalContentColor.current
) {
    val fontSize = with(LocalDensity.current) { size.toSp() }
    Text(
        text = glyph,
        modifier = modifier,
        fontFamily = FaSolid,
        fontSize = fontSize,
        color = tint,
        textAlign = TextAlign.Center
    )
}
