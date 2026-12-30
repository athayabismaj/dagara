package id.dagara.app.ui.piutang.batal

import id.dagara.app.data.local.database.PendingSubmissionScopes
import id.dagara.app.data.model.CashLocation
import id.dagara.app.data.model.ReceivablePaymentHistory
import id.dagara.app.ui.piutang.PiutangCapabilities
import id.dagara.app.ui.piutang.PiutangDetailViewModel
import id.dagara.app.ui.piutang.PiutangTab
import id.dagara.app.ui.piutang.PiutangViewModel
import id.dagara.app.ui.piutang.batal.CancelTestServer.Companion.cashPayment
import id.dagara.app.ui.piutang.samplePiutangPayments
import id.dagara.app.ui.transaksi.detail.PhoneStore
import java.time.LocalDate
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Pemilik membatalkan cicilan tunai: uangnya diambil dari laci mana. */
@OptIn(ExperimentalCoroutinesApi::class)
class BatalCicilanTest {
    @Before fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private val phone = PhoneStore()
    private val owner = PiutangCapabilities(canManageReceivables = true)
    private val today = LocalDate.of(2026, 12, 27)

    private fun CancelTestServer.page() = PiutangViewModel(
        receivables, null, capabilities = owner, initialTab = PiutangTab.PEMBAYARAN, todayProvider = { today },
        pendingSubmissionStore = phone, cashReconciliationRepository = shifts,
    )

    private fun TestScope.open(vm: PiutangViewModel, payment: ReceivablePaymentHistory) {
        advanceUntilIdle()
        vm.openPaymentDetail(payment)
        vm.openCancelDialog(payment)
        advanceUntilIdle()
    }

    private val PiutangViewModel.cancel get() = uiState.value.cancel

    @Test fun `shift penerima masih terbuka menjadi bawaan dan kasnya berkurang`() = runTest {
        val payment = cashPayment("s-sari")
        val server = CancelTestServer(payment)
        val vm = server.page()
        open(vm, payment)
        val cash = vm.cancel!!.cash!!
        assertEquals(CashSource.Drawer("s-sari"), cash.selected)
        assertEquals(OpenDrawer("s-sari", "Sari", "Toko Pusat · KSR-01", 300_000), cash.drawers.first())
        assertFalse("server akan tetap mengambilnya dari laci Sari", cash.canBeOutside)

        vm.confirmCancelPayment("Salah nominal")
        advanceUntilIdle()
        assertEquals("s-sari", server.sent.single().cashSessionId)
        assertEquals(100_000L, server.drawers.getValue("s-sari").expected)
        assertNull(vm.cancel)
        assertEquals("Pembayaran dibatalkan", vm.uiState.value.notice?.title)
        assertEquals("Kas shift Sari berkurang Rp 200.000.", vm.uiState.value.cashNote)
        assertTrue(phone.records.isEmpty())
    }

    @Test fun `shift penerima sudah ditutup tidak punya bawaan`() = runTest {
        for (batch in listOf(false, true)) {
            val payment = cashPayment("s-tutup", batch = batch)
            val server = CancelTestServer(payment)
            val vm = server.page()
            open(vm, payment)
            assertNull(vm.cancel!!.cash!!.selected)
            vm.confirmCancelPayment("Salah nominal")
            advanceUntilIdle()
            assertTrue("tidak terkirim tanpa pilihan", server.sent.isEmpty())
            assertEquals("Pilih dulu uangnya diambil dari mana.", vm.cancel!!.error)

            vm.chooseCashSource(CashSource.Drawer("s-andi"))
            assertNull("laci Andi hanya Rp 50.000", vm.cancel!!.cash!!.selected)
            vm.chooseCashSource(CashSource.Drawer("s-sari"))
            vm.confirmCancelPayment("Salah nominal")
            advanceUntilIdle()
            assertEquals("s-sari", server.sent.single().cashSessionId)
            assertEquals(100_000L, server.drawers.getValue("s-sari").expected)
        }
    }

    @Test fun `bukan dari laci tidak mengurangi kas dan ditandai di daftar`() = runTest {
        val payment = cashPayment("s-tutup")
        val server = CancelTestServer(payment)
        val vm = server.page()
        open(vm, payment)
        vm.chooseCashSource(CashSource.Outside)
        vm.confirmCancelPayment("Salah nominal")
        advanceUntilIdle()
        assertNull(server.sent.single().cashSessionId)
        assertEquals(300_000L, server.drawers.getValue("s-sari").expected)
        assertEquals("Uangnya bukan dari laci, jadi kas shift tidak berkurang.", vm.uiState.value.cashNote)
        assertEquals(setOf("p-1"), vm.uiState.value.outsideDrawerIds)

        val detail = PiutangDetailViewModel("cust-1", server.receivables, capabilities = owner, todayProvider = { today })
        advanceUntilIdle()
        assertEquals(setOf("p-1"), detail.uiState.value.outsideDrawerIds)
    }

    @Test fun `tunai yang diterima pemilik tidak pernah masuk laci`() = runTest {
        val payment = cashPayment(null).copy(cashLocation = CashLocation.OUTSIDE_DRAWER)
        val server = CancelTestServer(payment)
        val vm = server.page()
        open(vm, payment)
        assertEquals(CashSource.Outside, vm.cancel!!.cash!!.selected)
        vm.confirmCancelPayment("Salah nominal")
        advanceUntilIdle()
        assertNull(server.sent.single().cashSessionId)
        assertEquals(300_000L, server.drawers.getValue("s-sari").expected)
    }

