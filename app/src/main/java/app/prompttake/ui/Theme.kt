package app.prompttake.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController

/** 提词录制页专属暗色视觉色板，低眩光且高对比。 */
internal val PromptBg = Color(0xFF0A0C0E)
internal val PromptSurface = Color(0xFF181C22)
internal val PromptSurfaceElevated = Color(0xFF232933)
internal val PromptTextPrimary = Color(0xFFF3F4F6)
internal val PromptTextSecondary = Color(0xFF9CA3AF)

/** 全局语义强调色。 */
internal val AccentBlue = Color(0xFF3482FF)
internal val RecordRed = Color(0xFFEF4444)
internal val RecordRedActive = Color(0xFFDC2626)
internal val RecordWarmOrange = Color(0xFFFF7A45)
internal val RecordHighlight = Color(0xFFFFC4A3)
internal val RecordedGreen = Color(0xFF16A34A)
internal val WarnAmber = Color(0xFFF59E0B)

internal val TeleprompterDarkColorScheme = darkColorScheme(
    primary = Color(0xFF4DA6FF),
    onPrimary = Color(0xFF08121E),
    secondary = Color(0xFF60A5FA),
    background = PromptBg,
    onBackground = PromptTextPrimary,
    surface = PromptSurface,
    onSurface = PromptTextPrimary,
    surfaceVariant = PromptSurfaceElevated,
    onSurfaceVariant = PromptTextSecondary,
    error = RecordRed,
    onError = Color.White
)

/**
 * 应用根主题：使用 Miuix（Xiaomi HyperOS 风格）跟随系统浅/深色，
 * 并向 Material 3 兜底组件桥接一致的色板。
 */
@Composable
fun PromptTakeTheme(content: @Composable () -> Unit) {
    val controller = remember { ThemeController(ColorSchemeMode.System) }
    val isDark = isSystemInDarkTheme()
    MiuixTheme(controller = controller) {
        val miuixColors = MiuixTheme.colorScheme
        val bridgedM3Scheme = if (isDark) {
            darkColorScheme(
                primary = miuixColors.primary,
                onPrimary = miuixColors.onPrimary,
                background = miuixColors.surface,
                onBackground = miuixColors.onSurface,
                surface = miuixColors.surfaceContainer,
                onSurface = miuixColors.onSurfaceContainer,
                surfaceVariant = miuixColors.surface,
                onSurfaceVariant = miuixColors.onSurfaceVariantSummary,
                outline = miuixColors.dividerLine,
                error = RecordRed,
                onError = Color.White
            )
        } else {
            lightColorScheme(
                primary = miuixColors.primary,
                onPrimary = miuixColors.onPrimary,
                background = miuixColors.surface,
                onBackground = miuixColors.onSurface,
                surface = miuixColors.surfaceContainer,
                onSurface = miuixColors.onSurfaceContainer,
                surfaceVariant = miuixColors.surface,
                onSurfaceVariant = miuixColors.onSurfaceVariantSummary,
                outline = miuixColors.dividerLine,
                error = RecordRed,
                onError = Color.White
            )
        }
        MaterialTheme(
            colorScheme = bridgedM3Scheme,
            content = content
        )
    }
}
