package id.dagara.app.ui.kasir.bayar

import androidx.compose.runtime.Immutable
import id.dagara.app.ui.checkout.PaymentMethod
import id.dagara.app.ui.kasir.keranjang.KeranjangActions
import java.time.LocalDate

/** Semua yang bisa dilakukan di Pembayaran, sama untuk HP dan tablet. */
@Immutable
internal data class BayarActions(
    val onBack: () -> Unit = {},
    val onToKasir: () -> Unit = {},
    val onSelectMethod: (PaymentMethod) -> Unit = {},
    /** Uang diterima, atau jumlah DP. */
    val onAmountChanged: (String) -> Unit = {},
    val onExactCash: () -> Unit = {},
    val onPickCustomer: () -> Unit = {},
    val onDueDateChosen: (LocalDate) -> Unit = {},
    val onDpMethodChosen: (PaymentMethod) -> Unit = {},
    val onAccountChosen: (String) -> Unit = {},
    val onReferenceChanged: (String) -> Unit = {},
    val onMixedCashChanged: (String) -> Unit = {},
    val onMixedOtherChanged: (String) -> Unit = {},
    val onMixedMethodChosen: (PaymentMethod) -> Unit = {},
    val onFillMixedRest: () -> Unit = {},
    val onDownloadQris: () -> Unit = {},
    val delivery: PengirimanActions = PengirimanActions(),
    val onPay: () -> Unit = {},
    val onHold: () -> Unit = {},
    val onRecheck: () -> Unit = {},
    val onOpenShift: () -> Unit = {},
    /** Pelanggan dan diskon nota di panel kanan tablet. */
    val cart: KeranjangActions = KeranjangActions(),
)

@Immutable
internal data class PengirimanActions(
    val onToggle: (Boolean) -> Unit = {},
    val onFleetChosen: (String) -> Unit = {},
    val onAddressChanged: (String) -> Unit = {},
    val onPhoneChanged: (String) -> Unit = {},
    val onDriverChanged: (String) -> Unit = {},
    val onPlateChanged: (String) -> Unit = {},
    val onFeeChanged: (String) -> Unit = {},
    val onInstructionsChanged: (String) -> Unit = {},
)
