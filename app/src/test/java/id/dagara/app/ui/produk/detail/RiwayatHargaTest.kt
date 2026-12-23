package id.dagara.app.ui.produk.detail

import id.dagara.app.data.model.CatalogDiscount
import id.dagara.app.data.model.CatalogPriceChange
import id.dagara.app.data.model.CatalogPriceField
import id.dagara.app.data.model.CatalogPriceHistoryPage
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.produk.shared.FakeProductCatalogRepository
import id.dagara.app.ui.produk.shared.offline
import java.math.BigDecimal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RiwayatHargaTest {
    private val dispatcher = StandardTestDispatcher()
    private val repository = FakeProductCatalogRepository()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun change(id: String, field: CatalogPriceField = CatalogPriceField.RETAIL) =
        CatalogPriceChange(id = id, field = field, oldValue = 56_000, newValue = 58_000)

    private fun page(ids: IntRange, page: Int, totalPages: Int) = RepositoryResult.Success(
        CatalogPriceHistoryPage(ids.map { change("h$it") }, total = 41, page = page, totalPages = totalPages),
    )

    @Test
    fun `rows use Indonesian terms and explain new, removed, and cost changes`() {
        val retail = change("1").copy(changedByName = "Hendra Wijaya", changedAt = "2026-12-12T10:20:00").toRow("lembar")
        assertEquals("Harga retail", retail.title)
        assertEquals("12 Des 2026, 10.20 · Hendra Wijaya", retail.meta)
        assertEquals("Rp 58.000", retail.value)
        assertEquals("dari Rp 56.000", retail.previous)
        assertNull(retail.origin)

        val cost = change("2", CatalogPriceField.COST).copy(source = "PURCHASE", documentNumber = "PB-0012").toRow("lembar")
        assertEquals("Barang masuk · PB-0012", cost.origin)
        assertTrue(cost.meta.endsWith("· Sistem"))
        assertEquals("Belum diisi", change("3", CatalogPriceField.COST).copy(newValue = null).toRow("").value)

        val newTier = change("4", CatalogPriceField.TIER).copy(tierMinQty = BigDecimal("10.000"), oldValue = null).toRow("lembar")
        assertEquals("Grosir mulai 10 lembar", newTier.title)
        assertEquals("Baru diatur", newTier.previous)
        assertEquals("Dihapus", change("5", CatalogPriceField.TIER).copy(newValue = null).toRow("").value)

        val discount = CatalogPriceChange(
            id = "6",
            field = CatalogPriceField.DISCOUNT,
            oldDiscount = CatalogDiscount("PERCENTAGE", BigDecimal("5.00")),
        ).toRow("")
        assertEquals("Tanpa diskon", discount.value)
        assertEquals("dari 5%", discount.previous)
    }

    @Test
    fun `cost sources never show the raw server code`() {
        listOf(
            "PURCHASE", "PURCHASE_VOID", "OPENING_BALANCE", "OPNAME", "CORRECTION", "DAMAGE", "COST_ADJUSTMENT",
            "VOID", "REFUND", "LEGACY_IMPORT", "SALE", "KODE_BARU",
        ).forEach { code ->
            val label = costSourceLabel(code)
            assertFalse(label, label.contains('_') || label == code)
        }
        assertEquals("Koreksi harga beli", costSourceLabel("COST_ADJUSTMENT"))
        assertEquals("Perubahan lain", costSourceLabel("KODE_BARU"))
    }

    @Test
    fun `history is requested only when opened, and pages append without duplicates`() = runTest(dispatcher) {
        repository.onHistory = { _, page -> if (page == 1) page(1..20, 1, 2) else page(20..39, 2, 2) }
        val viewModel = RiwayatHargaViewModel("p1", repository)
        advanceUntilIdle()
        assertTrue(repository.historyCalls.isEmpty())

        viewModel.open()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.hasMore)
        viewModel.loadNextPage()
        viewModel.loadNextPage()
        advanceUntilIdle()
        assertEquals((1..39).map { "h$it" }, viewModel.state.value.items.map { it.id })
        assertFalse(viewModel.state.value.hasMore)
        assertEquals(2, repository.historyCalls.size)
    }

    @Test
    fun `filter is sent to the server and failures can be retried`() = runTest(dispatcher) {
        repository.onHistory = { _, _ -> page(1..3, 1, 1) }
        val viewModel = RiwayatHargaViewModel("p1", repository)
        viewModel.open()
        advanceUntilIdle()

        repository.onHistory = { _, _ -> offline() }
        viewModel.selectFilter(RiwayatHargaFilter.COST)
        advanceUntilIdle()
        assertEquals(setOf(CatalogPriceField.COST), repository.historyCalls.last().first)
        assertTrue(viewModel.state.value.items.isEmpty())
        assertNotNull(viewModel.state.value.error)

        repository.onHistory = { _, _ -> page(1..1, 1, 1) }
        viewModel.retry()
        advanceUntilIdle()
        assertNull(viewModel.state.value.error)
        assertEquals(1, viewModel.state.value.items.size)
        assertEquals(RiwayatHargaFilter.COST, viewModel.state.value.filter)
    }

    @Test
    fun `a failed next page keeps the rows already shown`() = runTest(dispatcher) {
        repository.onHistory = { _, page -> if (page == 1) page(1..20, 1, 2) else offline() }
        val viewModel = RiwayatHargaViewModel("p1", repository)
        viewModel.open()
        advanceUntilIdle()
        viewModel.loadNextPage()
        advanceUntilIdle()
        assertEquals(20, viewModel.state.value.items.size)
        assertNotNull(viewModel.state.value.loadMoreError)
    }
}
