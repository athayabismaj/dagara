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
}
