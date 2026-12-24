package id.dagara.app.ui.transaksi

import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.repository.RepositoryResult

/** Penolakan umum saat menyimpan atau membatalkan pembelian; dipilih dari kode error, bukan teks pesan. */
internal fun purchaseRejectionMessage(error: RepositoryResult.Error, fallback: String): String = when {
    error.httpStatus == 429 -> purchaseWaitMessage(error)
    error.code == ApiErrorCodes.FORBIDDEN -> "Akun ini tidak punya izin untuk pembelian."
    error.code == ApiErrorCodes.TENANT_SUSPENDED -> "Usaha ini sedang dinonaktifkan. Hubungi layanan Dagara."
    error.code == ApiErrorCodes.UNAUTHORIZED -> "Sesi sudah berakhir. Masuk lagi, lalu coba lagi."
    else -> error.message.ifBlank { fallback }
}

internal fun purchaseWaitMessage(error: RepositoryResult.Error): String = error.retryAfterSeconds
    ?.let { "Terlalu banyak percobaan. Tunggu $it detik, lalu coba lagi." }
    ?: "Terlalu banyak percobaan. Tunggu sebentar, lalu coba lagi."
