package id.dagara.app.ui.common

import java.math.BigDecimal
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols

/** Isi kolom setelah satu ketikan atau tempelan; [message] = sebab ketikannya tidak diterima. */
internal data class TypedNumber(val text: String, val message: String? = null)

internal const val UNREADABLE_NUMBER = "Angka ini belum terbaca. Contoh: 1.500 atau 1,5."
private const val ONE_NUMBER_ONLY = "Tulis satu angka saja, misalnya 1.500 atau 1,5."
private const val WRITE_IN_FULL = "Tulis angkanya lengkap, misalnya 1.500.000."
private const val RUPIAH_WITHOUT_COMMA = "Rupiah ditulis tanpa koma."
private const val NUMBER_TOO_LONG = "Angkanya terlalu besar."

private val GROUPED = Regex("[1-9]\\d{0,2}(\\.\\d{3})+")
private val GROUPED_START = Regex("[1-9]\\d{0,2}(\\.\\d{3})+\\.\\d{0,2}")
private val SINGLE_GROUP = Regex("[1-9]\\d{0,2}\\.\\d{3}")
private val GROUPED_WITH_DECIMALS = Regex("([1-9]\\d{0,2}(?:([.,])\\d{3})+)([.,])(\\d+)")
private val PLAIN_WITH_DOT = Regex("\\d*\\.(\\d{1,2}|\\d{4,})")
private val PLAIN = Regex("\\d+|\\d*[.,]\\d+")
private val NUMBER_TOKEN = Regex("[0-9.,]*[0-9][0-9.,]*|^[.,]$")
private val CURRENCY = Regex("(?i)(?<!\\p{L})(rp|idr)(?!\\p{L})\\.?")
private val AREA_UNIT = Regex("(?i)(?<!\\p{L})([cdm]?m)[23]\\b")
private val MULTIPLIER = Regex("(?i)(?<!\\p{L})(k|rb|ribu|jt|juta|miliar|milyar|lusin|kodi|gross|setengah|seperempat)(?!\\p{L})")
private val NUMBER_SYMBOLS = DecimalFormatSymbols().apply {
    groupingSeparator = '.'
    decimalSeparator = ','
}

/**
 * Satu-satunya aturan membaca jumlah, ukuran, dan persen. Koma selalu berarti desimal. Titik berarti ribuan bila diikuti tepat
 * tiga angka ("1.500" = seribu lima ratus, "0.500" tetap setengah), selain itu desimal ("1.5"). Bila keduanya ada, yang
 * terakhir desimal. `null` bila kosong atau tidak terbaca; bedakan dengan [isUnreadableNumber].
 */
internal fun readNumber(text: String): BigDecimal? {
    val number = text.trim().withoutOpenEnd()
    GROUPED_WITH_DECIMALS.matchEntire(number)?.let { match ->
        val (whole, grouping, mark, decimals) = match.destructured
        val usesOneGrouping = whole.none { it != grouping[0] && !it.isDigit() }
        if (grouping != mark && usesOneGrouping) return BigDecimal("${whole.replace(grouping, "")}.$decimals")
    }
    return when {
        GROUPED.matches(number) -> BigDecimal(number.replace(".", ""))
        PLAIN.matches(number) -> BigDecimal(number.replace(',', '.'))
        else -> null
    }
}

/** "2," dan "1.500," masih menunggu lanjutannya. */
private fun String.withoutOpenEnd(): String {
    val start = dropLast(1)
    val isOpen = endsWith(',') || endsWith('.')
    return if (isOpen && (start.all(Char::isDigit) || GROUPED.matches(start))) start else this
}

internal fun isUnreadableNumber(text: String): Boolean = text.isNotBlank() && readNumber(text) == null

/** Arti angka yang akan disimpan, untuk tulisan yang memakai titik; `null` bila tulisannya sudah jelas. */
internal fun numberMeaning(text: String): String? {
    val number = text.trim().withoutOpenEnd()
    if ('.' !in number) return null
    val value = readNumber(number) ?: return null
    val shown = value.toReadableNumber()
    if (!GROUPED.matches(number)) return "Dibaca $shown."
    val words = IndonesianNumberWords.toWords(value.toLong())
    if (!SINGLE_GROUP.matches(number)) return "Dibaca $shown ($words)."
    val other = BigDecimal(number).stripTrailingZeros()
    val hint = if (other.scale() > 0) "tulis dengan koma" else "tulis tanpa titik"
    return "Dibaca $shown ($words). Kalau maksudnya ${other.toReadableNumber()}, $hint."
}

private fun BigDecimal.toReadableNumber(): String = DecimalFormat("#,##0.######", NUMBER_SYMBOLS).format(this)

/**
 * Ketikan atau tempelan di kolom jumlah. Tulisan disimpan seperti yang diketik dan dibaca lewat [readNumber]. Yang tidak
 * terbaca ditolak seluruhnya: "2;5" tidak boleh menjadi 25, dan "1.234" tidak dipotong menjadi 1.23.
 */
