package id.dagara.app.ui.transaksi

import id.dagara.app.data.model.CashTransaction
import id.dagara.app.data.model.CashTransactionPage
import id.dagara.app.data.model.HistoryListSummary
import id.dagara.app.data.model.PurchaseSummary
import id.dagara.app.data.model.PurchaseSummaryPage
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.PurchasingRepository
import id.dagara.app.data.repository.RepositoryResult
import java.lang.reflect.Proxy
import java.math.BigDecimal
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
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
class TransaksiViewModelTest {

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
    fun loadsTodaySalesAndThisMonthPurchasesUsingIncludeSummary() = runTest {
        val salesCalls = mutableListOf<SalesCall>()
        val purchaseCalls = mutableListOf<PurchaseCall>()

        val cashRepo = fakeCashRepo { call ->
            salesCalls += call
            val summary = if (call.includeSummary) {
                HistoryListSummary(
                    totalAmount = 4_250_000L,
                    transactionCount = 18L,
                    voidedCount = 2L,
                    unpaidAmount = 300_000L,
                    unpaidCount = 1L,
                )
            } else null
            RepositoryResult.Success(
                CashTransactionPage(
                    data = listOf(sale("tx-1", 100_000L), sale("tx-2", 200_000L)),
                    total = if (call.includeSummary) 18L else 50L,
                    page = call.page,
                    limit = call.limit,
                    totalPages = 1,
                    summary = summary,
                )
            )
        }
        val purchaseRepo = fakePurchasingRepo { call ->
            purchaseCalls += call
            val summary = if (call.includeSummary) {
                HistoryListSummary(
                    totalAmount = 12_500_000L,
                    transactionCount = 7L,
                    voidedCount = 0L,
                    unpaidAmount = 4_000_000L,
                    unpaidCount = 2L,
                )
            } else null
            RepositoryResult.Success(
                PurchaseSummaryPage(
                    data = listOf(purchase("p-1", 1_000_000L)),
                    total = if (call.includeSummary) 7L else 20L,
                    page = call.page,
                    limit = call.limit,
                    totalPages = 1,
                    summary = summary,
                )
            )
        }

        val vm = TransaksiViewModel(
            cashReconciliationRepository = cashRepo,
            purchasingRepository = purchaseRepo,
            canViewPurchases = true,
            todayProvider = { today },
        )
        advanceUntilIdle()

        val summarySaleCall = salesCalls.first { it.includeSummary }
        assertEquals("2026-12-22", summarySaleCall.startDate)
        assertEquals("2026-12-22", summarySaleCall.endDate)
        assertEquals(1, summarySaleCall.limit)
        assertEquals("Tab Pembelian belum dimuat sebelum dibuka", 0, purchaseCalls.size)

        vm.selectTab(TransaksiTab.PEMBELIAN)
        advanceUntilIdle()

        val summaryPurchaseCall = purchaseCalls.first { it.includeSummary }
        assertEquals("2026-12-01", summaryPurchaseCall.startDate)
        assertEquals("2026-12-22", summaryPurchaseCall.endDate)
        assertEquals(1, summaryPurchaseCall.limit)

        val state = vm.uiState.value
        assertEquals(4_250_000L, state.salesSummary?.totalAmount)
        assertEquals(2L, state.salesSummary?.voidedCount)
        assertEquals(2, state.recentSales.size)
        assertEquals(12_500_000L, state.purchasesSummary?.totalAmount)
        assertEquals(1, state.recentPurchases.size)
        assertTrue(purchaseCalls.all { it.includeVoided })

        val callsBefore = purchaseCalls.size
        vm.refreshOnResume()
        advanceUntilIdle()
        assertEquals(callsBefore + 2, purchaseCalls.size)
        assertEquals(2, salesCalls.size)
    }

