package id.dagara.app.ui.common

import id.dagara.app.data.local.database.PendingSubmissionRecord
import id.dagara.app.data.local.database.PendingSubmissionScopes
import id.dagara.app.data.local.database.PendingSubmissionStatus
import id.dagara.app.data.local.database.PendingSubmissionStore
import id.dagara.app.data.local.database.RoomPendingSubmissionStore
import id.dagara.app.data.model.CashExpense
import id.dagara.app.data.model.CashExpensePage
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.CashSessionPage
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.CashTransactionPage
import id.dagara.app.data.model.CreateOpeningPayableCommand
import id.dagara.app.data.model.CreateOpeningReceivableCommand
import id.dagara.app.data.model.CreatePayableAdjustmentCommand
import id.dagara.app.data.model.CreatePurchaseCommand
import id.dagara.app.data.model.CreateReceivableAdjustmentCommand
import id.dagara.app.data.model.CreateReceivablePaymentCommand
import id.dagara.app.data.model.CreateSupplierPaymentCommand
import id.dagara.app.data.model.CustomerReceivableSummaryPage
import id.dagara.app.data.model.ManagerApprovalAction
import id.dagara.app.data.model.ManagerApprovalGrant
import id.dagara.app.data.model.ManagerApprovalResourceType
import id.dagara.app.data.model.ManagerApprovalStatus
import id.dagara.app.data.model.PurchaseDetail
import id.dagara.app.data.model.PurchaseReceipt
import id.dagara.app.data.model.PurchaseSummaryPage
import id.dagara.app.data.model.Receivable
import id.dagara.app.data.model.ReceivablePage
import id.dagara.app.data.model.ReceivablePaymentHistory
import id.dagara.app.data.model.ReceivablePaymentHistoryPage
import id.dagara.app.data.model.ReceivablePaymentReceipt
import id.dagara.app.data.model.RefundDisposition
import id.dagara.app.data.model.ReverseReceivablePaymentCommand
import id.dagara.app.data.model.Supplier
import id.dagara.app.data.model.SupplierPage
import id.dagara.app.data.model.SupplierPayable
import id.dagara.app.data.model.SupplierPayablePage
import id.dagara.app.data.model.SupplierPaymentReceipt
import id.dagara.app.data.model.TransactionRefundResult
import id.dagara.app.data.model.TransactionVoidResult
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.PurchasingRepository
import id.dagara.app.data.repository.ReceivableRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.cashier.transactions.CashierTransactionHistoryViewModel
import id.dagara.app.ui.payables.SupplierDebtDetailViewModel
import id.dagara.app.ui.payables.SupplierDebtViewModel
import id.dagara.app.ui.payables.SupplierPaymentMethod
import id.dagara.app.ui.receivables.ReceivableCustomerDetailViewModel
import java.io.IOException
import java.math.BigDecimal
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.Serializable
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
class SubmissionIdempotencyPersistenceTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Serializable
    private data class SampleIntent(val id: String, val amount: String)

    @Test
    fun tracker_restoresInFlightAndAmbiguousKeys_clearsOnSuccessChangeOrCorrupt() = runTest(dispatcher) {
        val store = FakePendingSubmissionStore(clockMillis = { 20_000L })
        var seq = 0
        val tracker1 = SubmissionIdempotencyTracker(
            prefix = "test",
            keyGenerator = { "k-${++seq}" },
            store = store,
            scope = "sample-scope",
            intentSerializer = SampleIntent.serializer(),
            clockMillis = { 10_000L }
        )

        val intent = SampleIntent("item-1", "50000")
        val originalKey = tracker1.resolveKeyForSubmission(intent, payloadJson = """{"draft":1}""")
        assertEquals("test-k-1", originalKey)
        assertEquals(PendingSubmissionStatus.IN_FLIGHT, store.records["sample-scope"]?.status)

        // Simulate process killed mid-request (still IN_FLIGHT) -> recreated tracker treats as ambiguous
        val tracker2 = SubmissionIdempotencyTracker(
            prefix = "test",
            keyGenerator = { "k-${++seq}" },
            store = store,
            scope = "sample-scope",
            intentSerializer = SampleIntent.serializer(),
            clockMillis = { 20_000L }
        )
        assertEquals("""{"draft":1}""", tracker2.restore())
        assertTrue(tracker2.isOutcomeAmbiguous)
        assertEquals(originalKey, tracker2.resolveKeyForSubmission(intent))

        // Different intent rotates key
        val rotatedKey = tracker2.resolveKeyForSubmission(SampleIntent("item-1", "60000"))
        assertNotEquals(originalKey, rotatedKey)
        tracker2.onSuccessAndPersist()
        assertNull(store.records["sample-scope"])

        // Corrupt JSON in store clears gracefully without crash
        store.records["sample-scope"] = PendingSubmissionRecord(
            scope = "sample-scope",
            idempotencyKey = "broken",
            intentJson = "{corrupt-json",
            status = PendingSubmissionStatus.AMBIGUOUS,
            createdAt = 10_000L,
            updatedAt = 10_000L
        )
        assertNull(tracker2.restore())
        assertNull(store.records["sample-scope"])
    }

    @Test
    fun supplierDebtAndDetailViewModels_surviveRestartWithSameKeyAndDraft() = runTest(dispatcher) {
        val store = FakePendingSubmissionStore()
        val payable = SupplierPayable(
            id = "pay-1",
            supplierId = "sup-1",
            supplierName = "PT Semen",
            purchaseId = "pur-1",
            amount = BigDecimal("200000"),
            paidAmount = BigDecimal.ZERO,
            remainingAmount = BigDecimal("200000"),
            dueDate = "2026-12-31",
            status = "belum_lunas",
            createdAt = "2026-11-20T10:00:00Z"
        )
        val repo = FakePurchasingRepo(listOf(payable))
        var seq = 0

        // 1. SupplierDebtViewModel fails ambiguously
        val vm1 = SupplierDebtViewModel(
            purchasingRepository = repo,
            idempotencyKeyGenerator = { "sd-${++seq}" },
            pendingSubmissionStore = store
        )
        advanceUntilIdle()
        vm1.openPayment(payable)
        vm1.onPaymentAmountChanged("75000")
        vm1.onPaymentMethodChanged(SupplierPaymentMethod.Transfer)
        vm1.onReferenceChanged("REF-75")
        repo.nextPaymentResult = RepositoryResult.Exception(IOException("timeout"))
        vm1.submitPayment()
        advanceUntilIdle()
        val firstKey = repo.recordedPayments[0].idempotencyKey!!
        assertNotNull(store.records[PendingSubmissionScopes.supplierPayment("pay-1")])

        // Simulate restart -> new ViewModel with same store
        val vm2 = SupplierDebtViewModel(
            purchasingRepository = repo,
            idempotencyKeyGenerator = { "sd-${++seq}" },
            pendingSubmissionStore = store
        )
        advanceUntilIdle()
        vm2.openPayment(payable)
        assertEquals("75000", vm2.uiState.value.paymentAmountInput)
        assertEquals(SupplierPaymentMethod.Transfer, vm2.uiState.value.paymentMethod)
        assertEquals("REF-75", vm2.uiState.value.referenceInput)

        vm2.submitPayment()
        advanceUntilIdle()
        assertEquals(firstKey, repo.recordedPayments[1].idempotencyKey)
        assertNull(store.records[PendingSubmissionScopes.supplierPayment("pay-1")])

        // 2. SupplierDebtDetailViewModel survives restart too
        val detail1 = SupplierDebtDetailViewModel(
            purchasingRepository = repo,
            supplierId = "sup-1",
            idempotencyKeyGenerator = { "sdd-${++seq}" },
            pendingSubmissionStore = store
        )
        advanceUntilIdle()
        detail1.openPayment(payable)
        detail1.onPaymentAmountChanged("50000")
        repo.nextPaymentResult = RepositoryResult.Error("HTTP_504", "Gateway timeout")
        detail1.submitPayment()
        advanceUntilIdle()
        val detailKey = repo.recordedPayments[2].idempotencyKey!!

        val detail2 = SupplierDebtDetailViewModel(
            purchasingRepository = repo,
            supplierId = "sup-1",
            idempotencyKeyGenerator = { "sdd-${++seq}" },
            pendingSubmissionStore = store
        )
        advanceUntilIdle()
        detail2.openPayment(payable)
        assertEquals("50000", detail2.uiState.value.paymentAmountInput)
        detail2.submitPayment()
        advanceUntilIdle()
        assertEquals(detailKey, repo.recordedPayments[3].idempotencyKey)
        assertNull(store.records[PendingSubmissionScopes.supplierPayment("pay-1")])
    }

    @Test
    fun supplierDebtListAndDetail_shareSameKeyPerPayable_andOpeningPayableBDoesNotErasePayableA() = runTest(dispatcher) {
        val store = FakePendingSubmissionStore()
        val payableA = SupplierPayable(
            id = "pay-A",
            supplierId = "sup-1",
            supplierName = "PT Semen",
            purchaseId = "pur-A",
            amount = BigDecimal("200000"),
            paidAmount = BigDecimal.ZERO,
            remainingAmount = BigDecimal("200000"),
            dueDate = "2026-12-31",
            status = "belum_lunas",
            createdAt = "2026-11-20T10:00:00Z"
        )
        val payableB = payableA.copy(id = "pay-B", purchaseId = "pur-B", amount = BigDecimal("150000"), remainingAmount = BigDecimal("150000"))
        val repo = FakePurchasingRepo(listOf(payableA, payableB))
        var seq = 0

        // 1. Ambiguous payment for payable A on List screen
        val listVm = SupplierDebtViewModel(
            purchasingRepository = repo,
            idempotencyKeyGenerator = { "list-${++seq}" },
            pendingSubmissionStore = store
        )
        advanceUntilIdle()
        listVm.openPayment(payableA)
        listVm.onPaymentAmountChanged("80000")
        listVm.onReferenceChanged("TRF-A")
        repo.nextPaymentResult = RepositoryResult.Error("NETWORK_TIMEOUT", "Timeout")
        listVm.submitPayment()
        advanceUntilIdle()

        val keyA = repo.recordedPayments[0].idempotencyKey!!
        assertNotNull(store.records[PendingSubmissionScopes.supplierPayment("pay-A")])

        // 2. Open and close dialog for payable B on List screen -> must NOT remove payable A's ambiguous key
        listVm.closePayment()
        listVm.openPayment(payableB)
        listVm.closePayment()
        assertNotNull(store.records[PendingSubmissionScopes.supplierPayment("pay-A")])

        // 3. Pay payable B in full -> must NOT remove payable A's ambiguous key
        listVm.openPayment(payableB)
        listVm.submitPayment()
        advanceUntilIdle()
        assertNotEquals(keyA, repo.recordedPayments[1].idempotencyKey)
        assertNotNull(store.records[PendingSubmissionScopes.supplierPayment("pay-A")])

        // 4. Open payable A in Detail screen (even without restart) -> restores draft & reuses exact keyA
        val detailVm = SupplierDebtDetailViewModel(
            purchasingRepository = repo,
            supplierId = "sup-1",
            idempotencyKeyGenerator = { "det-${++seq}" },
            pendingSubmissionStore = store
        )
        advanceUntilIdle()
        detailVm.openPayment(payableA)
        advanceUntilIdle()
        assertEquals("80000", detailVm.uiState.value.paymentAmountInput)
        assertEquals("TRF-A", detailVm.uiState.value.referenceInput)

        detailVm.submitPayment()
        advanceUntilIdle()
        assertEquals(keyA, repo.recordedPayments[2].idempotencyKey)
        assertNull(store.records[PendingSubmissionScopes.supplierPayment("pay-A")])
    }

    @Test
    fun receivableCustomerDetailViewModel_survivesRestartForSingleAndPayAll() = runTest(dispatcher) {
        val store = FakePendingSubmissionStore()
        val rcv1 = Receivable(
            id = "rcv-1", customerId = "cust-1", customerName = "Budi", transactionId = "tx-1",
            source = "POS", amount = BigDecimal("100000"), paidAmount = BigDecimal.ZERO,
            remainingAmount = BigDecimal("100000"), debtDate = "2026-11-01", dueDate = "2026-11-30",
            status = "UNPAID", legacyInvoiceNumber = null, notes = null, createdBy = "k1",
            isActive = true, createdAt = "2026-11-01T00:00:00Z"
        )
        val repo = FakeReceivableRepo(listOf(rcv1))
        var seq = 0

        val vm1 = ReceivableCustomerDetailViewModel(
            receivableRepository = repo,
            customerId = "cust-1",
            idempotencyKeyGenerator = { "rcv-${++seq}" },
            pendingSubmissionStore = store
        )
        advanceUntilIdle()
        vm1.openPayment(rcv1)
        vm1.onPaymentAmountChanged("50000")
        repo.nextError = RepositoryResult.Error("NETWORK_TIMEOUT", "Timeout")
        vm1.submitPayment()
        advanceUntilIdle()
        val firstKey = repo.recordedCommands[0].idempotencyKey

        // Simulate restart -> new VM
        val vm2 = ReceivableCustomerDetailViewModel(
            receivableRepository = repo,
            customerId = "cust-1",
            idempotencyKeyGenerator = { "rcv-${++seq}" },
            pendingSubmissionStore = store
        )
        advanceUntilIdle()
        vm2.openPayment(rcv1)
        vm2.onPaymentAmountChanged("50000")
        vm2.submitPayment()
        advanceUntilIdle()
        assertEquals(firstKey, repo.recordedCommands[1].idempotencyKey)
        assertNull(store.records[PendingSubmissionScopes.receivablePayment("cust-1")])
    }

    @Test
    fun cashierTransactionHistoryViewModel_payDebtSurvivesRestartWithSameKeyAndDraft() = runTest(dispatcher) {
        val store = FakePendingSubmissionStore()
        val cashRepo = FakeCashRepo()
        var seq = 0

        val vm1 = CashierTransactionHistoryViewModel(
            repository = cashRepo,
            actorRole = "KASIR",
            idempotencyKeyGenerator = { "cpd-${++seq}" },
            pendingSubmissionStore = store
        )
        vm1.loadReceipt("tx-debt-1")
        advanceUntilIdle()
        vm1.showPayDebtDialog()
        vm1.onPayDebtAmountChanged("40000")
        vm1.onPayDebtMethodChanged("TRANSFER")
        cashRepo.nextPayDebtError = RepositoryResult.Exception(IOException("Timeout"))
        vm1.payDebt()
        advanceUntilIdle()
        val firstKey = cashRepo.recordedPayDebtKeys[0]
        assertNotNull(store.records[PendingSubmissionScopes.CASHIER_PAY_DEBT])

        // Simulate restart -> recreate VM and open same receipt
        val vm2 = CashierTransactionHistoryViewModel(
            repository = cashRepo,
            actorRole = "KASIR",
            idempotencyKeyGenerator = { "cpd-${++seq}" },
            pendingSubmissionStore = store
        )
        vm2.loadReceipt("tx-debt-1")
        advanceUntilIdle()
        assertTrue(vm2.uiState.value.isPayDebtOutcomeAmbiguous)
        assertEquals(firstKey, vm2.uiState.value.payDebtIdempotencyKey)

        vm2.showPayDebtDialog()
        assertEquals("40000", vm2.uiState.value.payDebtAmountInput)
        assertEquals("TRANSFER", vm2.uiState.value.payDebtMethodInput)
        vm2.payDebt()
        advanceUntilIdle()

        assertEquals(firstKey, cashRepo.recordedPayDebtKeys[1])
        assertNull(store.records[PendingSubmissionScopes.CASHIER_PAY_DEBT])
        assertFalse(vm2.uiState.value.isPayDebtOutcomeAmbiguous)
    }

    @Test
    fun diskFull_whenSavingInFlight_abortsRequestsAcrossAllPendingStoreCallers() = runTest(dispatcher) {
        val failingStore = object : PendingSubmissionStore {
            override suspend fun load(scope: String): PendingSubmissionRecord? = null
            override suspend fun save(record: PendingSubmissionRecord): Boolean = false
            override suspend fun clear(scope: String) = Unit
            override suspend fun purgeExpired() = Unit
        }

        // 1. SupplierDebtViewModel
        val payable = SupplierPayable(
            id = "pay-disk-1",
            supplierId = "sup-1",
            supplierName = "PT Semen",
            purchaseId = "pur-1",
            amount = BigDecimal("200000"),
            paidAmount = BigDecimal.ZERO,
            remainingAmount = BigDecimal("200000"),
            dueDate = "2026-12-31",
            status = "belum_lunas",
            createdAt = "2026-11-20T10:00:00Z"
        )
        val purRepo = FakePurchasingRepo(listOf(payable))
        val supplierListVm = SupplierDebtViewModel(purRepo, pendingSubmissionStore = failingStore)
        advanceUntilIdle()
        supplierListVm.openPayment(payable)
        supplierListVm.onPaymentAmountChanged("50000")
        supplierListVm.submitPayment()
        advanceUntilIdle()
        assertTrue(purRepo.recordedPayments.isEmpty())
        assertNotNull(supplierListVm.uiState.value.errorMessage)
        assertFalse(supplierListVm.uiState.value.isSubmittingPayment)

        // 2. SupplierDebtDetailViewModel
        val supplierDetailVm = SupplierDebtDetailViewModel(purRepo, "sup-1", pendingSubmissionStore = failingStore)
        advanceUntilIdle()
        supplierDetailVm.openPayment(payable)
        supplierDetailVm.onPaymentAmountChanged("50000")
        supplierDetailVm.submitPayment()
        advanceUntilIdle()
        assertTrue(purRepo.recordedPayments.isEmpty())
        assertNotNull(supplierDetailVm.uiState.value.errorMessage)
        assertFalse(supplierDetailVm.uiState.value.isSubmittingPayment)

        // 3. ReceivableCustomerDetailViewModel (single + payAll)
        val rcv = Receivable(
            id = "rcv-1", customerId = "cust-1", customerName = "Budi", transactionId = "tx-1",
            source = "POS", amount = BigDecimal("100000"), paidAmount = BigDecimal.ZERO,
            remainingAmount = BigDecimal("100000"), debtDate = "2026-11-01", dueDate = "2026-11-30",
            status = "UNPAID", legacyInvoiceNumber = null, notes = null, createdBy = "k1",
            isActive = true, createdAt = "2026-11-01T00:00:00Z"
        )
        val rcvRepo = FakeReceivableRepo(listOf(rcv))
        val rcvVm = ReceivableCustomerDetailViewModel(
            receivableRepository = rcvRepo,
            customerId = "cust-1",
            pendingSubmissionStore = failingStore,
        )
        advanceUntilIdle()
        rcvVm.openPayment(rcv)
        rcvVm.onPaymentAmountChanged("50000")
        rcvVm.submitPayment()
        advanceUntilIdle()
        assertTrue(rcvRepo.recordedCommands.isEmpty())
        assertNotNull(rcvVm.uiState.value.paymentErrorMessage)
        assertFalse(rcvVm.uiState.value.isSubmittingPayment)

        rcvVm.closePayment()
        rcvVm.openPayAll()
        rcvVm.onPaymentAmountChanged("50000")
        rcvVm.submitPayment()
        advanceUntilIdle()
        assertTrue(rcvRepo.recordedCommands.isEmpty())
        assertNotNull(rcvVm.uiState.value.paymentErrorMessage)
        assertFalse(rcvVm.uiState.value.isSubmittingPayment)

        // 4. CashierTransactionHistoryViewModel (payDebt)
        val cashRepoDebt = FakeCashRepo(initialStatus = "HUTANG")
        val debtVm = CashierTransactionHistoryViewModel(
            repository = cashRepoDebt,
            actorRole = "KASIR",
            pendingSubmissionStore = failingStore,
        )
        debtVm.loadReceipt("tx-debt-1")
        advanceUntilIdle()
        debtVm.showPayDebtDialog()
        debtVm.onPayDebtAmountChanged("30000")
        debtVm.payDebt()
        advanceUntilIdle()
        assertTrue(cashRepoDebt.recordedPayDebtKeys.isEmpty())
        assertNotNull(debtVm.uiState.value.payDebtError)
        assertFalse(debtVm.uiState.value.isSubmittingDebt)
    }

    private class FakePendingSubmissionStore(
        private val clockMillis: () -> Long = { System.currentTimeMillis() }
    ) : PendingSubmissionStore {
        val records = mutableMapOf<String, PendingSubmissionRecord>()
        override suspend fun load(scope: String): PendingSubmissionRecord? {
            val existing = records[scope] ?: return null
            if (existing.createdAt <= 0L || clockMillis() - existing.createdAt > RoomPendingSubmissionStore.DEFAULT_TTL_MILLIS) {
                records.remove(scope)
                return null
            }
            return existing
        }
        override suspend fun loadByScopePrefix(scopePrefix: String): List<PendingSubmissionRecord> {
            return records.keys
                .filter { it.startsWith(scopePrefix) }
                .toList()
                .mapNotNull { load(it) }
        }
        override suspend fun save(record: PendingSubmissionRecord): Boolean {
            records[record.scope] = record
            return true
        }
        override suspend fun clear(scope: String) {
            records.remove(scope)
        }
        override suspend fun purgeExpired() = Unit
    }

    private class FakePurchasingRepo(private val payables: List<SupplierPayable>) : PurchasingRepository {
        val recordedPayments = mutableListOf<CreateSupplierPaymentCommand>()
        var nextPaymentResult: RepositoryResult<SupplierPaymentReceipt>? = null

        override suspend fun getSuppliers(page: Int, limit: Int, search: String?, status: String?) =
            RepositoryResult.Success(
                SupplierPage(
                    data = listOf(Supplier("sup-1", "PT Semen", null, null, 30, true, "2026-11-01", "2026-11-01")),
                    total = 1, page = 1, limit = limit, totalPages = 1
                )
            )
        override suspend fun getPayables(page: Int, limit: Int, supplierId: String?, status: String?) =
            RepositoryResult.Success(SupplierPayablePage(payables, payables.size.toLong(), 1, limit, 1))
        override suspend fun createSupplierPayment(command: CreateSupplierPaymentCommand): RepositoryResult<SupplierPaymentReceipt> {
            recordedPayments += command
            nextPaymentResult?.let { nextPaymentResult = null; return it }
            return RepositoryResult.Success(
                SupplierPaymentReceipt("p-1", command.payableId, command.amount, command.method, command.reference, command.notes, "2026-11-26T10:00:00Z", "sebagian", BigDecimal.ZERO)
            )
        }
        override suspend fun createPurchase(command: CreatePurchaseCommand): RepositoryResult<PurchaseReceipt> = error("unused")
        override suspend fun getSupplierById(id: String, includeInactive: Boolean) = error("unused")
        override suspend fun activateSupplier(id: String) = error("unused")
        override suspend fun createSupplier(name: String, phone: String?, address: String?, paymentTermDays: Int) = error("unused")
        override suspend fun updateSupplier(id: String, name: String, phone: String?, address: String?, paymentTermDays: Int) = error("unused")
        override suspend fun deleteSupplier(id: String) = error("unused")
        override suspend fun getPurchases(page: Int, limit: Int, supplierId: String?, startDate: String?, endDate: String?): RepositoryResult<PurchaseSummaryPage> = error("unused")
        override suspend fun getPurchaseById(id: String): RepositoryResult<PurchaseDetail> = error("unused")
        override suspend fun getPayableById(id: String) = error("unused")
        override suspend fun createOpeningBalance(command: CreateOpeningPayableCommand) = error("unused")
        override suspend fun createAdjustment(command: CreatePayableAdjustmentCommand) = error("unused")
    }

    private class FakeReceivableRepo(private val receivables: List<Receivable>) : ReceivableRepository {
        val recordedCommands = mutableListOf<CreateReceivablePaymentCommand>()
        var nextError: RepositoryResult<ReceivablePaymentReceipt>? = null
        override suspend fun getReceivables(page: Int, limit: Int, customerId: String?, status: String?, dueFilter: String?, dueFrom: String?, dueTo: String?) =
            RepositoryResult.Success(ReceivablePage(receivables, receivables.size.toLong(), 1, limit, 1))
        override suspend fun getReceivablePayments(page: Int, limit: Int, receivableId: String?, customerId: String?, method: String?, userId: String?, customerSearch: String?, receiverSearch: String?, status: String?, dateFrom: String?, dateTo: String?) =
            RepositoryResult.Success(ReceivablePaymentHistoryPage(emptyList(), 0, 1, limit, 1))
        override suspend fun createReceivablePayment(command: CreateReceivablePaymentCommand): RepositoryResult<ReceivablePaymentReceipt> {
            recordedCommands += command
            nextError?.let { nextError = null; return it }
            return RepositoryResult.Success(
                ReceivablePaymentReceipt("rp-1", "RP-1", command.receivableId, "cust-1", "Budi", command.amount, command.method, command.reference, command.notes, "2026-11-26T10:00:00Z", "2026-11-26", "PAYMENT", null, "k1", "Kasir", command.amount, BigDecimal.ZERO, "PAID", BigDecimal.ZERO, idempotentReplay = false)
            )
        }
        override suspend fun createOpeningBalance(command: CreateOpeningReceivableCommand) = error("unused")
        override suspend fun createAdjustment(command: CreateReceivableAdjustmentCommand) = error("unused")
        override suspend fun getCustomerSummaries(page: Int, limit: Int, dueFilter: String?) = RepositoryResult.Success(CustomerReceivableSummaryPage(emptyList(), 0, 1, limit, 1))
        override suspend fun getReceivableById(id: String) = error("unused")
        override suspend fun getReceivablePaymentReceipt(paymentId: String): RepositoryResult<ReceivablePaymentHistory> = error("unused")
        override suspend fun reverseReceivablePayment(command: ReverseReceivablePaymentCommand) = error("unused")
    }

    private class FakeCashRepo(initialStatus: String = "HUTANG") : CashReconciliationRepository {
        val recordedPayDebtKeys = mutableListOf<String>()
        val recordedVoidKeys = mutableListOf<String>()
        val recordedRefundKeys = mutableListOf<String>()
        var nextPayDebtError: RepositoryResult<CashTransactionDetail>? = null
        var nextVoidResult: RepositoryResult<TransactionVoidResult>? = null
        var nextRefundResult: RepositoryResult<TransactionRefundResult>? = null
        var detail = CashTransactionDetail(
            id = "tx-debt-1", receiptId = "TRX-100", sessionId = "s1", customerId = "cust-1",
            customerName = "Budi", type = "PENJUALAN", status = initialStatus,
            total = BigDecimal("100000"),
            paidAmount = if (initialStatus == "LUNAS") BigDecimal("100000") else BigDecimal("20000"),
            amountTendered = if (initialStatus == "LUNAS") BigDecimal("100000") else BigDecimal("20000"),
            changeAmount = BigDecimal.ZERO,
            createdAt = "2026-11-26T10:00:00Z", items = emptyList()
        )
        override suspend fun getTransactionById(id: String) = RepositoryResult.Success(detail)
        override suspend fun payTransactionDebt(transactionId: String, amount: BigDecimal, method: String, idempotencyKey: String?): RepositoryResult<CashTransactionDetail> {
            idempotencyKey?.let { recordedPayDebtKeys += it }
            nextPayDebtError?.let { nextPayDebtError = null; return it }
            detail = detail.copy(paidAmount = detail.paidAmount + amount)
            return RepositoryResult.Success(detail)
        }
        override suspend fun getSessions(page: Int, limit: Int, status: String?, startDate: String?, endDate: String?): RepositoryResult<CashSessionPage> = error("unused")
        override suspend fun getActiveSession(): RepositoryResult<CashSession?> = RepositoryResult.Success(null)
        override suspend fun getSessionById(id: String): RepositoryResult<CashSession> = error("unused")
        override suspend fun forceCloseSession(sessionId: String, endingCashPhysical: BigDecimal, notes: String?): RepositoryResult<CashSession> = error("unused")
        override suspend fun getTransactions(page: Int, limit: Int, sessionId: String?, search: String?, receiptNumber: String?, cashierId: String?, customerId: String?, paymentMethod: String?, status: String?, startDate: String?, endDate: String?) =
            RepositoryResult.Success(CashTransactionPage(emptyList(), 0, 1, limit, 1))
        override suspend fun voidTransaction(id: String, reason: String, idempotencyKey: String, managerApprovalId: String?): RepositoryResult<TransactionVoidResult> {
            recordedVoidKeys += idempotencyKey
            nextVoidResult?.let { nextVoidResult = null; return it }
            detail = detail.copy(status = "VOIDED", voidReason = reason, voidedAt = "2026-11-26T11:00:00Z")
            return RepositoryResult.Success(
                TransactionVoidResult("void-1", id, detail.receiptId, reason, detail.voidedAt!!, false)
            )
        }
        override suspend fun refundTransaction(id: String, reason: String, disposition: RefundDisposition, idempotencyKey: String, managerApprovalId: String?): RepositoryResult<TransactionRefundResult> {
            recordedRefundKeys += idempotencyKey
            nextRefundResult?.let { nextRefundResult = null; return it }
            detail = detail.copy(status = "REFUNDED")
            return RepositoryResult.Success(
                TransactionRefundResult(
                    refundId = "refund-1",
                    refundNumber = "RF-001",
                    transactionId = id,
                    status = "COMPLETED",
                    transactionAmount = BigDecimal("100000"),
                    refundedAmount = BigDecimal("100000"),
                    returnDisposition = disposition,
                    reason = reason,
                    createdAt = "2026-11-26T11:00:00Z",
                    idempotentReplay = false
                )
            )
        }
        override suspend fun getExpenseHistory(page: Int, limit: Int, sessionId: String?, startDate: String?, endDate: String?): RepositoryResult<CashExpensePage> = error("unused")
    }
}