    @Test fun `transfer tidak bertanya soal laci`() = runTest {
        val payment = samplePiutangPayments().first()
        val server = CancelTestServer(payment)
        val vm = server.page()
        open(vm, payment)
        assertNull(vm.cancel!!.cash)
        vm.confirmCancelPayment("Salah nominal")
        advanceUntilIdle()
        assertNull(server.sent.single().cashSessionId)
        assertEquals("Pembayaran dibatalkan", vm.uiState.value.notice?.title)
        assertNull(vm.uiState.value.cashNote)
    }

    @Test fun `ketuk dua kali hanya mengirim sekali`() = runTest {
        val payment = cashPayment("s-sari")
        val server = CancelTestServer(payment)
        val vm = server.page()
        open(vm, payment)
        repeat(2) { vm.confirmCancelPayment("Salah nominal") }
        advanceUntilIdle()
        assertEquals(1, server.sent.size)
    }

    @Test fun `jawaban hilang memakai kunci dan shift yang sama walau aplikasi mati`() = runTest {
        for (wasSaved in listOf(true, false)) {
            phone.records.clear()
            val payment = cashPayment("s-tutup")
            val server = CancelTestServer(payment)
            var vm = server.page()
            open(vm, payment)
            vm.chooseCashSource(CashSource.Drawer("s-sari"))
            server.loseNextAnswer = wasSaved
            vm.confirmCancelPayment("Salah nominal")
            advanceUntilIdle()
            assertNotNull(vm.cancel!!.uncertain)
            // Tidak bisa diganti atau dikirim lagi sebagai pembatalan baru.
            vm.chooseCashSource(CashSource.Outside)
            vm.confirmCancelPayment("Alasan lain")
            advanceUntilIdle()
            assertEquals(1, server.sent.size)

            vm = server.page()
            advanceUntilIdle()
            val notice = vm.uiState.value.uncertainCancellations.single()
            assertEquals("Laci Sari", notice.sourceText)
            vm.openUncertainCancellation(notice.cancellation.paymentId)
            advanceUntilIdle()
            assertEquals("Salah nominal", vm.cancel!!.uncertain!!.cancellation.reason)
            vm.checkCancelAgain()
            advanceUntilIdle()

            assertEquals("isi dan kuncinya sama", server.sent[0], server.sent[1])
            assertEquals(1, server.savedCount)
            assertEquals(100_000L, server.drawers.getValue("s-sari").expected)
            assertNull(vm.cancel)
            assertTrue(vm.uiState.value.uncertainCancellations.isEmpty())
            assertTrue(phone.records.isEmpty())
        }
    }

    @Test fun `belum tersimpan dan shiftnya ditutup, pemilik memilih lagi`() = runTest {
        val payment = cashPayment("s-tutup")
        val server = CancelTestServer(payment)
        val vm = server.page()
        open(vm, payment)
        vm.chooseCashSource(CashSource.Drawer("s-sari"))
        server.loseNextAnswer = false
        vm.confirmCancelPayment("Salah nominal")
        advanceUntilIdle()
        server.drawers.getValue("s-sari").isOpen = false
        vm.checkCancelAgain()
        advanceUntilIdle()
        val cancel = vm.cancel!!
        assertNull(cancel.uncertain)
        assertEquals("Pembatalan sebelumnya tidak tersimpan. Shift itu baru saja ditutup. Pilih lagi uangnya diambil dari mana.", cancel.error)
        assertEquals(listOf("s-andi"), cancel.cash!!.drawers.map { it.sessionId })
        assertNull(cancel.cash!!.selected)
        assertTrue(phone.records.isEmpty())
    }

    @Test fun `isi laci berkurang sebelum disimpan`() = runTest {
        val payment = cashPayment("s-sari")
        val server = CancelTestServer(payment)
        val vm = server.page()
        open(vm, payment)
        server.drawers.getValue("s-sari").expected = 100_000
        vm.confirmCancelPayment("Salah nominal")
        advanceUntilIdle()
        assertEquals("Uang di laci Sari sekarang Rp 100.000, tidak cukup. Pilih yang lain.", vm.cancel!!.error)
        assertEquals(100_000L, vm.cancel!!.cash!!.receiver!!.available)
        assertNull(vm.cancel!!.cash!!.selected)
    }

    @Test fun `daftar shift gagal dimuat tidak pernah menjadi bukan dari laci`() = runTest {
        val payment = cashPayment("s-sari")
        val server = CancelTestServer(payment).apply { failShifts = true }
        val vm = server.page()
        open(vm, payment)
        assertNotNull(vm.cancel!!.cash!!.loadError)
        vm.chooseCashSource(CashSource.Outside)
        vm.confirmCancelPayment("Salah nominal")
        advanceUntilIdle()
        assertTrue(server.sent.isEmpty())

        server.failShifts = false
        vm.reloadCashSources()
        advanceUntilIdle()
        assertEquals(CashSource.Drawer("s-sari"), vm.cancel!!.cash!!.selected)
    }

    @Test fun `bagian dari pembayaran gabungan membuka induknya`() = runTest {
        val part = cashPayment("s-sari").copy(batchId = "gab-1")
        val parent = cashPayment("s-sari", id = "gab-1", batch = true)
        val server = CancelTestServer(part, parent)
        val vm = server.page()
        open(vm, part)
        vm.confirmCancelPayment("Salah nominal")
        advanceUntilIdle()
        assertNull(vm.cancel)
        assertEquals("gab-1", vm.uiState.value.selectedPayment?.id)
        assertEquals(300_000L, server.drawers.getValue("s-sari").expected)
    }

    @Test fun `catatan yang belum pasti tidak kedaluwarsa dan bukan bayar piutang`() {
        val scope = PendingSubmissionScopes.receivableCancel("p-1")
        assertTrue(PendingSubmissionScopes.neverExpires(scope))
        assertFalse(scope.startsWith(PendingSubmissionScopes.RECEIVABLE_PAYMENT_PREFIX))
    }
}
