package id.dagara.app.ui.checkout

import id.dagara.app.domain.pricing.PaymentType
import id.dagara.app.ui.common.toWholeRupiahInputText
import java.math.BigDecimal

/** Pesanan di keranjang sebagai pesanan parkir; identitasnya tidak berubah. */
private fun CheckoutUiState.toHeldCart(note: String) = HeldCart(
    id = activeOrderId,
    note = note,
    customer = selectedCustomer,
    items = cartItems,
    transactionDiscount = transactionDiscount,
    deliveryFee = deliveryFee,
    deliveryAddress = deliveryAddress,
    deliveryCourier = deliveryCourier,
    deliveryFleet = deliveryFleet,
    deliveryRecipientPhone = deliveryRecipientPhone,
    deliveryVehiclePlate = deliveryVehiclePlate,
    deliverySpecialInstructions = deliverySpecialInstructions,
    isDeliveryEnabled = isDeliveryEnabled,
    subtotal = subtotal,
    finalTotal = finalTotal,
    quotationId = activeQuotationId,
    quotationNumber = activeQuotationNumber,
    discountApproval = discountApproval,
)

/**
 * Pembayaran kembali ke bawaan (Tunai). Cara bayar milik satu pesanan saja: bila terbawa ke pesanan berikutnya, totalnya
 * salah karena pembulatan tunai ikut atau tidak ikut dihitung.
 */
internal fun CheckoutUiState.withDefaultPayment(): CheckoutUiState = copy(
    selectedPaymentMethod = PaymentMethod.TUNAI,
    amountPaidInput = "",
    isExactCash = true,
    dpMethod = PaymentMethod.TUNAI,
    mixedPayment = MixedPayment(),
    chosenAccountId = null,
    transferReference = "",
    isTransferReferenceCut = false,
    priceChangeNotice = null,
    chosenDueDate = null,
)

internal fun CheckoutUiState.withActiveOrderParked(note: String): CheckoutUiState {
    if (cartItems.isEmpty()) return this
    val resolvedNote = note.trim().ifBlank {
        selectedCustomer?.name?.let { "Pesanan $it" } ?: "Pesanan #${heldCarts.size + 1}"
    }
    return copy(
        heldCarts = heldCarts + withTotalOfDefaultPayment().toHeldCart(resolvedNote),
        isHoldCartDialogOpen = false,
        quickFeedbackMessage = "\"$resolvedNote\" ditahan. Buka lagi di Transaksi diparkir.",
    ).withEmptyCart()
}

/** Total yang akan tampil saat pesanan dimuat lagi. Pesanan belum pasti memakai total yang sudah terkirim. */
private fun CheckoutUiState.withTotalOfDefaultPayment(): CheckoutUiState =
    if (hasAmbiguousCheckout || (selectedPaymentMethod == PaymentMethod.TUNAI)) {
        this
    } else {
        withDefaultPayment().recalculateCheckoutState(items = cartItems, discount = transactionDiscount)
    }

/**
 * Hitung ulang total di daftar parkir dengan pajak dan pembulatan toko. Draf dibaca sebelum pengaturan toko termuat, jadi
 * totalnya baru benar setelah ini. Pesanan yang belum pasti tidak disentuh.
 */
internal fun CheckoutUiState.withParkedTotalsRefreshed(): CheckoutUiState = copy(
    heldCarts = heldCarts.map { held ->
        if (held.id in uncertainOrderIds) return@map held
        val result = CartPricing.price(
            items = held.items,
            transactionDiscount = held.transactionDiscount,
            customerId = held.customer?.id,
            isContractor = held.customer?.isContractor == true,
            paymentType = PaymentType.PAID,
            hasCashPayment = true,
            settings = CartPricing.settingsOf(this),
        )?.result ?: return@map held
        held.copy(
            subtotal = BigDecimal.valueOf(result.grossSubtotal),
            finalTotal = BigDecimal.valueOf(result.total),
        )
    },
)

