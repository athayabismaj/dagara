package id.dagara.app.data.repository.v1

/**
 * Arti satu alasan tinjauan bagi pemilik. Semua alasan bisa "Terima" maupun "Jangan catat"; yang berbeda hanya
 * penjelasan dan bantuan tambahannya. Dipilih dari kode persis, tidak pernah dari potongan kata.
 */
data class SyncReviewReason(
    val label: String,
    /** Yang dilakukan server bila diterima, atau langkah yang perlu dilakukan pemilik lebih dulu. */
    val note: String? = null,
    val needsStockAdjustment: Boolean = false,
)

internal object SyncReviewReasons {
    const val CONTENT_REJECTED = "OFFLINE_CONTENT_REJECTED"
    const val STOCK_INSUFFICIENT = "OFFLINE_STOCK_INSUFFICIENT"
    const val TIME_IN_FUTURE = "OFFLINE_TIME_IN_FUTURE"

    private const val RECOVERED_SHIFT =
        "Bila diterima, data ini masuk ke shift susulan yang dibuat otomatis untuk tanggal itu."
    private const val CUSTOMER_PRICE = "Bila diterima, nilai yang sudah dibayar pembeli yang dicatat."

    private val byCode: Map<String, SyncReviewReason> = mapOf(
        CONTENT_REJECTED to SyncReviewReason("Isi data tidak lengkap atau tidak terbaca"),
        "OFFLINE_SESSION_DISMISSED" to SyncReviewReason("Buka shift-nya tidak dicatat", RECOVERED_SHIFT),
        "CASH_SESSION_NOT_FOUND" to SyncReviewReason("Shift tidak ditemukan", RECOVERED_SHIFT),
        "CUSTOMER_NOT_FOUND" to SyncReviewReason(
            "Pelanggan tidak ditemukan",
            "Nota tempo atau DP perlu pelanggan. Kamu bisa memilihnya saat menerima.",
        ),
        "PRODUCT_NOT_FOUND" to SyncReviewReason(
            "Barang tidak ditemukan",
            "Ada barang di nota ini yang tidak ada di daftar produkmu.",
        ),
        "RECEIPT_NUMBER_CONFLICT" to SyncReviewReason(
            "Nomor nota sudah dipakai",
            "Bila diterima, nota ini mendapat nomor baru berakhiran -S1. Nomor lamanya tetap bisa dicari.",
        ),
        "RECEIPT_DATE_MISMATCH" to SyncReviewReason("Tanggal di nomor nota berbeda"),
        "OFFLINE_MANUAL_DISCOUNT_NOT_ALLOWED" to SyncReviewReason("Diskon kasir melebihi batas", CUSTOMER_PRICE),
        "OFFLINE_PRICE_CONFLICT" to SyncReviewReason("Harga berbeda dengan harga toko", CUSTOMER_PRICE),
        "OFFLINE_UNIT_CONFLICT" to SyncReviewReason("Satuan jual berbeda", CUSTOMER_PRICE),
        "OFFLINE_TAX_CONFLICT" to SyncReviewReason("Pajak berbeda", CUSTOMER_PRICE),
        STOCK_INSUFFICIENT to SyncReviewReason(
            "Stok kurang",
            "Stok di aplikasi lebih sedikit dari yang terjual. Sesuaikan stoknya dulu, lalu terima.",
            needsStockAdjustment = true,
        ),
        TIME_IN_FUTURE to SyncReviewReason(
            "Jam HP kasir terlalu maju",
            "Bila diterima, tanggal yang dipakai adalah saat data ini sampai di server.",
        ),
        "OFFLINE_TIME_BEFORE_SESSION" to SyncReviewReason("Dicatat sebelum shift dibuka"),
        "OFFLINE_AFTER_SESSION_CLOSED" to SyncReviewReason(
            "Dicatat setelah shift ditutup",
            "Bila diterima, kas shift itu dihitung ulang dan perubahannya tampil di ringkasan shift.",
        ),
        "OFFLINE_SESSION_TOO_OLD" to SyncReviewReason("Shift terlalu lama baru terkirim"),
        "SESSION_ALREADY_CLOSED" to SyncReviewReason("Shift sudah ditutup"),
        "SESSION_NUMBER_CONFLICT" to SyncReviewReason("Nomor shift sudah dipakai"),
        "SESSION_NUMBER_DATE_MISMATCH" to SyncReviewReason("Tanggal di nomor shift berbeda"),
        "INVALID_SESSION_NUMBER_FORMAT" to SyncReviewReason("Nomor shift tidak dikenali"),
        "TERMINAL_INACTIVE" to SyncReviewReason("Perangkat kasir dinonaktifkan"),
        "TERMINAL_DEVICE_MISMATCH" to SyncReviewReason("Perangkat kasir sudah berganti HP"),
    )

    private val unknown = SyncReviewReason("Perlu diperiksa")

    val knownCodes: Set<String> get() = byCode.keys

    fun of(code: String): SyncReviewReason = byCode[code.trim()] ?: unknown
}
