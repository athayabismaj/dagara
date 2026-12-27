package id.dagara.app.ui.piutang

import id.dagara.app.data.model.CreateBatchReceivablePaymentCommand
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
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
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
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PiutangBayarViewModelTest {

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
    fun supportsFullOverduePartialAndRejectsInvalidAmounts() = runTest {
        val repo = FakeBatchRepo()
        val vm = PiutangBayarViewModel(
            customerId = "cust-8",
            receivableRepository = repo,
            todayProvider = { today },
        )
        advanceUntilIdle()

        val totalAll = samplePiutangInvoices().sumOf { it.remainingAmount.toLong() }
        val totalOverdue = samplePiutangInvoices().filter { daysOverdue(it.dueDate, today) > 0L }
            .sumOf { it.remainingAmount.toLong() }
        assertEquals(totalAll, vm.uiState.value.enteredAmount)
        assertTrue(vm.uiState.value.canSubmit)

        // Preset lewat tempo
        vm.selectPresetOverdue()
        assertEquals(totalOverdue, vm.uiState.value.enteredAmount)
        assertTrue(vm.uiState.value.canSubmit)

        // Jumlah 0
        vm.onAmountChanged("0")
        assertFalse(vm.uiState.value.canSubmit)
        assertEquals("Isi jumlah yang dibayar.", vm.uiState.value.validationError)

        // Jumlah melebihi total
        vm.onAmountChanged((totalAll + 1_000L).toString())
        assertFalse(vm.uiState.value.canSubmit)
        assertTrue(vm.uiState.value.validationError.orEmpty().contains("Jumlah lebih besar"))

        // Tanpa nota terpilih
        vm.toggleSelectAll()
        assertFalse(vm.uiState.value.canSubmit)
        assertEquals("Pilih minimal satu nota.", vm.uiState.value.validationError)

        // Pilih kembali lalu Lunasi semua
        vm.toggleSelectAll()
        vm.selectPresetFull()
        assertEquals(totalAll, vm.uiState.value.enteredAmount)
        assertTrue(vm.uiState.value.canSubmit)
    }

    @Test
    fun offlineBlocksSubmissionAndShowsMessage() = runTest {
        val repo = FakeBatchRepo()
        val vm = PiutangBayarViewModel(
            customerId = "cust-8",
            receivableRepository = repo,
            todayProvider = { today },
        )
        advanceUntilIdle()

        vm.setOnlineForTesting(false)
        assertFalse(vm.uiState.value.canSubmit)
        vm.submit()
        advanceUntilIdle()
        assertTrue(repo.batchCommands.isEmpty())
        assertTrue(vm.uiState.value.submitError.orEmpty().contains("koneksi internet"))
    }

    @Test
    fun doubleTapSendsOnlyOneRequest_andAnUnclearResultLocksTheFormUntilItIsSettled() = runTest {
        var seq = 0
        val gate = CompletableDeferred<RepositoryResult<ReceivablePaymentReceipt>>()
        var useGate = true
        var nextResult: RepositoryResult<ReceivablePaymentReceipt> = RepositoryResult.Error("NETWORK_TIMEOUT", "timeout")

        val repo = FakeBatchRepo(
            onBatch = { cmd ->
                if (useGate) gate.await() else nextResult
            }
        )
        val vm = PiutangBayarViewModel(
            customerId = "cust-8",
            receivableRepository = repo,
            todayProvider = { today },
            keyGenerator = { "k-${++seq}" },
        )
        advanceUntilIdle()

        vm.onAmountChanged("200000")
        vm.submit()
        vm.submit() // double tap saat in-flight
        testDispatcher.scheduler.runCurrent()
        assertEquals(1, repo.batchCommands.size)
        val firstKey = repo.batchCommands.first().idempotencyKey

        gate.complete(RepositoryResult.Error("NETWORK_TIMEOUT", "timeout"))
        advanceUntilIdle()
        useGate = false
        assertTrue(vm.uiState.value.isUncertain)
        assertTrue("Periksa lagi bisa diketuk", vm.uiState.value.canSubmit)

        // Isian terkunci dan pemeriksaan memakai kiriman yang sama persis.
        val locked = vm.uiState.value
        vm.onAmountChanged("250000")
        vm.selectPresetFull()
        vm.selectPresetOverdue()
        vm.onMethodChanged(PiutangPaymentMethod.QRIS)
        vm.onReferenceChanged("x")
        vm.onNotesChanged("x")
        vm.toggleInvoice(locked.invoices.first().id)
        vm.toggleSelectAll()
        assertEquals(locked, vm.uiState.value)
        vm.submit()
        advanceUntilIdle()
        assertEquals(repo.batchCommands[0], repo.batchCommands[1])
        assertTrue(vm.uiState.value.isUncertain)
        assertNotNull("pengguna tahu pemeriksaannya belum berhasil", vm.uiState.value.submitError)

        // Server memastikan kiriman lama tidak tersimpan: isian terbuka lagi dengan isi yang sama, dan kiriman berikutnya berkunci baru.
        nextResult = RepositoryResult.Error("SESSION_NOT_OPEN", "Buka shift dulu.", httpStatus = 409)
        vm.submit()
        advanceUntilIdle()
        assertFalse(vm.uiState.value.isUncertain)
        assertEquals("200000", vm.uiState.value.amountDigits)
        assertEquals("Pembayaran sebelumnya tidak tersimpan. Buka shift dulu.", vm.uiState.value.submitError)
        vm.onAmountChanged("250000")
        nextResult = RepositoryResult.Success(receipt(BigDecimal("250000")))
        vm.submit()
        advanceUntilIdle()
        assertEquals(4, repo.batchCommands.size)
        assertNotEquals(firstKey, repo.batchCommands[3].idempotencyKey)
        assertEquals(BigDecimal("250000"), repo.batchCommands[3].amount)
        assertNull(vm.uiState.value.submitError)
        assertNotNull(vm.uiState.value.lastReceipt)
    }

    @Test
    fun uncertainPaymentCannotBeRecheckedWhileOffline() = runTest {
        val repo = FakeBatchRepo { RepositoryResult.Error("NETWORK_TIMEOUT", "timeout") }
        val vm = PiutangBayarViewModel(customerId = "cust-8", receivableRepository = repo, todayProvider = { today })
        advanceUntilIdle()
        vm.submit()
        advanceUntilIdle()
        vm.setOnlineForTesting(false)
        assertFalse(vm.uiState.value.canSubmit)
        vm.submit()
        advanceUntilIdle()
        assertEquals(1, repo.batchCommands.size)
        assertTrue(vm.uiState.value.isUncertain)
    }

    @Test
    fun cashInstallmentReportsOnceAndOnlyAfterItIsSaved() = runTest {
        var isLost = true
        var cash = 0
        val repo = FakeBatchRepo { command ->
            if (isLost) RepositoryResult.Exception(java.io.IOException("terputus")) else RepositoryResult.Success(receipt(command.amount))
        }
        fun open() = PiutangBayarViewModel("cust-8", receivableRepository = repo, todayProvider = { today }, onCashReceived = { cash++ })
        val vm = open()
        advanceUntilIdle()
        vm.submit()
        advanceUntilIdle()
        assertEquals("belum pasti tersimpan", 0, cash)
        isLost = false
        vm.submit()
        advanceUntilIdle()
        assertEquals(1, cash)

        PiutangPaymentMethod.entries.filter { it != PiutangPaymentMethod.TUNAI }.forEach { method ->
            val other = open()
            advanceUntilIdle()
            other.onMethodChanged(method)
            other.submit()
            advanceUntilIdle()
        }
        assertEquals("transfer dan QRIS tidak menyentuh laci", 1, cash)
        assertEquals(1 + PiutangPaymentMethod.entries.size, repo.batchCommands.size)
    }

    private fun receipt(amount: BigDecimal) = ReceivablePaymentReceipt(
        id = "b-1", paymentNumber = "RCP-21122026-001", receivableId = "", customerId = "cust-8",
        customerName = "UD Sinar Abadi", amount = amount, method = "tunai", reference = null, notes = null,
        paidAt = "2026-12-19T05:00:00Z", paymentDate = "2026-12-19", entryType = "PAYMENT",
        reversedPaymentId = null, receivedBy = "u1", receivedByName = "Hendra",
        balanceBefore = BigDecimal("1058081"), balanceAfter = BigDecimal("1058081") - amount,
        receivableStatus = "PARTIAL", receivableRemainingAmount = BigDecimal("1058081") - amount,
        idempotentReplay = false, isBatch = true, allocationCount = 2,
    )

    private class FakeBatchRepo(
        private val onBatch: suspend (CreateBatchReceivablePaymentCommand) -> RepositoryResult<ReceivablePaymentReceipt> = {
            error("unused")
        },
    ) : ReceivableRepository {
        val batchCommands = mutableListOf<CreateBatchReceivablePaymentCommand>()

        override suspend fun getReceivables(page: Int, limit: Int, customerId: String?, status: String?, dueFilter: String?, dueFrom: String?, dueTo: String?) =
            RepositoryResult.Success(ReceivablePage(samplePiutangInvoices(), 4L, 1, limit, 1))
        override suspend fun createOpeningBalance(command: CreateOpeningReceivableCommand): RepositoryResult<Receivable> = error("unused")
        override suspend fun createAdjustment(command: CreateReceivableAdjustmentCommand): RepositoryResult<Receivable> = error("unused")
        override suspend fun getCustomerSummaries(page: Int, limit: Int, dueFilter: String?) =
            RepositoryResult.Success(CustomerReceivableSummaryPage(samplePiutangCustomers(), 4L, 1, limit, 1))
        override suspend fun getReceivableById(id: String): RepositoryResult<Receivable> = error("unused")
        override suspend fun createReceivablePayment(command: CreateReceivablePaymentCommand): RepositoryResult<ReceivablePaymentReceipt> = error("unused")
        override suspend fun createBatchReceivablePayment(command: CreateBatchReceivablePaymentCommand): RepositoryResult<ReceivablePaymentReceipt> {
            batchCommands += command
            return onBatch(command)
        }
        override suspend fun getReceivablePayments(page: Int, limit: Int, receivableId: String?, customerId: String?, method: String?, userId: String?, customerSearch: String?, receiverSearch: String?, status: String?, dateFrom: String?, dateTo: String?) =
            RepositoryResult.Success(ReceivablePaymentHistoryPage(emptyList(), 0L, 1, limit, 1))
        override suspend fun getReceivablePaymentReceipt(paymentId: String) = error("unused")
        override suspend fun getReceivablePaymentDetail(paymentId: String): RepositoryResult<ReceivablePaymentHistory> = error("unused")
        override suspend fun reverseReceivablePayment(command: ReverseReceivablePaymentCommand): RepositoryResult<ReceivablePaymentReceipt> = error("unused")
    }
}
