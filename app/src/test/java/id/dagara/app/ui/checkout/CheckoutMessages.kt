package id.dagara.app.ui.checkout

import id.dagara.app.ui.common.UiText

/** Isi kotak merah di atas tombol bayar. */
internal val CheckoutUiState.failureText: String? get() = (failure as? UiText.DynamicString)?.value

/** Isi pop up notif yang belum dikirim, sebagai satu baris. */
internal val CheckoutUiState.noticeText: String? get() = notice?.singleLine
