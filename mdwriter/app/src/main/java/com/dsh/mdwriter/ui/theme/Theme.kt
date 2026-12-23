package com.dsh.mdwriter.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF1F6FEB),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE8FF),
    onPrimaryContainer = Color(0xFF0A2A55),
    secondary = Color(0xFF4C5666),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE6EAF0),
    onSecondaryContainer = Color(0xFF1A2028),
    background = Color(0xFFF7F8FA),
    onBackground = Color(0xFF14171C),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF14171C),
    surfaceVariant = Color(0xFFEFF1F4),
    onSurfaceVariant = Color(0xFF5A6675),
    outline = Color(0xFFD5D9E0),
    outlineVariant = Color(0xFFE6E9EE),
    error = Color(0xFFBA1A1A)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8AB4F8),
    onPrimary = Color(0xFF0A2A55),
    primaryContainer = Color(0xFF1B2E4D),
    onPrimaryContainer = Color(0xFFD6E3FF),
    secondary = Color(0xFFB9C3D0),
    onSecondary = Color(0xFF1A2028),
    secondaryContainer = Color(0xFF2A313B),
    onSecondaryContainer = Color(0xFFDCE2EA),
    background = Color(0xFF0F1216),
    onBackground = Color(0xFFE6E9EE),
    surface = Color(0xFF161A20),
    onSurface = Color(0xFFE6E9EE),
    surfaceVariant = Color(0xFF212730),
    onSurfaceVariant = Color(0xFFA2ACB9),
    outline = Color(0xFF39424E),
    outlineVariant = Color(0xFF262D36),
    error = Color(0xFFFFB4AB)
)

@Composable
fun MarkdownWriterTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = Typography(),
        content = {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.foundation.LocalIndication provides NoIndication
            ) { content() }
        }
    )
}

/** 去掉默认的灰色矩形涟漪，交互反馈依靠颜色/透明度变化 */
private object NoIndication : androidx.compose.foundation.Indication {
    private object Instance : androidx.compose.foundation.IndicationInstance {
        override fun androidx.compose.ui.graphics.drawscope.ContentDrawScope.drawIndication() {
            drawContent()
        }
    }

    @Composable
    override fun rememberUpdatedInstance(
        interactionSource: androidx.compose.foundation.interaction.InteractionSource
    ): androidx.compose.foundation.IndicationInstance = Instance
}
