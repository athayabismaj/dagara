package id.dagara.app.data.costing

import id.dagara.app.domain.pricing.PricingSettings
import id.dagara.app.domain.pricing.TaxMode
import id.dagara.app.ui.pricemanagement.formLabel
import java.math.BigDecimal
import java.math.RoundingMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Vektor yang sama diuji di backend Go. */
class ProductMarginTest {
    private val noTax = PricingSettings()
    private val include = PricingSettings(taxEnabled = true, taxRate = BigDecimal("11.00"), taxMode = TaxMode.INCLUDE)
    private val exclude = include.copy(taxMode = TaxMode.EXCLUDE)

    private fun margin(
        price: Int,
        type: String? = null,
        value: String? = null,
        tax: PricingSettings = noTax,
        cost: Int = 54_000,
    ) = ProductMargin.of(BigDecimal(price), type, value?.let(::BigDecimal), BigDecimal(cost), tax)

    private fun check(actual: ProductMargin, effective: Long, net: Long, percent: String?, low: Boolean) {
        assertEquals(effective, actual.effectivePrice)
        assertEquals(net, actual.netPrice)
        assertEquals(percent?.let(::BigDecimal), actual.percent?.setScale(2, RoundingMode.HALF_UP))
        assertEquals(low, actual.isLow)
    }

    @Test
    fun `shared vectors match the server`() {
        check(margin(63_000), 63_000, 63_000, "14.29", false)
        check(margin(63_000, tax = exclude), 63_000, 63_000, "14.29", false)
        check(margin(63_000, tax = include), 63_000, 56_757, "4.86", true)
        check(margin(63_000, "PERCENTAGE", "5"), 59_850, 59_850, "9.77", true)
        check(margin(63_000, "PERCENTAGE", "5", include), 59_850, 53_919, "-0.15", true)
        check(margin(60_000, "PERCENTAGE", "5"), 57_000, 57_000, "5.26", true)
        check(margin(60_000, "PERCENTAGE", "5", include), 57_000, 51_351, "-5.16", true)
        check(margin(59_000, "PERCENTAGE", "5"), 56_050, 56_050, "3.66", true)
        check(margin(63_000, "FIXED_AMOUNT", "5000"), 58_000, 58_000, "6.90", true)
        check(margin(59_000, "FIXED_AMOUNT", "5000", include), 54_000, 48_649, "-11.00", true)
        check(margin(63_000, "PERCENTAGE", "100"), 0, 0, null, true)
        check(margin(63_000, cost = 0), 63_000, 63_000, null, false)
    }

    @Test
    fun `missing cost differs from selling at a total loss`() {
        val noCost = margin(63_000, cost = 0)
        assertFalse(noCost.hasCost)
        assertFalse(noCost.isLoss)
        assertEquals("Isi harga beli untuk margin", noCost.formLabel())

        val free = margin(63_000, "FIXED_AMOUNT", "999999")
        assertTrue(free.isLoss)
        assertNull(free.roundedPercent)
        assertEquals("Rugi", free.formLabel())
    }

    @Test
    fun `labels round but status keeps the original value`() {
        assertEquals("Margin +10%", margin(63_000, "PERCENTAGE", "5").formLabel(signed = true))
        assertTrue(margin(63_000, "PERCENTAGE", "5").isLow)
        assertEquals("Rugi <1%", margin(63_000, "PERCENTAGE", "5", include).formLabel())
        assertEquals("Rugi 11%", margin(59_000, "FIXED_AMOUNT", "5000", include).formLabel())
        assertEquals("Margin 14%", margin(63_000).formLabel())
    }
}
