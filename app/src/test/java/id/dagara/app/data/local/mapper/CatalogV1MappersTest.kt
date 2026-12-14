package id.dagara.app.data.local.mapper

import id.dagara.app.data.local.entity.LocalProductEntity
import id.dagara.app.data.local.model.ScaledDecimal2
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.remote.v1.CustomerDataDto
import id.dagara.app.data.remote.v1.ProductDataDto
import id.dagara.app.data.remote.v1.ProductPriceTierDto
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogV1MappersTest {
    private val product = ProductDataDto(
        id = "p-1",
        categoryId = "c-1",
        categoryName = "Semen",
        baseUnitId = "u-sak",
        baseUnitName = "Sak",
        baseUnitSymbol = "sak",
        sku = "SMN-50",
        name = "Semen 50kg",
        priceRetail = 65_000,
        priceContractor = 62_000,
        catalogDiscountType = "percentage",
        catalogDiscountValue = "5",
        minStock = BigDecimal("10"),
        secondaryUnitId = "u-plt",
        secondaryUnitName = "Palet",
        secondaryUnitSymbol = "plt",
        secondaryUnitFactor = "40",
        isActive = true,
        priceTiers = listOf(ProductPriceTierDto(minQty = BigDecimal("10"), unitPrice = 63_000)),
        createdAt = "2026-12-01T00:00:00Z",
        updatedAt = "2026-12-09T03:00:00Z",
    )

    @Test
    fun newProduct_mapsPricingFieldsTiersAndSecondaryUnit() {
        val entity = product.toLocalProductEntity(existing = null, now = 1L)
        assertEquals("p-1", entity.serverId)
        assertEquals(ScaledDecimal2.ofWhole(65_000), entity.priceRetail)
        assertEquals(ScaledDecimal2.ofWhole(62_000), entity.priceContractor)
        assertEquals("PERCENTAGE", entity.catalogDiscountType)
        assertEquals(BigDecimal("5"), entity.catalogDiscountValue)
        assertEquals(ScaledDecimal2.ZERO, entity.discount)
        assertEquals("u-plt", entity.secondaryUnitServerId)
        assertEquals(BigDecimal("40"), entity.secondaryUnitFactor)
        assertEquals(listOf(StoredPriceTier("10.00", 63_000)), decodePriceTiers(entity.priceTiersJson))
        assertEquals(SyncStatus.SYNCED, entity.syncStatus)
        assertEquals("2026-12-09T03:00:00Z", entity.remoteUpdatedAt)
    }

    @Test
    fun existingProduct_keepsLocalIdentityAndStock_andMarksInactive() {
        val existing = LocalProductEntity(
            localId = 42,
            serverId = "p-1",
            clientGeneratedId = "legacy-cg",
            name = "Lama",
            stock = ScaledDecimal2.ofWhole(7),
        )
        val entity = product.copy(isActive = false).toLocalProductEntity(existing, now = 2L)
        assertEquals(42L, entity.localId)
        assertEquals("legacy-cg", entity.clientGeneratedId)
        assertEquals(ScaledDecimal2.ofWhole(7), entity.stock)
        assertFalse(entity.isActive)
        assertNull(entity.deletedAt)
    }

    @Test
    fun fixedCatalogDiscount_fillsLegacyDiscountColumn_andInvalidTypeIsDropped() {
        val fixed = product.copy(catalogDiscountType = "FIXED_AMOUNT", catalogDiscountValue = "1500")
            .toLocalProductEntity(null, 1L)
        assertEquals(ScaledDecimal2.ofWhole(1_500), fixed.discount)
        assertEquals("FIXED_AMOUNT", fixed.catalogDiscountType)

        val invalid = product.copy(catalogDiscountType = "BOGUS", catalogDiscountValue = "10")
            .toLocalProductEntity(null, 1L)
        assertNull(invalid.catalogDiscountType)
        assertNull(invalid.catalogDiscountValue)
    }

    @Test
    fun productWithoutSecondaryUnit_clearsSecondaryFields() {
        val entity = product.copy(secondaryUnitId = null).toLocalProductEntity(null, 1L)
        assertNull(entity.secondaryUnitServerId)
        assertNull(entity.secondaryUnitName)
        assertNull(entity.secondaryUnitFactor)
    }

    @Test
    fun customer_mapsCreditAndOutstanding() {
        val entity = CustomerDataDto(
            id = "cu-1",
            code = "CUS-0001",
            name = "CV Kontraktor",
            isContractor = true,
            creditLimit = 5_000_000,
            paymentTermDays = 30,
            outstandingAmount = 1_250_000,
            updatedAt = "2026-12-09T03:00:00Z",
        ).toLocalCustomerEntity(null, 1L)
        assertTrue(entity.isContractor)
        assertTrue(entity.creditAllowed)
        assertEquals(ScaledDecimal2.ofWhole(5_000_000), entity.creditLimit)
        assertEquals(ScaledDecimal2.ofWhole(1_250_000), entity.outstandingAmount)
        assertEquals("CUS-0001", entity.code)
    }
}
