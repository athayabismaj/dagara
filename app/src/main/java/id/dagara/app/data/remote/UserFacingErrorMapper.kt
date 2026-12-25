package id.dagara.app.data.remote

import java.util.Locale

/**
 * One source of truth for transport & API error messages shown to users.
 * Decisions are driven strictly by `error.code`, `httpStatus`, and structured `details`.
 */
internal object UserFacingErrorMapper {
    fun message(
        httpStatus: Int? = null,
        code: String? = null,
        backendMessage: String? = null,
        retryAfterSeconds: Long? = null,
        parsedError: ParsedApiError? = null,
    ): String {
        val normalizedCode = code?.trim()?.uppercase(Locale.ROOT).orEmpty()
        val resolvedStatus = httpStatus ?: normalizedCode
            .removePrefix("HTTP_")
            .toIntOrNull()
        val effectiveRetryAfter = retryAfterSeconds ?: parsedError?.retryAfterSeconds
        val waitDuration = effectiveRetryAfter?.takeIf { it > 0L }?.let(::formatRetryWaitDuration)

        return when {
            normalizedCode == ApiErrorCodes.NETWORK_TIMEOUT ->
                "Request terlalu lama. Periksa koneksi lalu coba lagi."
            normalizedCode == ApiErrorCodes.NETWORK_UNAVAILABLE ->
                "Tidak ada koneksi internet. Periksa Wi-Fi atau data seluler."
            normalizedCode == ApiErrorCodes.CONNECTION_FAILED || normalizedCode == ApiErrorCodes.CONNECT_TIMEOUT ->
                "Server tidak merespons. Pastikan server aktif atau coba lagi nanti."
            normalizedCode == ApiErrorCodes.CONNECTION_INTERRUPTED ->
                "Koneksi bermasalah. Periksa jaringan dan status server."
            normalizedCode in INVALID_RESPONSE_CODES ->
                "Respons server tidak dapat diproses. Silakan coba lagi."

            normalizedCode == ApiErrorCodes.APP_UPDATE_REQUIRED || resolvedStatus == 426 ->
                backendMessage?.takeIf(String::isNotBlank)
                    ?: "Versi aplikasi sudah tidak didukung. Silakan perbarui aplikasi."
            normalizedCode == ApiErrorCodes.TENANT_SUSPENDED ->
                backendMessage?.takeIf(String::isNotBlank)
                    ?: "Usaha sedang dinonaktifkan sementara. Hubungi administrator."
            normalizedCode == ApiErrorCodes.MEMBERSHIP_DISABLED ->
                backendMessage?.takeIf(String::isNotBlank)
                    ?: "Keanggotaan Anda pada usaha ini dinonaktifkan. Hubungi pemilik usaha."
            normalizedCode == ApiErrorCodes.PASSWORD_CHANGE_REQUIRED ->
                backendMessage?.takeIf(String::isNotBlank)
                    ?: "Anda wajib mengganti kata sandi terlebih dahulu sebelum melanjutkan."
            normalizedCode == ApiErrorCodes.TENANT_SELECTION_REQUIRED ->
                backendMessage?.takeIf(String::isNotBlank)
                    ?: "Akun ini memiliki lebih dari satu usaha. Pilih usaha untuk melanjutkan."
            normalizedCode == ApiErrorCodes.DEFAULT_CREDENTIAL_FORBIDDEN ->
                backendMessage?.takeIf(String::isNotBlank)
                    ?: "Kredensial bawaan tidak diizinkan pada environment production."
            normalizedCode == ApiErrorCodes.RESET_CODE_INVALID ->
                backendMessage?.takeIf(String::isNotBlank)
                    ?: "Kode verifikasi tidak valid atau telah kedaluwarsa."
            normalizedCode == ApiErrorCodes.PIN_RESET_CODE_INVALID ->
                "Kode salah. Periksa lagi emailmu."
            normalizedCode == ApiErrorCodes.PIN_RESET_CODE_EXPIRED ->
                "Kode sudah kedaluwarsa. Kirim ulang kode."
            normalizedCode == ApiErrorCodes.PIN_RESET_CODE_EXHAUSTED ->
                "Kode sudah terlalu sering salah. Kirim ulang kode."
            normalizedCode == ApiErrorCodes.PIN_RESET_TOKEN_INVALID ->
                "Sesi kode sudah kedaluwarsa. Minta kode baru."
            normalizedCode == ApiErrorCodes.PIN_TOO_WEAK ->
                "PIN terlalu mudah ditebak. Pilih yang lain."

            normalizedCode == ApiErrorCodes.PLAN_LIMIT_REACHED -> formatPlanLimitMessage(parsedError, backendMessage)

            normalizedCode == ApiErrorCodes.INVALID_PIN -> {
                val left = parsedError?.attemptsLeft
                if (left != null) {
                    "PIN salah. Sisa $left percobaan."
                } else {
                    "PIN salah. Silakan coba lagi."
                }
            }
            normalizedCode == ApiErrorCodes.PIN_MAX_ATTEMPTS_EXCEEDED ->
                backendMessage?.takeIf(String::isNotBlank)
                    ?: "Terlalu banyak percobaan PIN salah. Silakan login ulang."
            normalizedCode == "TOO_MANY_ATTEMPTS" -> {
                if (waitDuration != null) {
                    "Terlalu banyak percobaan gagal. Coba lagi dalam $waitDuration."
                } else {
                    "Terlalu banyak percobaan gagal. Tunggu sebentar lalu coba lagi."
                }
            }
            normalizedCode == ApiErrorCodes.MANAGER_APPROVER_LOCKED -> {
                if (waitDuration != null) {
                    "Terlalu banyak PIN manager salah. Persetujuan akun ini dikunci sementara. Coba lagi dalam $waitDuration."
                } else {
                    "Terlalu banyak PIN manager salah. Persetujuan akun ini dikunci sementara. Coba lagi nanti."
                }
            }
            normalizedCode == ApiErrorCodes.PIN_LOCKED || resolvedStatus == 423 -> {
                if (waitDuration != null) {
                    "PIN terkunci sementara. Coba lagi dalam $waitDuration."
                } else {
                    "PIN terkunci sementara. Tunggu sebentar lalu coba lagi."
                }
            }
            normalizedCode == ApiErrorCodes.RATE_LIMITED || normalizedCode == "TOO_MANY_REQUESTS" || resolvedStatus == 429 -> {
                if (waitDuration != null) {
                    "Terlalu banyak percobaan. Tunggu $waitDuration lalu coba lagi."
                } else {
                    "Terlalu banyak percobaan. Tunggu sebentar lalu coba lagi."
                }
            }
            normalizedCode == ApiErrorCodes.TERMINAL_CODE_TAKEN ->
                "Kode perangkat sudah dipakai HP lain. Pilih kode lain."
            normalizedCode == ApiErrorCodes.TERMINAL_DEVICE_ALREADY_REGISTERED ->
                "HP ini sudah terdaftar dengan kode perangkat lain."
            normalizedCode == ApiErrorCodes.TERMINAL_NOT_FOUND ->
                "Kode perangkat tidak ditemukan di server."
            normalizedCode == ApiErrorCodes.TERMINAL_NOT_REGISTERED ->
                "HP ini belum terdaftar sebagai perangkat kasir. Minta pemilik mendaftarkannya di Pengaturan, Perangkat kasir."
            normalizedCode == ApiErrorCodes.TERMINAL_INACTIVE ->
                "HP ini dinonaktifkan oleh pemilik. Hubungi pemilik toko."
            normalizedCode == ApiErrorCodes.TERMINAL_DEVICE_MISMATCH ->
                "Kode perangkat di HP ini tidak cocok dengan data server. Minta pemilik memeriksanya di Pengaturan, Perangkat kasir."
            normalizedCode == ApiErrorCodes.RECEIPT_DATE_MISMATCH ->
                "Tanggal nomor nota tidak sesuai dengan waktu server."
            normalizedCode == ApiErrorCodes.RECEIPT_NUMBER_CONFLICT ->
                "Nomor nota sudah terpakai di server."
            normalizedCode == ApiErrorCodes.INVALID_TERMINAL_CODE ->
                "Kode terminal harus 2 digit angka antara 01 dan 99."
            normalizedCode == ApiErrorCodes.INVALID_RECEIPT_NUMBER_FORMAT ->
                "Format nomor nota tidak valid."
            normalizedCode == ApiErrorCodes.DEVICE_ID_REQUIRED ->
                "ID perangkat wajib diisi."
            normalizedCode == ApiErrorCodes.RECEIPT_ISSUED_AT_REQUIRED || normalizedCode == ApiErrorCodes.INVALID_RECEIPT_ISSUED_AT ->
                "Waktu penerbitan nomor nota tidak valid."
            normalizedCode == ApiErrorCodes.DUPLICATE_NAME ->
                backendMessage?.takeIf(String::isNotBlank)
                    ?: "Nama sudah digunakan. Gunakan nama lain."
            normalizedCode == ApiErrorCodes.RESOURCE_IN_USE ->
                backendMessage?.takeIf(String::isNotBlank)
                    ?: "Data sedang digunakan dan tidak dapat dihapus."
            normalizedCode == ApiErrorCodes.SKU_TAKEN ->
                "SKU sudah digunakan produk lain."
            normalizedCode == ApiErrorCodes.CATEGORY_NOT_FOUND ->
                "Kategori tidak ditemukan."
            normalizedCode == ApiErrorCodes.UNIT_NOT_FOUND ->
                "Satuan tidak ditemukan."
            normalizedCode == ApiErrorCodes.PRODUCT_NOT_FOUND ->
                "Produk tidak ditemukan."
            normalizedCode == ApiErrorCodes.PRODUCT_INACTIVE ->
                "Produk sedang nonaktif."
            normalizedCode == ApiErrorCodes.OUTLET_NOT_FOUND ->
                "Outlet tidak ditemukan."
            normalizedCode == ApiErrorCodes.BANK_ACCOUNT_NOT_FOUND ->
                "Rekening bank tidak ditemukan."
            normalizedCode == ApiErrorCodes.INVALID_FILE_TYPE ->
                "Format berkas foto tidak didukung. Gunakan JPG, PNG, atau WebP."
            normalizedCode == ApiErrorCodes.FEATURE_DISABLED ->
                backendMessage?.takeIf(String::isNotBlank)
                    ?: "Penyimpanan foto belum diaktifkan di server."
            normalizedCode == ApiErrorCodes.PAYLOAD_TOO_LARGE || resolvedStatus == 413 ->
                "Ukuran data terlalu besar untuk dikirim ke server."
            normalizedCode == ApiErrorCodes.STOCK_VERSION_CONFLICT ->
                "Stok produk berubah di server. Muat ulang data stok terbaru lalu coba lagi."
            normalizedCode == ApiErrorCodes.OPENING_BALANCE_EXISTS ->
                "Saldo awal stok untuk produk dan outlet ini sudah pernah dicatat."
            normalizedCode == ApiErrorCodes.STOCK_INSUFFICIENT ->
                backendMessage?.takeIf(String::isNotBlank)
                    ?: "Stok tidak mencukupi untuk operasi ini."
            normalizedCode == ApiErrorCodes.CSV_IMPORT_INVALID ->
                backendMessage?.takeIf(String::isNotBlank)
                    ?: "Beberapa baris CSV masih tidak valid. Periksa rincian error per baris."
            normalizedCode == ApiErrorCodes.SUPPLIER_NOT_FOUND ->
                "Supplier tidak ditemukan."
            normalizedCode == ApiErrorCodes.SUPPLIER_INACTIVE ->
                "Supplier sedang nonaktif."
            normalizedCode == ApiErrorCodes.PURCHASE_NOT_FOUND ->
                "Catatan pembelian tidak ditemukan."
            normalizedCode == ApiErrorCodes.PAYABLE_NOT_FOUND ->
                "Catatan hutang supplier tidak ditemukan."
            normalizedCode == ApiErrorCodes.PAYABLE_ALREADY_PAID ->
                "Hutang supplier ini sudah lunas."
            normalizedCode == ApiErrorCodes.PAYABLE_INACTIVE ->
                "Hutang supplier sedang nonaktif."
            normalizedCode == ApiErrorCodes.SUPPLIER_PAYMENT_NOT_FOUND ->
                "Pembayaran supplier tidak ditemukan."
            normalizedCode == ApiErrorCodes.SUPPLIER_PAYMENT_EXCEEDS_BALANCE ->
                "Nominal pembayaran melebihi sisa hutang supplier."
            normalizedCode == ApiErrorCodes.SUPPLIER_PAYMENT_ALREADY_REVERSED ->
                "Pembayaran ini sudah pernah dibatalkan."
            normalizedCode == ApiErrorCodes.SUPPLIER_PAYMENT_NOT_LATEST ->
                "Hanya pembayaran aktif terakhir yang dapat dibatalkan."
            normalizedCode == ApiErrorCodes.SUPPLIER_PAYMENT_NOT_REVERSIBLE ->
                "Entri ini tidak dapat dibatalkan."
            normalizedCode == ApiErrorCodes.SYNC_REVIEW_NOT_FOUND ->
                "Antrean tinjauan sync tidak ditemukan."
            normalizedCode == ApiErrorCodes.SYNC_REVIEW_ALREADY_RESOLVED ->
                "Item tinjauan sync ini sudah diselesaikan sebelumnya."
            normalizedCode == ApiErrorCodes.SYNC_REVIEW_ACTION_NOT_ALLOWED ->
                backendMessage?.takeIf(String::isNotBlank)
                    ?: "Aksi ini tidak sesuai untuk jenis konflik tinjauan ini."
            normalizedCode == ApiErrorCodes.REPORT_DATE_RANGE_EXCEEDED ->
                "Rentang tanggal laporan maksimal 366 hari."
            normalizedCode == ApiErrorCodes.EXPORT_TYPE_INVALID ->
                "Jenis ekspor CSV tidak dikenali server."
            normalizedCode == ApiErrorCodes.EXPORT_IN_PROGRESS ->
                "Ekspor data lengkap masih diproses. Tunggu hingga selesai."
            normalizedCode == ApiErrorCodes.DATA_EXPORT_NOT_FOUND ->
                "Permintaan ekspor data lengkap tidak ditemukan."
            normalizedCode == ApiErrorCodes.DATA_EXPORT_NOT_READY ->
                "Arsip ekspor data lengkap belum siap diunduh."
            normalizedCode == ApiErrorCodes.DATA_EXPORT_EXPIRED || resolvedStatus == 410 ->
                "Tautan arsip ekspor data lengkap sudah kedaluwarsa. Buat permintaan ekspor baru."
            normalizedCode == ApiErrorCodes.VOID_REQUIRES_OWNER ->
                "Pembatalan transaksi ini hanya dapat dilakukan oleh pemilik usaha."
            normalizedCode == ApiErrorCodes.TRANSACTION_NOT_FOUND ->
                "Transaksi tidak ditemukan."
            normalizedCode == ApiErrorCodes.TRANSACTION_ALREADY_FINAL ->
                "Transaksi sudah dibatalkan atau di-refund sebelumnya."
            normalizedCode == ApiErrorCodes.TRANSACTION_HAS_RECEIVABLE_PAYMENTS ->
                "Transaksi masih memiliki pembayaran piutang aktif. Batalkan pembayaran piutang lebih dulu."
            normalizedCode == ApiErrorCodes.CASH_SESSION_NOT_FOUND ->
                "Sesi kas tidak ditemukan."
            normalizedCode == ApiErrorCodes.SESSION_ALREADY_CLOSED ->
                "Sesi kas sudah ditutup sebelumnya."
            normalizedCode == ApiErrorCodes.SESSION_NOT_OPEN ->
                "Belum ada sesi kas terbuka untuk pembayaran tunai di laci."
            normalizedCode == ApiErrorCodes.RECEIVABLE_NOT_FOUND ->
                "Catatan piutang tidak ditemukan."
            normalizedCode == ApiErrorCodes.RECEIVABLE_INACTIVE ->
                "Catatan piutang sudah nonaktif."
            normalizedCode == ApiErrorCodes.RECEIVABLE_ALREADY_PAID ->
                "Piutang ini sudah lunas."
            normalizedCode == ApiErrorCodes.RECEIVABLE_PAYMENT_EXCEEDS_BALANCE ->
                "Nominal pembayaran melebihi sisa piutang."
            normalizedCode == ApiErrorCodes.RECEIVABLE_PAYMENT_NOT_FOUND ->
                "Catatan pembayaran piutang tidak ditemukan."
            normalizedCode == ApiErrorCodes.RECEIVABLE_PAYMENT_NOT_REVERSIBLE ->
                "Entri ini bukan pembayaran sehingga tidak dapat dibatalkan."
            normalizedCode == ApiErrorCodes.RECEIVABLE_PAYMENT_ALREADY_REVERSED ->
                "Pembayaran piutang ini sudah pernah dibatalkan."
            normalizedCode == ApiErrorCodes.RECEIVABLE_PAYMENT_NOT_LATEST ->
                "Hanya pembayaran aktif terakhir pada piutang ini yang dapat dibatalkan."
            normalizedCode == ApiErrorCodes.CUSTOMER_NOT_FOUND ->
                "Pelanggan tidak ditemukan."
            normalizedCode == ApiErrorCodes.CUSTOMER_INACTIVE ->
                "Pelanggan sedang nonaktif."
            normalizedCode == ApiErrorCodes.QUOTATION_NOT_FOUND ->
                "Penawaran (RAB) tidak ditemukan."
            normalizedCode == ApiErrorCodes.QUOTATION_EXPIRED ->
                "Masa berlaku penawaran (RAB) sudah habis."
            normalizedCode == ApiErrorCodes.QUOTATION_INVALID_STATUS_TRANSITION ->
                "Perubahan status penawaran (RAB) tidak diizinkan."
            normalizedCode == ApiErrorCodes.QUOTATION_NOT_CONVERTIBLE ->
                "Penawaran (RAB) ini sudah dikonversi atau dibatalkan."
            normalizedCode == ApiErrorCodes.IDEMPOTENCY_KEY_REUSED ->
                "Permintaan berulang dengan data berbeda terdeteksi. Muat ulang form sebelum mengirim ulang."
            resolvedStatus == 400 || resolvedStatus == 422 -> {
                backendMessage?.takeIf(String::isNotBlank)
                    ?: "Input tidak valid. Periksa kembali data yang diisi."
            }
            resolvedStatus == 401 -> {
                backendMessage?.takeIf(String::isNotBlank)
                    ?: "Sesi Anda telah habis. Silakan login kembali."
            }
            resolvedStatus == 403 -> "Anda tidak memiliki akses ke fitur ini."
            resolvedStatus == 404 -> "Data yang diminta tidak ditemukan."
            resolvedStatus == 409 -> "Data berubah atau sedang diproses. Muat ulang lalu coba lagi."
            resolvedStatus != null && resolvedStatus >= 500 ->
                "Server sedang mengalami gangguan. Silakan coba beberapa saat lagi."
            !backendMessage.isNullOrBlank() -> backendMessage
            else -> "Permintaan belum dapat diproses. Silakan coba lagi."
        }
    }

