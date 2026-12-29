package app.prompttake.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController

/** 全局语义强调色。 */
internal val RecordRed = Color(0xFFEF4444)
internal val RecordRedActive = Color(0xFFDC2626)
internal val RecordWarmOrange = Color(0xFFFF7A45)
internal val RecordHighlight = Color(0xFFFFC4A3)
internal val RecordedGreen = Color(0xFF16A34A)
internal val WarnAmber = Color(0xFFF59E0B)

/**
 * 应用根主题：纯 Miuix（Xiaomi HyperOS 风格），跟随系统浅/深色。
 */
@Composable
fun PromptTakeTheme(content: @Composable () -> Unit) {
    val controller = remember { ThemeController(ColorSchemeMode.System) }
    MiuixTheme(controller = controller, content = content)
}

/**
 * 提词录制页专属暗色 Miuix 主题，保持与全站完全一致的组件体系与视觉语言。
 */
@Composable
fun TeleprompterDarkTheme(content: @Composable () -> Unit) {
    val controller = remember { ThemeController(ColorSchemeMode.Dark) }
    MiuixTheme(controller = controller, content = content)
}
