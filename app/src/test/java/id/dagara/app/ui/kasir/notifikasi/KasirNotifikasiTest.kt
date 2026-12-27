package id.dagara.app.ui.kasir.notifikasi

import id.dagara.app.data.model.CachedCatalog
import id.dagara.app.data.model.CatalogSort
import id.dagara.app.data.model.CatalogStatusFilter
import id.dagara.app.data.model.CatalogStockFilter
import id.dagara.app.data.model.CatalogStockStatus
import id.dagara.app.data.model.ProductCatalogPage
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.produk.shared.FakeProductCatalogRepository
import id.dagara.app.ui.produk.shared.testItem
import id.dagara.app.ui.produk.shared.testStock
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class KasirNotifikasiTest {
    private val repository = FakeProductCatalogRepository()
    private val viewModel = KasirNotifikasiViewModel(repository) { LocalDate.of(2026, 12, 27) }
    private val state get() = viewModel.state.value

    private val habis = testItem("1", "Pasir Pasang", stock = testStock("0", CatalogStockStatus.OUT))
    private val menipis = testItem("2", "Semen", stock = testStock("2.50", CatalogStockStatus.LOW))

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `asks the server for products at or below the store minimum`() {
        repository.onPage = { RepositoryResult.Success(ProductCatalogPage(listOf(habis, menipis), 2, 1, 1)) }
        viewModel.refresh()
        val query = repository.pageCalls.single().query
        assertEquals(CatalogStockFilter.RESTOCK, query.stock)
        assertEquals(CatalogStatusFilter.ACTIVE, query.status)
        assertEquals(CatalogSort.STOCK_RATIO_ASC, query.sort)
        assertEquals(listOf("Stok habis", "Stok tinggal 2,5 sak"), state.items.map { it.stockText })
        assertNull(state.dataAsOf)
    }

    @Test
    fun `loads the next page without repeating a product`() {
        repository.onPage = { call ->
            RepositoryResult.Success(ProductCatalogPage(if (call.page == 1) listOf(habis) else listOf(habis, menipis), 2, call.page, 2))
        }
        viewModel.refresh()
        assertTrue(state.hasMore)
        viewModel.loadMore()
        assertEquals(listOf("1", "2"), state.items.map { it.id })
        assertEquals(false, state.hasMore)
        viewModel.loadMore()
        assertEquals(listOf(1, 2), repository.pageCalls.map { it.page })
    }

    @Test
    fun `offline shows the data on this phone with its time`() {
        repository.cachedRestockValue = CachedCatalog(listOf(menipis), "2026-12-26T03:00:00Z")
        viewModel.refresh()
        assertEquals(listOf("2"), state.items.map { it.id })
        assertTrue(state.dataAsOf.orEmpty().startsWith("Tidak tersambung."))
        assertNull(state.error)
    }

    @Test
    fun `offline without data and a refused request say so instead of showing nothing`() {
        viewModel.refresh()
        assertNotNull(state.error)

        repository.cachedRestockValue = CachedCatalog(listOf(menipis), null)
        repository.onPage = { RepositoryResult.Error(message = "Akses ditolak", code = "FORBIDDEN", httpStatus = 403) }
        viewModel.refresh()
        assertEquals("Akses ditolak", state.error)
        assertTrue(state.items.isEmpty())
    }

    @Test
    fun `a product without stock data is never called out of stock`() {
        assertNull(testItem("3", stock = null).toStokMenipis())
        assertNull(testItem("4").toStokMenipis())
    }
}
