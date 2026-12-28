package id.dagara.app.ui.checkout

import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Mengetik jumlah satu huruf demi satu huruf, seperti yang dikirim keyboard. */
class CartQuantityTest {
    private fun type(keys: String, unitFactor: String = "1"): TypedQuantity {
        var now = TypedQuantity("", null)
        keys.forEach { now = typeQuantity(now.text, now.text + it, BigDecimal(unitFactor), "meter") }
        return now
    }

    private fun paste(text: String, before: String = "1") = typeQuantity(before, text, BigDecimal.ONE, "sak")

    @Test fun `koma dan titik desimal terbaca sama dan artinya ditampilkan`() {
        assertEquals("2,5" to BigDecimal("2.5"), type("2,5").run { text to quantity })
        assertEquals("2.5" to BigDecimal("2.5"), type("2.5").run { text to quantity })
        assertEquals("Dibaca 2,5.", type("2.5").meaning)
        assertNull(type("2,5").meaning)
        assertEquals(BigDecimal("2.5"), paste("2,50").quantity)
    }

    @Test fun `titik ribuan terbaca sama seperti di layar pemilik`() {
        listOf(type("1.500"), paste("1.500"), paste("*1.500* sak")).forEach {
            assertEquals("1.500" to BigDecimal(1500), it.text to it.quantity)
            assertEquals("Dibaca 1.500 (seribu lima ratus). Kalau maksudnya 1,5, tulis dengan koma.", it.meaning)
        }
        assertEquals(BigDecimal("1234.56"), type("1.234,56").quantity)
    }

    @Test fun `angka dan koma keyboard bahasa lain terbaca sama`() {
        listOf("٢٫٥", "۲٫۵", "२.५", "2،5", "２，５", "２．５").forEach { assertEquals(it, BigDecimal("2.5"), paste(it).quantity) }
    }

    @Test fun `dua koma lima tidak pernah menjadi dua puluh lima`() {
        val odd = listOf("2;5", "2'5", "2 5", "2-5", "2\u00a05", "2,,5", "2.,5", "2,5,", "2..5", "2x5", "2·5", "2\u200b5", "2\n5")
        odd.forEach { typed ->
            assertEquals(typed, BigDecimal.ONE, paste(typed).quantity)
            assertEquals(typed, "1", paste(typed).text)
        }
        "2,5".indices.forEach { assertTrue(type("2,5".take(it + 1)).quantity!! < BigDecimal.TEN) }
    }

    @Test fun `angka ketiga di belakang koma ditolak dan angka sebelumnya tetap`() {
        val typed = type("2,555")
        assertEquals("2,55", typed.text)
        assertEquals(BigDecimal("2.55"), typed.quantity)
        assertTrue(typed.message!!.contains("2 angka"))
    }

    @Test fun `kosong, nol, dan koma saja belum menjadi jumlah tetapi teksnya tetap`() {
        listOf("" to "", "0" to "0", "0," to "0,", "0,0" to "0,0", "0,00" to "0,00", "," to "0,").forEach { (typed, shown) ->
            val now = paste(typed)
            assertNull(typed, now.quantity)
            assertEquals(shown, now.text)
        }
        assertEquals(BigDecimal("0.5"), type(",5").quantity)
        assertEquals(BigDecimal("2"), type("2,").quantity)
        assertEquals("7", paste("007").text)
    }

    @Test fun `jumlah terlalu besar ditolak`() {
        assertEquals("9999999", type("99999999").text)
    }

    @Test fun `jumlah yang jadi tiga angka desimal di satuan dasar diberi tahu saat mengetik`() {
        val typed = type("0,33", unitFactor = "2.5")
        assertNull(typed.quantity)
        assertTrue(typed.message!!.contains("0,825 meter"))
        assertEquals(BigDecimal("0.4"), type("0,4", unitFactor = "2.5").quantity)
        // Isi satuannya sendiri yang terlalu rinci: mengubah jumlah tidak menolong.
        assertEquals("Isi satuan ini belum bisa dihitung. Pakai satuan meter.", type("3", unitFactor = "2.125").message)
    }
}
