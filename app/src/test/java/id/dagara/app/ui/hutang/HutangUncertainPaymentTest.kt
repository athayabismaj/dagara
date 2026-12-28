package id.dagara.app.ui.hutang

import id.dagara.app.data.local.database.PendingSubmissionRecord
import id.dagara.app.data.local.database.PendingSubmissionStatus
import id.dagara.app.data.model.BatchSupplierPaymentReceipt
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.produk.form.FakeStore
import java.io.IOException
import java.math.BigDecimal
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Bayar hutang supplier memakai pengaman yang sama dengan bayar piutang. */
@OptIn(ExperimentalCoroutinesApi::class)
class HutangUncertainPaymentTest {
    private val dispatcher = StandardTestDispatcher()
    private var store = FakeStore()
    private var repository = FakeHutangPurchasingRepository()
    private var keys = 0

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.open(noteId: String? = null): HutangBayarViewModel = HutangBayarViewModel(
        supplierId = "sup-1",
        initialPayableId = noteId,
        purchasingRepository = repository,
        pendingSubmissionStore = store,
        todayProvider = { hutangPreviewToday },
        keyGenerator = { "kunci-${++keys}" },
    ).also { advanceUntilIdle() }

    private fun TestScope.submit(vm: HutangBayarViewModel) {
        vm.submit()
        advanceUntilIdle()
    }

    @Test
    fun changingTheFormAfterAnUnclearAnswer_resendsTheSamePayment() = runTest(dispatcher) {
        val unclear = listOf<RepositoryResult<BatchSupplierPaymentReceipt>>(
            RepositoryResult.Exception(IOException("terputus")),
            RepositoryResult.Error("NETWORK_TIMEOUT", "x"),
            RepositoryResult.Error("INTERNAL_SERVER_ERROR", "x", httpStatus = 500),
            RepositoryResult.Error("SERVICE_UNAVAILABLE", "x", httpStatus = 503),
            RepositoryResult.Error("CONFLICT", "x", httpStatus = 409),
        )
        for (answer in unclear) {
            for (isReopened in listOf(false, true)) {
                store = FakeStore()
                repository = FakeHutangPurchasingRepository()
                repository.batchResultProvider = { answer }
                var vm = open()
                vm.onAmountChanged("400")
                submit(vm)
                if (isReopened) vm = open(noteId = repository.payables.last().id)
                repository.batchResultProvider = null
                vm.onAmountChanged("500")
                vm.onMethodChanged(HutangPaymentMethod.TRANSFER)
                submit(vm)
                assertEquals("$answer, dibuka ulang=$isReopened", repository.batchCommands[0], repository.batchCommands[1])
                assertTrue(store.records.isEmpty())
            }
        }
    }

    @Test
    fun aReusedKey_stopsSendingAndPointsToTheHistory() = runTest(dispatcher) {
        for (isRecheck in listOf(false, true)) {
            store = FakeStore()
            repository = FakeHutangPurchasingRepository()
            val vm = open()
            vm.onAmountChanged("400")
            if (isRecheck) {
                repository.batchResultProvider = { RepositoryResult.Exception(IOException("terputus")) }
                submit(vm)
            }
            repository.batchResultProvider = { RepositoryResult.Error("IDEMPOTENCY_KEY_REUSED", "x", httpStatus = 409) }
            submit(vm)
            assertTrue(vm.uiState.value.historyNotice.orEmpty().contains("dulu sebelum mencatat lagi"))
            assertEquals(null, vm.uiState.value.submitError)
            assertEquals(400L, vm.uiState.value.enteredAmount)
            assertEquals("tidak mengirim sendiri", if (isRecheck) 2 else 1, repository.batchCommands.size)
            assertTrue(store.records.isEmpty())
        }
    }

    @Test
    fun paymentLeftByTheReleasedVersion_isStillSentWithItsOwnKeyAndContent() = runTest(dispatcher) {
        // Bentuk ini ditulis oleh versi 1a484e73 (main) dan tidak boleh berubah.
        store.records[RELEASED_SCOPE] = PendingSubmissionRecord(
            scope = RELEASED_SCOPE, idempotencyKey = "sup-batch-lama", intentJson = RELEASED_JSON,
            status = PendingSubmissionStatus.IN_FLIGHT, createdAt = 1L, updatedAt = 1L,
        )
        submit(open())
        val sent = repository.batchCommands.single()
        assertEquals("sup-batch-lama", sent.idempotencyKey)
        assertEquals(0, BigDecimal(400).compareTo(sent.amount))
        assertEquals("BCA 01", sent.reference)
        assertEquals(1, sent.payableIds.size)
        assertTrue(store.records.isEmpty())
    }

    @Test
    fun recordFormat_isTheReleasedOne() = runTest(dispatcher) {
        repository.batchResultProvider = { RepositoryResult.Error("NETWORK_TIMEOUT", "x") }
        val vm = open(noteId = NOTE)
        vm.onAmountChanged("400")
        vm.onMethodChanged(HutangPaymentMethod.TRANSFER)
        vm.onReferenceChanged(" BCA 01")
        submit(vm)
        val record = store.records.values.single()
        assertEquals(RELEASED_SCOPE, record.scope)
        assertEquals("sup-batch-kunci-1", record.idempotencyKey)
        assertEquals(RELEASED_JSON, record.intentJson)
    }

    private companion object {
        val NOTE = sampleHutangPayables().first { it.supplierId == "sup-1" }.id
        const val RELEASED_SCOPE = "supplier-pay:supplier:sup-1:batch"
        val RELEASED_JSON =
            """{"supplierId":"sup-1","amount":400,"method":"transfer","reference":"BCA 01","notes":"","payableIds":["$NOTE"]}"""
    }
}
