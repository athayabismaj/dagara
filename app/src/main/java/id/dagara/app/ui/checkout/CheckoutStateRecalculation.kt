package id.dagara.app.ui.checkout

import id.dagara.app.data.model.CheckoutDiscount
import id.dagara.app.domain.pricing.PaymentType
import id.dagara.app.ui.common.parseWholeRupiahInput
import id.dagara.app.ui.common.toWholeRupiahInputText
import java.math.BigDecimal

/**
 * Hitung ulang keranjang dengan mesin harga lokal ([CartPricing]). Ongkir pengiriman tidak
 * termasuk total transaksi karena `/api/v1` tidak mengenal ongkir (dicatat di catatan transaksi).
 */
internal fun CheckoutUiState.recalculateCheckoutState(
    items: List<CartItem>,
    discount: CheckoutDiscount?,
    preserveAmbiguousCheckout: Boolean = false,
): CheckoutUiState {
    val paymentType = CartPricing.paymentTypeOf(this)
    val outcome = CartPricing.price(
        items = items,
        transactionDiscount = discount,
        customerId = selectedCustomer?.id,
        isContractor = selectedCustomer?.isContractor == true,
        paymentType = paymentType,
        hasCashPayment = hasCashPaymentFor(paymentType),
        settings = CartPricing.settingsOf(this),
    )
    val result = outcome?.result
    val finalTotal = BigDecimal.valueOf(result?.total ?: 0L)
    return copy(
        cartItems = outcome?.items ?: items,
        subtotal = BigDecimal.valueOf(result?.grossSubtotal ?: 0L),
        itemDiscountTotal = BigDecimal.valueOf(result?.itemDiscountTotal ?: 0L),
        transactionDiscount = discount,
        transactionDiscountAmount = BigDecimal.valueOf(result?.transactionDiscountAmount ?: 0L),
        totalDiscount = BigDecimal.valueOf(result?.totalDiscount ?: 0L),
        taxableBase = BigDecimal.valueOf(result?.taxableBase ?: 0L),
        taxAmount = BigDecimal.valueOf(result?.taxAmount ?: 0L),
        roundingAmount = BigDecimal.valueOf(result?.roundingAmount ?: 0L),
        finalTotal = finalTotal,
        localPricing = result,
        checkoutPreview = null,
        approvedManagerApprovalId = null,
        hasAmbiguousCheckout = if (preserveAmbiguousCheckout) hasAmbiguousCheckout else false,
        isPreviewLoading = false,
        amountPaidInput = when (selectedPaymentMethod) {
            PaymentMethod.HUTANG -> "0"
            PaymentMethod.DP -> amountPaidInput
            else -> finalTotal.toWholeRupiahInputText()
        },
        errorEvent = null,
    )
}

/** Sama dengan petunjuk preview v1: kredit tanpa tunai; split → ada baris tunai; DP → tunai. */
internal fun CheckoutUiState.hasCashPaymentFor(paymentType: PaymentType): Boolean = when {
    paymentType == PaymentType.CREDIT -> false
    isSplitPaymentEnabled -> splitPaymentLines.any {
        it.method == PaymentMethod.TUNAI && (parseWholeRupiahInput(it.amountInput) ?: BigDecimal.ZERO) > BigDecimal.ZERO
    }
    paymentType == PaymentType.DOWN_PAYMENT -> true
    else -> selectedPaymentMethod == PaymentMethod.TUNAI
}
