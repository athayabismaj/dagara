package id.dagara.app.ui.syncreviews

import id.dagara.app.data.model.CatalogStock
import id.dagara.app.data.model.CatalogStockStatus
import id.dagara.app.data.model.ProductCatalogDetail
import id.dagara.app.data.model.ProductStock
import id.dagara.app.data.repository.v1.SyncReviewRecordedTime
import java.math.BigDecimal
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncReviewStockCheckerTest {
    private fun product(id: String, countedAt: String?, base: String, second: String? = null, factor: String? = null) = ProductCatalogDetail(
        product = ProductStock(
            productId = id, sku = id, productName = id, categoryName = "", unitName = "sak", quantity = BigDecimal.TEN,
            minStock = BigDecimal.ZERO, priceBuy = BigDecimal.ZERO, priceRetail = BigDecimal.ZERO, priceContractor = BigDecimal.ZERO,
            discount = BigDecimal.ZERO, isActive = true, baseUnitId = base, secondaryUnitId = second,
            secondaryUnitFactor = factor?.toBigDecimal(),
        ),
        stock = CatalogStock("o-1", BigDecimal.TEN, 1L, CatalogStockStatus.SAFE, lastCountedAt = countedAt),
        retail = null,
    )

    private suspend fun check(
        countedAt: String?,
        semen: ProductCatalogDetail? = product("p-1", countedAt, base = "u-sak"),
        time: SyncReviewRecordedTime = SyncReviewRecordedTime(LocalDate.of(2026, 12, 23), "x"),
        sessionOutlet: String? = "o-1",
        outlets: List<String> = listOf("o-1", "o-2"),
    ) = SyncReviewStockChecker(
        loadProduct = { id, outlet ->
            assertEquals("o-1", outlet)
            if (id == "p-1") semen else product(id, null, base = "u-kg")
        },
        outletOfSession = { sessionOutlet },
        outletIds = { outlets },
    ).check(sampleSyncReview(recordedTime = time)) as SyncReviewStockCheck.Done

    @Test
    fun countedAfterSaleNamesItemDateAndHowMuchToRaise() = runTest {
        val item = check("2026-12-24").counted.single()
        assertEquals("Semen Tiga Roda 50 kg", item.name)
        assertEquals(LocalDate.of(2026, 12, 24), item.countedOn)
        assertEquals(0, BigDecimal("4").compareTo(item.raiseBy))
        assertFalse(item.isOrderUnknown)
        val text = countedAfterSaleText(item)
        assertTrue(text, text.contains("24 Des 2026") && text.contains("Naikkan stoknya 4 sak dulu") && text.contains("sesudah barang ini terjual"))
    }

    @Test
    fun neverCountedOrCountedBeforeSaleIsSafe() = runTest {
        assertTrue(check(null).counted.isEmpty())
        assertTrue(check("2026-12-22").counted.isEmpty())
        assertTrue(check("2026-12-22").unchecked.isEmpty())
    }

    @Test
    fun sameDayCountIsReportedAsUncertainOrder() = runTest {
        val item = check("2026-12-23").counted.single()
        assertTrue(item.isOrderUnknown)
        assertTrue(countedAfterSaleText(item).contains("mungkin sesudah"))
    }

    @Test
    fun wrongPhoneClockAlsoWarnsForCountsShortlyBeforeReceiveTime() = runTest {
        val time = SyncReviewRecordedTime(LocalDate.of(2026, 12, 23), "x", isServerReceiveTime = true)
        assertTrue(check("2026-12-21", time = time).counted.single().isOrderUnknown)
        assertTrue(check("2026-12-19", time = time).counted.isEmpty())
    }

    @Test
    fun secondUnitIsConvertedAndUnknownUnitIsNotGuessed() = runTest {
        val converted = check(null, semen = product("p-1", "2026-12-24", base = "u-kg", second = "u-sak", factor = "50"))
        assertEquals(0, BigDecimal("200").compareTo(converted.counted.single().raiseBy))
        val unknown = check(null, semen = product("p-1", "2026-12-24", base = "u-lain")).counted.single()
        assertNull(unknown.raiseBy)
        assertTrue(countedAfterSaleText(unknown).contains("sebanyak yang terjual"))
    }

    @Test
    fun failedHistoryIsNeverTreatedAsSafe() = runTest {
        assertEquals(listOf("Semen Tiga Roda 50 kg"), check(null, semen = null).unchecked)
        assertEquals(listOf("Semen Tiga Roda 50 kg"), check("bukan tanggal").unchecked)
    }

    @Test
    fun outletFallsBackToTheOnlyOutletAndOtherwiseIsUnchecked() = runTest {
        assertEquals(1, check("2026-12-24", sessionOutlet = null, outlets = listOf("o-1")).counted.size)
        val unknown = check("2026-12-24", sessionOutlet = null)
        assertTrue(unknown.counted.isEmpty())
        assertEquals(2, unknown.unchecked.size)
    }
}
