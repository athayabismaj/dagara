package id.dagara.app.ui.piutang

import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.v1.AgingBuckets
import id.dagara.app.data.repository.v1.AgingReport
import id.dagara.app.data.repository.v1.ReportsRepository
import java.lang.reflect.Proxy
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Semua pelanggan berpiutang harus ada di daftar pemilik dan kasir, bukan hanya halaman pertama server. */
@OptIn(ExperimentalCoroutinesApi::class)
class PiutangListCompleteTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun open(server: ReceivableTestServer, isOwner: Boolean = true, reports: ReportsRepository? = null) = PiutangViewModel(
        receivableRepository = server.repository,
        reportsRepository = reports,
        capabilities = PiutangCapabilities(canManageReceivables = isOwner, canViewPaymentsTab = false),
        todayProvider = { LocalDate.of(2026, 12, 27) },
    )

    @Test
    fun everyCustomerIsListedOnceForOwnerAndCashier() = runTest(dispatcher) {
        for (count in listOf(0, 20, 21, 250)) {
            for (isOwner in listOf(true, false)) {
                val vm = open(ReceivableTestServer(count), isOwner)
                advanceUntilIdle()
                val ids = vm.uiState.value.customers.map { it.customerId }
                assertEquals("$count pelanggan, pemilik=$isOwner", (1..count).map { "cust-$it" }.toSet(), ids.toSet())
                assertEquals("tidak ada yang ganda", count, ids.size)
            }
        }
    }

    @Test
    fun customerCountAndTotalComeFromServer_notFromLoadedRows() = runTest(dispatcher) {
        val server = ReceivableTestServer(250)
        val vm = open(server, reports = agingReport(totalOutstanding = 99_000_000L, documentCount = 777L))
        advanceUntilIdle()
        val state = vm.uiState.value
        assertEquals(PiutangTagihanSummary(99_000_000L, 777L, 250L), state.tagihanSummary(state.customers))

        // Server belum menghitung total hasil filter: dijumlahkan dari daftar lengkap yang tampil.
        val filtered = state.copy(query = "Pelanggan 250")
        assertEquals(PiutangTagihanSummary(250_000L, 1L, 1L), filtered.tagihanSummary(visible(filtered)))
    }

    @Test
    fun withoutAgingReport_totalIsSummedFromTheCompleteList() = runTest(dispatcher) {
        val vm = open(ReceivableTestServer(250), reports = null)
        advanceUntilIdle()
        val state = vm.uiState.value
        assertEquals(PiutangTagihanSummary((1L..250L).sum() * 1_000L, 250L, 250L), state.tagihanSummary(state.customers))
    }

    @Test
    fun newDebtorArrivingBetweenPages_isNeitherDuplicatedNorSkipped() = runTest(dispatcher) {
        val server = ReceivableTestServer(250)
        var changed = false
        server.beforeSummaryPage = { page ->
            if (page == 2 && !changed) {
                changed = true
                // Masuk di urutan teratas, sehingga baris terakhir halaman 1 bergeser ke halaman 2.
                server.debtors += ReceivableTestServer.Debtor("cust-baru", "Baru", 9_000_000L, listOf("TRX-BARU"))
            }
        }
        val vm = open(server)
        advanceUntilIdle()
        val ids = vm.uiState.value.customers.map { it.customerId }
        assertEquals(251, ids.size)
        assertEquals(251, ids.toSet().size)
        assertEquals("urutan server", "cust-baru", ids.first())
    }

    @Test
    fun oneDebtorPaysAndAnotherArrivesBetweenPages_isDetectedEvenWhenTheCountIsUnchanged() = runTest(dispatcher) {
        val server = ReceivableTestServer(250)
        var changed = false
        server.beforeSummaryPage = { page ->
            if (page == 2 && !changed) {
                changed = true
                // Yang teratas lunas dan pelanggan baru masuk di urutan terbawah: satu baris tergeser ke halaman yang sudah dimuat.
                server.debtors = server.debtors.filterNot { it.id == "cust-250" } +
                    ReceivableTestServer.Debtor("cust-baru", "Baru", 1L, listOf("TRX-BARU"))
            }
        }
        val vm = open(server)
        advanceUntilIdle()
        assertEquals(server.debtors.map { it.id }.toSet(), vm.uiState.value.customers.map { it.customerId }.toSet())
    }

    @Test
    fun failedMiddlePage_isAnError_notAShorterList() = runTest(dispatcher) {
        val server = ReceivableTestServer(250).apply { failSummaryPage = 2 }
        val vm = open(server)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.customers.isEmpty())
        assertNotNull(vm.uiState.value.tagihanError)
    }

    @Test
    fun searchFindsCustomerBeyondFirstPage_byNameAndByNoteNumber() = runTest(dispatcher) {
        val server = ReceivableTestServer(250)
        val vm = open(server, isOwner = false)
        advanceUntilIdle()

        vm.updateQuery("pelanggan 003")
        advanceUntilIdle()
        assertEquals(listOf("cust-3"), visible(vm.uiState.value).map { it.customerId })

        vm.updateQuery(" TRX-01120007 ")
        advanceUntilIdle()
        assertEquals("nomor nota dicari server", listOf("cust-7"), visible(vm.uiState.value).map { it.customerId })
        assertTrue(server.requests.any { it.queryParameter("search") == "TRX-01120007" })

        // Hasil pencarian lama tidak terbawa ke kata kunci berikutnya.
        vm.updateQuery("tidak ada")
        advanceUntilIdle()
        assertTrue(visible(vm.uiState.value).isEmpty())
    }

    @Test
    fun typingSendsOneSearch_andFailedSearchKeepsLocalResults() = runTest(dispatcher) {
        val server = ReceivableTestServer(30)
        val vm = open(server)
        advanceUntilIdle()
        server.requests.clear()
        listOf("p", "pe", "pel", "pela", "pelanggan 03").forEach(vm::updateQuery)
        server.failNoteSearch = true
        advanceUntilIdle()
        assertEquals(setOf("pelanggan 03"), server.requests.mapNotNull { it.queryParameter("search") }.toSet())
        assertEquals(listOf("cust-30"), visible(vm.uiState.value).map { it.customerId })
    }

    private fun visible(state: PiutangUiState) =
        filterTagihanCustomers(state.customers, state.tagihanFilter, state.query, state.today, state.noteMatches)

    private fun agingReport(totalOutstanding: Long, documentCount: Long): ReportsRepository {
        val report = AgingReport(
            asOfDate = "2026-12-27",
            timezone = "Asia/Jakarta",
            totals = AgingBuckets(current = totalOutstanding, totalOutstanding = totalOutstanding, documentCount = documentCount),
            parties = emptyList(),
        )
        return Proxy.newProxyInstance(ReportsRepository::class.java.classLoader, arrayOf(ReportsRepository::class.java)) { _, method, _ ->
            if (method.name == "getReceivablesAgingReport") RepositoryResult.Success(report) else error("Unexpected ${method.name}")
        } as ReportsRepository
    }
}
