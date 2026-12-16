package id.dagara.app.ui.dashboard.owner

import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.v1.AgingReport
import id.dagara.app.data.repository.v1.CashSessionReport
import id.dagara.app.data.repository.v1.CashSessionReportFilter
import id.dagara.app.data.repository.v1.CashSessionReportSummary
import id.dagara.app.data.repository.v1.DailySalesMetrics
import id.dagara.app.data.repository.v1.DashboardDebtSummary
import id.dagara.app.data.repository.v1.DashboardReport
import id.dagara.app.data.repository.v1.PaymentMethodReportItem
import id.dagara.app.data.repository.v1.ReportFilterOption
import id.dagara.app.data.repository.v1.ReportsRepository
import id.dagara.app.data.repository.v1.SalesPeriodMetrics
import id.dagara.app.data.repository.v1.SalesReport
import id.dagara.app.data.repository.v1.SalesReportFilter
import id.dagara.app.data.repository.v1.StockValuationReport
import id.dagara.app.ui.dashboard.admin.AdminDashboardViewModel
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OwnerBerandaUnitTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun formatRupiahJutaFormatsMillionsUpToTwoDecimalsAndKeepsUnderMillionComplete() {
        assertEquals("Rp 214.600", formatRupiahJuta(214_600.0))
        assertEquals("Rp 999.999", formatRupiahJuta(999_999.0))
        assertEquals("Rp 1 juta", formatRupiahJuta(1_000_000.0))
        assertEquals("Rp 1,02 juta", formatRupiahJuta(1_020_000.0))
        assertEquals("Rp 1,29 juta", formatRupiahJuta(1_285_400.0))
        assertEquals("Rp 41,9 juta", formatRupiahJuta(41_902_000.0))
        assertEquals("Rp 45,28 juta", formatRupiahJuta(45_281_275.0))
        assertEquals("Rp 0", formatRupiahJuta(0.0))
    }

    @Test
    fun notificationsFingerprintReopensUnreadStateWhenValuesChange() {
        val dashboard1 = DashboardReport(
            businessDate = "2026-12-15",
            receivables = DashboardDebtSummary(overdueCount = 9L, overdueAmount = 3_280_000L),
            payables = DashboardDebtSummary(overdueCount = 2L, overdueAmount = 36_120_000L),
            lowStockProductCount = 6L,
            openCashSessionCount = 1L,
        )

        val initial = OwnerNotificationsBuilder.build(
            dashboard = dashboard1,
            isPrinterConfigured = false,
            role = "OWNER",
            readFingerprints = emptyMap(),
        )
        assertEquals(5, initial.size)
        assertTrue(initial.all { !it.isRead })

        // Simpan seluruh fingerprint sebagai terbaca
        val readMap = OwnerNotificationsBuilder.fingerprintMapForAll(initial)
        val afterMarkAll = OwnerNotificationsBuilder.build(
            dashboard = dashboard1,
            isPrinterConfigured = false,
            role = "OWNER",
            readFingerprints = readMap,
        )
        assertTrue(afterMarkAll.all { it.isRead })

        // Kondisi stok kritis berubah (6 -> 7) dan printer diatur -> stok kritis kembali belum dibaca
        val dashboard2 = dashboard1.copy(lowStockProductCount = 7L)
        val afterChange = OwnerNotificationsBuilder.build(
            dashboard = dashboard2,
            isPrinterConfigured = true,
            role = "OWNER",
            readFingerprints = readMap,
        )
        assertFalse(afterChange.any { it.id == OwnerNotificationsBuilder.ID_PRINTER_UNCONFIGURED })
        val stockItem = afterChange.first { it.id == OwnerNotificationsBuilder.ID_STOCK_CRITICAL }
        val recvItem = afterChange.first { it.id == OwnerNotificationsBuilder.ID_RECEIVABLE_OVERDUE }
        assertFalse(stockItem.isRead)
        assertTrue(recvItem.isRead)
    }

    @Test
    fun notificationsAndSettingsAndAddActionsRespectCapabilities() {
        val dashboard = DashboardReport(
            receivables = DashboardDebtSummary(overdueCount = 3L, overdueAmount = 500_000L),
            payables = DashboardDebtSummary(overdueCount = 1L, overdueAmount = 800_000L),
            lowStockProductCount = 4L,
            openCashSessionCount = 1L,
        )
        // Role tanpa hak akses backoffice tidak melihat menu operasional/kasir/aplikasi sensitif
        val noPermNotifs = OwnerNotificationsBuilder.build(
            dashboard = dashboard,
            isPrinterConfigured = false,
            role = "UNKNOWN",
            readFingerprints = emptyMap(),
        )
        assertTrue(noPermNotifs.isEmpty())

        val ownerSettings = buildOwnerSettingsSections(sampleOwnerSettingsUiState(showDevServerOption = false))
        assertEquals(listOf("Operasional", "Akun", "Aplikasi"), ownerSettings.map { it.title })
        assertEquals(7, ownerSettings[0].items.size)
        assertEquals(4, ownerSettings[1].items.size)
        assertEquals(4, ownerSettings[2].items.size) // Server dev disembunyikan saat non-debug

        val ownerWithDev = buildOwnerSettingsSections(sampleOwnerSettingsUiState(showDevServerOption = true))
        assertEquals(5, ownerWithDev[2].items.size)

        val ownerAddActions = buildOwnerAddActions("OWNER")
        assertEquals(5, ownerAddActions.size)
        assertTrue(buildOwnerAddActions("UNKNOWN").isEmpty())
    }

    @Test
    fun periodSelectionComparisonsAndCashInFollowContractRules() = runTest {
        val repo = PeriodTestReportsRepository()
        val vm = AdminDashboardViewModel(
            reportsRepository = repo,
            cashReconciliationRepository = null,
            includeFinancialSummary = true,
        )
        advanceUntilIdle()

        // Hari: metrik utama dari dashboard.today, perbandingan dari kemarin, open session cash in dari totalCashSales + totalCashInReceivable
        val hariUi = vm.uiState.value.toDashboardUiState("Hendra", balanceHidden = false, synced = true)
        assertEquals(Period.HARI, hariUi.period)
        assertEquals(1_285_400.0, hariUi.netSales, 0.1)
        assertNull(hariUi.cashIn) // Tidak memakai totalBilled; tampil "—" di UI
        assertEquals(1_020_000.0, hariUi.openSessionsCashIn ?: 0.0, 0.1)
        // Kemarin 1.000.000 -> hari ini 1.285.400 -> +28.54%
        assertEquals(28.54, hariUi.deltaPercent ?: 0.0, 0.1)
        // Chart selalu 5 hari terakhir sesuai beranda-dagara.html
        assertEquals(5, hariUi.chart.size)
        assertTrue(hariUi.chart.last().isToday)

        // Minggu: Senin minggu ini (14 Des) s.d. hari ini (Selasa 15 Des) vs Senin–Selasa minggu lalu
        vm.setPeriod(7)
        advanceUntilIdle()
        val mingguUi = vm.uiState.value.toDashboardUiState("Hendra", balanceHidden = false, synced = true)
        assertEquals(Period.MINGGU, mingguUi.period)
        assertEquals(14_000_000.0, mingguUi.netSales, 0.1)
        assertEquals(40.0, mingguUi.deltaPercent ?: 0.0, 0.1) // 14jt vs 10jt
        assertNull(mingguUi.cashIn)

        // Bulan: 1–15 Des vs 1–15 Nov; angka sama dengan kartu "Penjualan bulan ini" (dashboard.thisMonth)
        vm.setPeriod(30)
        advanceUntilIdle()
        val bulanUi = vm.uiState.value.toDashboardUiState("Hendra", balanceHidden = false, synced = true)
        assertEquals(Period.BULAN, bulanUi.period)
        assertEquals(45_281_275.0, bulanUi.netSales, 0.1)
        assertEquals(71L, bulanUi.transactionCount)
        assertEquals(25.0, bulanUi.deltaPercent ?: 0.0, 0.1) // 45.281.275 vs 36.225.020
        assertNull(bulanUi.cashIn)
    }
}

