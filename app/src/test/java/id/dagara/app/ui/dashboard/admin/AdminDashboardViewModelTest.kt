package id.dagara.app.ui.dashboard.admin

import id.dagara.app.data.model.CashExpense
import id.dagara.app.data.model.CashExpensePage
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.CashSessionPage
import id.dagara.app.data.model.CashTransaction
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.CashTransactionPage
import id.dagara.app.data.model.RefundDisposition
import id.dagara.app.data.model.TransactionRefundResult
import id.dagara.app.data.model.TransactionVoidResult
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.v1.AgingReport
import id.dagara.app.data.repository.v1.CashSessionReport
import id.dagara.app.data.repository.v1.CashSessionReportFilter
import id.dagara.app.data.repository.v1.CashSessionReportSummary
import id.dagara.app.data.repository.v1.DailySalesMetrics
import id.dagara.app.data.repository.v1.DashboardDebtSummary
import id.dagara.app.data.repository.v1.DashboardReport
import id.dagara.app.data.repository.v1.OnboardingRepository
import id.dagara.app.data.repository.v1.OnboardingStatus
import id.dagara.app.data.repository.v1.OwnerSyncReviewActionResult
import id.dagara.app.data.repository.v1.OwnerSyncReviewItem
import id.dagara.app.data.repository.v1.OwnerSyncReviewPage
import id.dagara.app.data.repository.v1.OwnerSyncReviewRepository
import id.dagara.app.data.repository.v1.ReportFilterOption
import id.dagara.app.data.repository.v1.ReportsRepository
import id.dagara.app.data.repository.v1.SalesPeriodMetrics
import id.dagara.app.data.repository.v1.SalesReport
import id.dagara.app.data.repository.v1.SalesReportFilter
import id.dagara.app.data.repository.v1.StockValuationReport
import id.dagara.app.data.repository.v1.TopProductReportItem
import java.math.BigDecimal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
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
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AdminDashboardViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val fakeReports = FakeDashboardReportsRepository()
    private val fakeCashRepo = FakeDashboardCashReconciliationRepository()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun initialLoadFetchesDashboardMetrics() = runTest {
        val viewModel = AdminDashboardViewModel(
            reportsRepository = fakeReports,
            cashReconciliationRepository = null,
            includeFinancialSummary = false
        )
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertNotNull(state.v1Dashboard)
        assertNotNull(state.metrics)
        assertEquals(0, BigDecimal("5000000").compareTo(state.metrics?.totalRevenueToday))
        assertNull(state.v1SalesReport)
        assertNull(state.fullSalesReport)
        assertNull(state.financialTotals)
    }

    @Test
    fun ownerModeLoadsFinancialReportAndDailySalesTrend() = runTest {
        val viewModel = AdminDashboardViewModel(
            reportsRepository = fakeReports,
            cashReconciliationRepository = null,
            includeFinancialSummary = true
        )
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertNotNull(state.v1Dashboard)
        assertNotNull(state.v1SalesReport)
        assertNotNull(state.fullSalesReport)
        assertNotNull(state.financialTotals)
        assertEquals(BigDecimal("5000000"), state.financialTotals?.netRevenue)
        assertEquals(BigDecimal("1200000"), state.financialTotals?.grossProfit)
        assertEquals(7, state.dailySalesTrend.size)
        assertEquals(1, state.fullSalesReport?.topProducts?.size)
    }

    @Test
    fun reconciliationRepositoryLoadsActiveSessionAndRecentTransactions() = runTest {
        val viewModel = AdminDashboardViewModel(
            reportsRepository = fakeReports,
            cashReconciliationRepository = fakeCashRepo,
            includeFinancialSummary = false
        )
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertNotNull(state.activeCashierSession)
        assertEquals("session-1", state.activeCashierSession?.id)
        assertEquals("Budi Kasir", state.activeCashierSession?.userName)
        assertEquals(1, state.recentTransactions.size)
        assertEquals("TRX-001", state.recentTransactions.first().receiptId)
    }

    @Test
    fun setPeriodUpdatesPeriodAndReloadsMetrics() = runTest {
        val viewModel = AdminDashboardViewModel(
            reportsRepository = fakeReports,
            cashReconciliationRepository = null,
            includeFinancialSummary = true
        )
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.selectedPeriodDays)

        viewModel.setPeriod(7)
        advanceUntilIdle()

        assertEquals(7, viewModel.uiState.value.selectedPeriodDays)
        assertNotNull(viewModel.uiState.value.fullSalesReport)
        assertEquals(BigDecimal("4800000"), viewModel.uiState.value.financialTotals?.netRevenue)
    }

    @Test
    fun pendingSyncReviewCountLoadsIndependentlyWhenReportsFail() = runTest {
        val failingReports = object : ReportsRepository {
            override suspend fun getDashboardReport(outletId: String?) =
                RepositoryResult.Error(code = "HTTP_404", message = "HTTP 404")
            override suspend fun getSalesReport(filter: SalesReportFilter) =
                RepositoryResult.Error(code = "HTTP_404", message = "HTTP 404")
            override suspend fun getCashSessionsReport(filter: CashSessionReportFilter) =
                RepositoryResult.Error(code = "HTTP_404", message = "HTTP 404")
            override suspend fun getStockValuationReport(
                outletId: String?,
                categoryId: String?,
                search: String?,
                includeZero: Boolean,
            ) = RepositoryResult.Error(code = "HTTP_404", message = "HTTP 404")
            override suspend fun getReceivablesAgingReport(asOfDate: String?, customerId: String?) =
                RepositoryResult.Error(code = "HTTP_404", message = "HTTP 404")
            override suspend fun getPayablesAgingReport(asOfDate: String?, supplierId: String?) =
                RepositoryResult.Error(code = "HTTP_404", message = "HTTP 404")
            override suspend fun listOutlets(): RepositoryResult<List<ReportFilterOption>> =
                RepositoryResult.Success(emptyList())
            override suspend fun listCashiers(): RepositoryResult<List<ReportFilterOption>> =
                RepositoryResult.Success(emptyList())
            override suspend fun listTerminals(): RepositoryResult<List<ReportFilterOption>> =
                RepositoryResult.Success(emptyList())
        }
        val reviewRepo = object : OwnerSyncReviewRepository {
            override val pendingCountFlow = MutableStateFlow<Int?>(null)
            override suspend fun listReviews(page: Int, limit: Int, status: String?, kind: String?, cashierId: String?, startDate: String?, endDate: String?) =
                RepositoryResult.Success(OwnerSyncReviewPage(emptyList(), 2L, page, limit, 1))
            override suspend fun getPendingCount(): RepositoryResult<Int> {
                pendingCountFlow.value = 2
                return RepositoryResult.Success(2)
            }
            override suspend fun getReviewDetail(id: String): RepositoryResult<OwnerSyncReviewItem> = error("unused")
            override suspend fun acceptReview(id: String, note: String, customerId: String?): RepositoryResult<OwnerSyncReviewActionResult> =
                error("unused")
            override suspend fun retryReview(id: String): RepositoryResult<OwnerSyncReviewActionResult> = error("unused")
            override suspend fun acceptClientValues(id: String, note: String): RepositoryResult<OwnerSyncReviewActionResult> = error("unused")
            override suspend fun acceptAdjustedTime(id: String, note: String): RepositoryResult<OwnerSyncReviewActionResult> = error("unused")
            override suspend fun dismissReview(id: String, reason: String): RepositoryResult<OwnerSyncReviewActionResult> = error("unused")
        }

        val viewModel = AdminDashboardViewModel(
            reportsRepository = failingReports,
            cashReconciliationRepository = null,
            includeFinancialSummary = true,
            ownerSyncReviewRepository = reviewRepo,
        )
        advanceUntilIdle()

        assertEquals(2, viewModel.uiState.value.pendingSyncReviewCount)
        assertNotNull(viewModel.uiState.value.error)

        reviewRepo.pendingCountFlow.value = 1
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.pendingSyncReviewCount)

        reviewRepo.pendingCountFlow.value = 5
        viewModel.refreshPendingSyncReviewCount()
        advanceUntilIdle()
        assertEquals(2, viewModel.uiState.value.pendingSyncReviewCount)
    }

    @Test
    fun onboardingStatus_populatesProgressBannerWhenNotReady() = runTest {
        val onboardingRepo = object : OnboardingRepository {
            override suspend fun getStatus(): RepositoryResult<OnboardingStatus> =
                RepositoryResult.Success(
                    OnboardingStatus(
                        ready = false,
                        completedRequired = 2,
                        totalRequired = 4,
                        items = emptyList(),
                    )
                )
        }
        val viewModel = AdminDashboardViewModel(
            reportsRepository = fakeReports,
            cashReconciliationRepository = null,
            includeFinancialSummary = true,
            onboardingRepository = onboardingRepo,
            localAppSettingsDataSource = null,
            tenantIdProvider = { "ten-1" },
        )
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(2, state.onboardingStatus?.completedRequired)
        assertEquals(4, state.onboardingStatus?.totalRequired)
        assertFalse(state.onboardingStatus?.ready ?: true)
    }
}

