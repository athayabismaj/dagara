package id.dagara.app.ui.piutang

import androidx.lifecycle.SavedStateHandle
import id.dagara.app.data.cash.CashierShift
import id.dagara.app.data.local.database.PendingSubmissionRecord
import id.dagara.app.data.local.database.PendingSubmissionStatus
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
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Cicilan tunai kasir selalu menyebut shift yang menerima uangnya, juga saat jawabannya hilang dan shiftnya sudah berganti. */
@OptIn(ExperimentalCoroutinesApi::class)
class CicilanShiftTest {
    private val dispatcher = StandardTestDispatcher()
    private val server = ReceivableTestServer(0).apply {
        debtors = listOf(ReceivableTestServer.Debtor("cust-1", "Pak Budi", 100_000L, listOf("TRX-001", "TRX-002")))
    }
    private val store = FakeStore()
    private var shift: () -> CashierShift = { CashierShift.Open("shift-pagi", null) }
    private var drawerOpened = 0

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    /** Memanggilnya lagi sama dengan membuka ulang aplikasi. */
    private fun TestScope.open(isOwner: Boolean = false) = PiutangBayarViewModel(
        "cust-1",
        receivableRepository = server.repository,
        pendingSubmissionStore = store,
        todayProvider = { LocalDate.of(2026, 12, 28) },
        onCashReceived = { drawerOpened++ },
        savedState = SavedStateHandle(),
        readShift = if (isOwner) null else ({ shift() }),
    ).also { advanceUntilIdle() }

    private fun TestScope.submit(vm: PiutangBayarViewModel) {
        vm.submit()
        settle(vm)
    }

    private fun TestScope.settle(vm: PiutangBayarViewModel) {
        advanceUntilIdle()
        val deadline = System.nanoTime() + 5_000_000_000L
        while (vm.uiState.value.isSubmitting && System.nanoTime() < deadline) {
            Thread.sleep(1)
            advanceUntilIdle()
        }
        check(!vm.uiState.value.isSubmitting) { "Kiriman tidak selesai" }
    }

    private val PiutangBayarViewModel.state get() = uiState.value
    private val JsonObject.shiftId get() = get("cashSessionId")?.jsonPrimitive?.content
    private val JsonObject.key get() = getValue("idempotencyKey").jsonPrimitive.content

    @Test fun `hanya tunai kasir yang membawa shift`() = runTest(dispatcher) {
        for ((isOwner, method, expected) in listOf(
            Triple(false, PiutangPaymentMethod.TUNAI, "shift-pagi"),
            Triple(false, PiutangPaymentMethod.TRANSFER, null),
            Triple(false, PiutangPaymentMethod.QRIS, null),
            Triple(true, PiutangPaymentMethod.TUNAI, null),
        )) {
            val vm = open(isOwner)
            vm.onAmountChanged("10000")
            vm.onMethodChanged(method)
            submit(vm)
            assertEquals("pemilik=$isOwner $method", expected, server.sentPayments.last().shiftId)
        }
        assertEquals(40_000L, server.paidTotal)
    }

    @Test fun `periksa lagi memakai shift yang sama walau shift sudah berganti dan aplikasi dibuka ulang`() = runTest(dispatcher) {
        server.paymentAnswer = PaymentAnswer.lost(saves = false)
        val first = open()
        first.onAmountChanged("50000")
        submit(first)

        shift = { CashierShift.Open("shift-malam", null) }
        val vm = open()
        assertTrue(vm.state.isUncertain)
        server.paymentAnswer = PaymentAnswer()
        submit(vm)
        assertEquals(listOf("shift-pagi", "shift-pagi"), server.sentPayments.map { it.shiftId })
        assertEquals(1, server.sentPayments.map { it.key }.toSet().size)
        assertEquals(50_000L, server.paidTotal)
        assertEquals(1, drawerOpened)
    }

    @Test fun `periksa lagi tidak menunggu shift`() = runTest(dispatcher) {
        server.paymentAnswer = PaymentAnswer.lost(saves = true)
        val vm = open()
        vm.onAmountChanged("50000")
        submit(vm)
        shift = { throw IOException("putus") }
        server.paymentAnswer = PaymentAnswer()
        submit(vm)
        assertEquals(50_000L, server.paidTotal)
        assertFalse(vm.state.isUncertain)
    }

