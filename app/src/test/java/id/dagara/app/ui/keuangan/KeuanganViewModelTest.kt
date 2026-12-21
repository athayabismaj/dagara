package id.dagara.app.ui.keuangan

import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.CashSessionPage
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.v1.DashboardDebtSummary
import id.dagara.app.data.repository.v1.DashboardReport
import id.dagara.app.data.repository.v1.ReportsRepository
import id.dagara.app.data.repository.v1.SalesPeriodMetrics
import java.lang.reflect.Proxy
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class KeuanganViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun sumsAllOpenShiftsAndUsesServerDashboardTotals() = runTest {
        val openShifts = listOf(
            session("s1", "OPEN", expectedCash = 312_000L),
            session("s2", "OPEN", expectedCash = 176_500L),
        )
        val reportsRepo = fakeReportsRepository(
            receivables = DashboardDebtSummary(outstandingAmount = 19_164_971L, outstandingCount = 45, overdueAmount = 12_000_000L, overdueCount = 24),
            payables = DashboardDebtSummary(outstandingAmount = 68_806_800L, outstandingCount = 3, overdueAmount = 68_806_800L, overdueCount = 3),
        )
        val cashRepo = fakeCashRepo(open = openShifts, closed = emptyList())

        val vm = KeuanganViewModel(reportsRepo, cashRepo)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals(2, state.openShiftCount)
        assertEquals(488_500L, state.openCashTotal)
        assertEquals(19_164_971L, state.receivablesOutstanding)
        assertEquals(24L, state.receivablesOverdueCount)
        assertEquals(68_806_800L, state.payablesOutstanding)
        assertEquals(3L, state.payablesOverdueCount)
    }

    @Test
    fun whenAllShiftsClosedPicksLatestClosedAtFromFirstPage() = runTest {
        val closedShifts = listOf(
            // openedAt lebih baru tapi closedAt lebih awal
            session("s-newer-open", "CLOSED", expectedCash = 100_000L, closingCash = 100_000L, openedAt = "2026-12-10T10:00:00+07:00", closedAt = "2026-12-10T15:00:00+07:00"),
            // openedAt lebih awal tapi closedAt PALING akhir
            session("s-latest-close", "CLOSED", expectedCash = 418_500L, closingCash = 418_500L, openedAt = "2026-12-10T07:00:00+07:00", closedAt = "2026-12-10T18:00:00+07:00"),
        )
        val reportsRepo = fakeReportsRepository(DashboardDebtSummary(), DashboardDebtSummary())
        val cashRepo = fakeCashRepo(open = emptyList(), closed = closedShifts)

        val vm = KeuanganViewModel(reportsRepo, cashRepo)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals(0, state.openShiftCount)
        assertTrue(state.hasAnyClosedShift)
        assertEquals(418_500L, state.lastClosedDeposit)
    }

    private fun session(
        id: String,
        status: String,
        expectedCash: Long,
        closingCash: Long? = null,
        openedAt: String = "2026-12-19T07:00:00+07:00",
        closedAt: String? = null,
    ) = CashSession(
        id = id,
        userId = "u1",
        userName = "Rina",
        openedAt = openedAt,
        closedAt = closedAt,
        openingCash = BigDecimal(200_000),
        closingCash = closingCash?.let(BigDecimal::valueOf),
        systemCash = BigDecimal.valueOf(expectedCash),
        difference = null,
        totalExpenses = BigDecimal.ZERO,
        notes = null,
        status = status,
    )

    private fun fakeReportsRepository(
        receivables: DashboardDebtSummary,
        payables: DashboardDebtSummary,
    ): ReportsRepository = Proxy.newProxyInstance(
        ReportsRepository::class.java.classLoader,
        arrayOf(ReportsRepository::class.java),
    ) { _, method, _ ->
        when (method.name) {
            "getDashboardReport" -> RepositoryResult.Success(
                DashboardReport(
                    businessDate = "2026-12-19",
                    timezone = "Asia/Jakarta",
                    today = SalesPeriodMetrics(),
                    thisMonth = SalesPeriodMetrics(),
                    receivables = receivables,
                    payables = payables,
                    lowStockProductCount = 0L,
                    openCashSessionCount = 2L,
                    pendingSyncReviewCount = 0L,
                )
            )
            else -> throw UnsupportedOperationException(method.name)
        }
    } as ReportsRepository

    private fun fakeCashRepo(
        open: List<CashSession>,
        closed: List<CashSession>,
    ): CashReconciliationRepository = Proxy.newProxyInstance(
        CashReconciliationRepository::class.java.classLoader,
        arrayOf(CashReconciliationRepository::class.java),
    ) { _, method, args ->
        when (method.name) {
            "getSessions" -> {
                val status = args?.getOrNull(2) as? String
                val list = if (status.equals("OPEN", ignoreCase = true)) open else closed
                RepositoryResult.Success(CashSessionPage(list, list.size.toLong(), 1, 100, 1))
            }
            else -> throw UnsupportedOperationException(method.name)
        }
    } as CashReconciliationRepository
}