// ═════════════════════════════════════════════════════════════════════════════
// FAKES
// ═════════════════════════════════════════════════════════════════════════════

private class FakeDashboardReportsRepository : ReportsRepository {
    override suspend fun getDashboardReport(outletId: String?): RepositoryResult<DashboardReport> =
        RepositoryResult.Success(
            DashboardReport(
                businessDate = "2026-10-19",
                timezone = "Asia/Jakarta",
                today = SalesPeriodMetrics(
                    transactionCount = 15L,
                    grossSales = 5200000L,
                    discounts = 200000L,
                    netSales = 5000000L,
                    tax = 0L,
                    totalBilled = 5000000L,
                    cogs = 3800000L,
                    grossProfit = 1200000L,
                ),
                thisMonth = SalesPeriodMetrics(
                    transactionCount = 240L,
                    grossSales = 88000000L,
                    discounts = 3000000L,
                    netSales = 85000000L,
                    totalBilled = 85000000L,
                    cogs = 63000000L,
                    grossProfit = 22000000L,
                ),
                receivables = DashboardDebtSummary(
                    outstandingAmount = 12500000L,
                    outstandingCount = 4L,
                    overdueAmount = 2000000L,
                    overdueCount = 1L,
                ),
                payables = DashboardDebtSummary(
                    outstandingAmount = 5000000L,
                    outstandingCount = 2L,
                    overdueAmount = 0L,
                    overdueCount = 0L,
                ),
                lowStockProductCount = 3L,
                openCashSessionCount = 1L,
                pendingSyncReviewCount = 0L,
            )
        )

