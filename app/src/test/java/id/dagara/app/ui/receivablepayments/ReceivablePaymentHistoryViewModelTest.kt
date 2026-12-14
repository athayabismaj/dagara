package id.dagara.app.ui.receivablepayments

import id.dagara.app.data.model.CreateOpeningReceivableCommand
import id.dagara.app.data.model.CreateReceivableAdjustmentCommand
import id.dagara.app.data.model.CreateReceivablePaymentCommand
import id.dagara.app.data.model.CustomerReceivableSummaryPage
import id.dagara.app.data.model.Receivable
import id.dagara.app.data.model.ReceivablePage
import id.dagara.app.data.model.ReceivablePaymentHistory
import id.dagara.app.data.model.ReceivablePaymentHistoryPage
import id.dagara.app.data.model.ReceivablePaymentReceipt
import id.dagara.app.data.model.ReverseReceivablePaymentCommand
import id.dagara.app.data.repository.ReceivableRepository
import id.dagara.app.data.repository.RepositoryResult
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
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReceivablePaymentHistoryViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun loadNextPageAppendsHandlesErrorRetryAndAppliesOwnerFilter() = runTest(dispatcher) {
        val page1Item = samplePayment("pay-1", "PAY-001", "TB Sumber Rejeki", "transfer", "PARTIAL")
        val page2Item = samplePayment("pay-2", "PAY-002", "CV Karya Mandiri", "tunai", "PAID")
        val repo = FakePaymentHistoryRepository(
            pageResponses = mutableMapOf(
                1 to RepositoryResult.Success(ReceivablePaymentHistoryPage(listOf(page1Item), total = 2L, page = 1, limit = 10, totalPages = 2)),
                2 to RepositoryResult.Error("TIMEOUT", "Koneksi lambat")
            )
        )

        val vm = ReceivablePaymentHistoryViewModel(repo)
        advanceUntilIdle()

        assertEquals(listOf("pay-1"), vm.uiState.value.payments.map { it.id })
        assertEquals(1, vm.uiState.value.page)
        assertEquals(2, vm.uiState.value.totalPages)

        vm.loadNextPage()
        advanceUntilIdle()

        assertEquals("Koneksi lambat", vm.uiState.value.loadMoreError)
        assertFalse(vm.uiState.value.isLoadingMore)
        assertEquals(listOf("pay-1"), vm.uiState.value.payments.map { it.id })

        repo.pageResponses[2] = RepositoryResult.Success(
            ReceivablePaymentHistoryPage(listOf(page2Item), total = 2L, page = 2, limit = 10, totalPages = 2)
        )
        vm.retryLoadMore(2)
        advanceUntilIdle()

        assertNull(vm.uiState.value.loadMoreError)
        assertEquals(listOf("pay-1", "pay-2"), vm.uiState.value.payments.map { it.id })
        assertEquals(2, vm.uiState.value.page)

        repo.pageResponses[1] = RepositoryResult.Success(
            ReceivablePaymentHistoryPage(listOf(page2Item), total = 1L, page = 1, limit = 10, totalPages = 1)
        )
        vm.applyOwnerFilter(
            methodFilter = ReceivablePaymentMethodFilter.Cash,
            statusFilter = ReceivablePaymentStatusFilter.Paid,
            selectedPreset = "Hari ini",
            dateFrom = "2026-12-02",
            dateTo = "2026-12-02"
        )
        advanceUntilIdle()

        assertEquals("tunai", repo.lastMethod)
        assertEquals("PAID", repo.lastStatus)
        assertEquals("2026-12-02", repo.lastDateFrom)
        assertEquals("Hari ini", vm.uiState.value.selectedPreset)
        assertEquals(listOf("pay-2"), vm.uiState.value.payments.map { it.id })
    }

    private fun samplePayment(
        id: String,
        number: String,
        customerName: String,
        method: String,
        status: String
    ) = ReceivablePaymentHistory(
        id = id,
        paymentNumber = number,
        receivableId = "rcv-1",
        customerId = "cust-1",
        customerName = customerName,
        transactionId = "TRX-001",
        source = "SALE",
        amount = BigDecimal("500000"),
        method = method,
        reference = null,
        notes = null,
        paidAt = "2026-12-02T10:00:00+07:00",
        paymentDate = "2026-12-02",
        entryType = "PAYMENT",
        reversedPaymentId = null,
        receivedBy = "u-1",
        receivedByName = "Budi Santoso",
        balanceBefore = BigDecimal("1000000"),
        balanceAfter = BigDecimal("500000"),
        isReversed = false,
        receivableStatus = status,
        receivableRemainingAmount = BigDecimal("500000")
    )
}

private class FakePaymentHistoryRepository(
    val pageResponses: MutableMap<Int, RepositoryResult<ReceivablePaymentHistoryPage>>
) : ReceivableRepository {
    var lastMethod: String? = null
    var lastStatus: String? = null
    var lastDateFrom: String? = null

    override suspend fun getReceivables(
        page: Int,
        limit: Int,
        customerId: String?,
        status: String?,
        dueFilter: String?,
        dueFrom: String?,
        dueTo: String?
    ): RepositoryResult<ReceivablePage> = error("unused")

    override suspend fun createOpeningBalance(command: CreateOpeningReceivableCommand): RepositoryResult<Receivable> =
        error("unused")

    override suspend fun createAdjustment(command: CreateReceivableAdjustmentCommand): RepositoryResult<Receivable> =
        error("unused")

    override suspend fun getCustomerSummaries(
        page: Int,
        limit: Int,
        dueFilter: String?
    ): RepositoryResult<CustomerReceivableSummaryPage> = error("unused")

    override suspend fun getReceivableById(id: String): RepositoryResult<Receivable> = error("unused")

    override suspend fun createReceivablePayment(
        command: CreateReceivablePaymentCommand
    ): RepositoryResult<ReceivablePaymentReceipt> = error("unused")

    override suspend fun getReceivablePayments(
        page: Int,
        limit: Int,
        receivableId: String?,
        customerId: String?,
        method: String?,
        userId: String?,
        customerSearch: String?,
        receiverSearch: String?,
        status: String?,
        dateFrom: String?,
        dateTo: String?
    ): RepositoryResult<ReceivablePaymentHistoryPage> {
        lastMethod = method
        lastStatus = status
        lastDateFrom = dateFrom
        return pageResponses[page] ?: RepositoryResult.Error("MISSING", "No stub for page $page")
    }

    override suspend fun getReceivablePaymentReceipt(paymentId: String): RepositoryResult<ReceivablePaymentHistory> =
        error("unused")

    override suspend fun reverseReceivablePayment(
        command: ReverseReceivablePaymentCommand
    ): RepositoryResult<ReceivablePaymentReceipt> = error("unused")
}