    private fun formatPlanLimitMessage(parsed: ParsedApiError?, backendMessage: String?): String {
        val resource = parsed?.planLimitResource
        val current = parsed?.planLimitCurrent
        val max = parsed?.planLimitMax
        if (resource != null && current != null && max != null) {
            return "Batas paket untuk $resource telah tercapai ($current/$max). Upgrade paket usaha untuk menambah kapasitas."
        }
        if (resource != null && max != null) {
            return "Batas paket untuk $resource (maksimal $max) telah tercapai. Upgrade paket usaha untuk menambah kapasitas."
        }
        return backendMessage?.takeIf(String::isNotBlank)
            ?: "Batas kuota paket langganan usaha telah tercapai. Upgrade paket untuk melanjutkan."
    }

    fun isNetworkErrorCode(code: String?): Boolean {
        val normalized = code?.trim()?.uppercase(Locale.ROOT) ?: return false
        return normalized in NETWORK_ERROR_CODES
    }

    @Deprecated("Legacy 11b/11c UI bridge; Fase 11a code must use isNetworkErrorCode(code)")
    fun isNetworkOrServerMessage(message: String?): Boolean {
        if (message.isNullOrBlank()) return false
        val lower = message.trim().lowercase(Locale.ROOT)
        return lower.contains("koneksi") ||
            lower.contains("internet") ||
            lower.contains("server sedang") ||
            lower.contains("server tidak") ||
            lower.contains("request terlalu lama") ||
            lower.contains("timeout") ||
            lower.contains("jaringan")
    }

