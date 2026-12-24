package id.dagara.app.ui.dashboard.owner

import java.math.BigDecimal
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class OwnerFormattersTest {
    @Test
    fun wholeRupiahAndShortDate() {
        assertEquals("Rp 38.000", formatRupiahWhole(BigDecimal("38000.00")))
        assertEquals("Rp 7.600.000", formatRupiahWhole(BigDecimal("7600000")))
        assertEquals("23 Des 2026", formatIndonesianDateShort(LocalDate.of(2026, 12, 23)))
    }
}