    @Test fun `catatan versi lama dituntaskan tanpa shift`() = runTest(dispatcher) {
        store.records[SCOPE] = PendingSubmissionRecord(
            scope = SCOPE, idempotencyKey = "rcv-batch-lama",
            intentJson = """{"customerId":"cust-1","amount":400,"method":"tunai","reference":"","notes":"","receivableIds":["TRX-001"]}""",
            status = PendingSubmissionStatus.AMBIGUOUS, createdAt = 1L, updatedAt = 1L,
        )
        submit(open())
        assertEquals("rcv-batch-lama", server.sentPayments.single().key)
        assertNull("Shift yang sekarang bukan yang menerima uangnya", server.sentPayments.single().shiftId)
        assertTrue(store.records.isEmpty())
    }

    /** Server menolak shift dari pemilik sebelum mencari kuncinya, jadi penolakan itu akan salah dibaca "tidak tersimpan". */
    @Test fun `pemilik yang memeriksa catatan kasir tidak mengirim shiftnya`() = runTest(dispatcher) {
        server.paymentAnswer = PaymentAnswer.lost(saves = true)
        val cashier = open()
        cashier.onAmountChanged("50000")
        submit(cashier)
        server.paymentAnswer = PaymentAnswer.lost(saves = false)
        val owner = open(isOwner = true)
        submit(owner)
        assertNull(server.sentPayments.last().shiftId)

        server.paymentAnswer = PaymentAnswer()
        submit(open())
        assertEquals("Shiftnya tetap tersimpan untuk kasir", "shift-pagi", server.sentPayments.last().shiftId)
        assertEquals(50_000L, server.paidTotal)
    }

    @Test fun `shift dibaca lagi saat menyimpan, bukan yang tampil sejak tadi`() = runTest(dispatcher) {
        val vm = open()
        vm.onAmountChanged("50000")
        shift = { CashierShift.Open("shift-malam", null) }
        submit(vm)
        assertEquals("shift-malam", server.sentPayments.single().shiftId)
    }

    @Test fun `shift yang baru ada di HP dikirim dulu, cicilannya menyusul dengan ID server`() = runTest(dispatcher) {
        var isSent = false
        shift = { CashierShift.Open(if (isSent) "shift-baru" else null, null, localId = 7) }
        val vm = open()
        vm.onAmountChanged("50000")
        submit(vm)
        assertTrue(server.sentPayments.isEmpty())
        assertEquals(ReceivingShift.NOT_SENT, vm.state.shift)
        isSent = true
        vm.refreshShift()
        advanceUntilIdle()
        submit(vm)
        assertEquals("shift-baru", server.sentPayments.single().shiftId)
    }

    @Test fun `tunai ditahan bila shiftnya tidak bisa dipastikan, isian tetap dan bisa dicoba lagi`() = runTest(dispatcher) {
        for ((isUnknownFromStart, answer) in listOf(true to CashierShift.Unknown, false to CashierShift.Unknown, false to CashierShift.None, false to CashierShift.Open(null, null))) {
            server.sentPayments.clear()
            shift = if (isUnknownFromStart) ({ throw IOException("putus") }) else ({ CashierShift.Open("shift-pagi", null) })
            val vm = open()
            vm.onAmountChanged("1000")
            shift = { answer }
            submit(vm)
            assertTrue("$answer", server.sentPayments.isEmpty())
            assertTrue(store.records.isEmpty())
            assertEquals(1_000L, vm.state.enteredAmount)
            assertTrue(vm.state.isWaitingForShift)
            assertFalse(vm.state.canSubmit)
            for (method in listOf(PiutangPaymentMethod.TRANSFER, PiutangPaymentMethod.QRIS)) {
                vm.onMethodChanged(method)
                assertTrue("$answer $method", vm.state.canSubmit)
            }
            vm.onMethodChanged(PiutangPaymentMethod.TUNAI)

            shift = { CashierShift.Open("shift-pagi", null) }
            vm.refreshShift()
            advanceUntilIdle()
            submit(vm)
            assertEquals("shift-pagi", server.sentPayments.single().shiftId)
        }
    }

    private companion object {
        const val SCOPE = "receivable-pay:cust-1:batch"
    }
}
