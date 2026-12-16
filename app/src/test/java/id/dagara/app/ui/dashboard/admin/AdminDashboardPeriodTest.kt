package id.dagara.app.ui.dashboard.admin

import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.v1.AgingReport
import id.dagara.app.data.repository.v1.CashSessionReport
import id.dagara.app.data.repository.v1.CashSessionReportFilter
import id.dagara.app.data.repository.v1.CashSessionReportSummary
import id.dagara.app.data.repository.v1.DailySalesMetrics
import id.dagara.app.data.repository.v1.DashboardReport
import id.dagara.app.data.repository.v1.ReportFilterOption
import id.dagara.app.data.repository.v1.ReportsRepository
import id.dagara.app.data.repository.v1.SalesPeriodMetrics
import id.dagara.app.data.repository.v1.SalesReport
import id.dagara.app.data.repository.v1.SalesReportFilter
import id.dagara.app.data.repository.v1.StockValuationReport
import id.dagara.app.ui.dashboard.owner.Period
import id.dagara.app.ui.dashboard.owner.toDashboardUiState
import java.io.IOException
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AdminDashboardPeriodTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel(repo: ReportsRepository, clock: Clock = Clock.systemUTC()) = AdminDashboardViewModel(
        reportsRepository = repo,
        cashReconciliationRepository = null,
        includeFinancialSummary = true,
        clock = clock,
    )

    private fun AdminDashboardUiState.ui() = toDashboardUiState("Hendra", balanceHidden = false, synced = true)

    private fun utcMillis(iso: String): Long =
        LocalDate.parse(iso).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    // ── Rentang yang dikirim per periode ────────────────────────────────────

    @Test
    fun dayUsesDashboardTodayAndComparesWithYesterdayFromSevenDaySeries() = runTest {
        val repo = PeriodScriptedReportsRepository(businessDate = "2026-12-16")
        val vm = viewModel(repo)
        advanceUntilIdle()

        assertEquals(listOf("2026-12-10..2026-12-16"), repo.salesRanges())
        val ui = vm.uiState.value.ui()
        assertEquals(Period.HARI, ui.period)
        assertEquals(TODAY_NET.toDouble(), ui.netSales, 0.1)
        // kemarin (15 Des) = 1.000.000 -> 1.285.400 = +28,54%
        assertEquals(28.54, ui.deltaPercent ?: 0.0, 0.01)
        assertFalse(ui.deltaUnavailable)
        assertEquals(5, ui.chart.size)
    }

    @Test
    fun weekSendsMondayToTodayAndSameSpanLastWeekWithSeparateTrend() = runTest {
        val repo = PeriodScriptedReportsRepository(businessDate = "2026-12-16") // Rabu
        val vm = viewModel(repo)
        advanceUntilIdle()
        repo.salesCalls.clear()

        vm.setPeriod(7)
        advanceUntilIdle()

        assertEquals(
            setOf("2026-12-14..2026-12-16", "2026-12-07..2026-12-09", "2026-12-10..2026-12-16"),
            repo.salesRanges().toSet(),
        )
        val ui = vm.uiState.value.ui()
        assertEquals(Period.MINGGU, ui.period)
        assertEquals(3_000_000.0, ui.netSales, 0.1)
        assertEquals(50.0, ui.deltaPercent ?: 0.0, 0.01) // 3jt vs 2jt
        // Grafik tetap 5 hari terakhir dari seri 7 hari, bukan hanya Senin–Rabu
        assertEquals(listOf("12 Des", "13 Des", "14 Des", "15 Des", "16 Des"), ui.chart.map { it.dateLabel })
    }

    @Test
    fun weekOnMondayIsSingleDayComparedWithLastMonday() = runTest {
        val repo = PeriodScriptedReportsRepository(businessDate = "2026-12-14")
        val vm = viewModel(repo)
        advanceUntilIdle()
        repo.salesCalls.clear()

        vm.setPeriod(7)
        advanceUntilIdle()

        assertTrue("2026-12-14..2026-12-14" in repo.salesRanges())
        assertTrue("2026-12-07..2026-12-07" in repo.salesRanges())
        assertEquals(5, vm.uiState.value.ui().chart.size)
    }

    @Test
    fun monthEqualsSummaryThisMonthCardAndComparesWithSameDaysLastMonth() = runTest {
        val repo = PeriodScriptedReportsRepository(businessDate = "2026-12-16")
        val vm = viewModel(repo)
        advanceUntilIdle()
        repo.salesCalls.clear()

        vm.setPeriod(30)
        advanceUntilIdle()

        // 16 Des sudah mencakup 7 hari terakhir -> tidak perlu panggilan tren terpisah
        assertEquals(
            setOf("2026-12-01..2026-12-16", "2026-11-01..2026-11-16"),
            repo.salesRanges().toSet(),
        )
        val state = vm.uiState.value
        val ui = state.ui()
        assertEquals(Period.BULAN, ui.period)
        // HARUS sama dengan kartu "Penjualan bulan ini" (dashboard.thisMonth), bukan summary /reports/sales
        assertEquals(state.v1Dashboard!!.thisMonth.netSales.toDouble(), ui.netSales, 0.0)
        assertEquals(THIS_MONTH.transactionCount, ui.transactionCount)
        assertEquals(THIS_MONTH.grossProfit.toDouble(), ui.estimatedProfit, 0.0)
        assertEquals(25.0, ui.deltaPercent ?: 0.0, 0.01) // 45jt vs 36jt
        assertEquals(5, ui.chart.size)
    }

    @Test
    fun monthOnFirstDayAndMarch31AndLeapDayUseCalendarMonths() = runTest {
        val cases = mapOf(
            "2026-12-01" to setOf("2026-12-01..2026-12-01", "2026-11-01..2026-11-01", "2026-11-25..2026-12-01"),
            "2027-03-31" to setOf("2027-03-01..2027-03-31", "2027-02-01..2027-02-28"),
            "2028-02-29" to setOf("2028-02-01..2028-02-29", "2028-01-01..2028-01-29"),
            "2027-01-01" to setOf("2027-01-01..2027-01-01", "2026-12-01..2026-12-01", "2026-12-26..2027-01-01"),
        )
        cases.forEach { (businessDate, expected) ->
            val repo = PeriodScriptedReportsRepository(businessDate = businessDate)
            val vm = viewModel(repo)
            advanceUntilIdle()
            repo.salesCalls.clear()
            vm.setPeriod(30)
            advanceUntilIdle()
            assertEquals("Bulan pada $businessDate", expected, repo.salesRanges().toSet())
        }
    }

    @Test
    fun customRangeComparesWithEqualLengthRangeBeforeStart() = runTest {
        val repo = PeriodScriptedReportsRepository(businessDate = "2026-12-16")
        val vm = viewModel(repo)
        advanceUntilIdle()
        repo.salesCalls.clear()

        vm.setCustomRange(utcMillis("2026-12-10"), utcMillis("2026-12-05"))
        advanceUntilIdle()

        assertEquals(
            setOf("2026-12-05..2026-12-10", "2026-11-29..2026-12-04"),
            repo.salesRanges().toSet(),
        )
        assertEquals(Period.KUSTOM, vm.uiState.value.ui().period)
    }

    @Test
    fun periodsFollowBusinessDateEvenWhenDeviceZoneIsStillYesterday() = runTest {
        // HP (New York) masih 31 Mar 14.00; zona usaha (Jakarta) sudah 1 Apr
        val deviceClock = Clock.fixed(Instant.parse("2026-03-31T18:00:00Z"), ZoneId.of("America/New_York"))

        val fromServer = PeriodScriptedReportsRepository(businessDate = "2026-04-01")
        val vm1 = viewModel(fromServer, deviceClock)
        advanceUntilIdle()
        fromServer.salesCalls.clear()
        vm1.setPeriod(30)
        advanceUntilIdle()
        assertTrue("2026-04-01..2026-04-01" in fromServer.salesRanges())
        assertTrue("2026-03-01..2026-03-01" in fromServer.salesRanges())

        // businessDate kosong -> dihitung dari zona usaha, bukan zona HP
        val fallback = PeriodScriptedReportsRepository(businessDate = "", timezone = "Asia/Jakarta")
        val vm2 = viewModel(fallback, deviceClock)
        advanceUntilIdle()
        assertEquals(listOf("2026-03-26..2026-04-01"), fallback.salesRanges())
        fallback.salesCalls.clear()
        vm2.setPeriod(7) // 1 Apr 2026 = Rabu -> Senin 30 Mar
        advanceUntilIdle()
        assertTrue("2026-03-30..2026-04-01" in fallback.salesRanges())
        assertTrue("2026-03-23..2026-03-25" in fallback.salesRanges())
    }

    // ── Paralel ─────────────────────────────────────────────────────────────

    @Test
    fun periodCallsRunInParallel() = runTest {
        val repo = PeriodScriptedReportsRepository(businessDate = "2026-12-16")
        repo.salesDelayMs = 1_000L
        val vm = viewModel(repo)
        advanceUntilIdle()
        repo.maxInFlight = 0

        vm.setPeriod(7)
        runCurrent()
        // Ketiga panggilan (periode, pembanding, tren) sudah berjalan bersamaan sebelum ada yang selesai
        assertEquals(3, repo.inFlight)
        val startedAt = currentTime
        advanceUntilIdle()
        assertEquals(3, repo.maxInFlight)
        assertEquals(1_000L, currentTime - startedAt)
        assertEquals(3_000_000.0, vm.uiState.value.ui().netSales, 0.1)
    }

    // ── Ganti periode cepat ─────────────────────────────────────────────────

    @Test
    fun rapidPeriodSwitchCancelsPreviousLoadAndIgnoresStaleResponses() = runTest {
        val repo = PeriodScriptedReportsRepository(businessDate = "2026-12-16")
        val vm = viewModel(repo)
        advanceUntilIdle()

        // Panggilan Minggu lambat dan TIDAK bisa dibatalkan (mis. HTTP yang sudah terkirim)
        repo.nonCancellableDelayFor["2026-12-14..2026-12-16"] = 5_000L
        repo.nonCancellableDelayFor["2026-12-07..2026-12-09"] = 5_000L
        repo.nonCancellableDelayFor["2026-12-10..2026-12-16"] = 5_000L

        vm.setPeriod(7)
        runCurrent()
        assertEquals(7, vm.uiState.value.selectedPeriodDays)
        assertTrue(vm.uiState.value.isLoading)
        // Angka periode lama (Hari) tidak ditampilkan di bawah label Minggu
        assertTrue(vm.uiState.value.ui().netSalesUnavailable)

        vm.setPeriod(30)
        advanceTimeBy(100)
        runCurrent()
        val bulan = vm.uiState.value.ui()
        assertEquals(Period.BULAN, bulan.period)
        assertEquals(THIS_MONTH.netSales.toDouble(), bulan.netSales, 0.0)

        // Respons Minggu yang basi tiba belakangan dan tidak boleh menimpa Bulan
        advanceUntilIdle()
        val state = vm.uiState.value
        assertEquals(30, state.selectedPeriodDays)
        assertFalse(state.isLoading)
        assertEquals(BigDecimal.valueOf(THIS_MONTH.netSales), state.financialTotals?.netRevenue)
        assertEquals(36_000_000.0, state.previousPeriodNetRevenue ?: 0.0, 0.0)
        assertEquals("2026-12-01", state.v1SalesReport?.startDate)
        assertEquals(25.0, state.ui().deltaPercent ?: 0.0, 0.01)
    }

    @Test
    fun rapidSwitchToCustomDiscardsStaleDashboardResponse() = runTest {
        val repo = PeriodScriptedReportsRepository(businessDate = "2026-12-16")
        val vm = viewModel(repo)
        advanceUntilIdle()

        repo.dashboardNonCancellableDelayMs = 3_000L
        vm.setPeriod(7)
        runCurrent()
        repo.dashboardNonCancellableDelayMs = 0L
        repo.salesCalls.clear()
        vm.setCustomRange(utcMillis("2026-12-05"), utcMillis("2026-12-10"))
        advanceUntilIdle()

        // Load Minggu dibatalkan sebelum memanggil /reports/sales
        assertFalse(repo.salesRanges().any { it.startsWith("2026-12-14") })
        val ui = vm.uiState.value.ui()
        assertEquals(Period.KUSTOM, ui.period)
        assertEquals(6_000_000.0, ui.netSales, 0.1)
    }

    // ── Kegagalan sebagian ──────────────────────────────────────────────────

    @Test
    fun failedComparisonShowsDashWhileCardKeepsLoadedFigures() = runTest {
        val repo = PeriodScriptedReportsRepository(businessDate = "2026-12-16")
        repo.failRanges += "2026-12-07..2026-12-09"
        val vm = viewModel(repo)
        advanceUntilIdle()
        vm.setPeriod(7)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertTrue(state.previousPeriodUnavailable)
        val ui = state.ui()
        assertFalse(ui.netSalesUnavailable)
        assertEquals(3_000_000.0, ui.netSales, 0.1)
        assertEquals(30L, ui.transactionCount)
        assertNull(ui.deltaPercent)
        assertTrue(ui.deltaUnavailable)
        assertEquals(5, ui.chart.size)
    }

    @Test
    fun comparisonThrowingExceptionDoesNotCancelOtherCalls() = runTest {
        val repo = PeriodScriptedReportsRepository(businessDate = "2026-12-16")
        repo.throwRanges += "2026-11-01..2026-11-16"
        val vm = viewModel(repo)
        advanceUntilIdle()
        vm.setPeriod(30)
        advanceUntilIdle()

        val ui = vm.uiState.value.ui()
        assertEquals(THIS_MONTH.netSales.toDouble(), ui.netSales, 0.0)
        assertNull(ui.deltaPercent)
        assertTrue(ui.deltaUnavailable)
        assertNotNull(vm.uiState.value.v1SalesReport)
    }

    @Test
    fun failedTrendKeepsCardAndComparison() = runTest {
        val repo = PeriodScriptedReportsRepository(businessDate = "2026-12-16")
        repo.failRanges += "2026-12-10..2026-12-16"
        val vm = viewModel(repo)
        advanceUntilIdle()
        vm.setPeriod(7)
        advanceUntilIdle()

        val ui = vm.uiState.value.ui()
        assertEquals(3_000_000.0, ui.netSales, 0.1)
        assertEquals(50.0, ui.deltaPercent ?: 0.0, 0.01)
        assertFalse(ui.deltaUnavailable)
        assertTrue(ui.chart.isEmpty())
    }

    @Test
    fun failedWeekReportShowsDashInsteadOfAnotherPeriodsFigures() = runTest {
        val repo = PeriodScriptedReportsRepository(businessDate = "2026-12-16")
        repo.failRanges += "2026-12-14..2026-12-16"
        val vm = viewModel(repo)
        advanceUntilIdle()
        vm.setPeriod(7)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertNull(state.financialTotals)
        val ui = state.ui()
        assertTrue(ui.netSalesUnavailable)
        assertNull(ui.deltaPercent)
        assertTrue(ui.deltaUnavailable)
        assertEquals(5, ui.chart.size) // tren tetap tampil dari panggilan tren sendiri
    }

    @Test
    fun failedDayReportKeepsDashboardTodayButComparisonIsDash() = runTest {
        val repo = PeriodScriptedReportsRepository(businessDate = "2026-12-16")
        repo.failRanges += "2026-12-10..2026-12-16"
        val vm = viewModel(repo)
        advanceUntilIdle()

        val ui = vm.uiState.value.ui()
        assertFalse(ui.netSalesUnavailable)
        assertEquals(TODAY_NET.toDouble(), ui.netSales, 0.1)
        assertNull(ui.deltaPercent)
        assertTrue(ui.deltaUnavailable)
    }

    @Test
    fun zeroPreviousSalesHidesComparisonWithoutDash() = runTest {
        val repo = PeriodScriptedReportsRepository(businessDate = "2026-12-16")
        repo.summaryOverride["2026-12-07..2026-12-09"] = SalesPeriodMetrics()
        val vm = viewModel(repo)
        advanceUntilIdle()
        vm.setPeriod(7)
        advanceUntilIdle()

        val ui = vm.uiState.value.ui()
        assertNull(ui.deltaPercent)
        assertFalse(ui.deltaUnavailable)
    }

    private companion object {
        const val TODAY_NET = 1_285_400L
        val THIS_MONTH = SalesPeriodMetrics(transactionCount = 71L, netSales = 45_000_000L, grossProfit = 7_500_000L)
    }

    private class PeriodScriptedReportsRepository(
        private val businessDate: String,
        private val timezone: String = "Asia/Jakarta",
    ) : ReportsRepository {
        val salesCalls = mutableListOf<SalesReportFilter>()
        val failRanges = mutableSetOf<String>()
        val throwRanges = mutableSetOf<String>()
        val nonCancellableDelayFor = mutableMapOf<String, Long>()
        val summaryOverride = mutableMapOf<String, SalesPeriodMetrics>()
        var salesDelayMs = 0L
        var dashboardNonCancellableDelayMs = 0L
        var inFlight = 0
        var maxInFlight = 0

        fun salesRanges(): List<String> = salesCalls.map { "${it.startDate}..${it.endDate}" }

        override suspend fun getDashboardReport(outletId: String?): RepositoryResult<DashboardReport> {
            if (dashboardNonCancellableDelayMs > 0L) {
                val wait = dashboardNonCancellableDelayMs
                withContext(NonCancellable) { delay(wait) }
            }
            return RepositoryResult.Success(
                DashboardReport(
                    businessDate = businessDate,
                    timezone = timezone,
                    today = SalesPeriodMetrics(transactionCount = 9L, netSales = TODAY_NET, grossProfit = 214_600L),
                    thisMonth = THIS_MONTH,
                    openCashSessionCount = 0L,
                )
            )
        }

        override suspend fun getSalesReport(filter: SalesReportFilter): RepositoryResult<SalesReport> {
            val key = "${filter.startDate}..${filter.endDate}"
            salesCalls += filter
            inFlight++
            maxInFlight = maxOf(maxInFlight, inFlight)
            try {
                nonCancellableDelayFor[key]?.let { wait -> withContext(NonCancellable) { delay(wait) } }
                if (salesDelayMs > 0L) delay(salesDelayMs)
                if (key in throwRanges) throw IOException("timeout")
                if (key in failRanges) return RepositoryResult.Error(code = "HTTP_503", message = "HTTP 503")
                val start = LocalDate.parse(filter.startDate)
                val end = LocalDate.parse(filter.endDate)
                val daily = generateSequence(start) { it.plusDays(1) }
                    .takeWhile { !it.isAfter(end) }
                    .map { date ->
                        val net = if (date.toString() == "2026-12-15") 1_000_000L else 500_000L
                        DailySalesMetrics(date = date.toString(), metrics = SalesPeriodMetrics(netSales = net))
                    }
                    .toList()
                return RepositoryResult.Success(
                    SalesReport(
                        startDate = filter.startDate.orEmpty(),
                        endDate = filter.endDate.orEmpty(),
                        timezone = timezone,
                        summary = summaryOverride[key] ?: summaryFor(key),
                        daily = daily,
                        byPaymentMethod = emptyList(),
                        byCashier = emptyList(),
                        topProducts = emptyList(),
                        byCategory = emptyList(),
                    )
                )
            } finally {
                inFlight--
            }
        }

        private fun summaryFor(key: String): SalesPeriodMetrics = when (key) {
            // Minggu ini & minggu lalu (Rabu 16 Des 2026)
            "2026-12-14..2026-12-16" -> SalesPeriodMetrics(transactionCount = 30L, netSales = 3_000_000L, grossProfit = 600_000L)
            "2026-12-07..2026-12-09" -> SalesPeriodMetrics(netSales = 2_000_000L)
            // Bulan ini (/reports/sales sengaja beda dari thisMonth) & bulan lalu
            "2026-12-01..2026-12-16" -> SalesPeriodMetrics(transactionCount = 70L, netSales = 44_000_000L)
            "2026-11-01..2026-11-16" -> SalesPeriodMetrics(netSales = 36_000_000L)
            // Kustom 5–10 Des
            "2026-12-05..2026-12-10" -> SalesPeriodMetrics(transactionCount = 12L, netSales = 6_000_000L)
            else -> SalesPeriodMetrics(transactionCount = 1L, netSales = 999L)
        }

        override suspend fun getCashSessionsReport(filter: CashSessionReportFilter) =
            RepositoryResult.Success(
                CashSessionReport("", "", timezone, CashSessionReportSummary(), emptyList(), emptyList())
            )

        override suspend fun getStockValuationReport(
            outletId: String?,
            categoryId: String?,
            search: String?,
            includeZero: Boolean,
        ) = RepositoryResult.Success(StockValuationReport("", "", 0L, BigDecimal.ZERO, 0L, emptyList()))

        override suspend fun getReceivablesAgingReport(asOfDate: String?, customerId: String?): RepositoryResult<AgingReport> =
            RepositoryResult.Error("UNUSED", "unused")

        override suspend fun getPayablesAgingReport(asOfDate: String?, supplierId: String?): RepositoryResult<AgingReport> =
            RepositoryResult.Error("UNUSED", "unused")

        override suspend fun listOutlets(): RepositoryResult<List<ReportFilterOption>> = RepositoryResult.Success(emptyList())
        override suspend fun listCashiers(): RepositoryResult<List<ReportFilterOption>> = RepositoryResult.Success(emptyList())
        override suspend fun listTerminals(): RepositoryResult<List<ReportFilterOption>> = RepositoryResult.Success(emptyList())
    }
}
