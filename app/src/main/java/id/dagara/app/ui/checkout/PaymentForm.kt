package id.dagara.app.ui.checkout

import androidx.compose.runtime.Immutable
import id.dagara.app.data.model.CheckoutPaymentLine
import id.dagara.app.data.model.PaymentReference
import id.dagara.app.data.validation.ServerTextLimit
import id.dagara.app.data.validation.charCount
import id.dagara.app.data.validation.limitChars
import id.dagara.app.domain.pricing.PaymentType
import id.dagara.app.ui.common.parseWholeRupiahInput
import id.dagara.app.ui.common.toWholeRupiahInputText
import java.math.BigDecimal
import java.time.LocalDate

/** Rekening toko yang bisa menerima transfer. */
@Immutable
data class TransferAccount(val id: String, val bankName: String, val number: String, val holder: String) {
    /** Yang tersimpan di nota: "BCA 7890". */
    val label: String get() = PaymentReference.accountLabel(bankName, number)
}

/** Isian Bayar campur: bagian tunai, dan sisanya lewat transfer atau QRIS. */
@Immutable
data class MixedPayment(
    val cashInput: String = "",
    val otherInput: String = "",
    val otherMethod: PaymentMethod = PaymentMethod.TRANSFER,
) {
    val cash: BigDecimal get() = cashInput.toRupiahOrZero()
    val other: BigDecimal get() = otherInput.toRupiahOrZero()
}

/** Memilih cara bayar menghitung ulang totalnya, karena hanya pembayaran bertunai yang dibulatkan. Memilih yang sama tidak mengubah apa pun. */
internal fun CheckoutUiState.withPaymentMethod(method: PaymentMethod, today: LocalDate? = businessToday): CheckoutUiState {
    if (method == selectedPaymentMethod) return copy(businessToday = today)
    return withDefaultPayment()
        .copy(selectedPaymentMethod = method, businessToday = today, chosenDueDate = chosenDueDate, chosenAccountId = chosenAccountId)
        .recalculateCheckoutState(cartItems, transactionDiscount)
}

/** Isian uang untuk [total]: uang pas mengikuti total terbaru, sedangkan yang diketik kasir tidak pernah diubah. */
internal fun CheckoutUiState.amountInputFor(total: BigDecimal): String = when (selectedPaymentMethod) {
    PaymentMethod.HUTANG -> "0"
    PaymentMethod.TUNAI -> if (isExactCash) total.toWholeRupiahInputText() else amountPaidInput
    PaymentMethod.DP, PaymentMethod.CAMPUR -> amountPaidInput
    PaymentMethod.TRANSFER, PaymentMethod.QRIS -> total.toWholeRupiahInputText()
}

/** Uang yang diserahkan pembeli untuk [total]; kembalian belum dikurangi. */
internal fun CheckoutUiState.amountTendered(total: BigDecimal = finalTotal): BigDecimal = when (selectedPaymentMethod) {
    PaymentMethod.HUTANG -> BigDecimal.ZERO
    PaymentMethod.TUNAI -> if (isExactCash) total else amountPaidInput.toRupiahOrZero()
    PaymentMethod.DP -> amountPaidInput.toRupiahOrZero()
    PaymentMethod.CAMPUR -> mixedPayment.cash + mixedPayment.other
    PaymentMethod.TRANSFER, PaymentMethod.QRIS -> total
}

/**
 * Rincian pembayaran yang dikirim, sama untuk online dan offline. `null` bila satu nominal sudah cukup, seperti tunai dan QRIS.
 */
internal fun CheckoutUiState.paymentLines(total: BigDecimal = finalTotal): List<CheckoutPaymentLine>? {
    fun line(method: PaymentMethod, amount: BigDecimal) = CheckoutPaymentLine(
        method = method.apiValue(),
        amount = amount.toWholeRupiahInputText(),
        reference = savedTransferReference.takeIf { method == PaymentMethod.TRANSFER },
    )
    return when (selectedPaymentMethod) {
        PaymentMethod.CAMPUR -> listOf(line(PaymentMethod.TUNAI, mixedPayment.cash), line(mixedPayment.otherMethod, mixedPayment.other))
        PaymentMethod.DP -> if (dpMethod == PaymentMethod.TRANSFER) listOf(line(PaymentMethod.TRANSFER, amountTendered())) else null
        PaymentMethod.TRANSFER -> if (savedTransferReference != null) listOf(line(PaymentMethod.TRANSFER, total)) else null
        PaymentMethod.TUNAI, PaymentMethod.QRIS, PaymentMethod.HUTANG -> null
    }
}

/** Cara uang diterima, bila berbeda dari nama metodenya. Sudah pasti sebelum jumlahnya diketik, jadi totalnya tidak berubah saat mengetik. */
internal val CheckoutUiState.paymentLineMethods: List<PaymentMethod>?
    get() = when (selectedPaymentMethod) {
        PaymentMethod.CAMPUR -> listOf(PaymentMethod.TUNAI, mixedPayment.otherMethod)
        PaymentMethod.DP -> listOf(dpMethod)
        else -> null
    }

/** Sama dengan petunjuk preview v1; menentukan pembulatan tunai. */
internal fun CheckoutUiState.hasCashPaymentFor(paymentType: PaymentType): Boolean =
    paymentType != PaymentType.CREDIT && PaymentMethod.TUNAI in (paymentLineMethods ?: listOf(selectedPaymentMethod))

internal val CheckoutUiState.usesTransfer: Boolean
    get() = selectedPaymentMethod == PaymentMethod.TRANSFER || paymentLineMethods.orEmpty().contains(PaymentMethod.TRANSFER)

internal val CheckoutUiState.usesQris: Boolean
    get() = selectedPaymentMethod == PaymentMethod.QRIS || paymentLineMethods.orEmpty().contains(PaymentMethod.QRIS)

/** Jumlah yang harus masuk lewat QRIS; di Bayar campur hanya bagiannya. */
internal val CheckoutUiState.qrisAmount: BigDecimal
    get() = if (selectedPaymentMethod == PaymentMethod.CAMPUR) mixedPayment.other else finalTotal

internal val CheckoutUiState.transferAccount: TransferAccount?
    get() = transferAccounts.firstOrNull { it.id == chosenAccountId } ?: transferAccounts.firstOrNull()

private val CheckoutUiState.savedTransferReference: String?
    get() = PaymentReference.join(transferAccount?.label.orEmpty(), transferReference)

/** Batas ketikan referensi: cukup untuk nomor transfer bank, dan gabungannya dengan rekening selalu muat di server. */
internal val CheckoutUiState.transferReferenceLimit: Int
    get() = PaymentReference.roomFor(transferAccount?.label.orEmpty(), ServerTextLimit.PAYMENT_REFERENCE).coerceIn(0, TRANSFER_REFERENCE_LIMIT)

internal fun CheckoutUiState.withTransferReference(typed: String): CheckoutUiState = copy(
    transferReference = typed.limitChars(transferReferenceLimit),
    isTransferReferenceCut = typed.charCount() > transferReferenceLimit,
)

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

/** 25%, 50%, dan 75% dari total, dibulatkan ke ribuan; yang hasilnya bukan DP yang sah tidak ditawarkan. */
internal fun dpQuickAmounts(total: Long): List<Pair<Int, Long>> =
    listOf(25, 50, 75).map { percent -> percent to (total * percent + 50_000) / 100_000 * 1_000 }.filter { (_, amount) -> amount in 1 until total }

private fun String.toRupiahOrZero(): BigDecimal = parseWholeRupiahInput(this) ?: BigDecimal.ZERO

private const val TRANSFER_REFERENCE_LIMIT = 40
