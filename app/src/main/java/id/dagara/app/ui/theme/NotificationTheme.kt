package id.dagara.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Semantic theme tokens for StatusBanner, Toast, and InlineAlert matching Dark.dc.html.
 */
@Immutable
data class NotificationColors(
    val canvas: Color,
    val surface: Color,
    val border: Color,
    val text: Color,
    val textSecondary: Color,
    val iconMuted: Color,
    val success: Color,
    val warning: Color,
    val error: Color,
    val shadow: Color,
)

val DarkNotificationColors = NotificationColors(
    canvas = Color(0xFF0B0F0D),
    surface = Color(0xFF151A17),
    border = Color(0xFF232B26),
    text = Color(0xFFF2F5F3),
    textSecondary = Color(0xFF9AA6A0),
    iconMuted = Color(0xFF8A968F),
    success = Color(0xFF4ADE80),
    warning = Color(0xFFFBBF24),
    error = Color(0xFFF87171),
    shadow = Color(0x73000000),
)

val LocalNotificationColors = staticCompositionLocalOf { DarkNotificationColors }

object NotificationTheme {
    val colors: NotificationColors
        @Composable
        get() = LocalNotificationColors.current
}
