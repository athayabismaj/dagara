package id.dagara.app.ui.cashier.sync

import id.dagara.app.data.local.model.SyncStatus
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
        val rawMessage = lastError?.trim().orEmpty()

        if (syncStatus == SyncStatus.PENDING &&
            OfflineTimeConflictPolicy.isOccurredAtInvalidCode(normalizedCode) &&
            deferredUntilMillis != null
        ) {
            val hhmm = Instant.ofEpochMilli(deferredUntilMillis)
                .atZone(ZoneId.systemDefault())
                .format(TIME_FORMATTER)
            return "Jam data lebih maju dari jam server. Akan dikirim otomatis setelah $hhmm."
        }

        if (normalizedCode == CashSessionActiveBlockingMatcher.ERROR_CODE_ACTIVE_SESSION_BLOCKING_OPEN) {
            return "Menunggu shift sebelumnya selesai ditutup di server."
        }

        KNOWN_CODE_MESSAGES[normalizedCode]?.let { return it }

        if (rawMessage.isBlank()) {
            return when (syncStatus) {
                SyncStatus.FAILED -> "Data belum bisa dikirim ke server. Coba kirim lagi."
                SyncStatus.CONFLICT -> "Data berbeda dengan aturan di server. Perlu dicek pemilik."
                SyncStatus.IN_REVIEW -> "Data menunggu tinjauan pemilik."
                SyncStatus.DISMISSED -> "Pemilik memutuskan data ini tidak dicatat."
                SyncStatus.PENDING, SyncStatus.SYNCING, SyncStatus.SYNCED -> null
            }
        }

        // Keputusan hanya dari error.code; pesan server ditampilkan apa adanya (dirapikan).
        return cleanTechnicalText(rawMessage)
            .ifBlank { "Data belum bisa dikirim ke server. Coba kirim lagi." }
    }

    private fun cleanTechnicalText(raw: String): String {
        return raw
            .replace(Regex("\\s*\\(\\d{3}\\)\\s*$"), "")
            .replace(Regex("HTTP\\s+\\d{3}", RegexOption.IGNORE_CASE), "kendala server")
            .trim()
    }

    private const val UNREADABLE_CONTENT =
        "Server tidak bisa menerima isi data ini. Datanya aman di HP ini. Jangan hapus aplikasi, lalu buka Bantuan."

    private val KNOWN_CODE_MESSAGES = mapOf(
        "INVALID_REQUEST" to UNREADABLE_CONTENT,
        "VALIDATION_ERROR" to UNREADABLE_CONTENT,
        "PAYLOAD_TOO_LARGE" to UNREADABLE_CONTENT,
        "OFFLINE_CONTENT_REJECTED" to "Ada isi data yang tidak lengkap atau tidak terbaca. Menunggu keputusan pemilik.",
        "OFFLINE_SESSION_DISMISSED" to "Buka shift-nya tidak dicatat pemilik. Data ini menunggu keputusan pemilik.",
        "CASH_SESSION_NOT_FOUND" to "Shift data ini tidak ditemukan di server. Menunggu keputusan pemilik.",
        "SESSION_ALREADY_CLOSED" to "Shift ini sudah ditutup di server. Menunggu keputusan pemilik.",
        "SESSION_NUMBER_CONFLICT" to "Nomor shift sudah dipakai shift lain. Menunggu keputusan pemilik.",
        "CUSTOMER_NOT_FOUND" to "Pelanggan di nota ini tidak ditemukan di server. Menunggu keputusan pemilik.",
        "PRODUCT_NOT_FOUND" to "Ada barang yang tidak ditemukan di server. Menunggu keputusan pemilik.",
        "SYNC_REVIEW_QUEUE_FULL" to
            "Terlalu banyak data menunggu keputusan pemilik. Dikirim lagi otomatis setelah sebagian diputuskan.",
        "OFFLINE_TIME_IN_FUTURE" to "Waktu data lebih maju dari jam server. Periksa jam HP ini lalu hubungi pemilik.",
        "OFFLINE_TIME_BEFORE_SESSION" to "Waktu data lebih awal dari pembukaan shift. Perlu dicek pemilik.",
        "OFFLINE_SESSION_TOO_OLD" to "Shift offline terlalu lama belum terkirim. Perlu dicek pemilik.",
        "OFFLINE_AFTER_SESSION_CLOSED" to "Data dibuat setelah shift ditutup di server. Perlu dicek pemilik.",
        "OFFLINE_DEPENDENCY_MISSING" to "Menunggu data sebelumnya (pelanggan atau shift) terkirim. Akan dicoba lagi otomatis.",
        "ACTIVE_CASH_SESSION_EXISTS" to "Masih ada shift aktif di server. Akan dicoba lagi setelah shift itu ditutup.",
        "OFFLINE_MANUAL_DISCOUNT_NOT_ALLOWED" to "Diskon manual tidak diizinkan untuk transaksi offline. Perlu dicek pemilik.",
        "OFFLINE_STOCK_INSUFFICIENT" to "Stok di server tidak mencukupi. Menunggu keputusan pemilik.",
        "STOCK_INSUFFICIENT" to "Stok di server tidak mencukupi. Menunggu keputusan pemilik.",
        "REVIEW_DISMISSED" to "Pemilik memutuskan data ini tidak dicatat. Tidak masuk omzet dan stok.",
        "OFFLINE_PRICE_CONFLICT" to "Harga produk di server berubah. Minta pemilik meninjau transaksi ini.",
        "OFFLINE_ROUNDING_CONFLICT" to "Aturan pembulatan kas di server berubah. Perlu dicek pemilik.",
        "OFFLINE_TAX_CONFLICT" to "Aturan pajak di server berubah. Perlu dicek pemilik.",
        "OFFLINE_UNIT_CONFLICT" to "Satuan produk berbeda dengan data server. Perlu dicek pemilik.",
        "OFFLINE_OCCURRED_AT_INVALID" to "Jam HP ini tidak cocok atau waktu transaksi di luar rentang shift.",
        "OFFLINE_OPENED_AT_INVALID" to "Shift belum terkirim lebih dari 72 jam, atau jam HP ini lebih cepat dari server.",
        "OFFLINE_CLOSED_AT_INVALID" to "Waktu tutup shift tidak sesuai dengan waktu buka shift atau jam server.",
        "FORBIDDEN_CASH_SESSION_ROLE" to "Akun ini tidak memiliki izin untuk membuka shift.",
        "RATE_LIMITED" to "Server sedang sibuk. Coba lagi beberapa saat lagi.",
        "TOO_MANY_REQUESTS" to "Server sedang sibuk. Coba lagi beberapa saat lagi.",
        "INVALID_RECEIPT_NUMBER_FORMAT" to "Format nomor nota tidak valid. Hubungi pemilik untuk memeriksa versi aplikasi.",
        "INVALID_TERMINAL_CODE" to "Kode perangkat tidak dikenal. Hubungi pemilik.",
        "DEVICE_ID_REQUIRED" to "Nomor perangkat tidak terbaca saat mengirim transaksi.",
        "RECEIPT_ISSUED_AT_REQUIRED" to "Waktu penerbitan nomor nota tidak lengkap.",
        "INVALID_RECEIPT_ISSUED_AT" to "Format waktu penerbitan nomor nota tidak valid.",
        "TERMINAL_NOT_FOUND" to "HP ini belum terdaftar di server. Minta pemilik mendaftarkannya lagi.",
        "TERMINAL_CODE_TAKEN" to "Kode perangkat sudah dipakai HP lain.",
        "TERMINAL_DEVICE_ALREADY_REGISTERED" to "HP ini sudah terdaftar dengan kode perangkat lain.",
        "TERMINAL_NOT_REGISTERED" to "HP ini belum terdaftar atau kodenya sudah dipindah ke HP lain. Hubungi pemilik.",
        "TERMINAL_INACTIVE" to "HP ini dinonaktifkan pemilik. Menunggu tinjauan pemilik.",
        "TERMINAL_DEVICE_MISMATCH" to "Kode perangkat di nota tidak cocok dengan HP ini. Hubungi pemilik.",
        "RECEIPT_DATE_MISMATCH" to "Tanggal nomor nota tidak cocok dengan waktu transaksi di server. Periksa jam HP ini.",
        "RECEIPT_NUMBER_CONFLICT" to "Nomor nota sudah dipakai transaksi lain di server. Minta pemilik meninjau.",
    )

    private val TIME_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("HH:mm", Locale.forLanguageTag("id-ID"))
}
