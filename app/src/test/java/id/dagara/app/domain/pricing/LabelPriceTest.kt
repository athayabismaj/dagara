package id.dagara.app.domain.pricing

import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal

class LabelPriceTest {
    private val none = PricingSettings(taxEnabled = false, taxRate = BigDecimal("11.00"), taxLabel = "PPN")
    private val exclude = none.copy(taxEnabled = true, taxMode = TaxMode.EXCLUDE)
    private val include = none.copy(taxEnabled = true, taxMode = TaxMode.INCLUDE)

    /** Total kasir untuk satu barang, dari mesin harga yang sama dengan server. */
    private fun cashierTotal(retail: Long, settings: PricingSettings, type: DiscountType?, value: String?) =
        PricingEngine.calculate(
            CalculateInput(
                paymentType = PaymentType.PAID,
                settings = settings,
                products = mapOf(
                    "p" to ProductSnapshot(
                        id = "p", name = "Semen", baseUnitId = "sak", baseUnitSymbol = "sak", priceRetail = retail,
                        priceContractor = 1_000, catalogDiscountType = type, catalogDiscountValue = value?.let(::BigDecimal),
                        priceTiers = listOf(ProductPriceTier(BigDecimal.TEN, 2_000)),
                    ),
                ),
                items = listOf(ItemInput(productId = "p", quantity = BigDecimal.ONE)),
            ),
        )

    private fun assertSameAsCashier(retail: Long, settings: PricingSettings, type: DiscountType? = null, value: String? = null): LabelPrice {
        val cashier = cashierTotal(retail, settings, type, value)
        val label = LabelPriceCalculator.calculate(retail, cashier.grossSubtotal - cashier.totalDiscount, settings)
        assertEquals(cashier.total, label.amount)
        return label
    }

    @Test
    fun `without tax the label shows the shelf price and no tax note`() {
        assertEquals(LabelPrice(60_000), assertSameAsCashier(60_000, none))
        assertEquals(
            LabelPrice(54_000, originalAmount = 60_000),
            assertSameAsCashier(60_000, none, DiscountType.PERCENTAGE, "10"),
        )
    }

    @Test
    fun `added tax is part of the label price with and without discount`() {
        assertEquals(LabelPrice(66_600, taxNote = "Termasuk PPN 11%"), assertSameAsCashier(60_000, exclude))
        assertEquals(
            LabelPrice(61_050, originalAmount = 66_600, taxNote = "Termasuk PPN 11%"),
            assertSameAsCashier(60_000, exclude, DiscountType.FIXED_AMOUNT, "5000"),
        )
    }

    @Test
    fun `included tax does not change the price`() {
        assertEquals(LabelPrice(60_000, taxNote = "Termasuk PPN 11%"), assertSameAsCashier(60_000, include))
        assertEquals(
            LabelPrice(55_000, originalAmount = 60_000, taxNote = "Termasuk PPN 11%"),
            assertSameAsCashier(60_000, include, DiscountType.FIXED_AMOUNT, "5000"),
        )
    }

    @Test
    fun `odd amounts round the same way as the cashier`() {
        for (retail in listOf(1L, 333L, 9_999L, 12_345L, 999_999_999L)) {
            for (settings in listOf(none, exclude, include)) {
                assertSameAsCashier(retail, settings)
                assertSameAsCashier(retail, settings, DiscountType.PERCENTAGE, "7.5")
            }
        }
    }

    @Test
    fun `tax note follows the shop label and rate and disappears at zero`() {
        val local = exclude.copy(taxLabel = "PB1", taxRate = BigDecimal("2.50"))
        assertEquals("Termasuk PB1 2,5%", LabelPriceCalculator.calculate(1_000, 1_000, local).taxNote)
        assertEquals(null, LabelPriceCalculator.calculate(1_000, 1_000, exclude.copy(taxRate = BigDecimal.ZERO)).taxNote)
    }
}
