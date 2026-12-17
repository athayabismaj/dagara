package id.dagara.app.ui.statussinkron

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import id.dagara.app.ui.theme.LocalStatusStripVisible
import id.dagara.app.ui.theme.StatusStripStatusBarIcons
import id.dagara.app.ui.theme.rememberDagaraColors

internal const val OFFLINE_STRIP_TAG = "status-strip"
internal const val OFFLINE_STRIP_CONTENT_TAG = "status-strip-content"
internal const val STATUS_FRAME_CONTENT_TAG = "status-frame-content"

/**
 * Bingkai semua halaman pemilik & kasir: strip Offline/Online yang menyatu dengan status bar,
 * isi halaman yang turun setinggi strip, dan [overlay] (toast, tombol bundar sinkron) yang
 * menerima tinggi strip saat ini supaya ikut turun.
 *
 * Halaman tetap menangani status bar-nya sendiri (`statusBarsPadding`, header hijau, dll.):
 * isi hanya digeser setinggi strip, dan bidang strip digambar menutupi area status bar milik halaman,
 * jadi tidak ada jarak atas dobel maupun yang terpotong.
 */
@Composable
fun OfflineStatusStripFrame(
    phase: OfflineStripPhase,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    isTablet: Boolean = rememberIsTabletWidth(),
    reduceMotion: Boolean = rememberReduceMotion(),
    statusBarHeight: Dp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding(),
    overlay: @Composable BoxScope.(stripOffset: Dp) -> Unit = {},
    content: @Composable () -> Unit,
) {
    val visible = enabled && phase != OfflineStripPhase.HIDDEN
    val stripHeight = if (isTablet) StripHeightTablet else StripHeightPhone
    val fraction by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 250, easing = StatusStandardEasing),
        label = "status-strip-fraction",
    )
    val stripOffset = stripHeight * fraction

    StatusStripStatusBarIcons(stripVisible = visible)
    CompositionLocalProvider(
        LocalStatusStripVisible provides visible,
        LocalStatusStripOffset provides stripOffset,
    ) {
        Box(modifier = modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = stripOffset)
                    .testTag(STATUS_FRAME_CONTENT_TAG),
            ) {
                content()
            }
            overlay(stripOffset)
            if (fraction > 0f || visible) {
                OfflineStatusStrip(
                    phase = phase,
                    visible = visible,
                    isTablet = isTablet,
                    reduceMotion = reduceMotion,
                    fraction = fraction,
                    statusBarHeight = statusBarHeight,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .zIndex(1001f),
                )
            }
        }
    }
}

/**
 * Satu bidang setinggi status bar + strip berlatar `statusOffline` (atau `statusOnline` sesaat
 * setelah tersambung lagi). Strip tidak bisa diketuk dan tidak bisa ditutup.
 */
@Composable
internal fun OfflineStatusStrip(
    phase: OfflineStripPhase,
    visible: Boolean,
    isTablet: Boolean,
    reduceMotion: Boolean,
    fraction: Float,
    statusBarHeight: Dp,
    modifier: Modifier = Modifier,
) {
    val colors = rememberDagaraColors()
    var lastShown by remember { mutableStateOf(OfflineStripPhase.OFFLINE) }
    if (phase != OfflineStripPhase.HIDDEN) lastShown = phase
    val isOnlineBack = lastShown == OfflineStripPhase.ONLINE
    val background by animateColorAsState(
        targetValue = if (isOnlineBack) colors.statusOnline else colors.statusOffline,
        animationSpec = tween(if (reduceMotion) 0 else 250),
        label = "status-strip-color",
    )
    val contentAlpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = if (reduceMotion) {
            tween(0)
        } else if (visible) {
            tween(durationMillis = 200, delayMillis = 100)
        } else {
            tween(durationMillis = 150)
        },
        label = "status-strip-content-alpha",
    )
    val contentShift by animateFloatAsState(
        targetValue = if (visible) 0f else -6f,
        animationSpec = if (reduceMotion) {
            tween(0)
        } else if (visible) {
            tween(durationMillis = 250, delayMillis = 50)
        } else {
            tween(durationMillis = 200)
        },
        label = "status-strip-content-shift",
    )
    val stripHeight = if (isTablet) StripHeightTablet else StripHeightPhone
    val label = if (isOnlineBack) "Online" else "Offline"
    val density = LocalDensity.current

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(statusBarHeight + stripHeight * fraction)
            .clipToBounds()
            .background(background.copy(alpha = background.alpha * fraction))
            .testTag(OFFLINE_STRIP_TAG),
    ) {
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(stripHeight)
                .padding(horizontal = 16.dp)
                .graphicsLayer {
                    alpha = contentAlpha
                    translationY = with(density) { contentShift.dp.toPx() }
                }
                .clearAndSetSemantics {
                    contentDescription = label
                    liveRegion = LiveRegionMode.Polite
                    testTag = OFFLINE_STRIP_CONTENT_TAG
                },
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (isOnlineBack) StatusSinkronIcons.CheckStrip else StatusSinkronIcons.CloudOff,
                contentDescription = null,
                tint = colors.teksStatusOffline,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = label,
                style = statusTextStyle(
                    fontSize = if (isTablet) 12.sp else 13.sp,
                    lineHeight = if (isTablet) 16.sp else 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.teksStatusOffline,
                ),
                maxLines = 1,
            )
        }
    }
}