internal fun typeNumber(previous: String, typed: String, maxDigits: Int, maxDecimals: Int): TypedNumber {
    val normal = typed.withPlainDigits().trim()
    if (normal.isEmpty()) return TypedNumber("")
    if (CURRENCY.containsMatchIn(normal)) return TypedNumber(previous, "Ini harga, bukan jumlah.")
    val number = findNumber(normal) ?: return TypedNumber(previous, refusal(normal))
    val text = number.withoutLeadingZeros()
    val value = readNumber(text)
    val isDeletion = typed.length < previous.length
    return when {
        value == null && !isDeletion && !GROUPED_START.matches(text) ->
            TypedNumber(previous, if (hasTooManyDecimals(text, maxDecimals)) tooManyDecimals(maxDecimals) else UNREADABLE_NUMBER)
        value == null -> TypedNumber(text, UNREADABLE_NUMBER.takeIf { !GROUPED_START.matches(text) })
        value.precision() - value.scale() > maxDigits -> TypedNumber(previous, NUMBER_TOO_LONG)
        // Angka lama yang lebih teliti tetap bisa diubah, asal tidak menambah angka di belakang koma.
        decimalsOf(text, value) > maxDecimals.coerceAtLeast(if (isDeletion) decimalsOf(previous) else 0) ->
            TypedNumber(previous, tooManyDecimals(maxDecimals))
        else -> TypedNumber(text)
    }
}

/**
 * Ketikan atau tempelan di kolom rupiah; hasilnya angka saja. [shown] adalah tulisan yang sedang tampil, boleh dengan titik
 * ribuan. Titik selagi mengetik hanya pemisah ribuan. Tempelan dibaca utuh: "Rp 15.000,00" adalah 15000, sedangkan "1.500,50"
 * dan "1.5" ditolak.
 */
internal fun typeRupiah(shown: String, typed: String, maxDigits: Int = DEFAULT_MAX_RUPIAH_DIGITS): TypedNumber {
    val old = shown.takeIf { ',' in it } ?: shown.filter(Char::isDigit)
    val normal = typed.withPlainDigits().trim()
    if (normal.isEmpty()) return TypedNumber("")
    val digits = if (isPlainEdit(shown, normal)) {
        normal.filter(Char::isDigit)
    } else {
        val number = findNumber(normal.replace(CURRENCY, " ")) ?: return TypedNumber(old, refusal(normal))
        val value = readNumber(number)
        val isWhole = value != null && value.scale() <= 2 && value.stripTrailingZeros().scale() <= 0
        val isRupiah = isWhole && !PLAIN_WITH_DOT.matches(number) && !normal.endsWith(',')
        if (value == null || !isRupiah) return TypedNumber(old, RUPIAH_WITHOUT_COMMA)
        value.toBigInteger().toString()
    }
    val clean = digits.trimStart('0').ifEmpty { if (digits.isEmpty()) "" else "0" }
    return if (clean.length > maxDigits) TypedNumber(old, NUMBER_TOO_LONG) else TypedNumber(clean)
}

/** Hanya menambah angka atau titik ribuan, atau menghapus; bukan tempelan yang punya arti sendiri. */
private fun isPlainEdit(shown: String, typed: String): Boolean {
    if (typed.any { !it.isDigit() && it != '.' }) return false
    val start = shown.commonPrefixWith(typed).length
    val end = shown.drop(start).commonSuffixWith(typed.drop(start)).length
    val added = typed.substring(start, typed.length - end)
    return added.all(Char::isDigit) || added == "."
}

private fun decimalsOf(text: String, value: BigDecimal? = readNumber(text)): Int =
    if (value == null) 0 else if (text.startsWith("0")) value.stripTrailingZeros().scale().coerceAtLeast(0) else value.scale()

private fun hasTooManyDecimals(text: String, maxDecimals: Int): Boolean = text.substringAfterLast(',', "").length > maxDecimals

private fun tooManyDecimals(max: Int) = "Paling banyak $max angka di belakang koma."

private fun refusal(typed: String): String = if (MULTIPLIER.containsMatchIn(typed)) WRITE_IN_FULL else ONE_NUMBER_ONLY

/** Satu-satunya angka di tulisan itu, misalnya "1.500" dari "*1.500* sak"; `null` bila tidak ada atau lebih dari satu. */
private fun findNumber(typed: String): String? {
    val text = typed.replace(AREA_UNIT, "")
    val match = NUMBER_TOKEN.findAll(text).singleOrNull() ?: return null
    val before = text.substring(0, match.range.first).trimEnd()
    if (before.lastOrNull()?.let { it in "-\u2212\u2013+/" } == true) return null
    val around = text.removeRange(match.range)
    val hasOtherWriting = around.any { it.isDigit() || it in "/\u00BD\u00BC\u00BE" }
    return match.value.takeUnless { hasOtherWriting || MULTIPLIER.containsMatchIn(around) }
}

private fun String.withoutLeadingZeros(): String {
    val whole = takeWhile(Char::isDigit)
    return whole.trimStart('0').ifEmpty { "0" } + drop(whole.length)
}

/** Angka dan koma dari keyboard bahasa lain. */
private fun String.withPlainDigits(): String = map { char ->
    when (char) {
        '\u066B', '\u060C', '\uFF0C' -> ','
        '\uFF0E' -> '.'
        else -> Character.digit(char, 10).takeIf { it >= 0 }?.let { '0' + it } ?: char
    }
}.joinToString("")

/** Aturan isi satu kolom angka. */
internal data class NumberRule(val maxDigits: Int = 9, val maxDecimals: Int = 2, val isRupiah: Boolean = false) {
    fun type(shown: String, typed: String): TypedNumber =
        if (isRupiah) typeRupiah(shown, typed, maxDigits) else typeNumber(shown, typed, maxDigits, maxDecimals)

    /** Rupiah tampil dengan titik ribuan, jadi artinya sudah terlihat. */
    fun meaning(text: String): String? = if (isRupiah) null else numberMeaning(text)

    companion object {
        val RUPIAH = NumberRule(maxDigits = DEFAULT_MAX_RUPIAH_DIGITS, isRupiah = true)
    }
}