private class PeriodTestReportsRepository : ReportsRepository {
    override suspend fun getDashboardReport(outletId: String?) = RepositoryResult.Success(
        DashboardReport(
            businessDate = "2026-12-15",
            timezone = "Asia/Jakarta",
            today = SalesPeriodMetrics(
                transactionCount = 9L,
                totalBilled = 2_000_000L, // mencakup penjualan kredit; tidak boleh jadi Kas masuk!
                netSales = 1_285_400L,
                grossProfit = 214_600L,
            ),
            thisMonth = SalesPeriodMetrics(transactionCount = 71L, netSales = 45_281_275L, grossProfit = 7_514_975L),
            receivables = DashboardDebtSummary(outstandingAmount = 19_160_000L, outstandingCount = 44L),
            payables = DashboardDebtSummary(outstandingAmount = 42_000_000L, outstandingCount = 3L),
            lowStockProductCount = 6L,
            openCashSessionCount = 1L,
        )
    )

    override suspend fun getSalesReport(filter: SalesReportFilter): RepositoryResult<SalesReport> {
        val start = filter.startDate.orEmpty()
        val end = filter.endDate.orEmpty()
        val summary = when {
            start == "2026-12-14" && end == "2026-12-15" -> SalesPeriodMetrics(
                transactionCount = 28L,
                netSales = 14_000_000L,
                grossProfit = 2_300_000L,
                totalBilled = 15_000_000L,
            )
            start == "2026-12-07" && end == "2026-12-08" -> SalesPeriodMetrics(netSales = 10_000_000L)
            start == "2026-12-01" && end == "2026-12-15" -> SalesPeriodMetrics(
                transactionCount = 70L,
                netSales = 45_000_000L,
                grossProfit = 7_500_000L,
            )
            start == "2026-11-01" && end == "2026-11-15" -> SalesPeriodMetrics(netSales = 36_225_020L)
            else -> SalesPeriodMetrics(transactionCount = 50L, netSales = 40_000_000L)
        }
        val daily = listOf(
            "2026-12-09" to 1_500_000L,
            "2026-12-10" to 1_900_000L,
            "2026-12-11" to 2_710_000L,
            "2026-12-12" to 2_550_000L,
            "2026-12-13" to 2_390_000L,
            "2026-12-14" to 1_000_000L,
            "2026-12-15" to 1_285_400L,
        ).map { (d, rev) -> DailySalesMetrics(date = d, metrics = SalesPeriodMetrics(netSales = rev)) }

        return RepositoryResult.Success(
            SalesReport(
                startDate = start,
                endDate = end,
                timezone = "Asia/Jakarta",
                summary = summary,
                daily = daily,
                byPaymentMethod = listOf(PaymentMethodReportItem("CASH", 5L, 900_000L)),
                byCashier = emptyList(),
                topProducts = emptyList(),
                byCategory = emptyList(),
            )
        )
    }

    override suspend fun getCashSessionsReport(filter: CashSessionReportFilter) =
        RepositoryResult.Success(
            CashSessionReport(
                startDate = "2026-12-15",
                endDate = "2026-12-15",
                timezone = "Asia/Jakarta",
                summary = CashSessionReportSummary(
                    sessionCount = 1L,
                    openCount = 1L,
                    closedCount = 0L,
                    totalCashSales = 820_000L,
                    totalCashInReceivable = 200_000L,
                ),
                byCashierTerminal = emptyList(),
                sessions = emptyList(),
            )
        )

    override suspend fun getStockValuationReport(outletId: String?, categoryId: String?, search: String?, includeZero: Boolean) =
        RepositoryResult.Success(StockValuationReport("", "", 0L, BigDecimal.ZERO, 0L, emptyList()))

    override suspend fun getReceivablesAgingReport(asOfDate: String?, customerId: String?) =
        RepositoryResult.Error("UNUSED", "unused")

    override suspend fun getPayablesAgingReport(asOfDate: String?, supplierId: String?) =
        RepositoryResult.Error("UNUSED", "unused")
}
