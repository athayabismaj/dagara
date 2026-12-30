package id.dagara.app.ui.kasir.shared

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.UNREADABLE_ORDER_MESSAGE
import id.dagara.app.ui.checkout.toQuantityText
import id.dagara.app.ui.common.UiText
import id.dagara.app.ui.components.notifications.FailureBox
import id.dagara.app.ui.dashboard.owner.berandaTextStyle
import id.dagara.app.ui.kasir.keranjang.KeranjangActions
import id.dagara.app.ui.theme.DagaraColorTokens

/** Kegagalan alur kasir, tepat di atas tombol bayar. Tidak memakan tempat bila tidak ada. */
@Composable
internal fun CheckoutFailureBoxes(
    state: CheckoutUiState,
    actions: KeranjangActions,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
    /** `false` bila halaman sudah menulis sebabnya sendiri, mis. kartu "Total berubah". */
    showFailure: Boolean = true,
) {
    val failure = (state.failure as? UiText.DynamicString)?.value?.takeIf { showFailure }
    val shiftProblem = (state.cashSessionError as? UiText.DynamicString)?.value
    if (failure == null && shiftProblem == null && !state.hasUnreadableOrder) return
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (state.hasUnreadableOrder) {
            FailureBox(UNREADABLE_ORDER_MESSAGE, colors, testTag = "kasir-unreadable-order", onClose = actions.onCloseUnreadable)
        }
        if (shiftProblem != null) {
            FailureBox(
                "Shift belum bisa diperiksa. $shiftProblem",
                colors,
                testTag = "kasir-shift-failure",
                onRetry = actions.onRetryShift,
                onClose = actions.onCloseFailure,
            )
        }
        if (failure != null) FailureBox(failure, colors, testTag = "kasir-failure", onClose = actions.onCloseFailure)
    }
}

/**
 * Barang terakhir dari pemindai fisik di HP, yang keranjangnya tidak terlihat di halaman ini. Di lembar pindai kamera hasilnya
 * sudah tampil sendiri.
 */
@Composable
internal fun LastScanLine(state: CheckoutUiState, colors: DagaraColorTokens, modifier: Modifier = Modifier) {
    val scan = state.lastScan?.takeIf { it.problem == null && !state.isCameraScannerOpen }
    val product = scan?.product ?: return
    val rows = state.cartItems.filter { it.productId == product.productId }
    if (rows.isEmpty()) return
    val amount = rows.joinToString(" + ") { "${it.quantity.toQuantityText()} ${it.unitName}".trim() }
    Text(
        "Terakhir dipindai: ${product.name} · $amount",
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        style = berandaTextStyle(fontSize = 13.sp, lineHeight = 18.sp, color = colors.teksKedua, tabularNumbers = true),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .testTag("kasir-last-scan"),
    )
}
