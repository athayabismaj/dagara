package id.dagara.app.ui.common

import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Satu aturan baca angka untuk layar pemilik dan kasir. */
class NumberInputTest {
    private fun paste(text: String, before: String = "", decimals: Int = 2) = typeNumber(before, text, maxDigits = 9, maxDecimals = decimals)
    private fun type(keys: String) = keys.fold(TypedNumber("")) { now, key -> typeNumber(now.text, now.text + key, 9, 2) }
    private fun read(text: String) = readNumber(text)?.stripTrailingZeros()?.toPlainString()

    /** Tulisan ke nilai yang tersimpan. */
    private val examples = mapOf(
        "1500" to "1500",
        "1.500" to "1500",
        "1,5" to "1.5",
        "1.5" to "1.5",
        "12.500" to "12500",
        "1.234,56" to "1234.56",
        "1,234.56" to "1234.56",
        "1.500.000" to "1500000",
        "0.500" to "0.5",
        "0,5" to "0.5",
        "2.50" to "2.5",
        "1234.5" to "1234.5",
    )

    @Test
    fun `mengetik dan menempel menghasilkan angka yang sama`() {
        examples.forEach { (text, value) ->
            assertEquals("tempel $text", value, read(paste(text).text))
            assertNull(text, paste(text).message)
            if (',' !in text.substringBefore('.')) assertEquals("ketik $text", value, read(type(text).text))
        }
    }

    @Test
    fun `tulisan yang bisa berarti dua hal selalu disertai artinya`() {
        assertEquals("Dibaca 1.500 (seribu lima ratus). Kalau maksudnya 1,5, tulis dengan koma.", numberMeaning("1.500"))
        assertEquals("Dibaca 12.500 (dua belas ribu lima ratus). Kalau maksudnya 12,5, tulis dengan koma.", numberMeaning("12.500"))
        assertEquals("Dibaca 2.000 (dua ribu). Kalau maksudnya 2, tulis tanpa titik.", numberMeaning("2.000"))
        assertEquals("Dibaca 1,5.", numberMeaning("1.5"))
        assertEquals("Dibaca 0,5.", numberMeaning("0.500"))
        assertEquals("Dibaca 1.234,56.", numberMeaning("1.234,56"))
        assertEquals("Dibaca 1.234,56.", numberMeaning("1,234.56"))
        assertEquals("Dibaca 1.500.000 (satu juta lima ratus ribu).", numberMeaning("1.500.000"))
        listOf("", "1500", "1,5", "1.", "1,", "abc").forEach { assertNull(it, numberMeaning(it)) }
    }

    @Test
    fun `tempelan WhatsApp dibaca utuh`() {
        listOf("1.500 sak", "*1.500* sak", "Semen: 1.500 sak\n", "\u200e1.500\u00a0sak", " 1.500 ", "1.500 m3", "1.500 m²", "_1.500_", "1.500 meter").forEach {
            assertEquals(it, TypedNumber("1.500"), paste(it))
        }
        assertEquals(TypedNumber("2,5"), paste("٢٫٥"))
    }

    @Test
    fun `tulisan yang bukan satu angka ditolak seluruhnya dengan penjelasan`() {
        val odd = listOf(
            "2 5", "2;5", "2-5", "2x5", "2x3", "2'5", "1/2", "-5", "2,,5", "2.,5", "2,5,", "2..5", "1.234.5678", "1,500,000", "sak",
            "1,5 juta", "2 rb", "2k", "1 setengah", "Rp 1.500", "2\u200b5", "semen 40 kg 5 sak", "1,500", "1.2345", "9999999999",
        )
        odd.forEach {
            assertEquals(it, "7", paste(it, before = "7").text)
            assertNotNull(it, paste(it, before = "7").message)
        }
    }

    @Test
    fun `angka di belakang koma tidak pernah dipotong diam-diam`() {
        assertEquals(TypedNumber("2,55", "Paling banyak 2 angka di belakang koma."), type("2,555"))
        assertEquals("1234.567", read(paste("1234.567", decimals = 4).text))
        assertEquals("1234,56", typeNumber("1234,56", "1234,567", 9, 2).text)
    }

    @Test
    fun `selama belum selesai diketik tulisannya tetap tetapi belum menjadi angka`() {
        listOf("1.500.", "1.500.0", "1.500.00").forEach { assertEquals(it, type(it).text) }
        assertEquals("1500", read("1.500."))
        listOf("1.500.0", "1.500.00", "2,5,", "abc").forEach { assertTrue(it, isUnreadableNumber(it)) }
        listOf("", " ", "0", "1.500", "2,").forEach { assertFalse(it, isUnreadableNumber(it)) }
        assertEquals("7", type("007").text)
        assertEquals("0,5", type(",5").text)
        assertEquals("", paste("", before = "5").text)
    }

    @Test
    fun `menghapus dari tengah tidak ditahan dan tidak menjadi angka lain diam-diam`() {
        val middle = typeNumber("1.500.000", "1.50.000", 9, 2)
        assertEquals("1.50.000", middle.text)
        assertEquals(UNREADABLE_NUMBER, middle.message)
        assertTrue(isUnreadableNumber(middle.text))
        assertEquals("12.345,6", typeNumber("12.345,6", "12.3456", 9, 2).text)
    }

    @Test
    fun `angka lama yang lebih teliti terbaca persis dan tetap bisa diubah`() {
        assertEquals(BigDecimal("1.333"), readNumber("1,333"))
        assertEquals("1,333", typeNumber("11,333", "1,333", 9, 2).text)
        assertEquals("1,33", typeNumber("1,333", "1,33", 9, 2).text)
    }

    @Test
    fun `rupiah yang ditempel dibaca utuh dan sen tidak pernah menjadi ribuan`() {
        listOf("Rp 15.000,00", "Rp15.000", "Rp.15.000,-", "15.000", "15000", "15.000,0", "*Rp 15.000*", "IDR 15,000.00", "15.000 per sak").forEach {
            assertEquals(it, TypedNumber("15000"), typeRupiah("", it))
        }
        listOf("1.500,50", "1.5", "15,000", "15.00", "1500,", "15 rb", "1,5 juta", "10.000 - 15.000", "9999999999999").forEach {
            assertEquals(it, "700", typeRupiah("700", it).text)
            assertNotNull(it, typeRupiah("700", it).message)
        }
    }

    @Test
    fun `mengetik rupiah berjalan di kolom polos maupun yang menampilkan titik ribuan`() {
        fun type(keys: String, show: (String) -> String) = keys.fold("") { now, key -> typeRupiah(show(now), show(now) + key).text }
        fun dotted(digits: String) = digits.reversed().chunked(3).joinToString(".").reversed()
        listOf<(String) -> String>({ it }, ::dotted).forEach { show ->
            assertEquals("15000", type("15000", show))
            assertEquals("15000", type("15.000", show))
            assertEquals("1500000", type("01500000", show))
        }
        assertEquals("1500000", typeRupiah("1.500", "1.500000").text)
        assertEquals("150", typeRupiah("1.500", "1.50").text)
        assertEquals("", typeRupiah("1", "").text)
        assertEquals("1500,5", typeRupiah("1500,5", "1500,55").text)
    }
}
