package id.dagara.app.ui.checkout.controller

import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.PaymentMethod
import id.dagara.app.ui.checkout.TransferAccount
import id.dagara.app.ui.checkout.amountInputFor
import id.dagara.app.ui.checkout.canUseQris
import id.dagara.app.ui.checkout.recalculateCheckoutState
import id.dagara.app.ui.checkout.withPaymentMethod
import id.dagara.app.ui.checkout.withTransferReference
import id.dagara.app.ui.common.sanitizeWholeRupiahInput
import id.dagara.app.ui.common.toWholeRupiahInputText
import java.math.BigDecimal
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** Cara bayar pesanan di keranjang. */
internal class PaymentController(
    private val uiState: MutableStateFlow<CheckoutUiState>,
    private val allowChange: () -> Boolean,
    private val businessToday: () -> LocalDate,
    private val refreshCredit: () -> Unit,
) {
    fun selectPaymentMethod(method: PaymentMethod) {
        if (!allowChange()) return
        change { if (method == PaymentMethod.QRIS && !canUseQris) this else withPaymentMethod(method, businessToday()) }
        refreshCredit()
    }

    /** Uang diterima, atau jumlah DP. */
    fun onAmountPaidChanged(value: String) = changeIfAllowed { copy(amountPaidInput = value.asRupiahInput(), isExactCash = false) }

    fun useExactCash() = changeIfAllowed { copy(isExactCash = true).run { copy(amountPaidInput = amountInputFor(finalTotal)) } }

    fun chooseDueDate(date: LocalDate) = changeIfAllowed { copy(chosenDueDate = date) }

    fun chooseDpMethod(method: PaymentMethod) = changeIfAllowed { copy(dpMethod = method) }

    fun chooseTransferAccount(id: String) = changeIfAllowed {
        // Nama bank yang lebih panjang menyisakan tempat lebih sedikit untuk referensi.
        copy(chosenAccountId = id).run { withTransferReference(transferReference) }
    }

    fun onTransferReferenceChanged(value: String) = changeIfAllowed { withTransferReference(value) }

    fun onMixedCashChanged(value: String) = changeIfAllowed { copy(mixedPayment = mixedPayment.copy(cashInput = value.asRupiahInput())) }

    fun onMixedOtherChanged(value: String) = changeIfAllowed { copy(mixedPayment = mixedPayment.copy(otherInput = value.asRupiahInput())) }

    fun chooseMixedOtherMethod(method: PaymentMethod) = changeIfAllowed {
        if (method == PaymentMethod.QRIS && !canUseQris) return@changeIfAllowed this
        copy(mixedPayment = mixedPayment.copy(otherMethod = method)).recalculateCheckoutState(cartItems, transactionDiscount)
    }

    /** "Isi sisanya": total dikurangi bagian tunai. */
    fun fillMixedRest() = changeIfAllowed {
        val rest = (finalTotal - mixedPayment.cash).coerceAtLeast(BigDecimal.ZERO)
        copy(mixedPayment = mixedPayment.copy(otherInput = rest.toWholeRupiahInputText()))
    }

    /** Dari pengaturan toko; bukan pilihan kasir, jadi boleh berubah kapan saja. */
    fun onTransferAccountsChanged(accounts: List<TransferAccount>) = uiState.update { it.copy(transferAccounts = accounts) }

    private inline fun changeIfAllowed(crossinline block: CheckoutUiState.() -> CheckoutUiState) {
        if (allowChange()) change(block)
    }

    private inline fun change(crossinline block: CheckoutUiState.() -> CheckoutUiState) = uiState.update { it.block().copy(errorEvent = null) }

    private fun String.asRupiahInput(): String = sanitizeWholeRupiahInput(this, MAX_CASH_INPUT_LENGTH)

    private companion object {
        const val MAX_CASH_INPUT_LENGTH = 12
    }
}
