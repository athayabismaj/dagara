package id.dagara.app.ui.produk.mutasi

import androidx.lifecycle.SavedStateHandle
import id.dagara.app.data.model.ProductCatalogDetail
import id.dagara.app.data.model.StockMutation
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.keuangan.shared.KeuanganPeriodPreset
import id.dagara.app.ui.produk.shared.FakeProductCatalogRepository
import id.dagara.app.ui.produk.shared.FakeStockCatalogRepository
import id.dagara.app.ui.produk.shared.mutationPage
import id.dagara.app.ui.produk.shared.offline
import id.dagara.app.ui.produk.shared.testMutation
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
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
class MutasiStokViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val scope = TestScope(dispatcher)
    private val stock = FakeStockCatalogRepository()
    private val catalog = FakeProductCatalogRepository()
    private var server: List<StockMutation> = ledger(120)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        stock.onMutations = { RepositoryResult.Success(mutationPage(server, it)) }
        catalog.onDetail = { offline<ProductCatalogDetail>() }
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    /** Terbaru dulu: kelipatan 3 masuk 5, lainnya keluar 1; saldo dihitung berurutan. */
    private fun ledger(count: Int): List<StockMutation> {
        var balance = 1_000
        return (1..count).map { seq ->
            val change = if (seq % 3 == 0) 5 else -1
            balance += change
            testMutation(seq.toLong(), change = "$change", balance = "$balance")
        }.reversed()
    }

    private fun append(vararg change: Int) = change.forEach {
        val last = server.first()
        server = listOf(testMutation(last.seq + 1, change = "$it", balance = "${last.balanceAfter.toInt() + it}")) + server
    }

    private fun viewModel(
        zone: ZoneId = ZoneId.of("Asia/Jakarta"),
        outletId: String? = "outlet-2",
        saved: SavedStateHandle = SavedStateHandle(),
        now: String = "2026-12-24T04:00:00Z",
    ) = MutasiStokViewModel(
        target = MutasiStokTarget("p1", outletId, zone, canSeeValue = true),
        stockRepository = stock,
        catalogRepository = catalog,
        savedState = saved,
        nowMillis = { Instant.parse(now).toEpochMilli() },
    )

    private fun opened() = viewModel().also {
        it.onScreenResumed()
        scope.advanceUntilIdle()
    }

    private fun MutasiStokViewModel.scrollToEnd() {
        repeat(20) {
            loadNextPage()
            scope.advanceUntilIdle()
        }
    }

    private val MutasiStokViewModel.seqs get() = state.value.mutations.map { it.seq }

    @Test
    fun `more than 100 mutations are all shown once with totals from the server`() = scope.runTest {
        val vm = opened()
        assertEquals(50, vm.seqs.size)
        // Total seluruh periode sudah benar sejak halaman pertama, sebelum semua baris dimuat.
        assertEquals(BigDecimal(200), vm.state.value.summary?.inQty)
        assertEquals(BigDecimal(80), vm.state.value.summary?.outQty)

        vm.scrollToEnd()
        assertEquals((120L downTo 1L).toList(), vm.seqs)
        assertFalse(vm.state.value.hasMore)
        assertEquals(listOf(1, 2, 3), stock.mutationCalls.map { it.page })
        assertEquals(120L, vm.state.value.summary?.count)
    }

    @Test
    fun `mutations arriving while scrolling cause no duplicates or gaps`() = scope.runTest {
        server = ledger(310)
        val vm = opened()
        vm.loadNextPage()
        advanceUntilIdle()
        // Penjualan baru menggeser semua halaman.
        append(-1, -1, 5)
        vm.loadNextPage()
        advanceUntilIdle()
        assertEquals(server.take(150).map { it.seq }, vm.seqs)

        vm.scrollToEnd()
        assertEquals((313L downTo 1L).toList(), vm.seqs)
        assertEquals(mutationPage(server, stock.mutationCalls.last()).summary, vm.state.value.summary)
    }

    @Test
    fun `reload of more than 200 rows stays complete when a mutation arrives between pages`() = scope.runTest {
        server = ledger(450)
        val vm = opened()
        repeat(5) { vm.loadNextPage(); advanceUntilIdle() }
        assertEquals(300, vm.seqs.size)
        var added = false
        stock.onMutations = {
            if (it.page == 2 && !added) {
                added = true
                append(-1)
            }
            RepositoryResult.Success(mutationPage(server, it))
        }
        vm.refresh()
        advanceUntilIdle()
        assertTrue(vm.seqs.size >= 300)
        assertEquals(server.take(vm.seqs.size).map { it.seq }, vm.seqs)
        assertEquals(451L, vm.state.value.summary?.count)
    }

    @Test
    fun `returning after an adjustment refreshes stock and rows without losing the scroll`() = scope.runTest {
        val vm = opened()
        vm.loadNextPage()
        advanceUntilIdle()
        val token = vm.state.value.contentToken
        append(-3)
        vm.onScreenResumed()
        runCurrent()
        assertFalse(vm.state.value.isLoading)
        advanceUntilIdle()
        assertEquals(121L, vm.seqs.first())
        assertEquals(server.first().balanceAfter, vm.state.value.card?.currentStock)
        assertEquals(token, vm.state.value.contentToken)
    }

    @Test
    fun `chosen outlet is used for both the ledger and the product`() = scope.runTest {
        val vm = opened()
        assertEquals("outlet-2", stock.mutationCalls.single().query.outletId)
        assertEquals(listOf<String?>("outlet-2"), catalog.detailOutlets)
        vm.selectOutlet("outlet-3")
        advanceUntilIdle()
        assertEquals("outlet-3", stock.mutationCalls.last().query.outletId)
        assertEquals("outlet-3", catalog.detailOutlets.last())
        assertEquals("outlet-3", vm.state.value.effectiveOutletId)
    }

    @Test
    fun `deactivated outlet falls back to the default outlet`() = scope.runTest {
        stock.onMutations = {
            if (it.query.outletId == "outlet-2") RepositoryResult.Error("OUTLET_NOT_FOUND", "Outlet tidak ditemukan", httpStatus = 404)
            else RepositoryResult.Success(mutationPage(server, it))
        }
        val vm = opened()
        assertNull(vm.state.value.error)
        assertEquals("outlet-1", vm.state.value.effectiveOutletId)
        assertEquals(50, vm.seqs.size)
    }

    @Test
    fun `this month follows the business time zone`() = scope.runTest {
        // 31 Des 18.00 UTC sudah 1 Januari di Jakarta, tetapi masih 31 Desember di New York.
        viewModel(now = "2026-12-31T18:00:00Z").onScreenResumed()
        advanceUntilIdle()
        assertEquals(LocalDate.of(2027, 1, 1), stock.mutationCalls.last().query.startDate)

        viewModel(zone = ZoneId.of("America/New_York"), now = "2026-12-31T18:00:00Z").onScreenResumed()
        advanceUntilIdle()
        assertEquals(LocalDate.of(2026, 12, 1), stock.mutationCalls.last().query.startDate)
    }

    @Test
    fun `changing the period keeps the stock card and restarts the rows`() = scope.runTest {
        val vm = opened()
        val gate = CompletableDeferred<Unit>()
        stock.onMutations = { gate.await(); RepositoryResult.Success(mutationPage(server.take(3), it)) }
        vm.showAllPeriods()
        runCurrent()
        assertTrue(vm.state.value.isLoading)
        assertNotNull(vm.state.value.card)
        assertTrue(vm.seqs.isEmpty())
        gate.complete(Unit)
        advanceUntilIdle()
        val query = stock.mutationCalls.last().query
        assertNull(query.startDate)
        assertNull(query.endDate)
        assertEquals(3, vm.seqs.size)
    }

    @Test
    fun `late answer of the previous period is ignored`() = scope.runTest {
        val vm = viewModel()
        val gate = CompletableDeferred<Unit>()
        stock.onMutations = {
            if (it.query.startDate != null) gate.await()
            RepositoryResult.Success(mutationPage(if (it.query.startDate != null) server.take(1) else server, it))
        }
        vm.onScreenResumed()
        runCurrent()
        vm.showAllPeriods()
        advanceUntilIdle()
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(50, vm.seqs.size)
    }

    @Test
    fun `chosen period and outlet survive process recreation`() = scope.runTest {
        val saved = SavedStateHandle()
        val first = viewModel(saved = saved)
        first.onScreenResumed()
        first.selectPeriod(KeuanganPeriodPreset.PILIH_TANGGAL, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 7))
        first.selectOutlet("outlet-3")
        advanceUntilIdle()
        viewModel(saved = saved).onScreenResumed()
        advanceUntilIdle()
        val query = stock.mutationCalls.last().query
        assertEquals(LocalDate.of(2026, 11, 1), query.startDate)
        assertEquals(LocalDate.of(2026, 11, 7), query.endDate)
        assertEquals("outlet-3", query.outletId)
    }

    @Test
    fun `losing the connection keeps the rows and says how old they are`() = scope.runTest {
        val vm = opened()
        stock.onMutations = { offline() }
        vm.refresh()
        advanceUntilIdle()
        assertEquals(50, vm.seqs.size)
        assertEquals("Tidak tersambung. Data per 11.00. Stok bisa sudah berubah.", vm.state.value.note)
        assertNull(vm.state.value.error)
    }

    @Test
    fun `next page failure keeps the rows and can be retried`() = scope.runTest {
        val vm = opened()
        stock.onMutations = { offline() }
        vm.loadNextPage()
        advanceUntilIdle()
        assertNotNull(vm.state.value.loadMoreError)
        stock.onMutations = { RepositoryResult.Success(mutationPage(server, it)) }
        vm.scrollToEnd()
        assertEquals((120L downTo 1L).toList(), vm.seqs)
    }
}
