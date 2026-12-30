package id.dagara.app.ui.statussinkron

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors

internal const val SYNC_BOX_TAG = "sync-box"
internal const val SYNC_BOX_RETRY_TAG = "sync-box-retry"
internal const val SYNC_BOX_OPEN_PAGE_TAG = "sync-box-open-page"
internal val SyncBoxWidth = 264.dp

/**
 * Kotak kecil dari tombol bundar. Menyinkronkan: ikon berputar, "x dari y perubahan terkirim.", tanpa tombol.
 * Gagal sinkron: jumlah belum terkirim, keterangan coba otomatis (hanya bila memang ada yang dicoba lagi
 * otomatis), "Coba lagi" (bila ada yang bisa dikirim ulang), dan tautan "Lihat di Pengiriman data" bila ada
 * perubahan yang perlu diperiksa (CONFLICT tidak diselesaikan oleh "Coba lagi").
 */
@Composable
fun SyncInfoBox(
    state: SyncIndicatorState,
    colors: DagaraColorTokens,
    onRetry: () -> Unit,
    onOpenSyncPage: (() -> Unit)?,
    modifier: Modifier = Modifier,
    width: Dp = SyncBoxWidth,
) {
    val syncing = state.mode != SyncButtonMode.FAILED
    val title = if (syncing) "Menyinkronkan" else "Belum terkirim"
    Column(
        modifier = modifier
            .width(width)
            .shadow(elevation = 8.dp, shape = RoundedCornerShape(14.dp))
            .clip(RoundedCornerShape(14.dp))
            .background(colors.permukaan)
            .border(1.dp, colors.garis, RoundedCornerShape(14.dp))
            .padding(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 16.dp)
            .semantics { paneTitle = title }
            .testTag(SYNC_BOX_TAG),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (syncing) {
                val spin = rememberInfiniteTransition(label = "sync-box-spin")
                val angle by spin.animateFloat(
                    initialValue = 0f,
                    targetValue = 360f,
                    animationSpec = infiniteRepeatable(tween(1_200, easing = LinearEasing), RepeatMode.Restart),
                    label = "sync-box-spin-angle",
                )
                Icon(
                    imageVector = StatusSinkronIcons.Sync,
                    contentDescription = null,
                    tint = colors.progres,
                    modifier = Modifier.size(20.dp).rotate(angle),
                )
            } else {
                Icon(
                    imageVector = StatusSinkronIcons.Alert,
                    contentDescription = null,
                    tint = colors.lencanaPeringatan,
                    modifier = Modifier.size(20.dp),
                )
            }
            Text(
                text = title,
                style = statusTextStyle(15.sp, 22.sp, FontWeight.Bold, colors.teks),
                modifier = Modifier.semantics { heading() },
            )
        }
        Text(
            text = if (syncing) {
                "${state.sent} dari ${state.total} perubahan terkirim."
            } else {
                "${state.unsent} perubahan belum terkirim."
            },
            style = statusTextStyle(13.sp, 18.sp, color = colors.teksKedua),
            modifier = Modifier.padding(start = 28.dp, top = 4.dp, bottom = 14.dp),
        )
        if (!syncing) {
            if (state.autoRetrying) {
                Text(
                    text = "Dicoba lagi otomatis secara berkala.",
                    style = statusTextStyle(12.sp, 16.sp, color = colors.teksKedua),
                    modifier = Modifier.pullUp(10.dp).padding(start = 28.dp, bottom = 14.dp),
                )
            }
            if (state.canRetry) {
                SyncBoxPrimaryButton(
                    label = "Coba lagi",
                    colors = colors,
                    onClick = onRetry,
                    modifier = Modifier.testTag(SYNC_BOX_RETRY_TAG),
                )
            }
            if (state.conflict > 0 && onOpenSyncPage != null) {
                if (state.canRetry) Spacer(Modifier.height(8.dp))
                SyncBoxLinkButton(
                    label = "Lihat di Pengiriman data",
                    colors = colors,
                    onClick = onOpenSyncPage,
                    modifier = Modifier.testTag(SYNC_BOX_OPEN_PAGE_TAG),
                )
            }
        }
    }
}

/** Margin atas negatif CSS (`.sm2{margin:-10px 0 14px 28px}`): naik [amount] ke elemen di atasnya. */
private fun Modifier.pullUp(amount: Dp): Modifier = this.layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val shift = amount.roundToPx()
    layout(placeable.width, (placeable.height - shift).coerceAtLeast(0)) {
        placeable.place(0, -shift)
    }
}

@Composable
private fun SyncBoxPrimaryButton(
    label: String,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (pressed) colors.tombolHijauTekan else colors.tombolHijau)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = statusTextStyle(14.sp, 20.sp, FontWeight.SemiBold, colors.teksTombolHijau),
        )
    }
}

@Composable
private fun SyncBoxLinkButton(
    label: String,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (pressed) colors.disentuh else Color.Transparent)
            .border(1.dp, colors.garis, RoundedCornerShape(10.dp))
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = statusTextStyle(14.sp, 20.sp, FontWeight.SemiBold, colors.teks),
        )
    }
}

@Preview(name = "Kotak sinkron · terang", widthDp = 320, heightDp = 420)
@Composable
private fun SyncInfoBoxLightPreview() {
    SyncInfoBoxPreview(LightDagaraColors)
}

@Preview(name = "Kotak sinkron · gelap", widthDp = 320, heightDp = 420)
@Composable
private fun SyncInfoBoxDarkPreview() {
    SyncInfoBoxPreview(DarkDagaraColors)
}

@Composable
private fun SyncInfoBoxPreview(colors: DagaraColorTokens) {
    Column(
        modifier = Modifier.background(colors.latar).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SyncInfoBox(
            state = SyncIndicatorState(SyncButtonMode.SYNCING, total = 3, unsent = 1, progress = 0.67f),
            colors = colors,
            onRetry = {},
            onOpenSyncPage = {},
        )
        SyncInfoBox(
            state = SyncIndicatorState(
                mode = SyncButtonMode.FAILED,
                total = 3,
                unsent = 3,
                autoRetrying = true,
                canRetry = true,
            ),
            colors = colors,
            onRetry = {},
            onOpenSyncPage = {},
        )
    }
}
