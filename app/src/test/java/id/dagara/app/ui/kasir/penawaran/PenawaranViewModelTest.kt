package id.dagara.app.ui.kasir.penawaran

import id.dagara.app.data.model.QuotationDetail
import id.dagara.app.data.model.QuotationPage
import id.dagara.app.data.model.QuotationStatus
import id.dagara.app.data.model.QuotationSummary
import id.dagara.app.data.repository.QuotationRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.keuangan.shared.KeuanganPeriodPreset
import id.dagara.app.ui.transaksi.barangmasuk.unusedProxy
import java.io.IOException
import java.math.BigDecimal
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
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
class PenawaranViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val server = FakeQuotationServer()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.open() = PenawaranViewModel(server, today = { LocalDate.of(2026, 12, 27) }).also {
        it.onResume()
        advanceUntilIdle()
    }

    private val PenawaranViewModel.ids get() = state.value.list.items.map { it.id }

    @Test fun `semua halaman tersambung tanpa ganda`() = runTest(dispatcher) {
        server.rows = (1..120).map { quotationRow("$it") }
        val vm = open()
        assertEquals(50 to true, vm.ids.size to vm.state.value.list.hasMore)
        vm.loadMore()
        advanceUntilIdle()
        vm.loadMore()
        advanceUntilIdle()
        assertEquals(server.rows.map { it.id }, vm.ids)
        assertFalse(vm.state.value.list.hasMore)
    }

    @Test fun `halaman berikutnya yang gagal membiarkan yang sudah tampil dan bisa dicoba lagi`() = runTest(dispatcher) {
        server.rows = (1..80).map { quotationRow("$it") }
        val vm = open()
        server.failure = RepositoryResult.Exception(IOException("putus"))
        vm.loadMore()
        advanceUntilIdle()
        assertEquals(50, vm.ids.size)
        assertTrue(vm.state.value.list.error!!.startsWith("Tidak tersambung"))
        val asked = server.requests.size
        vm.loadMore()
        advanceUntilIdle()
        assertEquals("tidak diulang sendiri", asked, server.requests.size)
        server.failure = null
        vm.retry()
        advanceUntilIdle()
        assertEquals(80, vm.ids.size)
    }

    @Test fun `jawaban pencarian lama yang terlambat dibuang`() = runTest(dispatcher) {
        server.rows = listOf(quotationRow("1", name = "Budi"), quotationRow("2", name = "Sari"))
        val vm = open()
        val gate = CompletableDeferred<Unit>()
        server.held["Budi"] = gate
        vm.onQueryChanged("Budi")
        advanceUntilIdle()
        vm.onQueryChanged("Sari")
        advanceUntilIdle()
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(listOf("2"), vm.ids)
    }

    @Test fun `status, periode, dan kata cari dikirim ke server`() = runTest(dispatcher) {
        val vm = open()
        vm.onQueryChanged(" Budi ")
        vm.applyFilter(PenawaranFilter(status = PenawaranStatus.EXPIRED, period = KeuanganPeriodPreset.BULAN_INI))
        advanceUntilIdle()
        assertEquals(Request(1, 50, "EXPIRED", "Budi", "2026-12-01", "2026-12-27"), server.requests.last())
    }

    @Test fun `urutan nilai terbesar menghitung semua halaman`() = runTest(dispatcher) {
        server.rows = (1..150).map { quotationRow("$it", total = "$it") }
        val vm = open()
        vm.applyFilter(PenawaranFilter(sort = PenawaranSort.HIGHEST))
        advanceUntilIdle()
        assertEquals((150 downTo 1).map { "$it" }, vm.ids)
    }

    @Test fun `status memakai yang dihitung server, bukan jam HP`() {
        assertEquals(PenawaranStatus.EXPIRED, quotationRow("1", isExpired = true).effectiveStatus)
        assertEquals(PenawaranStatus.DRAFT, quotationRow("1").copy(validUntil = "2020-01-01").effectiveStatus)
    }

    @Test fun `dibagikan menandai draf sebagai terkirim, sekali saja`() = runTest(dispatcher) {
        server.rows = listOf(quotationRow("1"))
        val vm = open()
        vm.openDetail("1")
        advanceUntilIdle()
        vm.onShared()
        vm.onShared()
        advanceUntilIdle()
        vm.onShared()
        advanceUntilIdle()
        assertEquals(listOf("1" to QuotationStatus.SENT), server.changes)
        assertEquals(PenawaranStatus.SENT, vm.state.value.detail?.quotation?.effectiveStatus)
        assertEquals("barisnya ikut berubah", PenawaranStatus.SENT, vm.state.value.list.items.single().effectiveStatus)
    }

    @Test fun `draf yang kedaluwarsa tidak ditandai terkirim`() = runTest(dispatcher) {
        server.rows = listOf(quotationRow("1", isExpired = true))
        val vm = open()
        vm.openDetail("1")
        advanceUntilIdle()
        vm.onShared()
        advanceUntilIdle()
        assertTrue(server.changes.isEmpty())
    }

    @Test fun `dibatalkan setelah dikonfirmasi`() = runTest(dispatcher) {
        server.rows = listOf(quotationRow("1"))
        val vm = open()
        vm.openDetail("1")
        advanceUntilIdle()
        vm.askCancel(true)
        advanceUntilIdle()
        assertTrue(vm.state.value.detail!!.isConfirmingCancel && server.changes.isEmpty())
        vm.cancel()
        advanceUntilIdle()
        assertEquals(PenawaranStatus.CANCELLED, vm.state.value.detail?.quotation?.effectiveStatus)
        assertEquals("Penawaran RAB-1 dibatalkan.", vm.state.value.message?.text)
    }

    @Test fun `status yang sudah berubah di tempat lain memuat yang terbaru`() = runTest(dispatcher) {
        server.rows = listOf(quotationRow("1"))
        val vm = open()
        vm.openDetail("1")
        advanceUntilIdle()
        server.rows = listOf(quotationRow("1").copy(status = QuotationStatus.CONVERTED))
        server.changeFailure = RepositoryResult.Error("QUOTATION_INVALID_STATUS_TRANSITION", "x", httpStatus = 409)
        vm.cancel()
        advanceUntilIdle()
        assertEquals(PenawaranStatus.CONVERTED, vm.state.value.detail?.quotation?.effectiveStatus)
        assertTrue(vm.state.value.message!!.text.startsWith("Penawaran ini sudah berubah"))
    }

    @Test fun `jawaban pembatalan yang hilang diperiksa ke server, tidak dikirim ulang`() = runTest(dispatcher) {
        server.rows = listOf(quotationRow("1"))
        val vm = open()
        vm.openDetail("1")
        advanceUntilIdle()
        server.rows = listOf(quotationRow("1").copy(status = QuotationStatus.CANCELLED))
        server.changeFailure = RepositoryResult.Exception(IOException("putus"))
        vm.cancel()
        advanceUntilIdle()
        assertEquals(1, server.changes.size)
        assertEquals(PenawaranStatus.CANCELLED, vm.state.value.detail?.quotation?.effectiveStatus)
    }

    @Test fun `penawaran yang sudah tidak ada menutup rinciannya dan memuat ulang daftar`() = runTest(dispatcher) {
        server.rows = listOf(quotationRow("1"))
        val vm = open()
        server.rows = emptyList()
        vm.openDetail("1")
        advanceUntilIdle()
        assertNull(vm.state.value.detail)
        assertTrue(vm.ids.isEmpty())
        assertEquals("Penawaran ini sudah tidak ada.", vm.state.value.message?.text)
    }

    @Test fun `menyegarkan mempertahankan semua halaman yang sudah dibuka`() = runTest(dispatcher) {
        server.rows = (1..120).map { quotationRow("$it") }
        val vm = open()
        vm.loadMore()
        advanceUntilIdle()
        vm.onResume()
        advanceUntilIdle()
        assertEquals(100, vm.ids.size)
    }
}

