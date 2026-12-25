package id.dagara.app.data.validation

/**
 * Batas panjang teks di server. Backend menghitung panjang dalam byte UTF-8 (`len()` Go), jadi satu
 * emoji bernilai 4, bukan 1.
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
}

fun String.utf8Size(): Int = codePoints().map(::utf8SizeOf).sum()

/** Batasi saat mengetik tanpa pernah memotong satu karakter (atau pasangan emoji) di tengah. */
fun String.limitUtf8(maxBytes: Int): String {
    var bytes = 0
    var index = 0
    while (index < length) {
        val codePoint = codePointAt(index)
        bytes += utf8SizeOf(codePoint)
        if (bytes > maxBytes) return substring(0, index)
        index += Character.charCount(codePoint)
    }
    return this
}

/** Penjaga terakhir sebelum disimpan: menolak dengan pesan jelas, tidak memotong diam-diam. */
fun requireServerText(value: String?, maxBytes: Int, label: String) {
    require((value?.utf8Size() ?: 0) <= maxBytes) {
        "$label terlalu panjang (maksimal $maxBytes huruf; emoji dihitung lebih). Pendekkan lalu coba lagi."
    }
}

private fun utf8SizeOf(codePoint: Int): Int = when {
    codePoint < 0x80 -> 1
    codePoint < 0x800 -> 2
    codePoint < 0x10000 -> 3
    else -> 4
}