    @Test
    fun hidesSummaryWhenServerReturnsNullWithoutSummingRecentRows() = runTest {
        val cashRepo = fakeCashRepo { call ->
            RepositoryResult.Success(
                CashTransactionPage(
                    data = listOf(sale("tx-1", 500_000L), sale("tx-2", 750_000L)),
                    total = 2L,
                    page = call.page,
                    limit = call.limit,
                    totalPages = 1,
                    summary = null,
                )
            )
        }
        val purchaseRepo = fakePurchasingRepo { call ->
            RepositoryResult.Success(
                PurchaseSummaryPage(
                    data = listOf(purchase("p-1", 900_000L)),
                    total = 1L,
                    page = call.page,
                    limit = call.limit,
                    totalPages = 1,
                    summary = null,
                )
            )
        }

        val vm = TransaksiViewModel(
            cashReconciliationRepository = cashRepo,
            purchasingRepository = purchaseRepo,
            canViewPurchases = true,
            todayProvider = { today },
        )
        advanceUntilIdle()
        vm.selectTab(TransaksiTab.PEMBELIAN)
        advanceUntilIdle()

        assertNull(vm.uiState.value.salesSummary)
        assertNull(vm.uiState.value.purchasesSummary)
        assertEquals(2L, vm.uiState.value.salesCountFallback)
        assertTrue(vm.uiState.value.recentSales.isNotEmpty())
    }

    @Test
    fun respectsCanViewPurchasesFalse() = runTest {
        var purchaseCalled = false
        val cashRepo = fakeCashRepo {
            RepositoryResult.Success(CashTransactionPage(emptyList(), 0L, 1, 6, 1))
        }
        val purchaseRepo = fakePurchasingRepo {
            purchaseCalled = true
            RepositoryResult.Success(PurchaseSummaryPage(emptyList(), 0L, 1, 6, 1))
        }

        val vm = TransaksiViewModel(cashRepo, purchaseRepo, canViewPurchases = false, todayProvider = { today })
        advanceUntilIdle()
        vm.selectTab(TransaksiTab.PEMBELIAN)
        advanceUntilIdle()

        assertEquals(TransaksiTab.PENJUALAN, vm.uiState.value.selectedTab)
        assertEquals(false, purchaseCalled)
    }

    private data class SalesCall(val page: Int, val limit: Int, val startDate: String?, val endDate: String?, val includeSummary: Boolean)
    private data class PurchaseCall(val page: Int, val limit: Int, val startDate: String?, val endDate: String?, val includeSummary: Boolean, val includeVoided: Boolean)

    private fun fakeCashRepo(handler: (SalesCall) -> RepositoryResult<CashTransactionPage>): CashReconciliationRepository {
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
            ): RepositoryResult<CashTransactionPage> = handler(SalesCall(page, limit, startDate, endDate, includeSummary))
        }
    }

    private fun fakePurchasingRepo(handler: (PurchaseCall) -> RepositoryResult<PurchaseSummaryPage>): PurchasingRepository {
        val proxy = Proxy.newProxyInstance(
            PurchasingRepository::class.java.classLoader,
            arrayOf(PurchasingRepository::class.java),
        ) { _, method, _ -> error("Unexpected call: ${method.name}") } as PurchasingRepository
        return object : PurchasingRepository by proxy {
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
            ): RepositoryResult<PurchaseSummaryPage> = handler(PurchaseCall(page, limit, startDate, endDate, includeSummary, includeVoided))
        }
    }

    private fun sale(id: String, total: Long) = CashTransaction(
        id = id,
        receiptId = "STR-$id",
        sessionId = "s-1",
        customerId = null,
        customerName = "Pelanggan umum",
        paymentMethods = listOf("CASH"),
        type = "SALE",
        status = "PAID",
        total = BigDecimal.valueOf(total),
        paidAmount = BigDecimal.valueOf(total),
        remainingAmount = BigDecimal.ZERO,
        createdAt = "2026-12-22T09:00:00+07:00",
    )

    private fun purchase(id: String, total: Long) = PurchaseSummary(
        id = id,
        supplierId = "sup-1",
        supplierName = "PT Sumber Makmur",
        invoiceNo = "INV-$id",
        total = BigDecimal.valueOf(total),
        receivedAt = "2026-12-22T08:00:00+07:00",
        createdAt = "2026-12-22T08:00:00+07:00",
        status = "PAID",
        remainingAmount = BigDecimal.ZERO,
    )
}
