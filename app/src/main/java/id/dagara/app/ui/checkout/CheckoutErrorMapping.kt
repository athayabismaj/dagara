package id.dagara.app.ui.checkout

import id.dagara.app.data.remote.PreDispatchIOException
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.common.UiText
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.UnknownHostException

/** Pemetaan error checkout berbasis `error.code` (bukan teks pesan). */
internal fun RepositoryResult.Error.toCheckoutUiText(): UiText {
    val message = when (code) {
        "INVALID_DISCOUNT" -> "Diskon tidak valid. Periksa jenis dan nilainya."
        "DISCOUNT_EXCEEDS_AMOUNT" -> "Diskon melebihi nilai barang atau transaksi."
        "DISCOUNT_OVERRIDE_REQUIRED", "MANAGER_APPROVAL_REQUIRED", "DISCOUNT_APPROVAL_REQUIRED" -> {
            "Diskon ini memerlukan persetujuan pemilik."
        }
        "DISCOUNT_APPROVAL_SCOPE_MISMATCH", "MANAGER_APPROVAL_SCOPE_MISMATCH", "DISCOUNT_ATTEMPT_MISMATCH",
        "MANAGER_APPROVAL_RESOURCE_MISMATCH", "MANAGER_APPROVAL_RESOURCE_TYPE_MISMATCH", "MANAGER_APPROVAL_ACTION_MISMATCH",
        "MANAGER_APPROVAL_REQUESTER_MISMATCH" -> "Isi keranjang berubah sejak disetujui. Minta persetujuan pemilik lagi."
        "MANAGER_APPROVAL_EXPIRED", "DISCOUNT_ATTEMPT_EXPIRED", "DISCOUNT_ATTEMPT_NOT_FOUND", "MANAGER_APPROVAL_NOT_FOUND" ->
            "Persetujuan pemilik sudah kedaluwarsa. Minta lagi."
        "MANAGER_APPROVAL_ALREADY_USED", "DISCOUNT_ATTEMPT_ALREADY_USED" -> "Persetujuan pemilik sudah terpakai. Minta lagi."
        "FINANCIAL_CONSTRAINT_VIOLATION" -> {
            "Pembayaran ditolak server karena hitungannya tidak cocok. Periksa lagi keranjangnya."
        }
        "TERMINAL_NOT_REGISTERED" -> {
            "HP ini belum terdaftar sebagai perangkat kasir. Minta pemilik mendaftarkannya di Pengaturan, Perangkat kasir."
        }
        "TERMINAL_INACTIVE" -> {
            "HP ini dinonaktifkan oleh pemilik. Hubungi pemilik toko."
        }
        "TERMINAL_DEVICE_MISMATCH" -> {
            "Kode perangkat di HP ini tidak cocok dengan data server. Minta pemilik memeriksanya di Pengaturan, Perangkat kasir."
        }
        "RECEIPT_DATE_MISMATCH" -> {
            "Tanggal nomor nota tidak cocok dengan jam server. Periksa sinkronisasi waktu perangkat lalu coba lagi."
        }
        "RECEIPT_NUMBER_CONFLICT" -> {
            "Nomor nota sudah terpakai dan sudah diganti. Tekan sekali lagi."
        }
        "INVALID_RECEIPT_NUMBER_FORMAT" -> "Format nomor nota tidak valid."
        "INVALID_TERMINAL_CODE" -> "Kode perangkat tidak valid. Gunakan angka 01 sampai 99."
        "DEVICE_ID_REQUIRED" -> "ID perangkat tidak terbaca. Muat ulang aplikasi lalu coba lagi."
        "RECEIPT_ISSUED_AT_REQUIRED", "INVALID_RECEIPT_ISSUED_AT" -> {
            "Waktu nota tidak diterima server. Periksa jam HP, lalu coba lagi."
        }
        else -> message
    }

    return UiText.DynamicString(message)
}

/** Kasir tanpa izin melihat pelanggan: daftarnya kosong, bukan gagal. */
internal fun RepositoryResult.Error.isCustomerLookupAccessDenied(): Boolean =
    httpStatus == HTTP_FORBIDDEN || code.uppercase() in setOf("FORBIDDEN", "UNAUTHORIZED")

private const val HTTP_FORBIDDEN = 403

/** Penawaran di keranjang tidak bisa jadi penjualan lagi. */
internal val QUOTATION_REFUSED_CODES = setOf("QUOTATION_NOT_CONVERTIBLE", "QUOTATION_NOT_FOUND", "QUOTATION_EXPIRED")

/** Server menolak karena harga, stok, atau barangnya sudah berbeda dari daftar di HP ini. */
internal val STALE_CATALOG_CODES =
    setOf("PRICE_CHANGED", "STOCK_INSUFFICIENT", "STOCK_VERSION_CONFLICT", "PRODUCT_INACTIVE", "PRODUCT_NOT_FOUND")

internal fun RepositoryResult.Error.isPreDispatchOfflineFallback(): Boolean {
    return code.uppercase() in setOf(
        "CONNECTION_FAILED",
        "CONNECT_TIMEOUT",
        "NETWORK_UNAVAILABLE",
    )
}

internal fun isPreDispatchOfflineFallbackThrowable(throwable: Throwable?): Boolean {
    var current = throwable
    var depth = 0
    while (current != null && depth < 16) {
        if (current is PreDispatchIOException ||
            current is ConnectException ||
            current is UnknownHostException ||
            current is NoRouteToHostException
        ) {
            return true
        }
        current = current.cause
        depth++
    }
    return false
}

internal const val UNREADABLE_ORDER_MESSAGE =
    "Ada pembayaran lama yang belum pasti dan catatannya tidak terbaca. Cek Riwayat dulu sebelum menjual pesanan yang sama lagi."

internal const val UNCERTAIN_ORDER_MESSAGE =
    "Pesanan ini belum pasti tersimpan. Tekan Periksa lagi, atau tahan dulu untuk melayani pembeli lain."
private const val SAFE_TO_RECHECK = "Aman ditekan berkali-kali, karena server mengenali kiriman yang sama."

/** Jalan keluar setelah "Periksa lagi" belum bisa memastikan; keadaannya selalu sementara. */
internal fun stillUncertainMessage(isTooEarly: Boolean): String = if (isTooEarly) {
    "Server belum menemukan nota pesanan ini. Tunggu 5 menit, lalu tekan Periksa lagi. $SAFE_TO_RECHECK"
} else {
    "Pesanan ini belum bisa dipastikan. Sambungkan internet, lalu tekan Periksa lagi. $SAFE_TO_RECHECK"
}

internal fun knownToServerMessage(receiptNumber: String): String =
    "Pesanan ini sudah tersimpan di server, jadi jangan dijual ulang. Cari nota $receiptNumber di Riwayat."

internal const val UNCERTAIN_ORDER_LOCKED_MESSAGE =
    "Pesanan ini belum pasti tersimpan, jadi belum bisa diubah atau dihapus. Tekan Periksa lagi dulu."

internal fun parkedOrderUnsavedMessage(reason: UiText): UiText {
    val detail = (reason as? UiText.DynamicString)?.value.orEmpty()
    return UiText.DynamicString("Transaksi diparkir ini pasti belum tersimpan dan bisa dibuka lagi untuk dibayar. $detail".trim())
}

/** Nomor notanya milik transaksi lain dan nomor baru gagal diterbitkan; kiriman ini pasti tidak tersimpan. */
internal val RECEIPT_CONFLICT = RepositoryResult.Error(
    code = "RECEIPT_NUMBER_CONFLICT",
    message = "Nomor nota sudah terpakai di server.",
)
