package id.dagara.app.ui.piutang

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
import id.dagara.app.data.repository.v1.AgingBuckets
import id.dagara.app.data.repository.v1.AgingReport
import id.dagara.app.data.repository.v1.ReportsRepository
import id.dagara.app.data.session.SessionUser
import id.dagara.app.navigation.ServerCapability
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
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PiutangViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val today = LocalDate.of(2026, 12, 19)

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun loadsAgingForBothOwnerAndCashierWithReceivablesView() = runTest {
        var agingCalls = 0
        val reportsRepo = fakeReportsRepo {
            agingCalls++
            RepositoryResult.Success(
                AgingReport(
                    asOfDate = "2026-12-19",
                    timezone = "Asia/Jakarta",
                    totals = AgingBuckets(current = 100, days1To30 = 200, days31To60 = 300, days61To90 = 400, over90 = 500, totalOutstanding = 1500, documentCount = 5),
                    parties = emptyList(),
                )
            )
        }
        val ownerCaps = PiutangCapabilities.fromUser(
            SessionUser(userId = "u1", name = "Pemilik", role = "OWNER", isActive = true, capabilities = ServerCapability.OWNER_DEFAULT_SET)
        )
        val cashierCaps = PiutangCapabilities.fromUser(
            SessionUser(userId = "u2", name = "Kasir", role = "KASIR", isActive = true, capabilities = ServerCapability.KASIR_DEFAULT_SET)
        )
        assertTrue(ownerCaps.canManageReceivables)
        assertFalse(cashierCaps.canManageReceivables)
        assertTrue(cashierCaps.canViewReceivables)
        assertTrue(cashierCaps.canPayReceivables)

        val ownerVm = PiutangViewModel(fakeReceivableRepo(), reportsRepo, capabilities = ownerCaps, initialTab = PiutangTab.TAGIHAN, todayProvider = { today })
        advanceUntilIdle()
        assertEquals(900L, ownerVm.uiState.value.agingBuckets.over60)

        val cashierVm = PiutangViewModel(fakeReceivableRepo(), reportsRepo, capabilities = cashierCaps, initialTab = PiutangTab.TAGIHAN, todayProvider = { today })
        advanceUntilIdle()
        assertEquals(900L, cashierVm.uiState.value.agingBuckets.over60)
        assertEquals(2, agingCalls)
    }

    @Test
    fun cancelPaymentHandlesSuccessNotLatestPartOfBatchAndUnauthorized() = runTest {
        val samplePay = samplePiutangPayments().first()
        val parentBatch = samplePay.copy(id = "batch-parent-1", paymentNumber = "RCP-PARENT-01")
        var reverseResult: RepositoryResult<ReceivablePaymentReceipt> = RepositoryResult.Success(
            ReceivablePaymentReceipt(
                id = "rev-1", paymentNumber = "REV-1", receivableId = "", customerId = "cust-8",
                customerName = "UD Sinar Abadi", amount = BigDecimal("-500000"), method = "transfer",
                reference = null, notes = null, paidAt = "2026-12-19T05:00:00Z", paymentDate = "2026-12-19",
                entryType = "REVERSAL", reversedPaymentId = samplePay.id, receivedBy = "u1", receivedByName = "Hendra",
                balanceBefore = BigDecimal("1141041"), balanceAfter = BigDecimal("1641041"),
                receivableStatus = "UNPAID", receivableRemainingAmount = BigDecimal("1641041"), idempotentReplay = false,
            )
        )
        val repo = fakeReceivableRepo(
            detailById = mapOf(samplePay.id to samplePay, parentBatch.id to parentBatch),
            onReverse = { reverseResult },
        )

        // 1. NOT_LATEST menampilkan blockingItems
        reverseResult = RepositoryResult.Error(
            code = "RECEIVABLE_PAYMENT_NOT_LATEST",
            httpStatus = 409,
            message = "blocked",
            details = Json.decodeFromString<JsonObject>(
                """{"blockingItems":[{"receivableId":"rec-1","documentNumber":"TRX-01122026-01-001","latestPaymentId":"p-new","latestPaymentNumber":"RCP-21122026-006"}]}"""
            ),
        )
        val vm = PiutangViewModel(
            receivableRepository = repo,
            reportsRepository = null,
            capabilities = PiutangCapabilities(canManageReceivables = true),
            initialTab = PiutangTab.PEMBAYARAN,
            todayProvider = { today },
        )
        advanceUntilIdle()
        vm.openPaymentDetail(samplePay)
        advanceUntilIdle()
        vm.openCancelDialog(samplePay)
        vm.confirmCancelPayment("Salah nominal")
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.cancel!!.blockers.size)
        assertTrue(vm.uiState.value.cancel!!.error.orEmpty().contains("TRX-01122026-01-001"))
        assertTrue(vm.uiState.value.cancel!!.error.orEmpty().contains("RCP-21122026-006"))

        // 2. PART_OF_BATCH membuka pembayaran induknya
        reverseResult = RepositoryResult.Error(
            code = "RECEIVABLE_PAYMENT_PART_OF_BATCH",
            httpStatus = 409,
            message = "part of batch",
            details = Json.decodeFromString<JsonObject>(
                """{"batchId":"batch-parent-1","paymentNumber":"RCP-PARENT-01"}"""
            ),
        )
        vm.confirmCancelPayment("Salah nominal")
        advanceUntilIdle()
        assertNull(vm.uiState.value.cancel)
        assertEquals("batch-parent-1", vm.uiState.value.selectedPayment?.id)
        assertTrue(vm.uiState.value.feedbackMessage.orEmpty().contains("RCP-PARENT-01"))

        // 3. Sukses
        reverseResult = RepositoryResult.Success(
            ReceivablePaymentReceipt(
                id = "rev-2", paymentNumber = "REV-2", receivableId = "", customerId = "cust-8",
                customerName = "UD Sinar Abadi", amount = BigDecimal("-500000"), method = "transfer",
                reference = null, notes = null, paidAt = "2026-12-19T05:00:00Z", paymentDate = "2026-12-19",
                entryType = "REVERSAL", reversedPaymentId = parentBatch.id, receivedBy = "u1", receivedByName = "Hendra",
                balanceBefore = BigDecimal("1141041"), balanceAfter = BigDecimal("1641041"),
                receivableStatus = "UNPAID", receivableRemainingAmount = BigDecimal("1641041"), idempotentReplay = false,
            )
        )
        vm.openCancelDialog(parentBatch)
        vm.confirmCancelPayment("Salah nominal input")
        advanceUntilIdle()
        assertNull(vm.uiState.value.selectedPayment)
        assertEquals("Pembayaran dibatalkan.", vm.uiState.value.feedbackMessage)

        // 4. Tanpa izin RECEIVABLES_MANAGE dialog tidak terbuka
        val kasirVm = PiutangViewModel(
            receivableRepository = repo,
            reportsRepository = null,
            capabilities = PiutangCapabilities(canManageReceivables = false),
            initialTab = PiutangTab.PEMBAYARAN,
            todayProvider = { today },
        )
        advanceUntilIdle()
        kasirVm.openCancelDialog(samplePay)
        assertNull(kasirVm.uiState.value.cancel)
        assertNotNull(kasirVm.uiState.value.allPeriodPayments)
    }

    private fun fakeReportsRepo(onAging: () -> RepositoryResult<AgingReport>): ReportsRepository =
        Proxy.newProxyInstance(
            ReportsRepository::class.java.classLoader,
            arrayOf(ReportsRepository::class.java),
        ) { _, method, _ ->
            if (method.name == "getReceivablesAgingReport") onAging() else error("Unexpected ${method.name}")
        } as ReportsRepository

    private fun fakeReceivableRepo(
        detailById: Map<String, ReceivablePaymentHistory> = emptyMap(),
        onReverse: (ReverseReceivablePaymentCommand) -> RepositoryResult<ReceivablePaymentReceipt> = { error("unused") },
    ): ReceivableRepository = object : ReceivableRepository {
        override suspend fun getReceivables(page: Int, limit: Int, customerId: String?, status: String?, dueFilter: String?, dueFrom: String?, dueTo: String?) =
            RepositoryResult.Success(ReceivablePage(samplePiutangInvoices(), 4L, 1, limit, 1))
        override suspend fun createOpeningBalance(command: CreateOpeningReceivableCommand): RepositoryResult<Receivable> = error("unused")
        override suspend fun createAdjustment(command: CreateReceivableAdjustmentCommand): RepositoryResult<Receivable> = error("unused")
        override suspend fun getCustomerSummaries(page: Int, limit: Int, dueFilter: String?) =
            RepositoryResult.Success(CustomerReceivableSummaryPage(samplePiutangCustomers(), 4L, 1, limit, 1))
        override suspend fun getReceivableById(id: String): RepositoryResult<Receivable> = error("unused")
        override suspend fun createReceivablePayment(command: CreateReceivablePaymentCommand): RepositoryResult<ReceivablePaymentReceipt> = error("unused")
        override suspend fun getReceivablePayments(page: Int, limit: Int, receivableId: String?, customerId: String?, method: String?, userId: String?, customerSearch: String?, receiverSearch: String?, status: String?, dateFrom: String?, dateTo: String?) =
            RepositoryResult.Success(ReceivablePaymentHistoryPage(samplePiutangPayments(), 3L, 1, limit, 1))
        override suspend fun getReceivablePaymentReceipt(paymentId: String) = error("unused")
        override suspend fun getReceivablePaymentDetail(paymentId: String): RepositoryResult<ReceivablePaymentHistory> =
            detailById[paymentId]?.let { RepositoryResult.Success(it) } ?: RepositoryResult.Error("NOT_FOUND", "missing")
        override suspend fun reverseReceivablePayment(command: ReverseReceivablePaymentCommand) = onReverse(command)
    }
}
