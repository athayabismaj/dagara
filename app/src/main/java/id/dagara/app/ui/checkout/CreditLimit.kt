package id.dagara.app.ui.checkout

import id.dagara.app.data.model.CheckoutSubmitCommand
import id.dagara.app.ui.common.parseWholeRupiahInput
import java.math.BigDecimal

internal const val CREDIT_EXCEEDED_OFFLINE_MESSAGE =
    "Melewati batas kredit menurut data terakhir di HP ini. Pemilik akan meninjaunya setelah terkirim."

internal enum class CreditStatus { FINE, EXCEEDED, REFUSED }

/** Bagian tagihan yang menjadi piutang bila pesanan ini diselesaikan sekarang. */
internal val CheckoutUiState.newDebt: BigDecimal
    get() = when {
        !isOnCredit -> BigDecimal.ZERO
        isSplitPaymentEnabled -> finalTotal - splitPaymentLines.sumOf { parseWholeRupiahInput(it.amountInput) ?: BigDecimal.ZERO }
        selectedPaymentMethod == PaymentMethod.DP -> finalTotal - (parseWholeRupiahInput(amountPaidInput) ?: BigDecimal.ZERO)
        else -> finalTotal
    }.coerceAtLeast(BigDecimal.ZERO)

/** [CreditStatus.REFUSED] hanya dari data yang baru dijawab server; selain itu kasir cukup diperingatkan dan server memutuskan. */
internal val CheckoutUiState.creditStatus: CreditStatus
    get() {
        val credit = customerCredit?.takeIf { it.customerId == selectedCustomer?.id } ?: return CreditStatus.FINE
        return when {
            !isOfflineMode && credit.isRefusedByServer(newDebt) -> CreditStatus.REFUSED
            credit.isExceededBy(newDebt) -> CreditStatus.EXCEEDED
            else -> CreditStatus.FINE
        }
    }

/** Piutang yang dibuat kiriman ini di server. */
internal fun CheckoutSubmitCommand.newDebt(): BigDecimal {
    if (dueDays == null || expectedTotal == null) return BigDecimal.ZERO
    val total = expectedTotal.toBigDecimal()
    return when (paymentMethod) {
        PaymentMethod.HUTANG.apiValue() -> total
        PaymentMethod.DP.apiValue() -> (total - (amountPaid.toBigDecimalOrNull() ?: total)).coerceAtLeast(BigDecimal.ZERO)
        else -> BigDecimal.ZERO
    }
}
