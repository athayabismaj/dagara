package id.dagara.app.ui.checkout

import id.dagara.app.data.model.CheckoutPreview
import id.dagara.app.data.model.CheckoutPreviewCommand
import id.dagara.app.data.model.CheckoutSubmitItem
import id.dagara.app.data.repository.v1.CheckoutV1Errors
import id.dagara.app.data.repository.v1.CheckoutV1PaymentMapper
import id.dagara.app.data.repository.v1.PriceChangeNotice
import id.dagara.app.ui.common.toWholeRupiahInputText
import java.math.BigDecimal

internal enum class CheckoutPreviewDecision {
    FINAL_CHECKOUT,
    MANAGER_APPROVAL,
}

internal fun CheckoutPreview.nextStep(): CheckoutPreviewDecision =
    if (approvalRequired) CheckoutPreviewDecision.MANAGER_APPROVAL
    else CheckoutPreviewDecision.FINAL_CHECKOUT

/**
 * Harga barang berubah antara preview yang dilihat kasir dan preview final sebelum submit:
 * jangan tagih diam-diam, tampilkan dialog harga berubah. Dibandingkan `netTotal` (nilai barang
 * setelah diskon) agar pergantian metode bayar yang hanya mengubah pembulatan tunai tidak memicu dialog.
 */
internal fun detectPriceChangeBeforeSubmit(shown: CheckoutPreview?, fresh: CheckoutPreview): PriceChangeNotice? {
    if (shown == null || shown.netTotal.compareTo(fresh.netTotal) == 0) return null
    return PriceChangeNotice(
        expectedTotal = shown.serverTotal ?: shown.netTotal.toLong(),
        actualTotal = fresh.serverTotal ?: fresh.netTotal.toLong(),
    )
}

internal fun CheckoutUiState.canStartCheckout(): Boolean = !isLoading && !isPreviewLoading && checkingOrderId == null

internal fun requiresFreshDiscountPreview(errorCode: String): Boolean = errorCode in setOf(
    "DISCOUNT_APPROVAL_SCOPE_MISMATCH",
    "MANAGER_APPROVAL_SCOPE_MISMATCH",
    "MANAGER_APPROVAL_EXPIRED",
    "MANAGER_APPROVAL_ALREADY_USED",
    "MANAGER_APPROVAL_NOT_FOUND",
    "MANAGER_APPROVAL_REQUESTER_MISMATCH",
    "MANAGER_APPROVAL_ACTION_MISMATCH",
    "MANAGER_APPROVAL_REQUIRED",
    CheckoutV1Errors.DISCOUNT_APPROVAL_REQUIRED,
    "INVALID_DISCOUNT",
    "DISCOUNT_EXCEEDS_AMOUNT",
) || errorCode in CheckoutV1Errors.FRESH_PREVIEW_CODES

/**
 * Preview v1 butuh paymentType + hasCashPayment agar total (pembulatan tunai, aturan kredit/DP)
 * sama persis dengan checkout; total itu dikirim balik sebagai `expectedTotal`.
 */
internal fun CheckoutUiState.buildPreviewCommand(
    items: List<CheckoutSubmitItem>,
    paymentMethod: PaymentMethod,
): CheckoutPreviewCommand {
    val methodValue = if (isSplitPaymentEnabled) {
        if (isSplitDpMode) PaymentMethod.DP.apiValue() else ""
    } else {
        paymentMethod.apiValue()
    }
    val (paymentType, hasCash) = CheckoutV1PaymentMapper.previewHints(
        paymentMethod = methodValue,
        splitMethods = splitPaymentLines.map { it.method.apiValue() }.takeIf { isSplitPaymentEnabled },
    )
    return CheckoutPreviewCommand(
        items = items,
        transactionDiscount = transactionDiscount,
        customerId = selectedCustomer?.id,
        paymentType = paymentType,
        hasCashPayment = hasCash,
        quotationId = activeQuotationId?.takeIf(String::isNotBlank),
    )
}

/**
 * Total yang harus dibayar menurut server: `total` preview v1 (sudah termasuk pajak dan pembulatan tunai
 * sesuai `hasCashPayment`). `netTotal` hanya nilai barang setelah diskon (sebelum pajak).
 */
internal val CheckoutPreview.payableTotal: BigDecimal
    get() = serverTotal?.let(BigDecimal::valueOf) ?: netTotal

internal fun CheckoutUiState.withAuthoritativePreview(preview: CheckoutPreview): CheckoutUiState = copy(
    subtotal = preview.grossSubtotal,
    itemDiscountTotal = preview.itemDiscountTotal,
    transactionDiscountAmount = preview.transactionDiscountAmount,
    totalDiscount = preview.totalDiscountAmount,
    // Tanpa ini baris PPN dan pembulatan di Rincian masih hitungan HP, sehingga jumlahnya bisa berbeda dari total server.
    taxableBase = if (preview.serverTotal != null) preview.taxableBase else taxableBase,
    taxAmount = if (preview.serverTotal != null) preview.taxAmount else taxAmount,
    roundingAmount = if (preview.serverTotal != null) preview.payableTotal - preview.totalWithTax else roundingAmount,
    finalTotal = preview.payableTotal,
    checkoutPreview = preview,
    amountPaidInput = when (selectedPaymentMethod) {
        PaymentMethod.HUTANG -> "0"
        PaymentMethod.DP -> amountPaidInput
        // Uang tunai kasir dipertahankan bila cukup (kembalian tidak hilang saat preview ulang).
        PaymentMethod.TUNAI -> amountPaidInput
            .takeIf { typed -> typed.toBigDecimalOrNull()?.let { it >= preview.payableTotal } == true }
            ?: preview.payableTotal.toWholeRupiahInputText()
        else -> preview.payableTotal.toWholeRupiahInputText()
    },
    isPreviewLoading = false,
    errorEvent = null,
    priceChangeNotice = null,
)
