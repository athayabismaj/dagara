package id.dagara.app.ui.piutang

import androidx.lifecycle.SavedStateHandle
import id.dagara.app.data.cash.CashierShift
import id.dagara.app.ui.piutang.ReceivableTestServer.PaymentAnswer
import id.dagara.app.ui.produk.form.FakeStore
import java.io.IOException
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Isian Bayar piutang di HP kasir: bertahan, mengenal shift, dan menyebut akibatnya. */
@OptIn(ExperimentalCoroutinesApi::class)
class PiutangBayarFormTest {
    private val dispatcher = StandardTestDispatcher()
    private val server = ReceivableTestServer(0).apply { debtors = listOf(debtor(100_000L, "TRX-001", "TRX-002")) }
    private val store = FakeStore()
    private var saved = SavedStateHandle()
    private var shift: () -> CashierShift = { CashierShift.Open("ses-1", null) }
    private var drawerOpened = 0

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun debtor(remaining: Long, vararg notes: String) = ReceivableTestServer.Debtor("cust-1", "Pak Budi", remaining, notes.toList())

    /** Memanggilnya lagi sama dengan membuka ulang aplikasi yang dimatikan Android. */
    private fun TestScope.open(isOwner: Boolean = false) = PiutangBayarViewModel(
        "cust-1",
        receivableRepository = server.repository,
        pendingSubmissionStore = store,
        todayProvider = { LocalDate.of(2026, 12, 27) },
        onCashReceived = { drawerOpened++ },
        savedState = saved,
        readShift = if (isOwner) null else ({ shift() }),
    ).also { advanceUntilIdle() }

    private fun TestScope.submit(vm: PiutangBayarViewModel) {
        vm.submit()
        advanceUntilIdle()
        val deadline = System.nanoTime() + 5_000_000_000L
        while (vm.uiState.value.isSubmitting && System.nanoTime() < deadline) {
            Thread.sleep(1)
            advanceUntilIdle()
        }
    }

    private val PiutangBayarViewModel.state get() = uiState.value

    @Test fun `memuat ulang nota tidak mengganti jumlah yang sudah diketik`() = runTest(dispatcher) {
        val vm = open()
        vm.onAmountChanged("50000")
        vm.toggleInvoice("TRX-002")
        vm.loadInvoices(); advanceUntilIdle()
        assertEquals(50_000L, vm.state.enteredAmount)
        assertEquals(setOf("TRX-001"), vm.state.selectedIds)
        assertNull(vm.state.remainingChange)
    }

    @Test fun `isian bertahan saat aplikasi dimatikan Android`() = runTest(dispatcher) {
        open().apply {
            onAmountChanged("50000")
            onMethodChanged(PiutangPaymentMethod.TRANSFER)
            onReferenceChanged("BCA 881")
            onNotesChanged("titip")
            toggleInvoice("TRX-002")
        }
        val vm = open()
        assertEquals(50_000L, vm.state.enteredAmount)
        assertEquals(setOf("TRX-001"), vm.state.selectedIds)
        assertEquals(Triple(PiutangPaymentMethod.TRANSFER, "BCA 881", "titip"), Triple(vm.state.method, vm.state.reference, vm.state.notes))
        submit(vm)
        assertEquals(50_000L, server.paidTotal)
    }

    @Test fun `isian pembayaran yang tersimpan tidak terbawa ke pembayaran berikutnya`() = runTest(dispatcher) {
        val first = open(isOwner = true)
        first.onNotesChanged("titip")
        submit(first)
        assertEquals("", open(isOwner = true).state.notes)
    }

    @Test fun `sisa yang berubah selama mengisi disebutkan dan jumlah lama tidak lolos`() = runTest(dispatcher) {
        val vm = open()
        vm.onAmountChanged("150000")
        server.debtors = listOf(debtor(60_000L, "TRX-001", "TRX-002"))
        vm.loadInvoices(); advanceUntilIdle()
        assertEquals(RemainingChange(200_000, 120_000), vm.state.remainingChange)
        assertEquals(150_000L, vm.state.enteredAmount)
        assertFalse(vm.state.canSubmit)
        submit(vm)
        assertTrue(server.sentPayments.isEmpty())
    }

    @Test fun `tanpa shift yang dikenal server, tunai ditahan tetapi transfer dan QRIS jalan`() = runTest(dispatcher) {
        for ((answer, expected) in listOf(CashierShift.None to ReceivingShift.CLOSED, CashierShift.Open(null, null) to ReceivingShift.NOT_SENT)) {
            saved = SavedStateHandle()
            shift = { answer }
            val vm = open()
            assertEquals("Diketahui sebelum mengisi", expected, vm.state.shift)
            submit(vm)
            assertTrue(server.sentPayments.isEmpty())
            listOf(PiutangPaymentMethod.TRANSFER, PiutangPaymentMethod.QRIS).forEach {
                vm.onMethodChanged(it)
                assertTrue("$answer $it", vm.state.canSubmit)
            }
        }
    }

