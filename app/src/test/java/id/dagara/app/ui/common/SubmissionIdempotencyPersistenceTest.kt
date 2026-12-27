package id.dagara.app.ui.common

import id.dagara.app.data.local.database.PendingSubmissionRecord
import id.dagara.app.data.local.database.PendingSubmissionScopes
import id.dagara.app.data.local.database.PendingSubmissionStatus
import id.dagara.app.data.local.database.PendingSubmissionStore
import id.dagara.app.data.local.database.RoomPendingSubmissionStore
import id.dagara.app.data.model.CreateOpeningPayableCommand
import id.dagara.app.data.model.CreatePayableAdjustmentCommand
import id.dagara.app.data.model.CreatePurchaseCommand
import id.dagara.app.data.model.CreateSupplierPaymentCommand
import id.dagara.app.data.model.PurchaseDetail
import id.dagara.app.data.model.PurchaseReceipt
import id.dagara.app.data.model.PurchaseSummaryPage
import id.dagara.app.data.model.Supplier
import id.dagara.app.data.model.SupplierPage
import id.dagara.app.data.model.SupplierPayable
import id.dagara.app.data.model.SupplierPayablePage
import id.dagara.app.data.model.SupplierPaymentReceipt
import id.dagara.app.data.repository.PurchasingRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.payables.SupplierDebtDetailViewModel
import id.dagara.app.ui.payables.SupplierDebtViewModel
import id.dagara.app.ui.payables.SupplierPaymentMethod
import java.io.IOException
import java.math.BigDecimal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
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
}
