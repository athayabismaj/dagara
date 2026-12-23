package id.dagara.app.ui.common

import kotlin.math.abs

/**
 * Konversi bilangan bulat rupiah ke teks terbilang bahasa Indonesia.
 * Menangani 0, belasan (11-19), seratus, seribu, jutaan, miliar, triliun, dan negatif.
 */
object IndonesianNumberWords {
    private val UNITS = arrayOf(
        "",
        "satu",
        "dua",
        "tiga",
        "empat",
        "lima",
        "enam",
        "tujuh",
        "delapan",
        "sembilan",
        "sepuluh",
        "sebelas",
    )

    fun toWords(amount: Long, capitalizeWords: Boolean = false): String {
        val raw = when {
            amount == 0L -> "nol"
            amount < 0L -> "minus ${convertPositive(abs(amount))}"
            else -> convertPositive(amount)
        }
        return if (capitalizeWords) {
            raw.split(' ').joinToString(" ") { word ->
                word.replaceFirstChar { ch -> ch.uppercaseChar() }
            }
        } else {
            raw
        }
    }

    fun terbilangRupiah(amount: Long): String {
        val words = toWords(amount, capitalizeWords = true)
        return "$words Rupiah"
    }

    private fun convertPositive(n: Long): String = when {
        n < 12L -> UNITS[n.toInt()]
        n < 20L -> "${convertPositive(n - 10L)} belas"
        n < 100L -> join(UNITS[(n / 10L).toInt()], "puluh", n % 10L)
        n < 200L -> join("seratus", n - 100L)
        n < 1_000L -> join(UNITS[(n / 100L).toInt()], "ratus", n % 100L)
        n < 2_000L -> join("seribu", n - 1_000L)
        n < 1_000_000L -> join(convertPositive(n / 1_000L), "ribu", n % 1_000L)
        n < 1_000_000_000L -> join(convertPositive(n / 1_000_000L), "juta", n % 1_000_000L)
        n < 1_000_000_000_000L -> join(convertPositive(n / 1_000_000_000L), "miliar", n % 1_000_000_000L)
        else -> join(convertPositive(n / 1_000_000_000_000L), "triliun", n % 1_000_000_000_000L)
    }

    private fun join(prefix: String, remainder: Long): String =
        if (remainder == 0L) prefix else "$prefix ${convertPositive(remainder)}"

    private fun join(left: String, unit: String, remainder: Long): String =
        if (remainder == 0L) "$left $unit" else "$left $unit ${convertPositive(remainder)}"
}
