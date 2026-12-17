package id.dagara.app.ui.statussinkron

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import kotlin.math.roundToInt

internal const val SYNC_BUTTON_TAG = "sync-button"
internal const val SYNC_BUTTON_PERCENT_TAG = "sync-button-percent"
internal const val SYNC_BUTTON_BADGE_TAG = "sync-button-badge"
internal const val SYNC_BUTTON_CHECK_TAG = "sync-button-check"

/**
 * Tampilan tombol bundar sinkron (tanpa letak dan gestur). Satu tombol, tiga keadaan:
 * Menyinkronkan (cincin + persen), Selesai (centang), Gagal sinkron (ikon + lencana "!").
 *
 * @param progress persen yang ditampilkan, 0..1 (sudah dianimasikan naik oleh pemanggil).
 */
@Composable
fun SyncFloatingButtonVisual(
    mode: SyncButtonMode,
    progress: Float,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
    pressed: Boolean = false,
    dragging: Boolean = false,
    focused: Boolean = false,
    reduceMotion: Boolean = false,
) {
    val failed = mode == SyncButtonMode.FAILED
    val colorSpec = tween<Color>(if (reduceMotion) 0 else 200)
    val background by animateColorAsState(
        targetValue = when {
            failed && pressed -> colors.tombolPeringatanDisentuh
            failed -> colors.tombolPeringatan
            pressed -> colors.disentuh
            else -> colors.tombolSinkron
        },
        animationSpec = colorSpec,
        label = "sync-button-bg",
    )
    val line by animateColorAsState(
        targetValue = if (failed) colors.garisTombolPeringatan else colors.garis,
        animationSpec = colorSpec,
        label = "sync-button-line",
    )
    Box(
        modifier = modifier
            .size(48.dp)
            .drawBehind {
                if (focused) {
                    // Cincin fokus di luar tombol (2 celah, 2 tebal), seperti `:focus-visible` desain.
                    drawCircle(
                        color = colors.fokus,
                        radius = size.minDimension / 2f + 3.dp.toPx(),
                        style = Stroke(width = 2.dp.toPx()),
                    )
                }
            },
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .shadow(elevation = if (dragging) 10.dp else 6.dp, shape = CircleShape)
                .clip(CircleShape)
                .background(background)
                .border(1.dp, line, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            when (mode) {
                SyncButtonMode.SYNCING, SyncButtonMode.HIDDEN -> {
                    SyncProgressRing(progress = progress, colors = colors)
                    SyncPercentText(progress = progress, colors = colors)
                }
                SyncButtonMode.DONE -> {
                    SyncProgressRing(progress = 1f, colors = colors)
                    SyncDoneCheck(colors = colors, reduceMotion = reduceMotion)
                }
                SyncButtonMode.FAILED -> Icon(
                    imageVector = StatusSinkronIcons.Sync,
                    contentDescription = null,
                    tint = colors.ikonTombolPeringatan,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
        if (failed) {
            // Lencana 18 di kanan atas (geser -2, -2) dengan cincin 2 warna latar isi.
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 4.dp, y = (-4).dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(colors.latar)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(colors.lencanaPeringatan),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "!",
                    style = statusTextStyle(
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = colors.teksLencanaPeringatan,
                    ),
                    modifier = Modifier.testTag(SYNC_BUTTON_BADGE_TAG),
                )
            }
        }
    }
}

@Composable
private fun SyncProgressRing(progress: Float, colors: DagaraColorTokens) {
    Canvas(modifier = Modifier.size(48.dp)) {
        val stroke = 3.dp.toPx()
        val radius = 21.dp.toPx()
        val topLeft = Offset(center.x - radius, center.y - radius)
        val arcSize = Size(radius * 2, radius * 2)
        drawCircle(color = colors.jalurProgres, radius = radius, style = Stroke(width = stroke))
        val sweep = 360f * progress.coerceIn(0f, 1f)
        if (sweep > 0f) {
            drawArc(
                color = colors.progres,
                startAngle = -90f,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
        }
    }
}

@Composable
private fun SyncPercentText(progress: Float, colors: DagaraColorTokens) {
    val percent = (progress.coerceIn(0f, 1f) * 100f).roundToInt()
    Text(
        text = buildAnnotatedString {
            append(percent.toString())
            withStyle(SpanStyle(fontSize = 9.sp, fontWeight = FontWeight.Bold)) { append("%") }
        },
        style = statusTextStyle(
            fontSize = 13.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.ExtraBold,
            color = colors.angkaProgres,
            tabularNumbers = true,
            letterSpacing = (-0.02).em,
        ),
        maxLines = 1,
        modifier = Modifier.testTag(SYNC_BUTTON_PERCENT_TAG),
    )
}

@Composable
private fun SyncDoneCheck(colors: DagaraColorTokens, reduceMotion: Boolean) {
    val scale = remember { Animatable(if (reduceMotion) 1f else 0.3f) }
    LaunchedEffect(Unit) {
        if (!reduceMotion) scale.animateTo(1f, tween(durationMillis = 250, easing = SyncCheckEasing))
    }
    Icon(
        imageVector = StatusSinkronIcons.Check,
        contentDescription = null,
        tint = colors.progres,
        modifier = Modifier
            .size(24.dp)
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
                alpha = ((scale.value - 0.3f) / 0.7f).coerceIn(0f, 1f)
            }
            .testTag(SYNC_BUTTON_CHECK_TAG),
    )
}

@Preview(name = "Tombol sinkron · terang", widthDp = 200, heightDp = 80)
@Composable
private fun SyncFloatingButtonLightPreview() {
    SyncButtonPreviewRow(LightDagaraColors)
}

@Preview(name = "Tombol sinkron · gelap", widthDp = 200, heightDp = 80)
@Composable
private fun SyncFloatingButtonDarkPreview() {
    SyncButtonPreviewRow(DarkDagaraColors)
}

@Composable
private fun SyncButtonPreviewRow(colors: DagaraColorTokens) {
    Row(
        modifier = Modifier.background(colors.latar).padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SyncFloatingButtonVisual(mode = SyncButtonMode.SYNCING, progress = 0.67f, colors = colors, reduceMotion = true)
        SyncFloatingButtonVisual(mode = SyncButtonMode.DONE, progress = 1f, colors = colors, reduceMotion = true)
        SyncFloatingButtonVisual(mode = SyncButtonMode.FAILED, progress = 0.33f, colors = colors, reduceMotion = true)
    }
}
