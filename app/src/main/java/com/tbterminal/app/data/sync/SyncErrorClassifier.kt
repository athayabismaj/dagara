package com.tbterminal.app.data.sync

import com.tbterminal.app.data.remote.ApiErrorCodes
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Locale

enum class SyncErrorCategory {
    NETWORK,
    AUTH,
    VALIDATION,
    CONFLICT,
    UNKNOWN
}

data class SyncErrorClassification(
    val category: SyncErrorCategory,
    val recommendation: String,
    val title: String? = null
)

private data class SyncConflictGuidance(
    val title: String,
    val recommendation: String
)

/**
 * Classifies sync errors strictly by HTTP status, `error.code`, `details.retryable`,
 * and transport [Throwable] — never by matching substrings inside error message text.
 */
object SyncErrorClassifier {
    fun classify(
        httpCode: Int? = null,
        message: String? = null,
        throwable: Throwable? = null,
        errorCode: String? = null,
        retryable: Boolean? = null,
    ): SyncErrorClassification {
        val normalizedCode = errorCode?.trim()?.uppercase(Locale.ROOT).orEmpty()
        val codeGuidance = CONFLICT_GUIDANCE_BY_CODE[normalizedCode]

        val category = when {
            codeGuidance != null || normalizedCode in OFFLINE_CONFLICT_CODES -> SyncErrorCategory.CONFLICT
            httpCode == 401 || normalizedCode == ApiErrorCodes.UNAUTHORIZED -> SyncErrorCategory.AUTH
            httpCode == 403 || httpCode == 409 -> SyncErrorCategory.CONFLICT
            httpCode == 429 || normalizedCode in RATE_LIMIT_CODES -> SyncErrorCategory.NETWORK
            httpCode != null && httpCode >= 500 -> SyncErrorCategory.NETWORK
            throwable.isNetworkError() || normalizedCode in TRANSPORT_CODES -> SyncErrorCategory.NETWORK
            retryable == true -> SyncErrorCategory.NETWORK
            httpCode != null && httpCode in 400..499 -> SyncErrorCategory.VALIDATION
            else -> SyncErrorCategory.UNKNOWN
        }
        val title = codeGuidance?.title ?: if (httpCode == 403 || normalizedCode == ApiErrorCodes.FORBIDDEN) {
            "Akses sinkronisasi ditolak"
        } else {
            null
        }
        val recommendation = when {
            codeGuidance != null -> codeGuidance.recommendation
            httpCode == 403 || normalizedCode == ApiErrorCodes.FORBIDDEN ->
                "Peran akun saat ini tidak diizinkan untuk melakukan tindakan sinkronisasi ini."
            httpCode == 429 || normalizedCode in RATE_LIMIT_CODES ->
                "Server sedang membatasi permintaan sementara. Sinkronisasi akan dicoba ulang otomatis."
            else -> category.recommendation()
        }
        return SyncErrorClassification(
            category = category,
            recommendation = recommendation,
            title = title
        )
    }

    fun classifyMessage(message: String?, errorCode: String? = null): SyncErrorClassification {
        return classify(message = message, errorCode = errorCode)
    }

    private fun Throwable?.isNetworkError(): Boolean {
        return this is IOException || this is SocketTimeoutException || this is UnknownHostException
    }

    private fun SyncErrorCategory.recommendation(): String {
        return when (this) {
            SyncErrorCategory.CONFLICT ->
                "Tinjau data lokal dan aturan bisnis server sebelum mencoba sync ulang."
            SyncErrorCategory.AUTH ->
                "Login ulang, lalu coba sinkronisasi kembali."
            SyncErrorCategory.NETWORK ->
                "Periksa koneksi dan status server, lalu coba lagi."
            SyncErrorCategory.VALIDATION ->
                "Periksa kelengkapan data lokal yang diminta server."
            SyncErrorCategory.UNKNOWN ->
                "Tinjau detail error sebelum retry."
        }
    }

    private val TRANSPORT_CODES = setOf(
        ApiErrorCodes.NETWORK_TIMEOUT,
        ApiErrorCodes.NETWORK_UNAVAILABLE,
        ApiErrorCodes.CONNECTION_FAILED,
        ApiErrorCodes.CONNECT_TIMEOUT,
        ApiErrorCodes.CONNECTION_INTERRUPTED,
    )

    private val RATE_LIMIT_CODES = setOf(
        ApiErrorCodes.RATE_LIMITED,
        "TOO_MANY_REQUESTS",
    )

