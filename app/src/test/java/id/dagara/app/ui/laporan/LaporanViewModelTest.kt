package id.dagara.app.ui.laporan

import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.v1.AgingReport
import id.dagara.app.data.repository.v1.CashSessionReport
import id.dagara.app.data.repository.v1.CashSessionReportFilter
import id.dagara.app.data.repository.v1.DashboardReport
import id.dagara.app.data.repository.v1.ReportsRepository
import id.dagara.app.data.repository.v1.SalesReport
import id.dagara.app.data.repository.v1.SalesReportFilter
import id.dagara.app.data.repository.v1.StockValuationReport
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LaporanViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val fixedToday = LocalDate.of(2026, 12, 19)

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun init_loadsCurrentAndPreviousSalesReport() = runTest {
        val fake = FakeReportsRepository()
        val vm = LaporanViewModel(fake, todayProvider = { fixedToday })
        advanceUntilIdle()

        assertEquals(2, fake.salesCalls.size)
        assertEquals("2026-12-01", fake.salesCalls[0].startDate)
        assertEquals("2026-12-19", fake.salesCalls[0].endDate)
        assertEquals(LAPORAN_TOP_PRODUCTS_LIMIT, fake.salesCalls[0].topProductsLimit)
        assertEquals("2026-11-01", fake.salesCalls[1].startDate)
        assertEquals("2026-11-19", fake.salesCalls[1].endDate)
        assertNotNull(vm.uiState.value.salesReport)
        assertNotNull(vm.uiState.value.prevSalesReport)
        assertFalse(vm.uiState.value.isLoadingSales)
    }

    @Test
    fun applyPeriod_duaBelasBulan_skipsPreviousComparisonCall() = runTest {
        val fake = FakeReportsRepository()
        val vm = LaporanViewModel(fake, todayProvider = { fixedToday })
        advanceUntilIdle()
        fake.salesCalls.clear()

        vm.applyPeriod(LaporanPeriodOption.DUA_BELAS_BULAN)
        advanceUntilIdle()

        assertEquals(1, fake.salesCalls.size)
        assertEquals(fixedToday.minusDays(364).toString(), fake.salesCalls[0].startDate)
        assertEquals(fixedToday.toString(), fake.salesCalls[0].endDate)
        assertNull(vm.uiState.value.prevSalesReport)
    }

    @Test
    fun selectTab_loadsShiftStockAndAgingLazily() = runTest {
        val fake = FakeReportsRepository()
        val vm = LaporanViewModel(fake, todayProvider = { fixedToday })
        advanceUntilIdle()

        vm.selectTab(LaporanTab.SHIFT)
        advanceUntilIdle()
        assertEquals(1, fake.shiftCalls)
        assertNotNull(vm.uiState.value.cashSessionReport)

        vm.selectTab(LaporanTab.STOK)
        advanceUntilIdle()
        assertEquals(1, fake.stockCalls.size)
        assertTrue(fake.stockCalls[0]) // includeZero = true

        vm.selectTab(LaporanTab.TAGIHAN)
        advanceUntilIdle()
        assertEquals(1, fake.recAgingCalls)
        assertEquals(1, fake.payAgingCalls)
    }

    @Test
    fun salesError_exposesErrorAndRetryRecovers() = runTest {
        val fake = FakeReportsRepository(failSales = true)
        val vm = LaporanViewModel(fake, todayProvider = { fixedToday })
        advanceUntilIdle()

        assertNull(vm.uiState.value.salesReport)
        assertEquals("Server bermasalah", vm.uiState.value.salesError)

        fake.failSales = false
        vm.refreshActiveTab()
        advanceUntilIdle()

        assertNotNull(vm.uiState.value.salesReport)
        assertNull(vm.uiState.value.salesError)
    }

    @Test
    fun toggles_updateStockQueryZeroAndExpandFlags() = runTest {
        val fake = FakeReportsRepository()
        val vm = LaporanViewModel(fake, todayProvider = { fixedToday })
        advanceUntilIdle()

        vm.setStockQuery("semen")
        vm.toggleShowZeroStock()
        vm.toggleExpandDaily()
        vm.toggleExpandProducts()
        vm.toggleExpandStock()

        val s = vm.uiState.value
        assertEquals("semen", s.stockQuery)
        assertTrue(s.showZeroStock)
        assertTrue(s.expandDaily)
        assertTrue(s.expandProducts)
        assertTrue(s.expandStock)
    }

    private class FakeReportsRepository(
        var failSales: Boolean = false,
    ) : ReportsRepository {
        val salesCalls = mutableListOf<SalesReportFilter>()
        var shiftCalls = 0
        val stockCalls = mutableListOf<Boolean>()
        var recAgingCalls = 0
        var payAgingCalls = 0

        override suspend fun getDashboardReport(outletId: String?): RepositoryResult<DashboardReport> =
            RepositoryResult.Success(DashboardReport())

        override suspend fun getSalesReport(filter: SalesReportFilter): RepositoryResult<SalesReport> {
            salesCalls.add(filter)
            if (failSales) return RepositoryResult.Error("SERVER_ERROR", "Server bermasalah")
            return RepositoryResult.Success(sampleLaporanSalesReport())
        }

        override suspend fun getCashSessionsReport(filter: CashSessionReportFilter): RepositoryResult<CashSessionReport> {
            shiftCalls++
            return RepositoryResult.Success(sampleLaporanCashSessionReport())
        }

        override suspend fun getStockValuationReport(
            outletId: String?,
            categoryId: String?,
            search: String?,
            includeZero: Boolean,
        ): RepositoryResult<StockValuationReport> {
            stockCalls.add(includeZero)
            return RepositoryResult.Success(sampleLaporanStockReport())
        }

        override suspend fun getReceivablesAgingReport(
            asOfDate: String?,
            customerId: String?,
        ): RepositoryResult<AgingReport> {
            recAgingCalls++
            return RepositoryResult.Success(sampleLaporanReceivablesAging())
        }

        override suspend fun getPayablesAgingReport(
            asOfDate: String?,
            supplierId: String?,
        ): RepositoryResult<AgingReport> {
            payAgingCalls++
            return RepositoryResult.Success(sampleLaporanPayablesAging())
        }
    }
}
