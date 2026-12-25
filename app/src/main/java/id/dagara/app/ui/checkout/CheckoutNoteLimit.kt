package id.dagara.app.ui.checkout

import id.dagara.app.data.validation.ServerTextLimit
import id.dagara.app.data.validation.limitChars
import id.dagara.app.data.validation.charCount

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
    return apply(value.limitChars((value.charCount() - overflow).coerceAtLeast(0)))
}

private fun CheckoutUiState.checkoutNoteSize(): Int =
    checkoutCustomerNote(this, customerSearchQuery.trim())?.charCount() ?: 0
