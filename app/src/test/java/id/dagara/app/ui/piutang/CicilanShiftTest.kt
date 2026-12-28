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

    /** Cicilan 50.000 yang jawabannya hilang, lalu diperiksa lagi setelah shiftnya terlalu lama ditutup. */
    private fun TestScope.openAfterShiftClosedLongAgo(): PiutangBayarViewModel {
        server.paymentAnswer = PaymentAnswer.lost(saves = false)
        val first = open()
        first.onAmountChanged("50000")
        first.onNotesChanged("titip")
        submit(first)
        server.paymentAnswer = PaymentAnswer()
        server.longClosedShifts = setOf("shift-pagi")
        shift = { CashierShift.Open("shift-malam", null) }
        return open().also { submit(it) }
    }

    @Test fun `shift yang sudah lama ditutup tidak dipindah sendiri, kasir yang memutuskan`() = runTest(dispatcher) {
        val vm = openAfterShiftClosedLongAgo()
        assertTrue(vm.state.needsShiftChoice)
        assertEquals("shift-pagi", server.sentPayments.last().shiftId)
        assertEquals(0L, server.paidTotal)
        assertFalse("Isian terkunci selama belum dipilih", vm.state.canSubmit)
        vm.submit()
        settle(vm)
        assertEquals("Tidak ada kiriman lain tanpa pilihan kasir", 2, server.sentPayments.size)
        assertEquals("Kiriman bertahan bila aplikasi ditutup sebelum memilih", 1, store.records.size)
    }

    @Test fun `penolakan karena shift lama pada kiriman pertama juga menunggu pilihan`() = runTest(dispatcher) {
        server.longClosedShifts = setOf("shift-pagi")
        val vm = open()
        vm.onAmountChanged("50000")
        submit(vm)
        assertTrue(vm.state.needsShiftChoice)
        assertEquals(1, store.records.size)
    }

    @Test fun `catat di shift yang terbuka memakai kunci yang sama tanpa shift`() = runTest(dispatcher) {
        val vm = openAfterShiftClosedLongAgo()
        vm.recordInOpenShift()
        settle(vm)
        assertNull(server.sentPayments.last().shiftId)
        assertEquals(1, server.sentPayments.map { it.key }.toSet().size)
        assertEquals(50_000L, server.paidTotal)
        assertFalse(vm.state.needsShiftChoice)
        assertEquals(1, drawerOpened)
        assertTrue(store.records.isEmpty())
    }

    @Test fun `jawaban yang hilang sesudah memilih tidak mencatat dua kali dan mengikuti pilihan terakhir`() = runTest(dispatcher) {
        for (isSaved in listOf(true, false)) {
            server.payments.clear()
            server.sentPayments.clear()
            store.records.clear()
            shift = { CashierShift.Open("shift-pagi", null) }
            server.longClosedShifts = emptySet()
            val chosen = openAfterShiftClosedLongAgo()
            server.paymentAnswer = PaymentAnswer.lost(saves = isSaved)
            chosen.recordInOpenShift()
            settle(chosen)
            assertTrue(chosen.state.isUncertain)
            assertFalse(chosen.state.needsShiftChoice)

            server.paymentAnswer = PaymentAnswer()
            val reopened = open()
            submit(reopened)
            assertEquals("tersimpan=$isSaved", listOf("shift-pagi", "shift-pagi", null, null), server.sentPayments.map { it.shiftId })
            assertEquals(1, server.sentPayments.map { it.key }.toSet().size)
            assertEquals(50_000L, server.paidTotal)
            assertEquals(1, server.payments.size)
        }
    }

    @Test fun `tanpa shift terbuka, pilihan ditahan dan kirimannya tidak hilang`() = runTest(dispatcher) {
        for (answer in listOf(CashierShift.None, CashierShift.Unknown, CashierShift.Open(null, null))) {
            store.records.clear()
            server.sentPayments.clear()
            server.longClosedShifts = emptySet()
            shift = { CashierShift.Open("shift-pagi", null) }
            val vm = openAfterShiftClosedLongAgo()
            shift = { answer }
            vm.recordInOpenShift()
            settle(vm)
            assertEquals("$answer", 2, server.sentPayments.size)
            assertTrue(vm.state.needsShiftChoice)
            assertFalse(vm.state.canRecordInOpenShift)
            assertEquals(1, store.records.size)
        }
    }

    @Test fun `jangan catat minta konfirmasi dulu, melepas kiriman, dan tidak membuka laci`() = runTest(dispatcher) {
        val vm = openAfterShiftClosedLongAgo()
        vm.askNotToRecord()
        assertTrue(vm.state.isConfirmingNotToRecord)
        assertEquals("Belum dilepas sebelum dikonfirmasi", 1, store.records.size)
        vm.keepChoosing()
        assertFalse(vm.state.isConfirmingNotToRecord)
        assertTrue(vm.state.needsShiftChoice)

        vm.askNotToRecord()
        vm.doNotRecord()
        settle(vm)
        assertTrue(store.records.isEmpty())
        assertEquals(2, server.sentPayments.size)
        assertEquals(0L, server.paidTotal)
        assertEquals(0, drawerOpened)
        assertFalse(vm.state.isUncertain)
        assertEquals("Isian tetap ada" to 50_000L, "Isian tetap ada" to vm.state.enteredAmount)
        assertEquals("titip", vm.state.notes)

        submit(vm)
        assertEquals("Dicatat ulang dengan kunci baru di shift sekarang", "shift-malam", server.sentPayments.last().shiftId)
        assertEquals(2, server.sentPayments.map { it.key }.toSet().size)
        assertEquals(50_000L, server.paidTotal)
    }

    @Test fun `tanpa konfirmasi tidak ada yang dilepas`() = runTest(dispatcher) {
        server.paymentAnswer = PaymentAnswer.lost(saves = true)
        val vm = open()
        vm.onAmountChanged("50000")
        submit(vm)
        vm.askNotToRecord()
        vm.doNotRecord()
        vm.recordInOpenShift()
        settle(vm)
        assertTrue("Yang belum pasti tidak boleh dilepas", vm.state.isUncertain)
        assertEquals(1, store.records.size)
        assertEquals(1, server.sentPayments.size)
    }

    @Test fun `shift yang tidak ditemukan menyebut sebabnya dan isian tidak hilang`() = runTest(dispatcher) {
        for (isRecheck in listOf(false, true)) {
            store.records.clear()
            server.sentPayments.clear()
            server.payments.clear()
            server.paymentAnswer = if (isRecheck) PaymentAnswer.lost(saves = false) else PaymentAnswer.error(409, "CASH_SESSION_NOT_FOUND")
            val vm = open()
            vm.onAmountChanged("50000")
            vm.onNotesChanged("titip")
            submit(vm)
            if (isRecheck) {
                server.paymentAnswer = PaymentAnswer.error(409, "CASH_SESSION_NOT_FOUND")
                submit(vm)
            }
            assertEquals(
                "Cicilan belum tersimpan, karena shift yang menerima uangnya tidak ditemukan di akunmu. Isianmu tetap ada. " +
                    "Periksa Kas shift, lalu simpan lagi.",
                vm.state.submitError,
            )
            assertEquals(50_000L to "titip", vm.state.enteredAmount to vm.state.notes)
            assertTrue(store.records.isEmpty())
            assertTrue(vm.state.canSubmit)

            server.paymentAnswer = PaymentAnswer()
            shift = { CashierShift.Open("shift-malam", null) }
            submit(vm)
            assertEquals("shift-malam", server.sentPayments.last().shiftId)
            assertEquals(50_000L, server.paidTotal)
        }
    }

    private companion object {
        const val SCOPE = "receivable-pay:cust-1:batch"
    }
}
