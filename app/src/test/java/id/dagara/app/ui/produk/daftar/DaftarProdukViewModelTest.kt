package id.dagara.app.ui.produk.daftar

import androidx.lifecycle.SavedStateHandle
import id.dagara.app.data.model.CachedCatalog
import id.dagara.app.data.model.CatalogPriceCondition
import id.dagara.app.data.model.CatalogSort
import id.dagara.app.data.model.CatalogStatusFilter
import id.dagara.app.data.model.CatalogStockFilter
import id.dagara.app.data.model.ProductCatalogFacets
import id.dagara.app.data.model.ProductCatalogItem
import id.dagara.app.data.model.ProductCatalogPage
import id.dagara.app.data.model.ProductCatalogSummary
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.produk.shared.CatalogPageCall
import id.dagara.app.ui.produk.shared.FakeProductCatalogRepository
import id.dagara.app.ui.produk.shared.offline
import id.dagara.app.ui.produk.shared.testItem
import id.dagara.app.ui.transaksi.components.FilterPreviewState
import java.time.LocalDateTime
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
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
class DaftarProdukViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val scope = TestScope(dispatcher)
    private val repository = FakeProductCatalogRepository()

    /** Isi "server"; test mengubahnya untuk meniru perubahan dari layar atau perangkat lain. */
    private var server: List<ProductCatalogItem> = items(1..45)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        repository.onPage = { serve(it) }
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun items(range: IntRange) = range.map { testItem("p%03d".format(it)) }

    private fun serve(call: CatalogPageCall): RepositoryResult<ProductCatalogPage> {
        val matching = server.filter { item ->
            item.product.productName.contains(call.query.search, ignoreCase = true) &&
                when (call.query.status) {
                    CatalogStatusFilter.ALL -> true
                    CatalogStatusFilter.ACTIVE -> item.product.isActive
                    CatalogStatusFilter.INACTIVE -> !item.product.isActive
                }
        }
        return RepositoryResult.Success(
            ProductCatalogPage(
                items = matching.drop((call.page - 1) * call.limit).take(call.limit),
                total = matching.size.toLong(),
                page = call.page,
                totalPages = maxOf(1, (matching.size + call.limit - 1) / call.limit),
                summary = if (call.includeSummary) {
                    val active = matching.count { it.product.isActive }.toLong()
                    ProductCatalogSummary(matching.size.toLong(), active, matching.size - active, 3, 2)
                } else {
                    null
                },
                facets = if (call.includeFacets) ProductCatalogFacets(9, 8, 1, 9, 2, 7, emptyList()) else null,
            ),
        )
    }

    private fun viewModel(
        saved: SavedStateHandle = SavedStateHandle(),
        filter: ProdukFilter = ProdukFilter(),
    ) = DaftarProdukViewModel(
        repository = repository,
        savedState = saved,
        initialFilter = filter,
        nowProvider = { LocalDateTime.of(2026, 12, 23, 10, 32) },
    )

    private fun opened(filter: ProdukFilter = ProdukFilter()) = viewModel(filter = filter).also {
        it.onScreenResumed()
        scope.advanceUntilIdle()
    }

    private val DaftarProdukViewModel.ids get() = state.value.items.map { it.id }

    @Test
    fun `first page and summary come from the server`() = scope.runTest {
        val vm = opened()
        assertEquals(20, vm.ids.size)
        assertEquals(45L, vm.state.value.summary?.totalCount)
        assertTrue(vm.state.value.hasMore)
        assertEquals(1, repository.pageCalls.size)
        assertEquals(20, repository.pageCalls.single().limit)
    }

    @Test
    fun `scrolling loads every row once`() = scope.runTest {
        val vm = opened()
        repeat(4) { vm.loadNextPage(); advanceUntilIdle() }
        assertEquals(server.map { it.id }, vm.ids)
        assertFalse(vm.state.value.hasMore)
        assertEquals(listOf(1, 2, 3), repository.pageCalls.map { it.page })
    }

    @Test
    fun `changed total while scrolling reloads all shown rows without duplicates or gaps`() = scope.runTest {
        val vm = opened()
        // Produk baru di depan menggeser halaman: tanpa muat ulang, p020 ganda dan p000 terlewat.
        server = listOf(testItem("p000")) + server
        vm.loadNextPage()
        advanceUntilIdle()
        assertEquals(server.take(40).map { it.id }, vm.ids)
        vm.loadNextPage()
        advanceUntilIdle()
        assertEquals(server.map { it.id }, vm.ids)
    }

    @Test
    fun `returning from another screen refreshes all shown rows in place`() = scope.runTest {
        val vm = opened()
        vm.loadNextPage()
        advanceUntilIdle()
        val token = vm.state.value.contentToken
        val renamed = testItem("p030", name = "Nama baru")
        server = server.map { if (it.id == "p030") renamed else it }
        val gate = CompletableDeferred<Unit>()
        repository.onPage = { gate.await(); serve(it) }

        vm.onScreenResumed()
        runCurrent()
        assertEquals(40, vm.ids.size)
        assertFalse(vm.state.value.isLoading)
        assertFalse(vm.state.value.isRefreshing)
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals("Nama baru", vm.state.value.items.first { it.id == "p030" }.product.productName)
        assertEquals(40, vm.ids.size)
        // Token tetap = posisi gulir tidak direset.
        assertEquals(token, vm.state.value.contentToken)
        assertEquals(40, repository.pageCalls.last().limit)
    }

    @Test
    fun `product that no longer matches the filter disappears and the count follows`() = scope.runTest {
        val vm = opened(ProdukFilter(status = CatalogStatusFilter.ACTIVE))
        assertEquals(45L, vm.state.value.summary?.totalCount)
        server = server.map { if (it.id == "p002") testItem("p002", active = false) else it }

        vm.onScreenResumed()
        advanceUntilIdle()
        assertFalse("p002" in vm.ids)
        assertEquals(44L, vm.state.value.summary?.totalCount)
        assertEquals(CatalogStatusFilter.ACTIVE, vm.state.value.filter.status)
    }

    @Test
    fun `reload of more than 200 rows stays complete when data changes between pages`() = scope.runTest {
        server = items(1..450)
        val vm = opened()
        repeat(12) { vm.loadNextPage(); advanceUntilIdle() }
        assertEquals(260, vm.ids.size)
        var changed = false
        repository.onPage = {
            if (it.page == 2 && !changed) {
                changed = true
                server = listOf(testItem("p000")) + server
            }
            serve(it)
        }
        vm.refresh()
        advanceUntilIdle()
        assertEquals(server.take(400).map { it.id }, vm.ids)
        vm.loadNextPage()
        advanceUntilIdle()
        assertEquals(server.take(420).map { it.id }, vm.ids)
    }

    @Test
    fun `typing waits for a pause and enter searches exactly once`() = scope.runTest {
        val vm = opened()
        repository.pageCalls.clear()
        "8991234567890".indices.forEach { vm.onSearchChanged("8991234567890".take(it + 1)); advanceTimeBy(5) }
        vm.submitSearch("8991234567890")
        advanceUntilIdle()
        assertEquals(listOf("8991234567890"), repository.pageCalls.map { it.query.search })

        // Enter kedua (sebagian alat mengirim CR + LF) tidak mengulang pencarian.
        vm.submitSearch("8991234567890")
        advanceUntilIdle()
        assertEquals(1, repository.pageCalls.size)
    }

    @Test
    fun `late response of an old search never replaces the newer one`() = scope.runTest {
        val vm = opened()
        val slow = CompletableDeferred<Unit>()
        repository.onPage = { if (it.query.search == "p001") slow.await(); serve(it) }
        server = listOf(testItem("a", name = "p001"), testItem("b", name = "p002"))
        vm.submitSearch("p001")
        runCurrent()
        vm.submitSearch("p002")
        advanceUntilIdle()
        slow.complete(Unit)
        advanceUntilIdle()
        assertEquals(listOf("b"), vm.ids)
    }

    @Test
    fun `restock shortcut keeps category and search and then hides itself`() = scope.runTest {
        val vm = opened(ProdukFilter(categoryId = "k1", categoryName = "Cat"))
        assertEquals(2L, vm.state.value.restockShortcutCount)
        vm.showRestock()
        advanceUntilIdle()
        val query = repository.pageCalls.last().query
        assertEquals(CatalogStatusFilter.ACTIVE, query.status)
        assertEquals(CatalogStockFilter.RESTOCK, query.stock)
        assertEquals("k1", query.categoryId)
        assertNull(vm.state.value.restockShortcutCount)
    }

    @Test
    fun `filter preview counts through the server and does not touch the list`() = scope.runTest {
        val vm = opened()
        val before = vm.ids
        vm.previewFilter(ProdukFilter(status = CatalogStatusFilter.INACTIVE))
        runCurrent()
        assertEquals(FilterPreviewState.Count(0), vm.state.value.preview)
        assertNotNull(vm.state.value.facets)
        val call = repository.pageCalls.last()
        assertEquals(1, call.limit)
        assertTrue(call.includeFacets)
        assertEquals(before, vm.ids)
        vm.cancelPreview()
        assertEquals(FilterPreviewState.Idle, vm.state.value.preview)
    }

    @Test
    fun `filter and search survive process death`() = scope.runTest {
        val saved = SavedStateHandle()
        val filter = ProdukFilter(CatalogStatusFilter.INACTIVE, CatalogStockFilter.SAFE, "k1", "Cat", CatalogSort.PRICE_ASC)
        viewModel(saved).apply {
            onScreenResumed()
            applyFilter(filter)
            submitSearch("semen")
        }
        advanceUntilIdle()
        val restored = viewModel(saved, ProdukFilter.RESTOCK).state.value
        assertEquals(filter, restored.filter)
        assertEquals("semen", restored.appliedSearch)
    }

    @Test
    fun `offline list says when it was saved and that filters are not applied`() = scope.runTest {
        repository.onPage = { offline() }
        repository.onCachedPage = { _, page, limit ->
            val rows = items(1..30)
            CachedCatalog(
                ProductCatalogPage(rows.drop((page - 1) * limit).take(limit), 30, page, 2),
                "2026-12-22T09:05:00",
            )
        }
        val vm = opened(ProdukFilter.RESTOCK)
        val state = vm.state.value
        assertTrue(state.isOffline)
        assertNull(state.summary)
        assertNull(state.restockShortcutCount)
        assertTrue(state.note!!.contains("Data per 22 Des 2026, 09.05"))
        assertTrue(state.note.contains("Filter tidak diterapkan"))
        vm.loadNextPage()
        advanceUntilIdle()
        assertEquals(30, vm.ids.size)

        // Tersambung lagi: filter yang tadi dipilih langsung berlaku.
        repository.onPage = { serve(it) }
        vm.onScreenResumed()
        advanceUntilIdle()
        assertFalse(vm.state.value.isOffline)
        assertNull(vm.state.value.note)
        assertEquals(CatalogStockFilter.RESTOCK, repository.pageCalls.last().query.stock)
    }

    @Test
    fun `offline without saved data is an error, not an empty catalog`() = scope.runTest {
        repository.onPage = { offline() }
        val state = opened().state.value
        assertTrue(state.items.isEmpty())
        assertNotNull(state.error)
        assertNull(state.summary)
    }

    @Test
    fun `losing connection on refresh keeps the last rows with their time`() = scope.runTest {
        val vm = opened()
        repository.onPage = { offline() }
        vm.refresh()
        advanceUntilIdle()
        assertEquals(20, vm.ids.size)
        assertEquals("Tidak tersambung. Data per 10.32.", vm.state.value.note)
        assertFalse(vm.state.value.isRefreshing)
    }

    @Test
    fun `failed next page can be retried`() = scope.runTest {
        val vm = opened()
        repository.onPage = { offline() }
        vm.loadNextPage()
        advanceUntilIdle()
        assertNotNull(vm.state.value.loadMoreError)
        repository.onPage = { serve(it) }
        vm.loadNextPage()
        advanceUntilIdle()
        assertEquals(40, vm.ids.size)
        assertNull(vm.state.value.loadMoreError)
    }

    @Test
    fun `price tab keeps its own filter across process death and explains missing cost offline`() = scope.runTest {
        val saved = SavedStateHandle()
        fun priceTab() = DaftarProdukViewModel(repository, saved, tab = DaftarProdukTab.HARGA)
        val vm = priceTab()
        vm.onScreenResumed()
        advanceUntilIdle()
        vm.showPriceCondition(CatalogPriceCondition.NO_COST)
        advanceUntilIdle()
        assertEquals(CatalogPriceCondition.NO_COST, repository.pageCalls.last().query.priceCondition)

        val restored = priceTab()
        assertEquals(CatalogPriceCondition.NO_COST, restored.state.value.filter.priceCondition)
        repository.onPage = { offline() }
        repository.onCachedPage = { _, _, _ ->
            CachedCatalog(ProductCatalogPage(items(1..2), 2, 1, 1), savedAt = "2026-12-23T03:00:00Z")
        }
        restored.onScreenResumed()
        advanceUntilIdle()
        assertTrue(restored.state.value.note!!.contains("Harga beli dan margin butuh internet."))
    }
}