    @Test fun `shift dibuka lalu kembali, isian yang sama bisa disimpan`() = runTest(dispatcher) {
        shift = { CashierShift.None }
        val vm = open()
        vm.onAmountChanged("50000")
        shift = { CashierShift.Open("ses-1", null) }
        vm.refreshShift(); advanceUntilIdle()
        assertTrue(vm.state.canSubmit)
        submit(vm)
        assertEquals(50_000L, server.paidTotal)
        assertEquals(1, drawerOpened)
    }

    @Test fun `shift yang tidak bisa diperiksa menahan tunai`() = runTest(dispatcher) {
        shift = { throw IOException("putus") }
        val vm = open()
        assertEquals(ReceivingShift.UNKNOWN, vm.state.shift)
        assertFalse(vm.state.canSubmit)
    }

    @Test fun `shift ditutup di tempat lain, penolakan server membaca ulang shift dan isian tetap`() = runTest(dispatcher) {
        val vm = open()
        vm.onAmountChanged("50000")
        server.paymentAnswer = PaymentAnswer.error(409, "SESSION_NOT_OPEN")
        server.beforePayment = { shift = { CashierShift.None } }
        submit(vm)
        assertEquals(ReceivingShift.CLOSED, vm.state.shift)
        assertEquals(50_000L, vm.state.enteredAmount)
        assertFalse(vm.state.canSubmit)
        assertEquals(0, drawerOpened)
    }

    @Test fun `laci terbuka sekali untuk tunai yang tersimpan, juga lewat Periksa lagi`() = runTest(dispatcher) {
        val vm = open()
        vm.onAmountChanged("50000")
        server.paymentAnswer = PaymentAnswer.lost(saves = true)
        submit(vm)
        assertEquals("Belum pasti tersimpan", 0, drawerOpened)
        server.paymentAnswer = PaymentAnswer()
        submit(vm)
        assertEquals(1, drawerOpened)
        submit(vm)
        assertEquals("Ketukan sesudah berhasil", 1, drawerOpened)
        assertEquals(50_000L, server.paidTotal)
        assertEquals(2, server.sentPayments.size)
    }

    @Test fun `pembayaran yang sudah tersimpan tidak bisa dicatat lagi setelah Android mematikan aplikasi`() = runTest(dispatcher) {
        val first = open()
        first.onAmountChanged("50000")
        submit(first)
        val vm = open()
        assertEquals(first.state.recordedPaymentId, vm.state.recordedPaymentId)
        assertTrue(vm.state.recordedPaymentId != null)
        submit(vm)
        assertEquals(1, server.sentPayments.size)
    }

    @Test fun `transfer dan QRIS tidak membuka laci`() = runTest(dispatcher) {
        for (method in listOf(PiutangPaymentMethod.TRANSFER, PiutangPaymentMethod.QRIS)) {
            saved = SavedStateHandle()
            val vm = open()
            vm.onMethodChanged(method)
            vm.onAmountChanged("50000")
            submit(vm)
            assertTrue(vm.state.lastReceipt != null)
        }
        assertEquals(0, drawerOpened)
    }

    @Test fun `bayar gabungan menyebut nota yang lunas dan sisa nota berikutnya`() = runTest(dispatcher) {
        server.debtors = listOf(debtor(100_000L, "TRX-001", "TRX-002", "TRX-003"))
        val vm = open()
        vm.onAmountChanged("150000")
        assertEquals("Melunasi 1 nota. TRX-002 masih sisa Rp 50.000. 1 nota lain belum terbayar.", vm.state.outcomeText())
        assertEquals("Rp 150.000 masuk ke laci shiftmu.", vm.state.destinationText())
        vm.onMethodChanged(PiutangPaymentMethod.QRIS)
        assertEquals("Tidak masuk laci.", vm.state.destinationText())
        vm.selectPresetFull()
        assertEquals("Melunasi 3 nota.", vm.state.outcomeText())
        vm.onAmountChanged("300001")
        assertNull(vm.state.outcomeText())
        assertFalse(vm.state.canSubmit)
    }

    @Test fun `pemilik menerima tunai tanpa shift`() = runTest(dispatcher) {
        val vm = open(isOwner = true)
        assertEquals(ReceivingShift.NOT_USED, vm.state.shift)
        assertNull(vm.state.destinationText())
        assertTrue(vm.state.canSubmit)
    }
}
