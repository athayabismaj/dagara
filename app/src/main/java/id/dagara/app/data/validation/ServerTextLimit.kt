package id.dagara.app.data.validation

/**
 * Batas panjang teks di server. Backend menghitung per karakter Unicode (code point), sama dengan
 * `char_length()` PostgreSQL, setelah spasi di awal dan akhir dibuang. Satu emoji sederhana bernilai 1.
 */
object ServerTextLimit {
    const val ITEM_NOTE = 300
    const val TRANSACTION_NOTES = 1000
    const val PAYMENT_REFERENCE = 100
    const val SHIFT_NOTE = 500
    const val EXPENSE_CATEGORY = 100
    const val EXPENSE_DESCRIPTION = 500
    const val CUSTOMER_NAME = 120
    const val CUSTOMER_PHONE = 24
    const val CUSTOMER_ADDRESS = 500
    const val REVIEW_NOTE = 1000
    const val REVIEW_PRODUCT_NAME = 150
}

/** Jumlah karakter seperti hitungan server: bukan byte, dan bukan `length` (yang menghitung emoji dua kali). */
fun String.charCount(): Int = codePointCount(0, length)

/** Batasi saat mengetik tanpa pernah memotong pasangan emoji di tengah. */
fun String.limitChars(max: Int): String =
    if (charCount() <= max) this else substring(0, offsetByCodePoints(0, max))

/** Penjaga terakhir sebelum disimpan: menolak dengan pesan jelas, tidak memotong diam-diam. */
fun requireServerText(value: String?, max: Int, label: String) {
    require((value?.trim()?.charCount() ?: 0) <= max) {
        "$label terlalu panjang (maksimal $max karakter). Pendekkan lalu coba lagi."
    }
}