internal data class Request(val page: Int, val limit: Int, val status: String?, val search: String?, val start: String?, val end: String?)

internal fun quotationRow(id: String, name: String? = "Bu Sari", total: String = "10000", isExpired: Boolean = false) = QuotationSummary(
    id = id, quotationNumber = "RAB-$id", userId = "k", customerName = name, status = QuotationStatus.DRAFT, total = BigDecimal(total),
    itemCount = 0, createdAt = "2026-12-20T09:00:00+07:00", isExpired = isExpired,
)

/** Menyaring dan membagi halaman seperti server. */
internal class FakeQuotationServer : QuotationRepository by unusedProxy<QuotationRepository>() {
    var rows: List<QuotationSummary> = emptyList()
    val requests = mutableListOf<Request>()
    val changes = mutableListOf<Pair<String, QuotationStatus>>()
    val held = mutableMapOf<String, CompletableDeferred<Unit>>()
    var failure: RepositoryResult<QuotationPage>? = null
    var changeFailure: RepositoryResult<QuotationDetail>? = null

    override suspend fun getQuotations(page: Int, limit: Int, status: String?, search: String?, startDate: String?, endDate: String?): RepositoryResult<QuotationPage> {
        requests += Request(page, limit, status, search, startDate, endDate)
        held[search]?.await()
        failure?.let { return it }
        val matching = rows.filter { search == null || it.customerName.orEmpty().contains(search, ignoreCase = true) }
        val pages = ((matching.size + limit - 1) / limit).coerceAtLeast(1)
        return RepositoryResult.Success(QuotationPage(matching.drop((page - 1) * limit).take(limit), matching.size.toLong(), page, limit, pages))
    }

    override suspend fun getQuotationById(id: String): RepositoryResult<QuotationDetail> =
        rows.firstOrNull { it.id == id }?.let { RepositoryResult.Success(it.toDetail()) } ?: RepositoryResult.Error("QUOTATION_NOT_FOUND", "x", httpStatus = 404)

    override suspend fun updateQuotationStatus(id: String, status: QuotationStatus, convertedTransactionId: String?): RepositoryResult<QuotationDetail> {
        changes += id to status
        changeFailure?.let { return it }
        rows = rows.map { if (it.id == id) it.copy(status = status) else it }
        return getQuotationById(id)
    }

    private fun QuotationSummary.toDetail() = QuotationDetail(
        id = id, quotationNumber = quotationNumber, userId = userId, customerName = customerName, status = status, validUntil = "2027-01-03",
        grossSubtotal = total, itemDiscountTotal = BigDecimal.ZERO, totalDiscountAmount = BigDecimal.ZERO, total = total,
        createdAt = createdAt, updatedAt = createdAt, items = emptyList(), isExpired = isExpired,
    )
}
