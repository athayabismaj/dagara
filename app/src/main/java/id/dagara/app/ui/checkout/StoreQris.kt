package id.dagara.app.ui.checkout

import id.dagara.app.ui.common.ReceiptIdentityUi

/** Keadaan gambar QRIS toko di HP ini. */
enum class StoreQrisStatus {
    /** Server menyatakan toko belum mengunggah gambar; QRIS tidak bisa dipilih. */
    NOT_UPLOADED,

    /** Gambarnya ada (atau belum diketahui), tetapi belum tersimpan di HP ini. */
    NOT_DOWNLOADED,
    READY,
}

internal fun ReceiptIdentityUi.storeQrisStatus(): StoreQrisStatus = when {
    // Pengaturan toko belum pernah termuat di HP ini, jadi belum bisa disebut "belum diunggah".
    outletId.isNullOrBlank() -> StoreQrisStatus.NOT_DOWNLOADED
    qrisUrl.isNullOrBlank() -> StoreQrisStatus.NOT_UPLOADED
    qrisFile == null -> StoreQrisStatus.NOT_DOWNLOADED
    else -> StoreQrisStatus.READY
}

/** Pilihan QRIS dilepas bila gambarnya memang belum diunggah; pesanan yang belum pasti tidak pernah diubah. */
internal fun CheckoutUiState.withStoreQris(status: StoreQrisStatus): CheckoutUiState {
    val updated = copy(storeQris = status)
    if (status != StoreQrisStatus.NOT_UPLOADED || !usesQris || hasAmbiguousCheckout || isLoading) return updated
    return if (selectedPaymentMethod == PaymentMethod.QRIS) {
        updated.withPaymentMethod(PaymentMethod.TUNAI)
    } else {
        updated.copy(mixedPayment = mixedPayment.copy(otherMethod = PaymentMethod.TRANSFER))
    }
}

internal val CheckoutUiState.canUseQris: Boolean get() = storeQris != StoreQrisStatus.NOT_UPLOADED