/** Buka pesanan parkir; keranjang yang sedang terisi otomatis diparkir dulu agar tidak hilang. */
internal fun CheckoutUiState.withParkedOrderResumed(heldCartId: String): CheckoutUiState {
    val target = heldCarts.firstOrNull { it.id == heldCartId } ?: return this
    val others = heldCarts.filterNot { it.id == heldCartId }
    val swapped = if (cartItems.isEmpty()) {
        others
    } else {
        others + withTotalOfDefaultPayment().toHeldCart(selectedCustomer?.name?.let { "Tukar ($it)" } ?: "Tukar Pesanan #${others.size + 1}")
    }
    return withDefaultPayment().copy(
        activeOrderId = target.id,
        heldCarts = swapped,
        isHeldCartsSheetOpen = false,
        selectedCustomer = target.customer,
        customerSearchQuery = target.customer?.name.orEmpty(),
        isDeliveryEnabled = target.isDeliveryEnabled,
        deliveryFee = target.deliveryFee,
        deliveryFeeInput = if (target.deliveryFee > BigDecimal.ZERO) target.deliveryFee.toWholeRupiahInputText() else "",
        deliveryAddress = target.deliveryAddress,
        deliveryCourier = target.deliveryCourier,
        deliveryFleet = target.deliveryFleet,
        deliveryRecipientPhone = target.deliveryRecipientPhone,
        deliveryVehiclePlate = target.deliveryVehiclePlate,
        deliverySpecialInstructions = target.deliverySpecialInstructions,
        activeQuotationId = target.quotationId,
        activeQuotationNumber = target.quotationNumber,
        discountApproval = target.discountApproval,
        quickFeedbackMessage = "Pesanan \"${target.note}\" dimuat ke keranjang.",
    ).recalculateCheckoutState(items = target.items, discount = target.transactionDiscount)
}

/** Keranjang kosong untuk pesanan berikutnya; RAB, pelanggan, diskon, dan pengiriman pesanan sebelumnya dilepas. */
internal fun CheckoutUiState.withEmptyCart(): CheckoutUiState = withDefaultPayment().copy(
    selectedCustomer = null,
    customerSearchQuery = "",
    isDeliveryEnabled = false,
    deliveryFee = BigDecimal.ZERO,
    deliveryFeeInput = "",
    deliveryAddress = "",
    deliveryCourier = "",
    deliveryFleet = "",
    deliveryRecipientPhone = "",
    deliveryVehiclePlate = "",
    deliverySpecialInstructions = "",
    activeQuotationId = null,
    activeQuotationNumber = null,
    discountApproval = null,
).recalculateCheckoutState(items = emptyList(), discount = null)

internal fun CheckoutUiState.itemsOfOrder(orderId: String): List<CartItem> = when (orderId) {
    activeOrderId -> cartItems
    else -> heldCarts.firstOrNull { it.id == orderId }?.items.orEmpty()
}

/**
 * Pesanan [orderId] sudah tersimpan: hanya pesanan itu yang keluar. Layar berhasilnya hanya tampil untuk pesanan di keranjang;
 * pesanan yang ditahan cukup diberitahukan supaya pembeli yang sedang dilayani tidak terganggu.
 */
internal fun CheckoutUiState.withOrderSold(orderId: String, sale: CompletedSale?): CheckoutUiState {
    val remainingUncertain = uncertainOrderIds - orderId
    if (orderId == activeOrderId) {
        return resetAfterSuccessfulCheckout().copy(uncertainOrderIds = remainingUncertain, completedSale = sale)
    }
    val note = heldCarts.firstOrNull { it.id == orderId }?.note
    val receipt = sale?.receiptNumber?.takeIf(String::isNotEmpty)?.let { ", $it" }.orEmpty()
    return copy(
        products = products.withSoldStockDeducted(soldBaseQuantities(itemsOfOrder(orderId))),
        heldCarts = heldCarts.filterNot { it.id == orderId },
        uncertainOrderIds = remainingUncertain,
        isHeldCartsSheetOpen = false,
        quickFeedbackMessage = note?.let { "Pesanan \"$it\" sudah tersimpan$receipt." } ?: quickFeedbackMessage,
    )
}
