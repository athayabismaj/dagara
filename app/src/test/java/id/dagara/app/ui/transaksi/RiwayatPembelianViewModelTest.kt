package id.dagara.app.ui.transaksi

import id.dagara.app.data.model.HistoryDailyTotal
import id.dagara.app.data.model.HistoryListSummary
import id.dagara.app.data.model.PurchaseSummary
import id.dagara.app.data.model.PurchaseSummaryPage
import id.dagara.app.data.model.Supplier
import id.dagara.app.data.model.SupplierPage
import id.dagara.app.data.repository.PurchasingRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.keuangan.shared.KeuanganPeriodPreset
import id.dagara.app.ui.transaksi.components.FilterPreviewState
import id.dagara.app.ui.transaksi.riwayat.RiwayatPembelianViewModel
import java.lang.reflect.Proxy
import java.math.BigDecimal
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RiwayatPembelianViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val today = LocalDate.of(2026, 12, 22)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun defaultsToBulanIniAndAppliesStatusSupplierAndSortFilters() = runTest {
        val calls = mutableListOf<Call>()
        val repo = fakeRepo { call ->
            calls += call
            RepositoryResult.Success(
                PurchaseSummaryPage(
                    data = listOf(purchase("p-1")),
                    total = 1L,
                    page = call.page,
                    limit = call.limit,
                    totalPages = 1,
                    summary = HistoryListSummary(250_000L, 1L, 0L, 250_000L, 1L),
                    dailyTotals = listOf(HistoryDailyTotal("2026-12-22", 250_000L, 1L, 0L)),
                )
            )
        }

        val vm = RiwayatPembelianViewModel(purchasingRepository = repo, todayProvider = { today })
        advanceUntilIdle()

        assertEquals(KeuanganPeriodPreset.BULAN_INI, vm.uiState.value.period)
        assertTrue(calls.first().includeSummary)
        assertEquals("newest", calls.first().sort)
        assertEquals(1, vm.uiState.value.suppliers.size)

        vm.applyFilter(
            PurchaseHistoryFilterDraft(
                status = PurchaseStatusFilter.BELUM_LUNAS,
                supplierId = "sup-1",
                supplierName = "PT Sumber Makmur",
                sort = PurchaseHistorySort.TEMPO_TERDEKAT,
            )
        )
        advanceUntilIdle()

        val filtered = calls.last()
        assertEquals("UNPAID", filtered.status)
        assertEquals("sup-1", filtered.supplierId)
        assertEquals("due_date", filtered.sort)
        assertTrue(calls.all { it.includeVoided })
    }

    @Test
    fun resumeReloadsOpenPagesWithoutClearingAndIgnoresFailure() = runTest {
        val calls = mutableListOf<Int>()
        var voided = false
        var fail = false
        val repo = fakeRepo { call ->
            calls += call.page
            if (fail) return@fakeRepo RepositoryResult.Exception(RuntimeException("offline"))
            val item = purchase("p-${call.page}")
            RepositoryResult.Success(
                PurchaseSummaryPage(listOf(if (voided) item.copy(status = "VOIDED") else item), 2L, call.page, 1, 2)
            )
        }
        val vm = RiwayatPembelianViewModel(purchasingRepository = repo, todayProvider = { today })
        vm.refreshOnResume()
        advanceUntilIdle()
        assertEquals("Muat pertama tidak dobel", listOf(1), calls)
        vm.loadNextPage()
        advanceUntilIdle()

        voided = true
        vm.refreshOnResume()
        assertEquals(2, vm.uiState.value.items.size)
        advanceUntilIdle()
        assertEquals(listOf(1, 2, 1, 2), calls)
        assertTrue(vm.uiState.value.items.all { it.isVoided })
        assertEquals(2, vm.uiState.value.page)

        fail = true
        vm.refreshOnResume()
        advanceUntilIdle()
        assertEquals(2, vm.uiState.value.items.size)
        assertEquals(null, vm.uiState.value.loadMoreError)
    }

    @Test
    fun previewDebounceCancelsStaleAndFallsBackOnError() = runTest {
        val previewCalls = mutableListOf<String?>()
        var fail = false
        val repo = fakeRepo { call ->
            if (call.limit == 1) {
                previewCalls += call.status
                if (fail) return@fakeRepo RepositoryResult.Exception(RuntimeException("offline"))
                RepositoryResult.Success(PurchaseSummaryPage(emptyList(), 3L, 1, 1, 1))
            } else {
                RepositoryResult.Success(PurchaseSummaryPage(listOf(purchase("p-1")), 3L, 1, 20, 1))
            }
        }

        val vm = RiwayatPembelianViewModel(purchasingRepository = repo, todayProvider = { today })
        advanceUntilIdle()

        vm.previewFilterCount(PurchaseHistoryFilterDraft(status = PurchaseStatusFilter.LUNAS))
        advanceTimeBy(100L)
        vm.previewFilterCount(PurchaseHistoryFilterDraft(status = PurchaseStatusFilter.SEBAGIAN))
        advanceTimeBy(350L)

        assertEquals(listOf("PARTIAL"), previewCalls)
        assertEquals(FilterPreviewState.Count(3L), vm.uiState.value.previewState)

        fail = true
        vm.previewFilterCount(PurchaseHistoryFilterDraft(status = PurchaseStatusFilter.BELUM_LUNAS))
        advanceTimeBy(350L)
        assertEquals(FilterPreviewState.Unavailable, vm.uiState.value.previewState)
    }

    @Test
    fun paginationSilentlyReloadsWhenTotalChanges() = runTest {
        val calls = mutableListOf<Int>()
        var updated = false
        val repo = fakeRepo { call ->
            calls += call.page
            when (call.page) {
                1 -> {
                    val items = if (!updated) listOf(purchase("p-1"), purchase("p-2")) else listOf(purchase("p-new"), purchase("p-1"))
                    val total = if (!updated) 4L else 5L
                    RepositoryResult.Success(PurchaseSummaryPage(items, total, 1, 2, 3))
                }
                2 -> {
                    updated = true
                    RepositoryResult.Success(PurchaseSummaryPage(listOf(purchase("p-2"), purchase("p-3")), 5L, 2, 2, 3))
                }
                else -> RepositoryResult.Success(PurchaseSummaryPage(emptyList(), 5L, call.page, 2, 3))
            }
        }

        val vm = RiwayatPembelianViewModel(purchasingRepository = repo, todayProvider = { today })
        advanceUntilIdle()

        vm.loadNextPage()
        advanceUntilIdle()

        assertEquals(listOf(1, 2, 1, 2), calls)
        assertEquals(listOf("p-new", "p-1", "p-2", "p-3"), vm.uiState.value.items.map { it.id })
    }

    @Test
    fun summaryCountUsesSummaryTransactionCountWhilePreviewUsesMetaTotal() = runTest {
        val repo = fakeRepo { call ->
            if (call.limit == 1) {
                RepositoryResult.Success(PurchaseSummaryPage(emptyList(), 15L, 1, 1, 1))
            } else {
                RepositoryResult.Success(
                    PurchaseSummaryPage(
                        data = listOf(purchase("p-1")),
                        total = 15L,
                        page = call.page,
                        limit = call.limit,
                        totalPages = 1,
                        summary = HistoryListSummary(
                            totalAmount = 2_500_000L,
                            transactionCount = 12L,
                            voidedCount = 3L,
                            unpaidAmount = 0L,
                            unpaidCount = 0L,
                        ),
                    )
                )
            }
        }
        val vm = RiwayatPembelianViewModel(purchasingRepository = repo, todayProvider = { today })
        advanceUntilIdle()

        assertEquals(12L, vm.uiState.value.summary?.transactionCount)
        assertEquals(3L, vm.uiState.value.summary?.voidedCount)
        assertEquals(15L, vm.uiState.value.totalCount)

        vm.previewFilterCount(PurchaseHistoryFilterDraft())
        advanceTimeBy(350L)
        assertEquals(FilterPreviewState.Count(15L), vm.uiState.value.previewState)
    }

    private data class Call(
        val page: Int,
        val limit: Int,
        val supplierId: String?,
        val status: String?,
        val sort: String?,
        val includeSummary: Boolean,
        val includeVoided: Boolean,
    )

    private fun fakeRepo(handler: (Call) -> RepositoryResult<PurchaseSummaryPage>): PurchasingRepository {
        val proxy = Proxy.newProxyInstance(
            PurchasingRepository::class.java.classLoader,
            arrayOf(PurchasingRepository::class.java),
        ) { _, method, _ -> error("Unexpected call: ${method.name}") } as PurchasingRepository
        return object : PurchasingRepository by proxy {
            override suspend fun getSuppliers(
                page: Int,
                limit: Int,
                search: String?,
                status: String?,
            ): RepositoryResult<SupplierPage> = RepositoryResult.Success(
                SupplierPage(
                    data = listOf(
                        Supplier(
                            id = "sup-1",
                            name = "PT Sumber Makmur",
                            phone = "08123456789",
                            address = "Jl. Merdeka 10",
                            paymentTermDays = 14,
                            isActive = true,
                            createdAt = "2026-01-01T00:00:00Z",
                            updatedAt = "2026-01-01T00:00:00Z",
                        )
                    ),
                    total = 1L,
                    page = 1,
                    limit = 100,
                    totalPages = 1,
                )
            )

            override suspend fun getPurchases(
                page: Int,
                limit: Int,
                supplierId: String?,
                startDate: String?,
                endDate: String?,
                search: String?,
                status: String?,
                sort: String?,
                includeSummary: Boolean,
                includeVoided: Boolean,
            ): RepositoryResult<PurchaseSummaryPage> = handler(
                Call(page, limit, supplierId, status, sort, includeSummary, includeVoided)
            )
        }
    }

    private fun purchase(id: String) = PurchaseSummary(
        id = id,
        supplierId = "sup-1",
        supplierName = "PT Sumber Makmur",
        invoiceNo = "INV-$id",
        total = BigDecimal("250000"),
        receivedAt = "2026-12-22T08:00:00+07:00",
        createdAt = "2026-12-22T08:00:00+07:00",
        status = "UNPAID",
        remainingAmount = BigDecimal("250000"),
        dueDate = "2026-12-29",
    )
}
