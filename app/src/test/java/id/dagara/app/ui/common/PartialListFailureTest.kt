package id.dagara.app.ui.common

import id.dagara.app.data.model.SupplierPayable
import id.dagara.app.data.model.SupplierPayablePage
import id.dagara.app.data.repository.PurchasingRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.hutang.FakeHutangPurchasingRepository
import id.dagara.app.ui.hutang.HutangBayarViewModel
import id.dagara.app.ui.hutang.HutangCapabilities
import id.dagara.app.ui.hutang.HutangDetailViewModel
import id.dagara.app.ui.piutang.PiutangBayarViewModel
import id.dagara.app.ui.piutang.PiutangDetailViewModel
import id.dagara.app.ui.piutang.PiutangViewModel
import id.dagara.app.ui.piutang.ReceivableTestServer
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Bila satu halaman nota gagal dimuat, sisa utang yang ditampilkan tidak boleh lebih kecil dari yang sebenarnya. */
@OptIn(ExperimentalCoroutinesApi::class)
class PartialListFailureTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun receivables() = ReceivableTestServer(0).apply {
        debtors = listOf(ReceivableTestServer.Debtor("cust-1", "Pak Budi", 1_000L, (1..130).map { "TRX-%03d".format(it) }))
        failReceivablesPage = 2
    }

    @Test
    fun receivableDetail_showsErrorThenEveryNote_andKeepsThemWhenRefreshFails() = runTest(dispatcher) {
        val server = receivables()
        val vm = PiutangDetailViewModel("cust-1", server.repository, todayProvider = { LocalDate.of(2026, 12, 27) })
        advanceUntilIdle()
        assertNotNull(vm.uiState.value.error)
        assertEquals(0L, vm.uiState.value.totalRemaining)

        server.failReceivablesPage = null
        vm.load()
        advanceUntilIdle()
        assertNull(vm.uiState.value.error)
        assertEquals(130_000L, vm.uiState.value.totalRemaining)

        server.failReceivablesPage = 2
        vm.load()
        advanceUntilIdle()
        assertEquals("data lama tetap utuh", 130_000L, vm.uiState.value.totalRemaining)
        assertNotNull(vm.uiState.value.feedbackMessage)
    }

    @Test
    fun receivablePayment_waitsForEveryNote() = runTest(dispatcher) {
        val server = receivables()
        val vm = PiutangBayarViewModel(customerId = "cust-1", receivableRepository = server.repository, todayProvider = { LocalDate.of(2026, 12, 27) })
        advanceUntilIdle()
        assertNotNull(vm.uiState.value.loadError)
        assertTrue(vm.uiState.value.invoices.isEmpty())

        server.failReceivablesPage = null
        vm.loadInvoices()
        advanceUntilIdle()
        assertNull(vm.uiState.value.loadError)
        assertEquals(130_000L, vm.uiState.value.enteredAmount)
    }

    @Test
    fun billMessage_isNotBuiltFromSomeNotes_andCanBeRetried() = runTest(dispatcher) {
        val server = receivables()
        val vm = PiutangViewModel(server.repository, null, todayProvider = { LocalDate.of(2026, 12, 27) })
        advanceUntilIdle()
        vm.loadQuickBillInvoices("cust-1")
        advanceUntilIdle()
        assertNull(vm.uiState.value.quickBillInvoicesByCustomer["cust-1"])
        assertNull(vm.uiState.value.quickBillLoadingCustomerId)
        assertEquals("cust-1", vm.uiState.value.quickBillFailedCustomerId)

        server.failReceivablesPage = null
        vm.loadQuickBillInvoices("cust-1")
        advanceUntilIdle()
        assertEquals(130, vm.uiState.value.quickBillInvoicesByCustomer["cust-1"]?.size)
    }

    @Test
    fun supplierDebtDetailAndPayment_waitForEveryNote() = runTest(dispatcher) {
        val repository = PagedPayables()
        val detail = HutangDetailViewModel("sup-1", repository, capabilities = HutangCapabilities(canManagePayables = true))
        val pay = HutangBayarViewModel(supplierId = "sup-1", purchasingRepository = repository)
        advanceUntilIdle()
        assertNotNull(detail.uiState.value.error)
        assertEquals(0L, detail.uiState.value.totalRemaining)
        assertNotNull(pay.uiState.value.loadError)
        assertTrue(pay.uiState.value.invoices.isEmpty())

        repository.failPage = null
        detail.load()
        pay.loadInvoices()
        advanceUntilIdle()
        assertEquals(130_000L, detail.uiState.value.totalRemaining)
        assertEquals(130_000L, pay.uiState.value.enteredAmount)
    }

    private class PagedPayables : PurchasingRepository by FakeHutangPurchasingRepository() {
        var failPage: Int? = 2
        private val rows = (1..130).map {
            val amount = BigDecimal(1_000)
            SupplierPayable("pay-$it", "sup-1", "PT Semen", "p-$it", amount, BigDecimal.ZERO, amount, "2027-01-10", "UNPAID", "")
        }

        override suspend fun getPayables(page: Int, limit: Int, supplierId: String?, status: String?): RepositoryResult<SupplierPayablePage> =
            if (page == failPage) {
                RepositoryResult.Error("INTERNAL_SERVER_ERROR", "Gangguan server.", httpStatus = 500)
            } else {
                RepositoryResult.Success(SupplierPayablePage(rows.drop((page - 1) * limit).take(limit), 130, page, limit, 2))
            }

        override suspend fun getPayables(
            page: Int, limit: Int, supplierId: String?, status: String?, dueFilter: String?, number: String?, search: String?,
        ) = getPayables(page, limit, supplierId, status)
    }
}
