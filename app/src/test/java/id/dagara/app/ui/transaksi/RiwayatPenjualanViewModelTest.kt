package id.dagara.app.ui.transaksi

import id.dagara.app.data.model.CashTransaction
import id.dagara.app.data.model.CashTransactionPage
import id.dagara.app.data.model.HistoryDailyTotal
import id.dagara.app.data.model.HistoryListSummary
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.keuangan.shared.KeuanganPeriodPreset
import id.dagara.app.ui.transaksi.components.FilterPreviewState
import id.dagara.app.ui.transaksi.riwayat.RiwayatPenjualanViewModel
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RiwayatPenjualanViewModelTest {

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
    fun defaultsToBulanIniWithIncludeSummaryAndTempoFilterAndSort() = runTest {
        val calls = mutableListOf<Call>()
        val repo = fakeRepo { call ->
            calls += call
            RepositoryResult.Success(
                CashTransactionPage(
                    data = listOf(sale("tx-1")),
                    total = 1L,
                    page = call.page,
                    limit = call.limit,
                    totalPages = 1,
                    summary = HistoryListSummary(100_000L, 1L, 0L, 100_000L, 1L),
                    dailyTotals = listOf(HistoryDailyTotal("2026-12-22", 100_000L, 1L, 0L)),
                )
            )
        }

        val vm = RiwayatPenjualanViewModel(repository = repo, todayProvider = { today })
        advanceUntilIdle()

        assertEquals(KeuanganPeriodPreset.BULAN_INI, vm.uiState.value.period)
        assertEquals("2026-12-01", calls.first().startDate)
        assertEquals("2026-12-22", calls.first().endDate)
        assertTrue(calls.first().includeSummary)
        assertEquals("newest", calls.first().sort)

        vm.applyFilter(
            SalesHistoryFilterDraft(
                paymentMethod = SalesPaymentMethodFilter.TEMPO,
                status = SalesStatusFilter.BELUM_LUNAS,
                sort = SalesHistorySort.NOMINAL_TERBESAR,
            )
        )
        advanceUntilIdle()

        val filtered = calls.last()
        assertEquals("TEMPO", filtered.paymentMethod)
        assertEquals("UNPAID", filtered.status)
        assertEquals("amount_desc", filtered.sort)
    }

    @Test
    fun previewFilterDebouncesCancelsStaleAndFallsBackOnError() = runTest {
        val previewCalls = mutableListOf<String?>()
        var failPreview = false
        val repo = fakeRepo { call ->
            if (call.limit == 1) {
                previewCalls += call.paymentMethod
                if (failPreview) {
                    return@fakeRepo RepositoryResult.Error("HTTP_500", "Gagal")
                }
                val total = if (call.paymentMethod == "QRIS") 7L else 20L
                RepositoryResult.Success(CashTransactionPage(emptyList(), total, 1, 1, 1))
            } else {
                RepositoryResult.Success(CashTransactionPage(listOf(sale("tx-1")), 20L, 1, 20, 1))
            }
        }

        val vm = RiwayatPenjualanViewModel(repository = repo, todayProvider = { today })
        advanceUntilIdle()

        vm.previewFilterCount(SalesHistoryFilterDraft(paymentMethod = SalesPaymentMethodFilter.TUNAI))
        advanceTimeBy(150L)
        vm.previewFilterCount(SalesHistoryFilterDraft(paymentMethod = SalesPaymentMethodFilter.QRIS))
        advanceTimeBy(350L)

        assertEquals(listOf("QRIS"), previewCalls)
        assertEquals(FilterPreviewState.Count(7L), vm.uiState.value.previewState)

        failPreview = true
        vm.previewFilterCount(SalesHistoryFilterDraft(paymentMethod = SalesPaymentMethodFilter.TRANSFER))
        advanceTimeBy(350L)
        assertEquals(FilterPreviewState.Unavailable, vm.uiState.value.previewState)
    }

    @Test
    fun paginationDistinctsByIdAndSilentlyReloadsWhenTotalChanges() = runTest {
        val calls = mutableListOf<Int>()
        var page1Version = 1
        val repo = fakeRepo { call ->
            calls += call.page
            when (call.page) {
                1 -> {
                    val items = if (page1Version == 1) listOf(sale("tx-1"), sale("tx-2")) else listOf(sale("tx-new"), sale("tx-1"))
                    val total = if (page1Version == 1) 4L else 5L
                    RepositoryResult.Success(CashTransactionPage(items, total, 1, 2, 3))
                }
                2 -> {
                    // Simulasi total berubah di halaman 2 (baris baru masuk saat filter aktif)
                    page1Version = 2
                    RepositoryResult.Success(CashTransactionPage(listOf(sale("tx-2"), sale("tx-3")), 5L, 2, 2, 3))
                }
                else -> RepositoryResult.Success(CashTransactionPage(emptyList(), 5L, call.page, 2, 3))
            }
        }

        val vm = RiwayatPenjualanViewModel(repository = repo, todayProvider = { today })
        advanceUntilIdle()
        assertEquals(listOf("tx-1", "tx-2"), vm.uiState.value.items.map { it.id })

        vm.loadNextPage()
        advanceUntilIdle()

        // Harus memuat ulang diam-diam halaman 1..2 lalu distinctBy id tanpa duplikat tx-1
        assertEquals(listOf(1, 2, 1, 2), calls)
        assertEquals(listOf("tx-new", "tx-1", "tx-2", "tx-3"), vm.uiState.value.items.map { it.id })
        assertEquals(5L, vm.uiState.value.totalCount)
    }

    @Test
    fun seeAllDatesClearsDateBounds() = runTest {
        val calls = mutableListOf<Call>()
        val repo = fakeRepo { call ->
            calls += call
            RepositoryResult.Success(CashTransactionPage(emptyList(), 0L, 1, 20, 1))
        }
        val vm = RiwayatPenjualanViewModel(repository = repo, todayProvider = { today })
        advanceUntilIdle()

        vm.seeAllDates()
        advanceUntilIdle()

        assertEquals(KeuanganPeriodPreset.SEMUA, vm.uiState.value.period)
        assertNull(calls.last().startDate)
        assertNull(calls.last().endDate)
    }

    @Test
    fun summaryCountUsesSummaryTransactionCountWhilePreviewAndPaginationUseMetaTotal() = runTest {
        val repo = fakeRepo { call ->
            if (call.limit == 1) {
                RepositoryResult.Success(CashTransactionPage(emptyList(), 12L, 1, 1, 1))
            } else {
                RepositoryResult.Success(
                    CashTransactionPage(
                        data = listOf(sale("tx-1")),
                        total = 12L,
                        page = call.page,
                        limit = call.limit,
                        totalPages = 1,
                        summary = HistoryListSummary(
                            totalAmount = 1_000_000L,
                            transactionCount = 10L,
                            voidedCount = 2L,
                            unpaidAmount = 0L,
                            unpaidCount = 0L,
                        ),
                    )
                )
            }
        }
        val vm = RiwayatPenjualanViewModel(repository = repo, todayProvider = { today })
        advanceUntilIdle()

        assertEquals(10L, vm.uiState.value.summary?.transactionCount)
        assertEquals(2L, vm.uiState.value.summary?.voidedCount)
        assertEquals(12L, vm.uiState.value.totalCount)

        vm.previewFilterCount(SalesHistoryFilterDraft())
        advanceTimeBy(350L)
        assertEquals(FilterPreviewState.Count(12L), vm.uiState.value.previewState)
    }

    @Test
    fun receiptNumberSortPreservesExactServerOrderWithoutClientResorting() = runTest {
        // Urutan server lintas hari: 22122026 lebih dulu daripada 01122026 (secara leksikal murni 01122026 lebih kecil).
        val serverOrder = listOf(
            sale("tx-1").copy(receiptId = "STR-22122026-001", createdAt = "2026-12-22T10:00:00+07:00"),
            sale("tx-2").copy(receiptId = "STR-22122026-002", createdAt = "2026-12-22T09:00:00+07:00"),
            sale("tx-3").copy(receiptId = "STR-01122026-001", createdAt = "2026-12-01T08:00:00+07:00"),
        )
        val calls = mutableListOf<Call>()
        val repo = fakeRepo { call ->
            calls += call
            RepositoryResult.Success(CashTransactionPage(serverOrder, 3L, 1, 20, 1))
        }
        val vm = RiwayatPenjualanViewModel(repository = repo, todayProvider = { today })
        advanceUntilIdle()

        vm.applyFilter(SalesHistoryFilterDraft(sort = SalesHistorySort.NO_STRUK))
        advanceUntilIdle()

        assertEquals("receipt_number", calls.last().sort)
        assertEquals(
            listOf("STR-22122026-001", "STR-22122026-002", "STR-01122026-001"),
            vm.uiState.value.items.map { it.receiptId },
        )
    }

    private data class Call(
        val page: Int,
        val limit: Int,
        val paymentMethod: String?,
        val status: String?,
        val startDate: String?,
        val endDate: String?,
        val sort: String?,
        val includeSummary: Boolean,
    )

    private fun fakeRepo(handler: (Call) -> RepositoryResult<CashTransactionPage>): CashReconciliationRepository {
        val proxy = Proxy.newProxyInstance(
            CashReconciliationRepository::class.java.classLoader,
            arrayOf(CashReconciliationRepository::class.java),
        ) { _, method, _ -> error("Unexpected call: ${method.name}") } as CashReconciliationRepository
        return object : CashReconciliationRepository by proxy {
            override suspend fun getTransactions(
                page: Int,
                limit: Int,
                sessionId: String?,
                search: String?,
                receiptNumber: String?,
                cashierId: String?,
                customerId: String?,
                paymentMethod: String?,
                status: String?,
                startDate: String?,
                endDate: String?,
                flags: List<String>?,
                sort: String?,
                includeSummary: Boolean,
            ): RepositoryResult<CashTransactionPage> = handler(
                Call(page, limit, paymentMethod, status, startDate, endDate, sort, includeSummary)
            )
        }
    }

    private fun sale(id: String) = CashTransaction(
        id = id,
        receiptId = "STR-$id",
        sessionId = "s-1",
        customerId = null,
        customerName = "Pelanggan umum",
        paymentMethods = listOf("CASH"),
        type = "SALE",
        status = "PAID",
        total = BigDecimal("100000"),
        paidAmount = BigDecimal("100000"),
        remainingAmount = BigDecimal.ZERO,
        createdAt = "2026-12-22T09:00:00+07:00",
    )
}
