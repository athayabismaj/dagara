package id.dagara.app.ui.checkout.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.tooling.preview.Preview
import id.dagara.app.data.repository.v1.CheckoutV1Errors
import id.dagara.app.data.repository.v1.PriceChangeNotice
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.components.AppAlertDialog
import kotlinx.coroutines.delay

/** Dialog PRICE_CHANGED: total server berbeda dari preview; kasir harus mengonfirmasi total baru. */
@Composable
fun PriceChangedDialog(
    notice: PriceChangeNotice,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val message = buildString {
        append("Harga barang berubah di server sejak preview.")
        val actual = notice.actualTotal
        if (actual != null) {
            append(" Total baru ")
            append(CheckoutV1Errors.rupiah(actual))
            notice.expectedTotal?.let {
                append(" (sebelumnya ")
                append(CheckoutV1Errors.rupiah(it))
                append(")")
            }
            append(".")
        }
        append(" Perbarui harga lalu periksa total sebelum menekan bayar lagi.")
    }
    AppAlertDialog(
        title = "Harga berubah",
        message = message,
        confirmText = "Perbarui harga",
        onConfirm = onConfirm,
        onDismiss = onDismiss,
    )
}

private const val PAYMENT_PREVIEW_DEBOUNCE_MS = 400L

/** Preview server saat layar bayar dibuka dan setiap kali isi pembayaran berubah (debounce). */
@Composable
fun CheckoutPaymentPreviewEffect(state: CheckoutUiState, onRefreshPreview: () -> Unit) {
    LaunchedEffect(
        state.cartItems,
        state.selectedCustomer?.id,
        state.selectedPaymentMethod,
        state.isSplitPaymentEnabled,
        state.isSplitDpMode,
        state.splitPaymentLines.map { it.method },
        state.transactionDiscount,
    ) {
        delay(PAYMENT_PREVIEW_DEBOUNCE_MS)
        onRefreshPreview()
    }
}

@Preview
@Composable
private fun PriceChangedDialogPreview() {
    PriceChangedDialog(
        notice = PriceChangeNotice(expectedTotal = 650_000, actualTotal = 700_000),
        onConfirm = {},
        onDismiss = {},
    )
}