    internal fun formatRetryWaitDuration(seconds: Long): String {
        val safe = seconds.coerceAtLeast(1L)
        if (safe < 60L) {
            return "$safe detik"
        }
        val minutes = safe / 60L
        val remainingSeconds = safe % 60L
        return if (remainingSeconds == 0L) {
            "$minutes menit"
        } else {
            "$minutes menit $remainingSeconds detik"
        }
    }

    private val INVALID_RESPONSE_CODES = setOf(
        ApiErrorCodes.INVALID_RESPONSE,
        ApiErrorCodes.EMPTY_BODY,
    )

    private val NETWORK_ERROR_CODES = setOf(
        ApiErrorCodes.NETWORK_TIMEOUT,
        ApiErrorCodes.NETWORK_UNAVAILABLE,
        ApiErrorCodes.CONNECTION_FAILED,
        ApiErrorCodes.CONNECT_TIMEOUT,
        ApiErrorCodes.CONNECTION_INTERRUPTED,
        "HTTP_502",
        "HTTP_503",
        "HTTP_504",
        ApiErrorCodes.SERVICE_UNAVAILABLE,
    )

    private val KNOWN_NETWORK_AND_SERVER_MESSAGES = setOf(
        "Request terlalu lama. Periksa koneksi lalu coba lagi.",
        "Tidak ada koneksi internet. Periksa Wi-Fi atau data seluler.",
        "Server tidak merespons. Pastikan server aktif atau coba lagi nanti.",
        "Koneksi bermasalah. Periksa jaringan dan status server.",
        "Server sedang mengalami gangguan. Silakan coba beberapa saat lagi.",
    )
}
