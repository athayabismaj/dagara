package id.dagara.app.ui.produk.stok

import androidx.lifecycle.SavedStateHandle
import id.dagara.app.data.model.CatalogStatusFilter
import id.dagara.app.data.model.CatalogStockStatus
import id.dagara.app.data.model.StockCondition
import id.dagara.app.data.model.StockListItem
import id.dagara.app.data.model.StockOpnameFilter
import id.dagara.app.data.model.StockSort
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.produk.shared.FakeStockCatalogRepository
import id.dagara.app.ui.produk.shared.offline
import id.dagara.app.ui.produk.shared.stockPage
import id.dagara.app.ui.produk.shared.testStockItem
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
class StokViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val scope = TestScope(dispatcher)
    private val repository = FakeStockCatalogRepository()
    private var server: List<StockListItem> = (1..45).map { testStockItem("p%03d".format(it)) }

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        repository.onPage = { RepositoryResult.Success(stockPage(server, it)) }
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(
        tab: StokTab = StokTab.KARTU,
        canSeeValue: Boolean = true,
        filter: StokFilter = StokFilter(),
        saved: SavedStateHandle = SavedStateHandle(),
    ) = StokViewModel(repository, tab, canSeeValue, saved, filter) { LocalDateTime.of(2026, 12, 24, 10, 32) }

    private fun opened(tab: StokTab = StokTab.KARTU, filter: StokFilter = StokFilter()) =
        viewModel(tab, filter = filter).also {
            it.onScreenResumed()
            scope.advanceUntilIdle()
        }

    private val StokViewModel.ids get() = state.value.items.map { it.productId }

    @Test
    fun `scrolling loads every row once and always asks for the summary`() = scope.runTest {
        val vm = opened()
        assertEquals(20, vm.ids.size)
        assertEquals(45L, vm.state.value.summary?.totalCount)
        repeat(4) { vm.loadNextPage(); advanceUntilIdle() }
        assertEquals(server.map { it.productId }, vm.ids)
        assertEquals(listOf(1, 2, 3), repository.pageCalls.map { it.page })
        assertTrue(repository.pageCalls.all { it.includeSummary })
    }

    @Test
    fun `changed total while scrolling causes no duplicates or gaps`() = scope.runTest {
        val vm = opened()
        server = listOf(testStockItem("p000")) + server
        repeat(4) { vm.loadNextPage(); advanceUntilIdle() }
        assertEquals(server.map { it.productId }, vm.ids)
        assertEquals(46L, vm.state.value.summary?.totalCount)
    }

    @Test
    fun `returning after an adjustment refreshes in place`() = scope.runTest {
        val vm = opened()
        vm.loadNextPage()
        advanceUntilIdle()
        val token = vm.state.value.contentToken
        server = server.map { if (it.productId == "p030") testStockItem("p030", quantity = "7") else it }
        vm.onScreenResumed()
        runCurrent()
        assertFalse(vm.state.value.isLoading)
        advanceUntilIdle()
        assertEquals("7", vm.state.value.items.first { it.productId == "p030" }.quantity.toPlainString())
        assertEquals(40, vm.ids.size)
        assertEquals(token, vm.state.value.contentToken)
    }

    @Test
    fun `active products only by default, shortcut keeps to products that need restock`() = scope.runTest {
        server = server + testStockItem("p100", status = CatalogStockStatus.OUT) + testStockItem("p101", active = false)
        val vm = opened()
        assertEquals(CatalogStatusFilter.ACTIVE, repository.pageCalls.single().query.status)
        assertEquals(1L, vm.state.value.summary?.restockCount)
        vm.showShortcut()
        advanceUntilIdle()
        assertEquals(StockCondition.RESTOCK, repository.pageCalls.last().query.condition)
        assertEquals(listOf("p100"), vm.ids)
        vm.clearFilter()
        advanceUntilIdle()
        assertEquals(StockCondition.ALL, repository.pageCalls.last().query.condition)
    }

    @Test
    fun `opname shortcut shows only differences`() = scope.runTest {
        val vm = opened(StokTab.OPNAME)
        vm.showShortcut()
        advanceUntilIdle()
        assertEquals(StockOpnameFilter.DIFFERENCE, repository.pageCalls.last().query.opname)
    }

    @Test
    fun `late answer of an earlier search is ignored`() = scope.runTest {
        val vm = opened()
        val gate = CompletableDeferred<Unit>()
        repository.onPage = {
            if (it.query.search == "p00") gate.await()
            RepositoryResult.Success(stockPage(server, it))
        }
        vm.submitSearch("p00")
        runCurrent()
        vm.submitSearch("p045")
        advanceUntilIdle()
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(listOf("p045"), vm.ids)
    }

    @Test
    fun `typing waits, scanner enter searches at once and only once`() = scope.runTest {
        val vm = opened()
        vm.onSearchChanged("p04")
        advanceTimeBy(200)
        assertEquals(1, repository.pageCalls.size)
        vm.submitSearch("p04 ")
        advanceUntilIdle()
        vm.submitSearch("p04")
        advanceUntilIdle()
        assertEquals(listOf("", "p04"), repository.pageCalls.map { it.query.search })
    }

    @Test
    fun `exact code on the opname tab opens that product without filtering the list`() = scope.runTest {
        server = server + testStockItem("p045-besar", name = "SKU-p045 besar")
        repository.onPage = { call ->
            val found = server.filter { it.sku.contains(call.query.search, true) || it.name.contains(call.query.search, true) }
            RepositoryResult.Success(stockPage(found, call.copy(query = call.query.copy(search = ""))))
        }
        val vm = opened(StokTab.OPNAME)
        vm.onSearchChanged("sku-p045")
        vm.submitCode("sku-p045")
        advanceUntilIdle()
        assertEquals("p045", vm.state.value.scanned?.productId)
        assertEquals("", vm.state.value.appliedSearch)
        vm.cancelCode()
        assertNull(vm.state.value.scanned)

        vm.submitCode("p04")
        advanceUntilIdle()
        assertNull(vm.state.value.scanned)
        assertEquals("p04", vm.state.value.appliedSearch)
    }

    @Test
    fun `a late code answer opens nothing after leaving the page`() = scope.runTest {
        val vm = opened(StokTab.OPNAME)
        val gate = CompletableDeferred<Unit>()
        repository.onPage = { gate.await(); RepositoryResult.Success(stockPage(server, it.copy(query = it.query.copy(search = "")))) }
        vm.submitCode("SKU-p001")
        runCurrent()
        vm.cancelCode()
        gate.complete(Unit)
        advanceUntilIdle()
        assertNull(vm.state.value.scanned)
    }

    @Test
    fun `outlet is sent and survives process recreation`() = scope.runTest {
        val saved = SavedStateHandle()
        val vm = viewModel(saved = saved)
        vm.onScreenResumed()
        advanceUntilIdle()
        assertNull(repository.pageCalls.single().query.outletId)
        assertEquals("outlet-1", vm.state.value.effectiveOutletId)
        vm.selectOutlet("outlet-2")
        vm.applyFilter(StokFilter(condition = StockCondition.LOW, sort = StockSort.VALUE_DESC))
        advanceUntilIdle()

        viewModel(saved = saved).onScreenResumed()
        advanceUntilIdle()
        val query = repository.pageCalls.last().query
        assertEquals("outlet-2", query.outletId)
        assertEquals(StockCondition.LOW, query.condition)
        assertEquals(StockSort.VALUE_DESC, query.sort)
    }

    @Test
    fun `unopened tab only remembers the outlet and the search`() = scope.runTest {
        val vm = viewModel(StokTab.OPNAME)
        vm.selectOutlet("outlet-2")
        vm.submitSearch("semen")
        advanceUntilIdle()
        assertTrue(repository.pageCalls.isEmpty())
        vm.onScreenResumed()
        advanceUntilIdle()
        assertEquals("outlet-2", repository.pageCalls.single().query.outletId)
        assertEquals("semen", repository.pageCalls.single().query.search)
    }

    @Test
    fun `deactivated outlet falls back to the default outlet`() = scope.runTest {
        repository.onPage = {
            if (it.query.outletId != null) RepositoryResult.Error("OUTLET_NOT_FOUND", "Outlet tidak ditemukan", httpStatus = 404)
            else RepositoryResult.Success(stockPage(server, it))
        }
        val vm = opened()
        vm.selectOutlet("outlet-2")
        advanceUntilIdle()
        assertNull(vm.state.value.outletId)
        assertNull(vm.state.value.error)
        assertEquals(20, vm.ids.size)
    }

    @Test
    fun `sorting by value is never requested without permission`() = scope.runTest {
        val vm = viewModel(canSeeValue = false, filter = StokFilter(sort = StockSort.VALUE_DESC))
        vm.onScreenResumed()
        advanceUntilIdle()
        assertEquals(StockSort.NAME_ASC, repository.pageCalls.single().query.sort)
        StokTab.entries.forEach { tab -> assertTrue(tab.sorts(canSeeValue = false).none { it.ownerOnly }) }
    }

    @Test
    fun `losing the connection keeps the rows, first load offline shows an error`() = scope.runTest {
        val vm = opened()
        repository.onPage = { offline() }
        vm.refresh()
        advanceUntilIdle()
        assertEquals(20, vm.ids.size)
        assertEquals("Tidak tersambung. Data per 10.32. Stok bisa sudah berubah.", vm.state.value.note)

        val empty = opened()
        assertTrue(empty.ids.isEmpty())
        assertNotNull(empty.state.value.error)
        assertFalse(empty.state.value.isLoading)
    }

    @Test
    fun `filter preview counts with the current search and outlet`() = scope.runTest {
        val vm = opened()
        vm.selectOutlet("outlet-2")
        vm.submitSearch("p04")
        advanceUntilIdle()
        vm.previewFilter(StokFilter(condition = StockCondition.SAFE))
        advanceUntilIdle()
        val call = repository.pageCalls.last()
        assertTrue(call.includeFacets)
        assertEquals(1, call.limit)
        assertEquals("outlet-2", call.query.outletId)
        assertEquals("p04", call.query.search)
        assertEquals(FilterPreviewState.Count(6), vm.state.value.preview)
        vm.cancelPreview()
        assertEquals(FilterPreviewState.Idle, vm.state.value.preview)
    }
}
