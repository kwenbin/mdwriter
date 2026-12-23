package com.dsh.mdwriter.ui.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf

/** 当前界面是否为英文 */
val LocalIsEnglish = staticCompositionLocalOf { false }

/** 取当前语言文案：t("中文", "English") */
@Composable
fun t(zh: String, en: String): String = if (LocalIsEnglish.current) en else zh