    override suspend fun getSalesReport(filter: SalesReportFilter): RepositoryResult<SalesReport> =
        RepositoryResult.Success(
            SalesReport(
                startDate = filter.startDate ?: "2026-10-13",
                endDate = filter.endDate ?: "2026-10-19",
                timezone = "Asia/Jakarta",
                summary = SalesPeriodMetrics(
                    transactionCount = 15L,
                    grossSales = 5000000L,
                    discounts = 200000L,
                    netSales = 4800000L,
                    totalBilled = 4800000L,
                    cogs = 3600000L,
                    grossProfit = 1200000L,
                ),
                daily = (0 until 7).map { index ->
                    DailySalesMetrics(
                        date = "2026-10-1$index",
                        metrics = SalesPeriodMetrics(
                            transactionCount = 10L,
                            netSales = 1500000L,
                            totalBilled = 1500000L,
                        ),
                    )
                },
                byPaymentMethod = emptyList(),
                byCashier = emptyList(),
                topProducts = listOf(
                    TopProductReportItem(
                        productId = "prod-1",
                        sku = "SMN-50",
                        productName = "Semen Tiga Roda 50kg",
                        categoryName = "Semen",
                        baseUnitSymbol = "zak",
                        quantitySold = BigDecimal("50"),
                        sales = 3250000L,
                        cogs = 2800000L,
                        grossProfit = 450000L,
                    )
                ),
                byCategory = emptyList(),
            )
        )

    override suspend fun getCashSessionsReport(filter: CashSessionReportFilter) =
        RepositoryResult.Success(
            CashSessionReport(
                startDate = filter.startDate ?: "",
                endDate = filter.endDate ?: "",
                timezone = "Asia/Jakarta",
                summary = CashSessionReportSummary(),
                byCashierTerminal = emptyList(),
                sessions = emptyList(),
            )
        )

