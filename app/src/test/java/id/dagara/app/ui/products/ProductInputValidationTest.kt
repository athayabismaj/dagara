package id.dagara.app.ui.products

import id.dagara.app.domain.pricing.PricingSettings
import id.dagara.app.domain.pricing.TaxMode
import java.math.BigDecimal
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull

class ProductInputValidationTest {
    private val valid = ProductFormInput(
        sku = "sku-01", name = "Semen", categoryId = "category", baseUnitId = "unit",
        priceBuy = "50000", priceRetail = "60000", priceContractor = "58000", minStock = "5"
    )

    @Test
    fun blankSkuIsAllowedOnCreateForAutoGeneration() {
        assertNull(validateProductFormInput(valid.copy(sku = "   ", priceBuy = "", minStock = ""), isEditMode = false))
    }

    @Test
    fun catalogDiscountValidationChecksBounds() {
        assertNull(
            validateProductFormInput(
                valid.copy(catalogDiscountType = "PERCENTAGE", catalogDiscountValue = "10"),
                isEditMode = false
            )
        )
        assertNotNull(
            validateProductFormInput(
                valid.copy(catalogDiscountType = "PERCENTAGE", catalogDiscountValue = "101"),
                isEditMode = false
            )
        )
        assertNotNull(
            validateProductFormInput(
                valid.copy(catalogDiscountType = "FIXED_AMOUNT", catalogDiscountValue = "60001"),
                isEditMode = false
            )
        )
    }

    @Test
    fun validInputUsesSameNormalizedSkuRuleAsBackend() {
        assertEquals("SKU-01", normalizeProductSku(valid.sku))
        assertNull(validateProductFormInput(valid, isEditMode = false))
    }

    @Test
    fun invalidSkuNegativePriceAndPrecisionAreBlocked() {
        assertNotNull(validateProductFormInput(valid.copy(sku = "SKU 01"), false))
        assertNotNull(validateProductFormInput(valid.copy(priceBuy = "-1"), false))
        assertNotNull(validateProductFormInput(valid.copy(minStock = "1.001"), false))
    }

    @Test
    fun secondaryUnitRequiresDifferentUnitAndValidFactor() {
        val withSecondary = valid.copy(
            usesSecondaryUnit = true,
            secondaryUnitId = "box",
            secondaryUnitFactor = "12"
        )

        assertNull(validateProductFormInput(withSecondary, false))
        assertNotNull(validateProductFormInput(withSecondary.copy(secondaryUnitId = "unit"), false))
        assertNotNull(validateProductFormInput(withSecondary.copy(secondaryUnitFactor = "0"), false))
        assertNotNull(validateProductFormInput(withSecondary.copy(secondaryUnitFactor = "1.00001"), false))
    }

    @Test
    fun idrFormattingEnforcesDecimalBuyPriceAndWholeRupiahSellingPrices() {
        assertNull(
            validateProductFormInput(
                valid.copy(priceBuy = "1.333,33", priceRetail = "60.000", priceContractor = "58000,00"),
                isEditMode = false
            )
        )
        val priced = valid.copy(priceBuy = "15.000", priceRetail = "20.000", priceContractor = "0")
        assertEquals("Margin 25%", priced.retailMarginText(PricingSettings()))
        assertEquals("Ikut harga retail", priced.contractorMarginText(PricingSettings()))
        assertEquals("Rugi 50%", priced.copy(priceContractor = "10.000").contractorMarginText(PricingSettings()))
        assertEquals("Isi harga beli untuk margin", priced.copy(priceBuy = "").retailMarginText(PricingSettings()))
        val includeTax = PricingSettings(taxEnabled = true, taxRate = BigDecimal("11"), taxMode = TaxMode.INCLUDE)
        assertEquals("Margin 17%", priced.retailMarginText(includeTax))

        assertNotNull(validateProductFormInput(valid.copy(priceBuy = "1333.33"), false))
        assertNotNull(validateProductFormInput(valid.copy(priceBuy = "1.333,333"), false))
        assertNotNull(validateProductFormInput(valid.copy(priceRetail = "60000,5"), false))
        assertNotNull(validateProductFormInput(valid.copy(priceContractor = "58000.50"), false))
    }
}
