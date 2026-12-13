package com.tbterminal.app.ui.checkout

import com.tbterminal.app.data.local.checkout.LocalCheckoutItemCommand
import com.tbterminal.app.data.local.entity.LocalProductEntity
import com.tbterminal.app.data.local.model.ScaledDecimal2
import com.tbterminal.app.data.model.ProductStock
import com.tbterminal.app.data.remote.v1.StockLevelV1Dto
import com.tbterminal.app.data.repository.v1.toProductStock
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CheckoutMultiUnitTest {

    @Test
    fun `stockLevelV1Dto and local cache maps secondary unit fields to ProductStock`() {
        val dto = StockLevelV1Dto(
            productId = "prod-cement",
            sku = "CEM-50",
            productName = "Semen Padang 50kg",
            categoryName = "Semen & Mortar",
            baseUnitId = "unit-kg",
            baseUnitName = "Kg",
            baseUnitSymbol = "kg",
            quantity = BigDecimal("500"),
            minStock = BigDecimal("50"),
            priceRetail = 1500,
            priceContractor = 1400,
            avgCost = 1200,
            isActive = true,
        )
        val local = LocalProductEntity(
            serverId = "prod-cement",
            clientGeneratedId = "prod-cement",
            name = "Semen Padang 50kg",
            sku = "CEM-50",
            unitServerId = "unit-kg",
            unitName = "Kg",
            secondaryUnitServerId = "unit-sak",
            secondaryUnitName = "Sak",
            secondaryUnitFactor = BigDecimal("50"),
            priceSell = ScaledDecimal2.ofExact(BigDecimal("1500")),
            priceBuy = ScaledDecimal2.ofExact(BigDecimal("1200")),
        )

        val productStock = dto.toProductStock(local)

        assertEquals("unit-sak", productStock.secondaryUnitId)
        assertEquals("Sak", productStock.secondaryUnitName)
        assertEquals(0, BigDecimal("50").compareTo(productStock.secondaryUnitFactor))
    }

    @Test
    fun `cartItem equivalentBaseQuantity calculates correctly for base and secondary units`() {
        val baseItem = CartItem(
            productId = "prod-cement",
            productName = "Semen Padang",
            unitPrice = BigDecimal("1500"),
            quantity = 5,
            unitName = "Kg",
            cartItemId = "prod-cement",
            baseUnitPrice = BigDecimal("1500"),
            baseUnitName = "Kg",
            secondaryUnitId = "unit-sak",
            secondaryUnitName = "Sak",
            secondaryUnitFactor = BigDecimal("50"),
            isSecondaryUnit = false
        )

        val secondaryItem = CartItem(
            productId = "prod-cement",
            productName = "Semen Padang",
            unitPrice = BigDecimal("75000"),
            quantity = 2,
            unitName = "Sak",
            cartItemId = "prod-cement__sec",
            baseUnitPrice = BigDecimal("1500"),
            baseUnitName = "Kg",
            secondaryUnitId = "unit-sak",
            secondaryUnitName = "Sak",
            secondaryUnitFactor = BigDecimal("50"),
            isSecondaryUnit = true
        )

        assertTrue(baseItem.hasSecondaryUnit)
        assertFalse(baseItem.isSecondaryUnit)
        assertEquals(5.0, baseItem.equivalentBaseQuantity, 0.001)
        assertEquals(0, BigDecimal("5").compareTo(baseItem.equivalentBaseQuantityBigDecimal))

        assertTrue(secondaryItem.hasSecondaryUnit)
        assertTrue(secondaryItem.isSecondaryUnit)
        // 2 Sak * 50 = 100 Kg base quantity
        assertEquals(100.0, secondaryItem.equivalentBaseQuantity, 0.001)
        assertEquals(0, BigDecimal("100").compareTo(secondaryItem.equivalentBaseQuantityBigDecimal))
    }

    @Test
    fun `estimateCheckoutTotals calculates correct gross with mixed multi-unit items`() {
        // Line 1: 2 Sak Semen @ Rp 75.000 = Rp 150.000
        val line1 = CartItem(
            productId = "prod-cement",
            productName = "Semen Padang",
            unitPrice = BigDecimal("75000"),
            quantity = 2,
            unitName = "Sak",
            cartItemId = "prod-cement__sec",
            baseUnitPrice = BigDecimal("1500"),
            baseUnitName = "Kg",
            secondaryUnitFactor = BigDecimal("50"),
            isSecondaryUnit = true
        )

        // Line 2: 5 Kg Semen Eceran @ Rp 1.500 = Rp 7.500
        val line2 = CartItem(
            productId = "prod-cement",
            productName = "Semen Padang",
            unitPrice = BigDecimal("1500"),
            quantity = 5,
            unitName = "Kg",
            cartItemId = "prod-cement",
            baseUnitPrice = BigDecimal("1500"),
            baseUnitName = "Kg",
            secondaryUnitFactor = BigDecimal("50"),
            isSecondaryUnit = false
        )

        val totals = estimateCheckoutTotals(listOf(line1, line2), null)

        // Gross = 150,000 + 7,500 = 157,500.00
        assertEquals(0, BigDecimal("157500.00").compareTo(totals.grossSubtotal))
        assertEquals(0, BigDecimal("157500.00").compareTo(totals.netTotal))
        assertEquals(0, BigDecimal.ZERO.compareTo(totals.totalDiscountAmount))
    }

    @Test
    fun `localCheckoutItemCommand carries baseQuantity and conversionFactor`() {
        val command = LocalCheckoutItemCommand(
            productLocalId = 101L,
            productServerId = "prod-cement",
            productNameSnapshot = "Semen Padang",
            skuSnapshot = "CEM-50",
            unitNameSnapshot = "Sak",
            quantity = BigDecimal("2"),
            baseQuantity = BigDecimal("100"),
            conversionFactor = BigDecimal("50"),
            priceAtTransaction = BigDecimal("75000.00"),
            cogsAtTransaction = BigDecimal("60000.00"),
            discount = BigDecimal.ZERO,
            subtotal = BigDecimal("150000.00")
        )

        assertEquals(0, BigDecimal("2").compareTo(command.quantity))
        assertEquals(0, BigDecimal("100").compareTo(command.baseQuantity))
        assertEquals(0, BigDecimal("50").compareTo(command.conversionFactor))
        assertEquals(0, BigDecimal("75000.00").compareTo(command.priceAtTransaction))
    }
}
