package id.dagara.app.ui.cashier.sync

import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.remote.UserFacingErrorMapper
import id.dagara.app.data.sync.CashSessionActiveBlockingMatcher
import id.dagara.app.data.sync.OfflineTimeConflictPolicy
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object CashierSyncErrorFormatter {
    /** Pelanggan kontraktor buatan kasir yang ditolak server lalu terkirim sebagai pelanggan umum. */
    const val SENT_AS_GENERAL_CUSTOMER =
        "Dikirim sebagai pelanggan umum. Minta pemilik menandainya sebagai kontraktor."

    fun formatReason(
        syncStatus: SyncStatus,
        lastError: String?,
        lastErrorCode: String?,
        deferredUntilMillis: Long? = null,
    ): String? {
        if (syncStatus == SyncStatus.SYNCED) return null
        val normalizedCode = lastErrorCode?.trim()?.uppercase(Locale.ROOT).orEmpty()

        if (syncStatus == SyncStatus.PENDING &&
            OfflineTimeConflictPolicy.isOccurredAtInvalidCode(normalizedCode) &&
            deferredUntilMillis != null
        ) {
            val hhmm = Instant.ofEpochMilli(deferredUntilMillis)
                .atZone(ZoneId.systemDefault())
                .format(TIME_FORMATTER)
            return "Jam di catatan ini terlalu maju. Akan dikirim otomatis setelah $hhmm."
        }

        if (normalizedCode == CashSessionActiveBlockingMatcher.ERROR_CODE_ACTIVE_SESSION_BLOCKING_OPEN) {
            return "Menunggu shift sebelumnya selesai ditutup."
        }

        KNOWN_CODE_MESSAGES[normalizedCode]?.let { return it }

        // Teks tersimpan tidak ditampilkan: baris lama bisa berisi pesan mentah. Teks dipilih dari error.code.
        if (normalizedCode.isNotEmpty()) {
            UserFacingErrorMapper.message(code = normalizedCode)
                .takeIf { it != UserFacingErrorMapper.UNKNOWN }
                ?.let { return it }
        }

        return when (syncStatus) {
            SyncStatus.FAILED -> "Belum terkirim. Coba kirim lagi."
            SyncStatus.CONFLICT -> "Data ini tidak cocok dengan aturan toko. Perlu dicek pemilik."
            SyncStatus.IN_REVIEW -> "Data menunggu tinjauan pemilik."
            SyncStatus.DISMISSED -> "Pemilik memutuskan data ini tidak dicatat."
            SyncStatus.PENDING -> "Belum terkirim. Akan dikirim lagi otomatis."
                .takeIf { normalizedCode.isNotEmpty() || !lastError.isNullOrBlank() }
            SyncStatus.SYNCING, SyncStatus.SYNCED -> null
        }
    }

    private const val UNREADABLE_CONTENT =
        "Data ini belum bisa diterima. Datanya aman di HP ini. Jangan hapus aplikasi, lalu buka Bantuan & info."

    private val KNOWN_CODE_MESSAGES = mapOf(
        "INVALID_REQUEST" to UNREADABLE_CONTENT,
        "VALIDATION_ERROR" to UNREADABLE_CONTENT,
        "PAYLOAD_TOO_LARGE" to UNREADABLE_CONTENT,
        "OFFLINE_CONTENT_REJECTED" to "Ada isi data yang tidak lengkap atau tidak terbaca. Menunggu keputusan pemilik.",
        "OFFLINE_SESSION_DISMISSED" to "Buka shift-nya tidak dicatat pemilik. Data ini menunggu keputusan pemilik.",
        "CASH_SESSION_NOT_FOUND" to "Shift data ini tidak ditemukan. Menunggu keputusan pemilik.",
        "SESSION_ALREADY_CLOSED" to "Shift ini sudah ditutup. Menunggu keputusan pemilik.",
        "SESSION_NUMBER_CONFLICT" to "Nomor shift sudah dipakai shift lain. Menunggu keputusan pemilik.",
        "CUSTOMER_NOT_FOUND" to "Pelanggan di nota ini tidak ditemukan. Menunggu keputusan pemilik.",
        "PRODUCT_NOT_FOUND" to "Ada barang yang tidak ditemukan. Menunggu keputusan pemilik.",
        "SYNC_REVIEW_QUEUE_FULL" to
            "Terlalu banyak data menunggu keputusan pemilik. Dikirim lagi otomatis setelah sebagian diputuskan.",
        "OFFLINE_TIME_IN_FUTURE" to "Jam di catatan ini terlalu maju. Periksa jam HP ini, lalu hubungi pemilik.",
        "OFFLINE_TIME_BEFORE_SESSION" to "Waktu data lebih awal dari pembukaan shift. Perlu dicek pemilik.",
        "OFFLINE_SESSION_TOO_OLD" to "Shift offline terlalu lama belum terkirim. Perlu dicek pemilik.",
        "OFFLINE_AFTER_SESSION_CLOSED" to "Ini dicatat setelah shift ditutup. Perlu dicek pemilik.",
        "OFFLINE_DEPENDENCY_MISSING" to "Menunggu data sebelumnya (pelanggan atau shift) terkirim. Akan dicoba lagi otomatis.",
        "ACTIVE_CASH_SESSION_EXISTS" to "Masih ada shift lain yang terbuka. Akan dicoba lagi setelah shift itu ditutup.",
        "OFFLINE_MANUAL_DISCOUNT_NOT_ALLOWED" to "Diskon manual tidak diizinkan untuk transaksi offline. Perlu dicek pemilik.",
        "OFFLINE_STOCK_INSUFFICIENT" to "Stok tercatat tidak cukup. Menunggu keputusan pemilik.",
        "STOCK_INSUFFICIENT" to "Stok tercatat tidak cukup. Menunggu keputusan pemilik.",
        "REVIEW_DISMISSED" to "Pemilik memutuskan data ini tidak dicatat. Tidak masuk omzet dan stok.",
        "OFFLINE_PRICE_CONFLICT" to "Harga produk sudah berubah. Minta pemilik meninjau transaksi ini.",
        "OFFLINE_ROUNDING_CONFLICT" to "Aturan pembulatan uang sudah berubah. Perlu dicek pemilik.",
        "OFFLINE_TAX_CONFLICT" to "Aturan pajak sudah berubah. Perlu dicek pemilik.",
        "OFFLINE_UNIT_CONFLICT" to "Satuan produk tidak cocok dengan data toko. Perlu dicek pemilik.",
        "OFFLINE_OCCURRED_AT_INVALID" to "Jam HP ini tidak cocok atau waktu transaksi di luar rentang shift.",
        "OFFLINE_OPENED_AT_INVALID" to "Shift belum terkirim lebih dari 72 jam, atau jam HP ini terlalu cepat.",
        "OFFLINE_CLOSED_AT_INVALID" to "Waktu tutup shift tidak cocok dengan waktu bukanya atau jam sebenarnya.",
        "FORBIDDEN_CASH_SESSION_ROLE" to "Akun ini tidak memiliki izin untuk membuka shift.",
        "RATE_LIMITED" to "Dagara sedang sibuk. Coba lagi sebentar lagi.",
        "TOO_MANY_REQUESTS" to "Dagara sedang sibuk. Coba lagi sebentar lagi.",
        "INVALID_RECEIPT_NUMBER_FORMAT" to "Nomor nota tidak terbaca. Minta pemilik memeriksa apakah aplikasi ini perlu diperbarui.",
        "INVALID_TERMINAL_CODE" to "Kode perangkat tidak dikenal. Hubungi pemilik.",
        "DEVICE_ID_REQUIRED" to "Nomor perangkat tidak terbaca saat mengirim transaksi.",
        "RECEIPT_ISSUED_AT_REQUIRED" to "Waktu penerbitan nomor nota tidak lengkap.",
        "INVALID_RECEIPT_ISSUED_AT" to "Waktu di nomor nota tidak terbaca. Hubungi pemilik.",
        "TERMINAL_NOT_FOUND" to "HP ini belum terdaftar. Minta pemilik mendaftarkannya lagi.",
        "TERMINAL_CODE_TAKEN" to "Kode perangkat sudah dipakai HP lain.",
        "TERMINAL_DEVICE_ALREADY_REGISTERED" to "HP ini sudah terdaftar dengan kode perangkat lain.",
        "TERMINAL_NOT_REGISTERED" to "HP ini belum terdaftar atau kodenya sudah dipindah ke HP lain. Hubungi pemilik.",
        "TERMINAL_INACTIVE" to "HP ini dinonaktifkan pemilik. Menunggu tinjauan pemilik.",
        "TERMINAL_DEVICE_MISMATCH" to "Kode perangkat di nota tidak cocok dengan HP ini. Hubungi pemilik.",
        "RECEIPT_DATE_MISMATCH" to "Tanggal nomor nota tidak cocok dengan waktu transaksi. Periksa jam HP ini.",
        "RECEIPT_NUMBER_CONFLICT" to "Nomor nota sudah dipakai transaksi lain. Minta pemilik meninjau.",
    )

    private val TIME_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("HH:mm", Locale.forLanguageTag("id-ID"))
}
