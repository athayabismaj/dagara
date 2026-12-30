package id.dagara.app.ui.components.notifications

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.PlusJakartaSans

private val SWIPE_UP_DISMISS = 16.dp

/**
 * Kartu pop up notif sesuai desain: ikon berwarna, judul, dan satu keterangan, masing-masing satu baris. Ketuk atau geser ke
 * atas menutupnya. Dipakai jendela notif dan halaman PIN.
 */
@Composable
fun NotifCard(
    notif: Notif,
    colors: DagaraColorTokens,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val shape = RoundedCornerShape(16.dp)
    val swipeDistance = with(LocalDensity.current) { SWIPE_UP_DISMISS.toPx() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .clip(shape)
            .background(colors.notif)
            .border(1.dp, colors.garisNotif, shape)
            .pointerInput(Unit) { detectTapGestures { currentOnDismiss() } }
            .pointerInput(Unit) {
                var dragged = 0f
                detectVerticalDragGestures(
                    onDragStart = { dragged = 0f },
                    onDragEnd = { if (dragged < -swipeDistance) currentOnDismiss() },
                ) { change, amount ->
                    change.consume()
                    dragged += amount
                }
            }
            .semantics(mergeDescendants = true) {
                liveRegion = LiveRegionMode.Polite
                dismiss("Tutup") { currentOnDismiss(); true }
            }
            .padding(start = 9.dp, top = 9.dp, bottom = 9.dp, end = if (notif.action != null) 7.dp else 17.dp)
            .testTag("notif-card"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        NotifIcon(notif.kind, colors)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = notif.title,
                style = notifTextStyle(15, 19, FontWeight.SemiBold, colors.teks),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("notif-title"),
            )
            if (!notif.detail.isNullOrBlank()) {
                Text(
                    text = notif.detail,
                    style = notifTextStyle(13, 17, FontWeight.Medium, colors.keteranganNotif),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("notif-detail"),
                )
            }
        }
        notif.action?.let { action ->
            Box(
                modifier = Modifier
                    .widthIn(min = 48.dp)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(role = Role.Button) {
                        currentOnDismiss()
                        action.run()
                    }
                    .padding(horizontal = 10.dp)
                    .testTag("notif-action"),
                contentAlignment = Alignment.Center,
            ) {
                Text(text = action.label, style = notifTextStyle(14, 20, FontWeight.SemiBold, colors.tautan), maxLines = 1)
            }
        }
    }
}

private fun notifTextStyle(size: Int, lineHeight: Int, weight: FontWeight, color: Color) = TextStyle(
    fontFamily = PlusJakartaSans,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    fontWeight = weight,
    color = color,
)

@Composable
private fun NotifIcon(kind: NotifKind, colors: DagaraColorTokens) {
    val (box, ink, label) = when (kind) {
        NotifKind.BERHASIL -> Triple(colors.kotakNotifBerhasil, colors.ikonNotifBerhasil, "Berhasil")
        NotifKind.TERTAHAN -> Triple(colors.kotakNotifTertahan, colors.ikonNotifTertahan, "Tertahan")
        NotifKind.INFO -> Triple(colors.kotakNotifInfo, colors.ikonNotifInfo, "Info")
    }
    val context = LocalContext.current
    val isStill = remember(context) { isReduceMotionEnabled(context) }
    // Hanya centang yang digambar pelan-pelan.
    val drawn = remember { Animatable(if (kind == NotifKind.BERHASIL && !isStill) 0f else 1f) }
    LaunchedEffect(drawn) { drawn.animateTo(1f, tween(durationMillis = 300, delayMillis = 100)) }
    Box(
        modifier = Modifier
            .size(36.dp)
            .background(box, RoundedCornerShape(10.dp))
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(22.dp)) {
            val stroke = Stroke(width = 2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            scale(scale = size.minDimension / 24f, pivot = Offset.Zero) {
                when (kind) {
                    NotifKind.BERHASIL -> {
                        val check = Path().apply {
                            moveTo(5.5f, 12.5f)
                            relativeLineTo(4.2f, 4.2f)
                            relativeLineTo(8.8f, -9.2f)
                        }
                        val visible = Path()
                        PathMeasure().run {
                            setPath(check, false)
                            getSegment(0f, length * drawn.value, visible, true)
                        }
                        drawPath(visible, ink, style = stroke)
                    }
                    NotifKind.TERTAHAN -> {
                        val triangle = Path().apply {
                            moveTo(12f, 4.2f)
                            lineTo(3.4f, 19f)
                            relativeLineTo(17.2f, 0f)
                            close()
                        }
                        drawPath(triangle, ink, style = stroke)
                        drawLine(ink, Offset(12f, 10f), Offset(12f, 14f), strokeWidth = 2.4f, cap = StrokeCap.Round)
                        drawCircle(ink, radius = 1.2f, center = Offset(12f, 16.6f))
                    }
                    NotifKind.INFO -> {
                        drawCircle(ink, radius = 8.5f, center = Offset(12f, 12f), style = stroke)
                        drawLine(ink, Offset(12f, 11.2f), Offset(12f, 15.8f), strokeWidth = 2.4f, cap = StrokeCap.Round)
                        drawCircle(ink, radius = 1.2f, center = Offset(12f, 8.2f))
                    }
                }
            }
        }
    }
}
