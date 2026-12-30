package id.dagara.app.ui.hutang

import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.keuangan.shared.TagihanPaymentMethodFilter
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

@OptIn(ExperimentalCoroutinesApi::class)
class HutangViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        HutangTabMemory.lastTab = HutangTab.TAGIHAN
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun loadsSuppliersAgingMergedOver60AndPaymentsAndRemembersTab() = runTest {
        val repo = FakeHutangPurchasingRepository()
        val reports = FakePayablesAgingReportsRepository()
        val vm = HutangViewModel(
            purchasingRepository = repo,
            reportsRepository = reports,
            capabilities = HutangCapabilities(canManagePayables = true),
            todayProvider = { hutangPreviewToday },
        )
        advanceUntilIdle()

        val s = vm.uiState.value
        assertEquals(3, s.suppliers.size)
        assertEquals(5_500_000L, s.agingBuckets.over60) // 3jt + 2.5jt
        assertTrue("Tab Pembayaran belum dimuat sebelum dibuka", s.allPeriodPayments.isEmpty())

        vm.selectTab(HutangTab.PEMBAYARAN)
        advanceUntilIdle()
        assertEquals(HutangTab.PEMBAYARAN, HutangTabMemory.lastTab)
        assertEquals(3, vm.uiState.value.allPeriodPayments.size)

        vm.applyPaymentFilter(s.paymentFilter.copy(actorUserId = "usr-1", method = TagihanPaymentMethodFilter.TRANSFER))
        advanceUntilIdle()
        assertEquals("usr-1", repo.lastActorFilter)
        assertEquals("transfer", repo.lastMethodFilter)
    }

    @Test
    fun agingErrorCanBeRetried() = runTest {
        val repo = FakeHutangPurchasingRepository()
        val reports = FakePayablesAgingReportsRepository(
            reportResult = RepositoryResult.Error("SERVER", "Gagal"),
        )
        val vm = HutangViewModel(repo, reports, capabilities = HutangCapabilities(canManagePayables = true))
        advanceUntilIdle()
        assertNotNull(vm.uiState.value.agingError)

        reports.reportResult = FakePayablesAgingReportsRepository().reportResult
        vm.retryAging()
        advanceUntilIdle()
        assertNull(vm.uiState.value.agingError)
        assertTrue(vm.uiState.value.agingLoaded)
        assertEquals(2, reports.agingCalls)
    }

    @Test
    fun reverseSuccessNotLatestAndPartOfBatchAreHandledByCode() = runTest {
        val repo = FakeHutangPurchasingRepository()
        val reports = FakePayablesAgingReportsRepository()
        val vm = HutangViewModel(
            purchasingRepository = repo,
            reportsRepository = reports,
            capabilities = HutangCapabilities(canManagePayables = true),
            keyGenerator = { "rev-fixed" },
        )
        advanceUntilIdle()

        val target = sampleHutangPayments().first()
        vm.openPaymentDetail(target)
        advanceUntilIdle()
        vm.openCancelDialog(target)

        // 1. SUPPLIER_PAYMENT_NOT_LATEST
        repo.reverseResultProvider = { _, _, _ ->
            RepositoryResult.Error(
                code = "SUPPLIER_PAYMENT_NOT_LATEST",
                message = "raw backend msg",
                details = supplierNotLatestDetails("PO-20112026-001", "SPY-20122026-011"),
                httpStatus = 409,
            )
        }
        vm.confirmCancelPayment("Salah input nominal")
        advanceUntilIdle()
        assertTrue(vm.uiState.value.cancel!!.error!!.contains("PO-20112026-001"))
        assertEquals(1, vm.uiState.value.cancel!!.blockers.size)

        // 2. SUPPLIER_PAYMENT_PART_OF_BATCH -> buka pembayaran induk
        repo.reverseResultProvider = { _, _, _ ->
            RepositoryResult.Error(
                code = "SUPPLIER_PAYMENT_PART_OF_BATCH",
                message = "raw",
                details = supplierPartOfBatchDetails("sp-batch-1", "SPY-19122026-003"),
                httpStatus = 409,
            )
        }
        vm.confirmCancelPayment("Salah input nominal")
        advanceUntilIdle()
        assertNull(vm.uiState.value.cancel)
        assertEquals("sp-batch-1", vm.uiState.value.selectedPayment?.id)
        assertTrue(vm.uiState.value.feedbackMessage!!.contains("SPY-19122026-003"))

        // 3. Sukses
        vm.openCancelDialog(target)
        repo.reverseResultProvider = null
        vm.confirmCancelPayment("Salah input nominal")
        advanceUntilIdle()
        assertNull(vm.uiState.value.selectedPayment)
        assertEquals("Pembayaran dibatalkan.", vm.uiState.value.feedbackMessage)
    }
}
