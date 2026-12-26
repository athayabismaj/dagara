package id.dagara.app.ui.checkout.controller

import id.dagara.app.data.validation.ServerTextLimit
import id.dagara.app.data.validation.limitChars
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.PaymentMethod
import id.dagara.app.ui.checkout.SplitPaymentLineUi
import id.dagara.app.ui.checkout.canUseQris
import id.dagara.app.ui.checkout.recalculateCheckoutState
import id.dagara.app.ui.common.UiText
import id.dagara.app.ui.common.parseWholeRupiahInput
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
    fun selectPaymentMethod(paymentMethod: PaymentMethod) {
        if (!allowChange()) return
        uiState.update { state ->
            val updated = state.copy(
                selectedPaymentMethod = paymentMethod,
                businessToday = businessToday(),
                isSplitPaymentEnabled = false,
                isSplitDpMode = false,
            ).recalculateCheckoutState(state.cartItems, state.transactionDiscount)
            updated.copy(
                amountPaidInput = when (paymentMethod) {
                    PaymentMethod.HUTANG -> "0"
                    PaymentMethod.DP -> {
                        if (state.selectedPaymentMethod == PaymentMethod.DP) state.amountPaidInput else ""
                    }
                    else -> updated.finalTotal.toWholeRupiahInputText()
                }
            )
        }
        refreshCredit()
    }

    fun onAmountPaidChanged(value: String) {
        if (!allowChange()) return
        uiState.update { state ->
            state.copy(amountPaidInput = sanitizeWholeRupiahInput(value, MAX_CASH_INPUT_LENGTH), errorEvent = null)
        }
    }

    fun chooseDueDate(date: LocalDate) {
        if (!allowChange()) return
        uiState.update { it.copy(chosenDueDate = date, errorEvent = null) }
    }

    fun toggleSplitPayment(enabled: Boolean) {
        if (!allowChange()) return
        uiState.update { state ->
            if (!enabled) {
                state.copy(
                    isSplitPaymentEnabled = false,
                    isSplitDpMode = false,
                    errorEvent = null
                ).recalculateCheckoutState(state.cartItems, state.transactionDiscount)
            } else {
                val existingLines = state.splitPaymentLines
                val starterLines = if (existingLines.isNotEmpty()) {
                    existingLines
                } else {
                    val primaryMethod = if (state.selectedPaymentMethod in setOf(PaymentMethod.TUNAI, PaymentMethod.TRANSFER, PaymentMethod.QRIS)) {
                        state.selectedPaymentMethod
                    } else {
                        PaymentMethod.TUNAI
                    }
                    val secondaryMethod = when {
                        primaryMethod != PaymentMethod.TUNAI -> PaymentMethod.TUNAI
                        state.canUseQris -> PaymentMethod.QRIS
                        else -> PaymentMethod.TRANSFER
                    }
                    listOf(
                        SplitPaymentLineUi(
                            method = primaryMethod,
                            amountInput = state.finalTotal.stripTrailingZeros().toPlainString()
                        ),
                        SplitPaymentLineUi(
                            method = secondaryMethod,
                            amountInput = "0"
                        )
                    )
                }
                state.copy(
                    isSplitPaymentEnabled = true,
                    splitPaymentLines = starterLines,
                    errorEvent = null
                ).recalculateCheckoutState(state.cartItems, state.transactionDiscount)
            }
        }
    }

    fun setSplitDpMode(enabled: Boolean) {
        if (!allowChange()) return
        uiState.update { it.copy(isSplitDpMode = enabled, errorEvent = null) }
    }

    fun addSplitPaymentLine(method: PaymentMethod = PaymentMethod.TRANSFER) {
        if (!allowChange()) return
        uiState.update { state ->
            if (state.splitPaymentLines.size >= 5) return@update state
            val preferredMethod = if (method == PaymentMethod.TUNAI && state.splitPaymentLines.any { it.method == PaymentMethod.TUNAI }) {
                PaymentMethod.TRANSFER
            } else {
                method
            }
            val currentPaid = state.splitPaymentLines.fold(BigDecimal.ZERO) { acc, line ->
                acc.add(parseWholeRupiahInput(line.amountInput) ?: BigDecimal.ZERO)
            }
            val remaining = state.finalTotal.subtract(currentPaid).coerceAtLeast(BigDecimal.ZERO)
            val newLines = state.splitPaymentLines + SplitPaymentLineUi(
                method = preferredMethod,
                amountInput = if (remaining > BigDecimal.ZERO) remaining.stripTrailingZeros().toPlainString() else "0"
            )
            state.copy(splitPaymentLines = newLines, errorEvent = null)
                .recalculateCheckoutState(state.cartItems, state.transactionDiscount)
        }
    }

    fun removeSplitPaymentLine(lineId: String) {
        if (!allowChange()) return
        uiState.update { state ->
            if (state.splitPaymentLines.size <= 1) return@update state
            val newLines = state.splitPaymentLines.filterNot { it.id == lineId }
            state.copy(splitPaymentLines = newLines, errorEvent = null)
                .recalculateCheckoutState(state.cartItems, state.transactionDiscount)
        }
    }

    fun updateSplitPaymentLineMethod(lineId: String, method: PaymentMethod) {
        if (method !in setOf(PaymentMethod.TUNAI, PaymentMethod.TRANSFER, PaymentMethod.QRIS)) return
        if (!allowChange()) return
        uiState.update { state ->
            if (method == PaymentMethod.TUNAI && state.splitPaymentLines.any { it.id != lineId && it.method == PaymentMethod.TUNAI }) {
                return@update state.copy(errorEvent = UiText.DynamicString("Maksimal 1 baris pembayaran Tunai dalam split payment."))
            }
            val newLines = state.splitPaymentLines.map { line ->
                if (line.id == lineId) line.copy(method = method) else line
            }
            state.copy(splitPaymentLines = newLines, errorEvent = null)
                .recalculateCheckoutState(state.cartItems, state.transactionDiscount)
        }
    }

    fun updateSplitPaymentLineAmount(lineId: String, value: String) {
        if (!allowChange()) return
        uiState.update { state ->
            val sanitized = sanitizeWholeRupiahInput(value, MAX_CASH_INPUT_LENGTH)
            val newLines = state.splitPaymentLines.map { line ->
                if (line.id == lineId) line.copy(amountInput = sanitized) else line
            }
            state.copy(splitPaymentLines = newLines, errorEvent = null)
                .recalculateCheckoutState(state.cartItems, state.transactionDiscount)
        }
    }

    fun updateSplitPaymentLineReference(lineId: String, reference: String) {
        if (!allowChange()) return
        uiState.update { state ->
            val newLines = state.splitPaymentLines.map { line ->
                if (line.id == lineId) line.copy(reference = reference.limitChars(ServerTextLimit.PAYMENT_REFERENCE)) else line
            }
            state.copy(splitPaymentLines = newLines)
        }
    }

    private companion object {
        const val MAX_CASH_INPUT_LENGTH = 12
    }
}
