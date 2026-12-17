package id.dagara.app.ui.statussinkron

import android.content.Context
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import id.dagara.app.ui.components.notifications.isReduceMotionEnabled
import id.dagara.app.ui.theme.PlusJakartaSans

/** Kurva standar keluar desain (`cubic-bezier(.2,0,0,1)`). */
internal val StatusStandardEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

/** Kurva memantul tombol bundar (`cubic-bezier(.2,.9,.3,1.3)`). */
internal val SyncButtonPopEasing = CubicBezierEasing(0.2f, 0.9f, 0.3f, 1.3f)

/** Kurva tempel ke tepi (`cubic-bezier(.2,.9,.3,1.15)`). */
internal val SyncButtonSnapEasing = CubicBezierEasing(0.2f, 0.9f, 0.3f, 1.15f)

/** Kurva centang Selesai (`cubic-bezier(.2,.9,.3,1.4)`). */
internal val SyncCheckEasing = CubicBezierEasing(0.2f, 0.9f, 0.3f, 1.4f)

internal const val TABLET_MIN_WIDTH_DP = 600
internal val StripHeightPhone = 28.dp
internal val StripHeightTablet = 24.dp

internal fun statusTextStyle(
    fontSize: TextUnit,
    lineHeight: TextUnit,
    fontWeight: FontWeight = FontWeight.Normal,
    color: Color = Color.Unspecified,
    tabularNumbers: Boolean = false,
    letterSpacing: TextUnit = TextUnit.Unspecified,
): TextStyle = TextStyle(
    fontFamily = PlusJakartaSans,
    fontSize = fontSize,
    lineHeight = lineHeight,
    fontWeight = fontWeight,
    color = color,
    letterSpacing = letterSpacing,
    fontFeatureSettings = if (tabularNumbers) "tnum" else null,
    lineHeightStyle = LineHeightStyle(
        alignment = LineHeightStyle.Alignment.Center,
        trim = LineHeightStyle.Trim.None,
    ),
)

@Composable
internal fun rememberIsTabletWidth(): Boolean =
    LocalConfiguration.current.screenWidthDp >= TABLET_MIN_WIDTH_DP

@Composable
internal fun rememberReduceMotion(): Boolean {
    val context: Context = LocalContext.current
    return remember(context) { isReduceMotionEnabled(context) }
}
