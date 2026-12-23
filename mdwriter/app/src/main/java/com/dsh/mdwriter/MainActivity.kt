package com.dsh.mdwriter

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.dsh.mdwriter.data.FontScales
import com.dsh.mdwriter.data.ThemeMode
import com.dsh.mdwriter.ui.AppNav
import com.dsh.mdwriter.ui.components.LocalFontScale
import com.dsh.mdwriter.ui.theme.MarkdownWriterTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as MdApp
        setContent {
            val mode by app.settings.theme.collectAsState()
            val darkTheme = when (mode) {
                ThemeMode.Light -> false
                ThemeMode.Dark -> true
                ThemeMode.System -> isSystemInDarkTheme()
            }
            val languageSetting by app.settings.language.collectAsState()
            val language = if (languageSetting == "zh" || languageSetting == "en") {
                languageSetting
            } else if (java.util.Locale.getDefault().language.startsWith("zh")) {
                "zh"
            } else {
                "en"
            }
            val fontIndex by app.settings.fontScaleIndex.collectAsState()
            val fontScale = FontScales[fontIndex.coerceIn(0, FontScales.size - 1)]

            MarkdownWriterTheme(darkTheme = darkTheme) {
                CompositionLocalProvider(
                    LocalFontScale provides fontScale,
                    com.dsh.mdwriter.ui.i18n.LocalIsEnglish provides (language == "en")
                ) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        // safeDrawing = 状态栏 + 导航栏 + 刘海 + 输入法
                        Box(
                            Modifier
                                .fillMaxSize()
                                .safeDrawingPadding()
                        ) {
                            AppNav(app)
                        }
                    }
                }
            }
        }
    }
}
