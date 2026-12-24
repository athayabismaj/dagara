package id.dagara.app.ui.produk.shared

import java.math.BigDecimal
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class ProdukFormatTest {
    @Test
    fun `quantity uses Indonesian separators and drops trailing zeros`() {
        assertEquals("40", formatProdukQty(BigDecimal("40.000")))
        assertEquals("1.200", formatProdukQty(BigDecimal("1200")))
        assertEquals("1.234.567,25", formatProdukQty(BigDecimal("1234567.250")))
        assertEquals("-2,5", formatProdukQty(BigDecimal("-2.5")))
        assertEquals("0", formatProdukQty(BigDecimal("0.000")))
        assertEquals("9 lembar", formatProdukQtyUnit(BigDecimal("9"), "lembar"))
        assertEquals("9", formatProdukQtyUnit(BigDecimal("9"), " "))
    }

    @Test
    fun `saved data label includes the date only when it is not today`() {
        val saved = "2026-12-22T10:32:00"
        assertEquals("Data per 10.32", formatDataAsOf(saved, LocalDate.of(2026, 12, 22)))
        assertEquals("Data per 22 Des 2026, 10.32", formatDataAsOf(saved, LocalDate.of(2026, 12, 23)))
        assertEquals("Waktu data tidak diketahui", formatDataAsOf(null, LocalDate.of(2026, 12, 23)))
    }

    @Test
    fun `short rupiah keeps enough digits and never says 1000 jt`() {
        assertEquals("Rp 0", formatRupiahRingkas(0))
        assertEquals("Rp 420.000", formatRupiahRingkas(420_000))
        assertEquals("Rp 3,52 jt", formatRupiahRingkas(3_520_000))
        assertEquals("Rp 283,1 jt", formatRupiahRingkas(283_120_000))
        assertEquals("Rp 1 M", formatRupiahRingkas(999_990_000))
        assertEquals("Rp 1,25 M", formatRupiahRingkas(1_250_000_000))
        assertEquals("−Rp 3,5 jt", formatRupiahRingkas(-3_500_000))
    }
}
