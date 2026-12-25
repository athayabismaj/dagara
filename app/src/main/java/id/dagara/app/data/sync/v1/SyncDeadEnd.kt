package id.dagara.app.data.sync.v1

/**
 * Kegagalan yang belum punya jalan penyelesaian tanpa perubahan backend (lihat docs/SINKRON_OFFLINE.md).
 * Datanya tetap disimpan di HP kasir dan pengguna diarahkan ke Bantuan. Jangan menyarankan mencatat
 * ulang: setelah backend diperbaiki, data lama bisa diterima dan penjualannya tercatat dua kali.
 */
object SyncDeadEnd {
    /** Alasan tinjauan yang hanya bisa ditutup pemilik dengan tidak mencatatnya. */
    private val REVIEW_REASONS = setOf(
        "RECEIPT_NUMBER_CONFLICT",
        "SESSION_NUMBER_CONFLICT",
        "CASH_SESSION_NOT_FOUND",
        "CUSTOMER_NOT_FOUND",
        "PRODUCT_NOT_FOUND",
        "TERMINAL_DEVICE_MISMATCH",
    )
    private val REJECTED_CONTENT_STATUSES = setOf(400, 422)

    const val TITLE = "Belum bisa diselesaikan"
    const val CASHIER_ADVICE = "Datanya aman di HP ini. Jangan hapus aplikasi, lalu buka Bantuan."
    const val OWNER_ADVICE =
        "Datanya aman di HP kasir. Jangan hapus aplikasi di HP itu dan biarkan dulu di sini, lalu buka Bantuan."

    fun isReviewDeadEnd(reasonCode: String?): Boolean = reasonCode?.trim()?.uppercase() in REVIEW_REASONS

    /** Isinya ditolak server, sehingga mengirim ulang isi yang sama selalu ditolak dan tidak masuk tinjauan. */
    fun isRejectedContent(httpStatus: Int?): Boolean = httpStatus in REJECTED_CONTENT_STATUSES
}
