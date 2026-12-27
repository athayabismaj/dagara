package id.dagara.app.ui.hutang.batal

import id.dagara.app.data.local.database.PendingSubmissionScopes
import id.dagara.app.data.model.SupplierPaymentEntry
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.hutang.FakeHutangPurchasingRepository
import id.dagara.app.ui.hutang.HutangDetailViewModel
import id.dagara.app.ui.hutang.HutangTab
import id.dagara.app.ui.hutang.HutangViewModel
import id.dagara.app.ui.hutang.hutangPreviewToday
import id.dagara.app.ui.hutang.sampleHutangPayments
import id.dagara.app.ui.transaksi.detail.PhoneStore
import java.io.IOException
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
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Pembatalan pembayaran hutang supplier yang jawabannya hilang. */
@OptIn(ExperimentalCoroutinesApi::class)
class BatalHutangTest {
    @Before fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private val phone = PhoneStore()
    private val sent = mutableListOf<Triple<String, String, String>>()
    private var answer: RepositoryResult<SupplierPaymentEntry>? = null
    private val repository = FakeHutangPurchasingRepository().apply {
        reverseResultProvider = { id, reason, key ->
            sent += Triple(id, reason, key)
            answer ?: RepositoryResult.Success(sampleHutangPayments().first().copy(entryType = "REVERSAL", reversesPaymentId = id))
        }
    }

    private val payment = sampleHutangPayments().first { !it.isReversed }

    private fun list() = HutangViewModel(
        repository, null, initialTab = HutangTab.PEMBAYARAN, todayProvider = { hutangPreviewToday }, pendingSubmissionStore = phone,
    )

    private fun detail() = HutangDetailViewModel(payment.supplierId, repository, todayProvider = { hutangPreviewToday }, pendingSubmissionStore = phone)

    /** Halaman dibuka dari awal, seperti setelah aplikasi mati. */
    private class Page(val open: (SupplierPaymentEntry) -> Unit, val confirm: (String) -> Unit, val checkAgain: () -> Unit, val cancel: () -> SupplierCancelState?)

    private fun TestScope.page(isDetail: Boolean): Page = if (isDetail) {
        val vm = detail()
        Page(vm::openCancelDialog, vm::confirmCancelPayment, vm::checkCancelAgain) { vm.uiState.value.cancel }
    } else {
        val vm = list()
        Page(vm::openCancelDialog, vm::confirmCancelPayment, vm::checkCancelAgain) { vm.uiState.value.cancel }
    }.also { advanceUntilIdle() }

    private fun TestScope.cancel(isDetail: Boolean, reason: String): Page = page(isDetail).also {
        it.open(payment)
        advanceUntilIdle()
        it.confirm(reason)
        advanceUntilIdle()
    }

    private val unclear = listOf<RepositoryResult<SupplierPaymentEntry>>(
        RepositoryResult.Exception(IOException("terputus")),
        RepositoryResult.Error("NETWORK_TIMEOUT", "x"),
        RepositoryResult.Error("SERVICE_UNAVAILABLE", "x", httpStatus = 503),
        RepositoryResult.Error("CONFLICT", "x", httpStatus = 409),
    )

    @Test fun `setelah aplikasi mati kunci dan alasannya tetap sama`() = runTest {
        for (lost in unclear) for (isDetail in listOf(false, true)) for (isReopenedInDetail in listOf(false, true)) {
            phone.records.clear()
            sent.clear()
            answer = lost
            val first = cancel(isDetail, "Salah nominal")
            assertNotNull("$lost", first.cancel()!!.uncertain)

            val reopened = page(isReopenedInDetail)
            reopened.open(payment)
            advanceUntilIdle()
            assertEquals("Salah nominal", reopened.cancel()!!.uncertain!!.cancellation.reason)
            reopened.confirm("Dobel catat")
            advanceUntilIdle()
            assertEquals("alasan lain tidak boleh terkirim", 1, sent.size)

            answer = null
            reopened.checkAgain()
            advanceUntilIdle()
            assertEquals(2, sent.size)
            assertEquals(sent[0], sent[1])
            assertNull(reopened.cancel())
            assertTrue(phone.records.isEmpty())
        }
    }