    private val OFFLINE_CONFLICT_CODES = setOf(
        ApiErrorCodes.OFFLINE_PRICE_CONFLICT,
        "OFFLINE_ROUNDING_CONFLICT",
        ApiErrorCodes.OFFLINE_TAX_CONFLICT,
        ApiErrorCodes.OFFLINE_UNIT_CONFLICT,
        ApiErrorCodes.OFFLINE_TIME_IN_FUTURE,
        ApiErrorCodes.OFFLINE_TIME_BEFORE_SESSION,
        ApiErrorCodes.OFFLINE_SESSION_TOO_OLD,
        ApiErrorCodes.OFFLINE_AFTER_SESSION_CLOSED,
        ApiErrorCodes.OFFLINE_DEPENDENCY_MISSING,
        ApiErrorCodes.OFFLINE_MANUAL_DISCOUNT_NOT_ALLOWED,
        ApiErrorCodes.OFFLINE_STOCK_INSUFFICIENT,
        "OFFLINE_OCCURRED_AT_INVALID",
        "OFFLINE_OPENED_AT_INVALID",
        "OFFLINE_CLOSED_AT_INVALID",
        "FORBIDDEN_CASH_SESSION_ROLE",
        ApiErrorCodes.TERMINAL_NOT_REGISTERED,
        ApiErrorCodes.TERMINAL_INACTIVE,
        ApiErrorCodes.TERMINAL_DEVICE_MISMATCH,
        ApiErrorCodes.RECEIPT_DATE_MISMATCH,
        ApiErrorCodes.RECEIPT_NUMBER_CONFLICT,
        ApiErrorCodes.ACTIVE_CASH_SESSION_EXISTS,
    )

    private val CONFLICT_GUIDANCE_BY_CODE = mapOf(
        "OFFLINE_PRICE_CONFLICT" to SyncConflictGuidance(
            title = "Konflik harga produk",
            recommendation = "Harga transaksi offline berbeda dengan daftar harga server. Cek daftar harga terbaru lalu tinjau transaksi lokal ini."
        ),
        "OFFLINE_ROUNDING_CONFLICT" to SyncConflictGuidance(
            title = "Konflik aturan pembulatan",
            recommendation = "Nominal pembulatan tidak sesuai aturan kas server. Segarkan pengaturan toko dan tinjau nominal pembulatan transaksi ini."
        ),
        "OFFLINE_TAX_CONFLICT" to SyncConflictGuidance(
            title = "Konflik aturan pajak",
            recommendation = "Pengaturan pajak transaksi offline berbeda dengan pengaturan pajak server saat ini. Segarkan pengaturan toko lalu tinjau transaksi."
        ),
        "OFFLINE_UNIT_CONFLICT" to SyncConflictGuidance(
            title = "Konflik satuan produk",
            recommendation = "Satuan atau isi per satuan berbeda dengan server. Segarkan data produk lalu tinjau transaksi ini."
        ),
        "OFFLINE_OCCURRED_AT_INVALID" to SyncConflictGuidance(
            title = "Waktu kejadian di luar jendela sesi",
            recommendation = "Waktu transaksi atau pengeluaran berada di luar rentang sesi kas atau mendahului jam server. Pastikan jam perangkat akurat lalu coba sinkronkan lagi bila hanya selisih waktu."
        ),
        "OFFLINE_OPENED_AT_INVALID" to SyncConflictGuidance(
            title = "Waktu buka sesi kas tidak valid",
            recommendation = "Sesi kas offline melewati batas umur sinkronisasi (72 jam) atau jam perangkat terlalu cepat dari server. Tunggu jam server menyusul jika selisih waktu; jika kedaluwarsa, tinjau data lokal."
        ),
        "OFFLINE_CLOSED_AT_INVALID" to SyncConflictGuidance(
            title = "Waktu tutup sesi kas tidak valid",
            recommendation = "Waktu tutup sesi lebih awal dari pembukaan sesi atau mendahului jam server. Pastikan jam perangkat akurat lalu coba sinkronkan ulang."
        ),
        "FORBIDDEN_CASH_SESSION_ROLE" to SyncConflictGuidance(
            title = "Akses buka sesi kas ditolak",
            recommendation = "Hanya peran KASIR yang boleh membuka sesi kas. Masuk dengan akun kasir atau tandai item ini sudah ditinjau."
        ),
        "TERMINAL_NOT_REGISTERED" to SyncConflictGuidance(
            title = "Terminal perangkat belum terdaftar",
            recommendation = "Perangkat ini belum terdaftar aktif atau kode terminal sudah dipindahkan ke HP lain. Buka Pengaturan Perangkat dan minta owner memeriksa terminal."
        ),
        "TERMINAL_INACTIVE" to SyncConflictGuidance(
            title = "Terminal dinonaktifkan oleh pemilik",
            recommendation = "Aktifkan kembali terminal terlebih dahulu di Pengaturan Perangkat, lalu proses ulang di menu Tinjauan Sinkronisasi."
        ),
        "TERMINAL_DEVICE_MISMATCH" to SyncConflictGuidance(
            title = "Kode terminal tidak cocok",
            recommendation = "Kode terminal pada nomor nota berbeda dengan registrasi perangkat di server. Sinkronkan status terminal di Pengaturan Perangkat."
        ),
        "RECEIPT_DATE_MISMATCH" to SyncConflictGuidance(
            title = "Tanggal nomor nota tidak cocok",
            recommendation = "Tanggal pada nomor nota berbeda dengan waktu transaksi di zona WIB atau melewati batas waktu server. Periksa jam perangkat dan tinjau item ini."
        ),
        "RECEIPT_NUMBER_CONFLICT" to SyncConflictGuidance(
            title = "Nomor nota bentrok di server",
            recommendation = "Nomor nota ini sudah digunakan oleh transaksi lain di server. Sinkronkan status terminal di Pengaturan Perangkat dan minta owner meninjau."
        ),
    )
}
