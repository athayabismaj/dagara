package id.dagara.app.ui.checkout

import id.dagara.app.data.model.CheckoutDiscount
import id.dagara.app.data.model.Customer
import id.dagara.app.data.model.DiscountType
import id.dagara.app.data.model.ProductPriceTier
import id.dagara.app.data.repository.v1.toV1Item
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CartPricingTest {

    private fun semen(qty: Int, secondary: Boolean = false) = CartItem(
        productId = "prod-semen",
        productName = "Semen",
        unitPrice = BigDecimal("60000"),
        quantity = qty,
        unitName = if (secondary) "palet" else "sak",
        cartItemId = if (secondary) "prod-semen__sec" else "prod-semen",
        baseUnitName = "sak",
        baseUnitId = "unit-sak",
        secondaryUnitId = "unit-palet",
        secondaryUnitName = "palet",
        secondaryUnitFactor = BigDecimal("40"),
        isSecondaryUnit = secondary,
        retailBaseUnitPrice = BigDecimal("60000"),
        contractorBaseUnitPrice = BigDecimal("54000"),
        priceTiers = listOf(
            ProductPriceTier(minQty = BigDecimal("10"), unitPrice = BigDecimal("58000")),
            ProductPriceTier(minQty = BigDecimal("40"), unitPrice = BigDecimal("55000")),
        ),
    )

    private fun customer(contractor: Boolean) = Customer(
        id = "cust-1", name = "Budi", phone = null, address = null, isContractor = contractor,
        creditLimit = BigDecimal.ZERO, paymentTermDays = 0, isActive = true, createdAt = "", updatedAt = "",
    )

    @Test
    fun `tier comes from total base qty across palet and sak lines`() {
        val state = CheckoutUiState().recalculateCheckoutState(listOf(semen(1, secondary = true), semen(5)), null)
        val (palet, sak) = state.cartItems
        assertEquals(BigDecimal("2200000"), palet.unitPrice)
        assertEquals(BigDecimal("55000"), sak.unitPrice)
        assertEquals(BigDecimal("40"), sak.appliedPriceTierMinQty)
        assertEquals(BigDecimal("2475000"), state.subtotal)
        assertEquals(BigDecimal("2475000"), state.finalTotal)
        assertEquals(2, state.localPricing!!.items.size)
    }

    @Test
    fun `catalog percentage and fixed discounts are exact`() {
        val pct = semen(3).copy(catalogDiscountType = "PERCENTAGE", catalogDiscountValue = BigDecimal("2.5"))
        val pctState = CheckoutUiState().recalculateCheckoutState(listOf(pct), null)
        // 3 × 60.000 = 180.000; 2,5% = 4.500
        assertEquals(BigDecimal("4500"), pctState.itemDiscountTotal)
        assertTrue(pctState.cartItems.single().isMasterDiscountApplied)
        assertEquals(BigDecimal("175500"), pctState.finalTotal)

        val fixed = semen(1, secondary = true).copy(catalogDiscountType = "FIXED_AMOUNT", catalogDiscountValue = BigDecimal("500"))
        val fixedState = CheckoutUiState().recalculateCheckoutState(listOf(fixed), null)
        // per satuan dasar: 500 × 40 sak
        assertEquals(BigDecimal("20000"), fixedState.itemDiscountTotal)
        assertEquals(BigDecimal("2180000"), fixedState.finalTotal)
    }

    @Test
    fun `manual discount replaces catalog discount and is the only discount requested`() {
        val item = semen(2).copy(
            catalogDiscountType = "PERCENTAGE",
            catalogDiscountValue = BigDecimal("10"),
            discountRequest = CheckoutDiscount(DiscountType.FIXED_AMOUNT, BigDecimal("1000")),
            hasManualDiscountOverride = true,
        )
        val state = CheckoutUiState().recalculateCheckoutState(listOf(item), null)
        val priced = state.cartItems.single()
        assertFalse(priced.isMasterDiscountApplied)
        assertEquals(BigDecimal("1000"), state.itemDiscountTotal)
        assertEquals(item.discountRequest, CartPricing.manualDiscountOf(priced))

        val catalogOnly = CheckoutUiState().recalculateCheckoutState(listOf(item.copy(discountRequest = null)), null)
        assertNull(CartPricing.manualDiscountOf(catalogOnly.cartItems.single()))
        // Re-pricing is idempotent: catalog discount is not fed back as manual.
        val again = catalogOnly.recalculateCheckoutState(catalogOnly.cartItems, null)
        assertEquals(catalogOnly.itemDiscountTotal, again.itemDiscountTotal)
    }

    @Test
    fun `contractor price beats tiers`() {
        val state = CheckoutUiState(selectedCustomer = customer(contractor = true))
            .recalculateCheckoutState(listOf(semen(50)), null)
        val item = state.cartItems.single()
        assertTrue(item.isContractorPriceApplied)
        assertNull(item.appliedPriceTierMinQty)
        assertEquals(BigDecimal("2700000"), state.finalTotal)
    }

    @Test
    fun `tax exclude and cash rounding follow settings and payment type`() {
        val base = CheckoutUiState(
            taxEnabled = true, taxRate = BigDecimal("11"), taxMode = "EXCLUDE",
            cashRoundingUnit = 500, cashRoundingRule = "NEAREST",
        )
        val item = semen(1).copy(retailBaseUnitPrice = BigDecimal("12345"), priceTiers = emptyList())
        val cash = base.recalculateCheckoutState(listOf(item), null)
        // 12.345 + PPN 1.358 = 13.703 → pembulatan 500 terdekat = 13.500
        assertEquals(BigDecimal("1358"), cash.taxAmount)
        assertEquals(BigDecimal("-203"), cash.roundingAmount)
        assertEquals(BigDecimal("13500"), cash.finalTotal)

        val transfer = base.copy(selectedPaymentMethod = PaymentMethod.TRANSFER).recalculateCheckoutState(listOf(item), null)
        assertEquals(BigDecimal("13703"), transfer.finalTotal)
    }

    @Test
    fun `transaction discount applies after item discounts`() {
        val state = CheckoutUiState().recalculateCheckoutState(
            listOf(semen(2)),
            CheckoutDiscount(DiscountType.PERCENTAGE, BigDecimal("10")),
        )
        assertEquals(BigDecimal("12000"), state.transactionDiscountAmount)
        assertEquals(BigDecimal("108000"), state.finalTotal)
    }
}

class CheckoutUnitIdMappingTest {
    @Test
    fun `v1 item carries unitId and qty in that unit`() {
        val item = id.dagara.app.data.model.CheckoutSubmitItem(productId = "p", quantity = BigDecimal("2"), unitId = " unit-palet ")
        val dto = item.toV1Item()
        assertEquals("unit-palet", dto.unitId)
        assertEquals(0, BigDecimal("2").compareTo(dto.qty))
        assertNull(id.dagara.app.data.model.CheckoutSubmitItem("p", BigDecimal.ONE).toV1Item().unitId)
    }
}
