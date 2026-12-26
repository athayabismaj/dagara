package id.dagara.app.ui.checkout

import id.dagara.app.ui.common.toWholeRupiahInputText
import java.math.BigDecimal
import java.time.LocalDate

/** Memilih cara bayar menghitung ulang totalnya, karena hanya pembayaran bertunai yang dibulatkan. Memilih yang sama tidak mengubah apa pun. */
internal fun CheckoutUiState.withPaymentMethod(method: PaymentMethod, today: LocalDate? = businessToday): CheckoutUiState {
    if (method == selectedPaymentMethod && !isSplitPaymentEnabled) return copy(businessToday = today)
    return copy(
        selectedPaymentMethod = method,
        businessToday = today,
        isExactCash = true,
        amountPaidInput = "",
        isSplitPaymentEnabled = false,
        isSplitDpMode = false,
        splitPaymentLines = emptyList(),
    ).recalculateCheckoutState(cartItems, transactionDiscount)
}

/** Isian uang untuk [total]: uang pas mengikuti total terbaru, sedangkan yang diketik kasir tidak pernah diubah. */
internal fun CheckoutUiState.amountInputFor(total: BigDecimal): String = when (selectedPaymentMethod) {
    PaymentMethod.HUTANG -> "0"
    PaymentMethod.DP -> amountPaidInput
    PaymentMethod.TUNAI -> if (isExactCash) total.toWholeRupiahInputText() else amountPaidInput
    PaymentMethod.TRANSFER, PaymentMethod.QRIS -> total.toWholeRupiahInputText()
}

/** Dua uang bulat berikutnya di atas [total] yang wajar diserahkan pembeli. */
internal fun cashQuickAmounts(total: Long): List<Long> {
    if (total <= 0) return emptyList()
    val steps = when {
        total < 20_000 -> listOf(5_000L, 10_000L, 20_000L, 50_000L)
        total < 1_000_000 -> listOf(10_000L, 50_000L, 100_000L)
        else -> listOf(50_000L, 100_000L, 500_000L)
    }
    return steps.map { step -> (total / step + 1) * step }.distinct().sorted().take(2)
}
