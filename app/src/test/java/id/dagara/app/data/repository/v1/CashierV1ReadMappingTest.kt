package id.dagara.app.data.repository.v1

import id.dagara.app.data.local.entity.LocalProductEntity
import id.dagara.app.data.local.mapper.encodePriceTiers
import id.dagara.app.data.local.model.ScaledDecimal2
import id.dagara.app.data.remote.v1.CashierTransactionDto
import id.dagara.app.data.remote.v1.CustomerDataDto
import id.dagara.app.data.remote.v1.ProductPriceTierDto
import id.dagara.app.data.remote.v1.StockLevelCashierDto
import id.dagara.app.data.remote.v1.TransactionItemDto
import id.dagara.app.data.remote.v1.TransactionPaymentDto
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CashierV1ReadMappingTest {
    private val local = LocalProductEntity(
        localId = 1,
        serverId = "p-1",
        clientGeneratedId = "cg",
        name = "Semen",
        secondaryUnitServerId = "u-plt",
        secondaryUnitName = "Palet",
        secondaryUnitFactor = BigDecimal("40"),
        catalogDiscountType = "PERCENTAGE",
        catalogDiscountValue = BigDecimal("10"),
        priceTiersJson = encodePriceTiers(listOf(ProductPriceTierDto(minQty = BigDecimal("10"), unitPrice = 63_000))),
        photoUrl = "https://cdn/x.jpg",
        stock = ScaledDecimal2.ofWhole(3),
    )

    @Test
    fun stockRow_isEnrichedFromRoomCatalog() {
        val stock = StockLevelCashierDto(
            productId = "p-1", sku = "SMN", productName = "Semen 50kg", categoryName = "Semen",
            baseUnitId = "u-sak", baseUnitName = "Sak", priceRetail = 65_000, priceContractor = 62_000,
            quantity = BigDecimal("120.50"),
        ).toProductStock(local)
        assertEquals(BigDecimal("120.50"), stock.quantity)
        assertEquals(BigDecimal.valueOf(65_000), stock.priceRetail)
        assertEquals(BigDecimal("6500"), stock.discount)
        assertEquals("u-plt", stock.secondaryUnitId)
        assertEquals(BigDecimal("40"), stock.secondaryUnitFactor)
        assertEquals(1, stock.priceTiers.size)
        assertEquals(0, BigDecimal("10").compareTo(stock.priceTiers.single().minQty))
        assertEquals("u-sak", stock.baseUnitId)
    }

    @Test
    fun stockRow_withoutRoomCatalog_stillUsable() {
        val stock = StockLevelCashierDto(productId = "p-9", productName = "Pasir", baseUnitSymbol = "m3", priceRetail = 300_000).toProductStock(null)
        assertEquals("m3", stock.unitName)
        assertEquals(BigDecimal.ZERO, stock.discount)
        assertTrue(stock.priceTiers.isEmpty())
        assertNull(stock.secondaryUnitId)
    }

    @Test
    fun catalogDiscountEstimate() {
        assertEquals(BigDecimal("1500"), catalogUnitDiscount("FIXED_AMOUNT", BigDecimal("1500"), BigDecimal("65000")))
        assertEquals(BigDecimal("65000"), catalogUnitDiscount("FIXED_AMOUNT", BigDecimal("99000"), BigDecimal("65000")))
        assertEquals(BigDecimal("3250"), catalogUnitDiscount("PERCENTAGE", BigDecimal("5"), BigDecimal("65000")))
        assertEquals(BigDecimal.ZERO, catalogUnitDiscount(null, BigDecimal("5"), BigDecimal("65000")))
    }

    @Test
    fun offlineRoomRow_mapsToProductStock() {
        val stock = local.toProductStock()
        assertEquals("p-1", stock.productId)
        assertEquals(BigDecimal("3.00"), stock.quantity)
    }

    @Test
    fun transactionDetail_usesServerNumbersWithoutRecalculation() {
        val dto = CashierTransactionDto(
            id = "tx-1",
            receiptNumber = "TRX-09122026-01-007",
            cashSessionId = "s-1",
            cashierUserId = "k-1",
            cashierName = "Kasir Satu",
            status = "PARTIAL",
            paymentType = "DOWN_PAYMENT",
            grossSubtotal = 200_000,
            totalDiscount = 10_000,
            taxAmount = 20_900,
            roundingAmount = 100,
            total = 211_000,
            paidAmount = 100_000,
            remainingAmount = 111_000,
            amountTendered = 100_000,
            changeAmount = 0,
            occurredAt = "2026-12-09T03:00:00Z",
            items = listOf(TransactionItemDto(productId = "p-1", productName = "Semen", unitId = "u-sak", unitSymbol = "sak", quantity = BigDecimal("3"), unitPrice = 65_000, subtotal = 195_000)),
            payments = listOf(TransactionPaymentDto(id = "pay-1", method = "CASH", amount = 100_000, entryType = "SALE")),
        )
        val detail = dto.toCashTransactionDetail()
        assertEquals("TRX-09122026-01-007", detail.receiptId)
        assertEquals(BigDecimal.valueOf(211_000), detail.total)
        assertEquals(BigDecimal.valueOf(100), detail.roundingAmount)
        assertEquals(listOf("cash"), detail.paymentMethods)
        assertEquals("CHECKOUT", detail.payments.single().paymentSource)
        assertEquals(BigDecimal.valueOf(65_000), detail.items.single().priceAtTransaction)
        assertEquals("sak", detail.items.single().unitName)

        val credit = dto.copy(paymentType = "CREDIT", payments = emptyList(), paymentMethods = emptyList()).toCashTransaction()
        assertEquals(listOf("credit"), credit.paymentMethods)
        assertEquals("s-1", credit.sessionId)
    }

    @Test
    fun customer_mapsForPos() {
        val customer = CustomerDataDto(id = "c-1", name = "CV Bangun", isContractor = true, creditLimit = 5_000_000, paymentTermDays = 30).toCustomer()
        assertTrue(customer.isContractor)
        assertEquals(BigDecimal.valueOf(5_000_000), customer.creditLimit)
        assertEquals(30, customer.paymentTermDays)
    }
}
