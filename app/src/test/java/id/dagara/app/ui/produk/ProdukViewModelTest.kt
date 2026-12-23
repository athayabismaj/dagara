package id.dagara.app.ui.produk

import id.dagara.app.data.model.CachedCatalog
import id.dagara.app.data.model.CachedCatalogCounts
import id.dagara.app.data.model.CatalogStatusFilter
import id.dagara.app.data.model.ProductCatalogPage
import id.dagara.app.data.model.ProductCatalogSummary
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.produk.shared.FakeProductCatalogRepository
import id.dagara.app.ui.produk.shared.offline
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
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
class ProdukViewModelTest {
    private val repository = FakeProductCatalogRepository()

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = ProdukViewModel(repository, todayProvider = { LocalDate.of(2026, 12, 23) })

    private fun page(active: Long, restock: Long) = RepositoryResult.Success(
        ProductCatalogPage(
            items = emptyList(), total = 60, page = 1, totalPages = 60,
            summary = ProductCatalogSummary(60, active, 60 - active, 12, restock),
        ),
    )

    @Test
    fun `summary comes from the server without downloading the catalog`() {
        repository.onPage = { page(57, 7) }
        val vm = viewModel().apply { refresh() }

        val call = repository.pageCalls.single()
        assertEquals(1, call.limit)
        assertTrue(call.includeSummary)
        assertEquals(CatalogStatusFilter.ALL, call.query.status)
        assertEquals(ProdukSummaryState(57, 60, 7, loading = false), vm.state.value)
    }

    @Test
    fun `returning to the screen keeps old numbers until new ones arrive`() {
        repository.onPage = { page(57, 7) }
        val vm = viewModel().apply { refresh() }
        val gate = CompletableDeferred<Unit>()
        repository.onPage = { gate.await(); page(56, 6) }

        vm.refresh()
        assertEquals(57L, vm.state.value.activeCount)
        assertTrue(!vm.state.value.showSkeleton)
        gate.complete(Unit)
        assertEquals(56L, vm.state.value.activeCount)
        assertEquals(6L, vm.state.value.restockCount)
    }

    @Test
    fun `offline uses saved numbers with their date and hides the catalog total`() {
        repository.onPage = { offline() }
        repository.cachedCountsValue = CachedCatalog(CachedCatalogCounts(55, 4), "2026-12-22T10:32:00")
        val state = viewModel().apply { refresh() }.state.value

        assertEquals(55L, state.activeCount)
        assertEquals(4L, state.restockCount)
        assertNull(state.totalCount)
        assertEquals("Tidak tersambung. Data per 22 Des 2026, 10.32.", state.dataAsOf)
        assertNull(state.error)
    }

    @Test
    fun `offline without any saved catalog stays unknown instead of zero`() {
        repository.onPage = { offline() }
        val state = viewModel().apply { refresh() }.state.value

        assertNull(state.activeCount)
        assertNull(state.restockCount)
        assertTrue(state.neverLoaded)
        assertNotNull(state.error)
    }

    @Test
    fun `server error keeps previous numbers and offers retry`() {
        repository.onPage = { page(57, 7) }
        val vm = viewModel().apply { refresh() }
        repository.onPage = { RepositoryResult.Error("INTERNAL_ERROR", "Terjadi gangguan.") }
        vm.refresh()

        assertEquals(57L, vm.state.value.activeCount)
        assertEquals("Terjadi gangguan.", vm.state.value.error)
    }
}
