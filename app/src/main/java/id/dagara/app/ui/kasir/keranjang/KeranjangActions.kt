package id.dagara.app.ui.kasir.keranjang

import androidx.compose.runtime.Immutable
import id.dagara.app.ui.checkout.DiscountTarget
import java.math.BigDecimal

/** Semua yang bisa dilakukan di Keranjang, sama untuk HP dan panel tablet. */
@Immutable
internal data class KeranjangActions(
    val onPickCustomer: () -> Unit = {},
    /** Tombol tambah (1) dan kurang (-1); mengurangi sampai habis berarti menghapus barangnya. */
    val onStepQuantity: (cartItemId: String, step: Int) -> Unit = { _, _ -> },
    val onTypeQuantity: (cartItemId: String, quantity: BigDecimal) -> Unit = { _, _ -> },
    /** Selesai mengetik jumlah. */
    val onQuantityTyped: (cartItemId: String) -> Unit = {},
    val onChangeUnit: (cartItemId: String, toSecondary: Boolean) -> Unit = { _, _ -> },
    val onOpenDiscount: (DiscountTarget) -> Unit = {},
    val onHold: () -> Unit = {},
    val onPay: () -> Unit = {},
    val onRecheck: () -> Unit = {},
    val onOpenShift: () -> Unit = {},
    val onOpenParked: () -> Unit = {},
    val onSaveQuotation: () -> Unit = {},
    val onClear: () -> Unit = {},
    /** Menutup kotak merah, atau mencoba lagi memeriksa shift. */
    val onCloseFailure: () -> Unit = {},
    val onRetryShift: () -> Unit = {},
    val onCloseUnreadable: () -> Unit = {},
)