    @Test fun `catatan sudah ada di HP sebelum kiriman berangkat`() = runTest {
        var saved = -1
        repository.reverseResultProvider = { _, _, _ ->
            saved = phone.records.size
            RepositoryResult.Exception(IOException("terputus"))
        }
        cancel(isDetail = false, "Salah nominal")
        assertEquals(1, saved)
        assertTrue(PendingSubmissionScopes.neverExpires(phone.records.keys.single()))
    }

    @Test fun `gagal menyimpan catatan berarti tidak dikirim`() = runTest {
        phone.isFull = true
        val page = cancel(isDetail = false, "Salah nominal")
        assertTrue(sent.isEmpty())
        assertEquals("Belum bisa disimpan di HP ini. Coba lagi.", page.cancel()!!.error)
    }

    @Test fun `ditolak dengan jelas melepas isian dan memakai kunci baru`() = runTest {
        answer = RepositoryResult.Error("SUPPLIER_PAYMENT_NOT_REVERSIBLE", "Pembayaran ini tidak bisa dibatalkan.", httpStatus = 409)
        val page = cancel(isDetail = false, "Salah nominal")
        assertNull(page.cancel()!!.uncertain)
        assertEquals("Pembayaran ini tidak bisa dibatalkan.", page.cancel()!!.error)
        page.confirm("Dobel catat")
        advanceUntilIdle()
        assertNotEquals(sent[0].third, sent[1].third)
        assertTrue(phone.records.isEmpty())
    }

    @Test fun `sudah batal setelah jawaban hilang berarti selesai`() = runTest {
        answer = unclear.first()
        val page = cancel(isDetail = false, "Salah nominal")
        answer = RepositoryResult.Error("SUPPLIER_PAYMENT_ALREADY_REVERSED", "x", httpStatus = 409)
        page.checkAgain()
        advanceUntilIdle()
        assertNull(page.cancel())
        assertTrue(phone.records.isEmpty())
    }

    @Test fun `masuk ulang setelah jawaban hilang tidak melepas kiriman`() = runTest {
        answer = unclear.first()
        val page = cancel(isDetail = false, "Salah nominal")
        for (code in listOf("UNAUTHORIZED" to 401, "RATE_LIMITED" to 429, "CONFLICT" to 409)) {
            answer = RepositoryResult.Error(code.first, "x", httpStatus = code.second)
            page.checkAgain()
            advanceUntilIdle()
            assertNotNull(code.first, page.cancel()!!.uncertain)
        }
        assertEquals(1, sent.toSet().size)
    }

    @Test fun `pemberitahuan di daftar membuka pembatalan yang belum pasti`() = runTest {
        answer = unclear.first()
        cancel(isDetail = true, "Salah nominal")
        val vm = list()
        advanceUntilIdle()
        assertEquals(payment.supplierName, vm.uiState.value.uncertainCancellations.single().cancellation.partyName)
        // Server ternyata sudah membatalkannya.
        repository.paymentDetailById = mapOf(payment.id to payment.copy(isReversed = true, reversedAt = "2026-12-10T16:05:00"))
        vm.openUncertainCancellation(payment.id)
        advanceUntilIdle()
        assertNotNull(vm.uiState.value.cancel!!.uncertain)
        answer = null
        vm.checkCancelAgain()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.uncertainCancellations.isEmpty())
        assertEquals("Pembayaran dibatalkan.", vm.uiState.value.feedbackMessage)
    }

    @Test fun `ketuk dua kali hanya mengirim sekali`() = runTest {
        val page = page(isDetail = false)
        page.open(payment)
        advanceUntilIdle()
        page.confirm("Salah nominal")
        page.confirm("Salah nominal")
        advanceUntilIdle()
        assertEquals(1, sent.size)
    }
}
