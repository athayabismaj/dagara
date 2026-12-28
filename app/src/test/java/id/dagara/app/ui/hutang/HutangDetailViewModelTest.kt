package id.dagara.app.ui.hutang

import id.dagara.app.data.repository.RepositoryResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HutangDetailViewModelTest {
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
    fun openedFromTheHistoryButton_startsAtThePayments() = runTest {
        val vm = HutangDetailViewModel("sup-1", FakeHutangPurchasingRepository(), startsAtPayments = true)
        advanceUntilIdle()
        assertEquals(HutangDetailSegment.PEMBAYARAN, vm.uiState.value.activeSegment)
    }

    @Test
    fun loadsInvoicesAndPaymentsAndHandlesReversalErrors() = runTest {
        val repo = FakeHutangPurchasingRepository()
        val vm = HutangDetailViewModel(
            supplierId = "sup-1",
            purchasingRepository = repo,
            capabilities = HutangCapabilities(canManagePayables = true),
            todayProvider = { hutangPreviewToday },
            keyGenerator = { "det-rev-1" },
        )
        advanceUntilIdle()

        assertEquals("PT Semen Nusantara", vm.uiState.value.supplierName)
        assertEquals(3, vm.uiState.value.activeInvoices.size)
        assertEquals(32_000_000L, vm.uiState.value.totalRemaining)
        assertEquals(12_500_000L, vm.uiState.value.overdueAmount)
        assertEquals(1, vm.uiState.value.visiblePayments.size)

        vm.selectSegment(HutangDetailSegment.PEMBAYARAN)
        assertEquals(HutangDetailSegment.PEMBAYARAN, vm.uiState.value.activeSegment)

        val payment = vm.uiState.value.visiblePayments.first()
        vm.openPaymentDetail(payment)
        advanceUntilIdle()
        vm.openCancelDialog(payment)

        repo.reverseResultProvider = { _, _, _ ->
            RepositoryResult.Error(
                code = "SUPPLIER_PAYMENT_NOT_LATEST",
                message = "blocked",
                details = supplierNotLatestDetails("PO-28112026-004", "SPY-99"),
                httpStatus = 409,
            )
        }
        vm.confirmCancelPayment("Alasan pembatalan valid")
        advanceUntilIdle()
        assertTrue(vm.uiState.value.cancel!!.error!!.contains("PO-28112026-004"))

        repo.reverseResultProvider = { _, _, _ ->
            RepositoryResult.Error(
                code = "SUPPLIER_PAYMENT_PART_OF_BATCH",
                message = "batch",
                details = supplierPartOfBatchDetails("sp-batch-1", "SPY-19122026-003"),
                httpStatus = 409,
            )
        }
        vm.confirmCancelPayment("Alasan pembatalan valid")
        advanceUntilIdle()
        assertNull(vm.uiState.value.cancel)
        assertEquals("sp-batch-1", vm.uiState.value.selectedPayment?.id)

        vm.openCancelDialog(payment)
        repo.reverseResultProvider = null
        vm.confirmCancelPayment("Alasan pembatalan valid")
        advanceUntilIdle()
        assertEquals("Pembayaran dibatalkan.", vm.uiState.value.feedbackMessage)
    }
}
