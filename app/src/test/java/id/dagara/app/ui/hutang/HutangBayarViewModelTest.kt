package id.dagara.app.ui.hutang

import org.junit.Assert.assertNull
import id.dagara.app.data.repository.RepositoryResult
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HutangBayarViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun partialMultipleNotesFullAndInvalidAmountsValidateProperly() = runTest {
        val repo = FakeHutangPurchasingRepository()
        val vm = HutangBayarViewModel(
            supplierId = "sup-1",
            purchasingRepository = repo,
            todayProvider = { hutangPreviewToday },
            keyGenerator = { "batch-key-fixed" },
        )
        advanceUntilIdle()

        // Default: semua nota terpilih & lunasi semua (32.000.000)
        assertEquals(32_000_000L, vm.uiState.value.enteredAmount)
        assertEquals(0L, vm.uiState.value.preview.remainingAfterPayment)
        assertTrue(vm.uiState.value.canSubmit)

        // Preset Lewat tempo (6.5jt + 6jt = 12.5jt)
        vm.selectPresetOverdue()
        assertEquals(12_500_000L, vm.uiState.value.enteredAmount)
        assertEquals(19_500_000L, vm.uiState.value.preview.remainingAfterPayment)

        // Jumlah 0 -> error
        vm.onAmountChanged("0")
        assertNotNull(vm.uiState.value.validationError)
        assertFalse(vm.uiState.value.canSubmit)

        // Melebihi total -> error
        vm.onAmountChanged("99000000")
        assertTrue(vm.uiState.value.validationError!!.contains("lebih besar"))
        assertFalse(vm.uiState.value.canSubmit)

        // Batalkan semua nota -> error
        vm.toggleSelectAll()
        assertTrue(vm.uiState.value.validationError!!.contains("Pilih minimal satu nota"))

        // Pilih ulang & lunasi semua
        vm.toggleSelectAll()
        vm.selectPresetFull()
        assertEquals(32_000_000L, vm.uiState.value.enteredAmount)
        assertTrue(vm.uiState.value.canSubmit)
    }

    @Test
    fun offlineBlocksSubmission() = runTest {
        val repo = FakeHutangPurchasingRepository()
        val vm = HutangBayarViewModel(
            supplierId = "sup-1",
            purchasingRepository = repo,
            todayProvider = { hutangPreviewToday },
        )
        advanceUntilIdle()

        vm.setOnlineForTesting(false)
        assertFalse(vm.uiState.value.canSubmit)
        vm.submit()
        advanceUntilIdle()
        assertEquals(0, repo.batchCallCount)
        assertNull(vm.uiState.value.submitError)
    }

    @Test
    fun doubleTapSendsOnlyOneRequest_andAnUnclearResultLocksTheFormUntilItIsSettled() = runTest {
        val repo = FakeHutangPurchasingRepository()
        var seq = 0
        val vm = HutangBayarViewModel(
            supplierId = "sup-1",
            purchasingRepository = repo,
            todayProvider = { hutangPreviewToday },
            keyGenerator = { "key-${++seq}" },
        )
        advanceUntilIdle()

        val gate = CompletableDeferred<Unit>()
        repo.pendingBatchGate = gate
        repo.batchResultProvider = {
            RepositoryResult.Exception(RuntimeException("timeout"))
        }

        vm.submit()
        vm.submit() // tekan dua kali saat masih mengirim
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, repo.batchCallCount)
        val firstKey = repo.batchCommands.first().idempotencyKey
        assertNotNull(firstKey)

        // Isian terkunci selama belum pasti.
        val locked = vm.uiState.value
        assertTrue(locked.isUncertain)
        vm.onAmountChanged("1")
        vm.selectPresetFull()
        vm.onMethodChanged(HutangPaymentMethod.QRIS)
        vm.onNotesChanged("x")
        vm.toggleSelectAll()
        vm.toggleInvoice(locked.invoices.first().id)
        assertEquals(locked, vm.uiState.value)

        // Periksa lagi mengirim ulang isi dan kunci yang sama.
        repo.pendingBatchGate = null
        repo.batchResultProvider = null
        var succeeded = false
        vm.submit { succeeded = true }
        advanceUntilIdle()

        assertTrue(succeeded)
        assertEquals(2, repo.batchCallCount)
        assertEquals(firstKey, repo.batchCommands[1].idempotencyKey)
        assertEquals(repo.batchCommands[0], repo.batchCommands[1])
        assertFalse(vm.uiState.value.isUncertain)
    }
}
