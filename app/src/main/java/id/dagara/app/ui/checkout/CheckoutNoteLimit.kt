package id.dagara.app.ui.checkout

import id.dagara.app.data.validation.ServerTextLimit
import id.dagara.app.data.validation.limitUtf8
import id.dagara.app.data.validation.utf8Size

/**
 * Data pengiriman digabung menjadi satu catatan transaksi, sehingga batasnya berlaku untuk gabungannya.
 * Isian yang sedang diketik ([value]) berhenti bertambah begitu catatan gabungan penuh.
 */
internal fun CheckoutUiState.withDeliveryText(
    value: String,
    apply: CheckoutUiState.(String) -> CheckoutUiState,
): CheckoutUiState {
    val updated = apply(value)
    val overflow = updated.checkoutNoteSize() - ServerTextLimit.TRANSACTION_NOTES
    if (overflow <= 0) return updated
    return apply(value.limitUtf8((value.utf8Size() - overflow).coerceAtLeast(0)))
}

private fun CheckoutUiState.checkoutNoteSize(): Int =
    checkoutCustomerNote(this, customerSearchQuery.trim())?.utf8Size() ?: 0