    override suspend fun getStockValuationReport(
        outletId: String?,
        categoryId: String?,
        search: String?,
        includeZero: Boolean,
    ) = RepositoryResult.Success(
        StockValuationReport(
            outletId = outletId ?: "outlet-1",
            outletName = "Toko Demo",
            totalSkuCount = 0L,
            totalQuantity = BigDecimal.ZERO,
            totalValuation = 0L,
            items = emptyList(),
        )
    )

    override suspend fun getReceivablesAgingReport(asOfDate: String?, customerId: String?) =
        RepositoryResult.Error(code = "UNUSED", message = "unused")

    override suspend fun getPayablesAgingReport(asOfDate: String?, supplierId: String?) =
        RepositoryResult.Error(code = "UNUSED", message = "unused")

    override suspend fun listOutlets(): RepositoryResult<List<ReportFilterOption>> =
        RepositoryResult.Success(emptyList())

    override suspend fun listCashiers(): RepositoryResult<List<ReportFilterOption>> =
        RepositoryResult.Success(emptyList())

    override suspend fun listTerminals(): RepositoryResult<List<ReportFilterOption>> =
        RepositoryResult.Success(emptyList())
}

private class FakeDashboardCashReconciliationRepository : CashReconciliationRepository {
    override suspend fun getActiveSession(): RepositoryResult<CashSession?> = RepositoryResult.Success(
        CashSession(
            id = "session-1",
            userId = "user-1",
            userName = "Budi Kasir",
            openingCash = BigDecimal("200000"),
            closingCash = null,
            systemCash = null,
            difference = null,
            totalExpenses = BigDecimal.ZERO,
            notes = null,
            status = "OPEN",
            openedAt = "2026-10-19T08:00:00Z",
            closedAt = null
        )
    )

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
        endDate: String?
    ): RepositoryResult<CashTransactionPage> = RepositoryResult.Success(
        CashTransactionPage(
            data = listOf(
                CashTransaction(
                    id = "trx-1",
                    receiptId = "TRX-001",
                    sessionId = "session-1",
                    customerId = "cust-1",
                    customerName = "Pak Slamet",
                    cashierName = "Budi Kasir",
                    paymentMethods = listOf("TUNAI"),
                    type = "SALE",
                    status = "Lunas",
                    total = BigDecimal("150000"),
                    paidAmount = BigDecimal("150000"),
                    createdAt = "2026-10-19T09:30:00Z"
                )
            ),
            total = 1,
            page = 1,
            limit = 5,
            totalPages = 1
        )
    )

    override suspend fun getSessions(page: Int, limit: Int, status: String?, startDate: String?, endDate: String?): RepositoryResult<CashSessionPage> = error("Not used")
    override suspend fun getSessionById(id: String): RepositoryResult<CashSession> = error("Not used")
    override suspend fun openSession(startingCash: BigDecimal): RepositoryResult<CashSession> = error("Not used")
    override suspend fun closeSession(endingCashPhysical: BigDecimal, notes: String?): RepositoryResult<CashSession> = error("Not used")
    override suspend fun forceCloseSession(sessionId: String, endingCashPhysical: BigDecimal, notes: String?): RepositoryResult<CashSession> = error("Not used")
    override suspend fun getTransactionById(id: String): RepositoryResult<CashTransactionDetail> = error("Not used")
    override suspend fun voidTransaction(id: String, reason: String, idempotencyKey: String, managerApprovalId: String?): RepositoryResult<TransactionVoidResult> = error("Not used")
    override suspend fun refundTransaction(id: String, reason: String, disposition: id.dagara.app.data.model.RefundDisposition, idempotencyKey: String, managerApprovalId: String?): RepositoryResult<TransactionRefundResult> = error("Not used")
    override suspend fun addExpense(amount: BigDecimal, description: String): RepositoryResult<CashExpense> = error("Not used")
    override suspend fun getExpenses(sessionId: String): RepositoryResult<List<CashExpense>> = error("Not used")
    override suspend fun getExpenseHistory(page: Int, limit: Int, sessionId: String?, startDate: String?, endDate: String?): RepositoryResult<CashExpensePage> = error("Not used")
    override suspend fun payTransactionDebt(transactionId: String, amount: BigDecimal, method: String, idempotencyKey: String?): RepositoryResult<CashTransactionDetail> = error("Not used")
}
