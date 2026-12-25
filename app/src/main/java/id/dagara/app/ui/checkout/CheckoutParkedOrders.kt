package id.dagara.app.ui.checkout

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
)

internal fun CheckoutUiState.withActiveOrderParked(note: String): CheckoutUiState {
    if (cartItems.isEmpty()) return this
    val resolvedNote = note.trim().ifBlank {
        selectedCustomer?.name?.let { "Pesanan $it" } ?: "Pesanan #${heldCarts.size + 1}"
    }
    return copy(
        heldCarts = heldCarts + toHeldCart(resolvedNote),
        isHoldCartDialogOpen = false,
        quickFeedbackMessage = "Pesanan \"$resolvedNote\" berhasil diparkir.",
    ).withEmptyCart()
}

/** Buka pesanan parkir; keranjang yang sedang terisi otomatis diparkir dulu agar tidak hilang. */
internal fun CheckoutUiState.withParkedOrderResumed(heldCartId: String): CheckoutUiState {
    val target = heldCarts.firstOrNull { it.id == heldCartId } ?: return this
    val others = heldCarts.filterNot { it.id == heldCartId }
    val swapped = if (cartItems.isEmpty()) {
        others
    } else {
        others + toHeldCart(selectedCustomer?.name?.let { "Tukar ($it)" } ?: "Tukar Pesanan #${others.size + 1}")
    }
    return copy(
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
        quickFeedbackMessage = "Pesanan \"${target.note}\" dimuat ke keranjang.",
    ).recalculateCheckoutState(items = target.items, discount = target.transactionDiscount)
}

/** Keranjang kosong untuk pesanan berikutnya; RAB, pelanggan, diskon, dan pengiriman pesanan sebelumnya dilepas. */
internal fun CheckoutUiState.withEmptyCart(): CheckoutUiState = copy(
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
).recalculateCheckoutState(items = emptyList(), discount = null)

internal fun CheckoutUiState.itemsOfOrder(orderId: String): List<CartItem> = when (orderId) {
    activeOrderId -> cartItems
    else -> heldCarts.firstOrNull { it.id == orderId }?.items.orEmpty()
}

/** Pesanan [orderId] sudah tersimpan: hanya pesanan itu yang keluar, keranjang lain tidak tersentuh. */
internal fun CheckoutUiState.withOrderSaved(orderId: String): CheckoutUiState {
    val remainingUncertain = uncertainOrderIds - orderId
    if (orderId == activeOrderId) return resetAfterSuccessfulCheckout().copy(uncertainOrderIds = remainingUncertain)
    val note = heldCarts.firstOrNull { it.id == orderId }?.note
    return copy(
        products = products.withSoldStockDeducted(soldBaseQuantities(itemsOfOrder(orderId))),
        heldCarts = heldCarts.filterNot { it.id == orderId },
        uncertainOrderIds = remainingUncertain,
        isHeldCartsSheetOpen = false,
        quickFeedbackMessage = note?.let { "Pesanan \"$it\" sudah tersimpan." } ?: quickFeedbackMessage,
    )
}
