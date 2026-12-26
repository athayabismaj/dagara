package id.dagara.app.ui.kasir.bayar

import androidx.compose.runtime.Immutable
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.CreditStatus
import id.dagara.app.ui.checkout.PaymentMethod
import id.dagara.app.ui.checkout.changeAmount
import id.dagara.app.ui.checkout.creditStatus
import id.dagara.app.ui.checkout.newDebt
import id.dagara.app.ui.checkout.paymentProblem
import id.dagara.app.ui.checkout.productKindCount
import id.dagara.app.ui.checkout.toQuantityText
import id.dagara.app.ui.checkout.usesQris
import id.dagara.app.ui.common.toRupiahText
import id.dagara.app.ui.kasir.jual.KasirPayBar
import id.dagara.app.ui.kasir.jual.cartProblems
import id.dagara.app.ui.kasir.jual.needShift
import id.dagara.app.ui.kasir.jual.shortLabel
import id.dagara.app.ui.kasir.jual.shortTimeText
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId

internal val PaymentMethod.label: String
    get() = when (this) {
        PaymentMethod.TUNAI -> "Tunai"
        PaymentMethod.TRANSFER -> "Transfer"
        PaymentMethod.QRIS -> "QRIS"
        PaymentMethod.HUTANG -> "Tempo"
        PaymentMethod.DP -> "DP"
        PaymentMethod.CAMPUR -> "Bayar campur"
    }

/** Bilah bawah Pembayaran. */
@Immutable
internal sealed interface BayarBar {
    data class Ready(val label: String, val amount: BigDecimal, val button: String) : BayarBar

    /** [message] adalah sebab tombolnya belum bisa ditekan. */
    data class Incomplete(val message: String, val button: String) : BayarBar

    data class Saving(val total: BigDecimal) : BayarBar

    data class Uncertain(val total: BigDecimal, val isChecking: Boolean) : BayarBar

    data class NeedShift(val shift: KasirPayBar.NeedShift) : BayarBar
}

/** Isian terkunci selama pesanannya sedang disimpan atau belum pasti tersimpan. */
internal val CheckoutUiState.isPaymentLocked: Boolean get() = isLoading || hasAmbiguousCheckout

internal fun CheckoutUiState.bayarBar(): BayarBar {
    val button = if (usesQris) "Uang sudah masuk" else "Selesaikan pembayaran"
    val problem = cartProblems().shortLabel() ?: paymentProblem()
    return when {
        hasAmbiguousCheckout -> BayarBar.Uncertain(finalTotal, isChecking = isLoading || checkingOrderId == activeOrderId)
        isLoading -> BayarBar.Saving(finalTotal)
        !hasActiveCashSession && !isCashSessionLoading -> BayarBar.NeedShift(needShift())
        problem != null -> BayarBar.Incomplete(problem, button)
        else -> when (selectedPaymentMethod) {
            PaymentMethod.TUNAI, PaymentMethod.CAMPUR -> BayarBar.Ready("Kembalian", changeAmount, button)
            PaymentMethod.TRANSFER -> BayarBar.Ready("Total transfer", finalTotal, button)
            PaymentMethod.QRIS -> BayarBar.Ready("Harus dibayar", finalTotal, button)
            PaymentMethod.HUTANG -> BayarBar.Ready("Dicatat sebagai piutang", finalTotal, button)
            PaymentMethod.DP -> BayarBar.Ready("Sisa jadi piutang", newDebt, button)
        }
    }
}

/** "2 barang · termasuk PPN 11%". Pajak yang sudah ada di dalam harga ditulis "sudah termasuk". */
internal fun CheckoutUiState.totalCaption(): String = listOfNotNull(
    "${cartItems.productKindCount()} barang",
    if (taxEnabled) {
        val prefix = if (taxMode.equals("INCLUDE", ignoreCase = true)) "sudah termasuk" else "termasuk"
        "$prefix ${taxLabel.ifBlank { "PPN" }} ${taxRate.toQuantityText()}%"
    } else {
        null
    },
).joinToString(" · ")

/** Kartu Sisa batas kredit; pelanggan tanpa batas tidak punya kartu ini. */
@Immutable
internal data class BatasKredit(
    val left: BigDecimal,
    val detail: String,
    val dataTime: String,
    val note: String?,
    val status: CreditStatus,
)

internal fun CheckoutUiState.batasKredit(device: String, now: Instant, zone: ZoneId): BatasKredit? {
    val credit = customerCredit?.takeIf { it.customerId == selectedCustomer?.id && it.hasLimit } ?: return null
    val isDp = selectedPaymentMethod == PaymentMethod.DP
    val debt = "${if (isDp) "Sisa" else "Total"} ${newDebt.toRupiahText()}"
    return BatasKredit(
        left = credit.left,
        detail = "Batas ${credit.limit.toRupiahText()}, terpakai ${credit.used.toRupiahText()}",
        dataTime = "Data per ${Instant.ofEpochMilli(credit.dataAtMillis).shortTimeText(now, zone)}" +
            if (credit.unsent.signum() > 0) ", ditambah ${credit.unsent.toRupiahText()} yang belum terkirim dari $device" else "",
        note = when (creditStatus) {
            CreditStatus.FINE -> null
            CreditStatus.REFUSED -> "Belum bisa dilanjutkan. $debt melewati sisa batas ${credit.left.toRupiahText()}. " +
                "${if (isDp) "Naikkan DP" else "Terima DP"} atau pilih metode lain."
            CreditStatus.EXCEEDED -> if (isOfflineMode) {
                "$debt melewati batas menurut data terakhir di $device. Pemilik akan meninjaunya setelah terkirim."
            } else {
                "$debt melewati batas menurut data di $device. Server memeriksanya lagi saat disimpan."
            }
        },
        status = creditStatus,
    )
}
