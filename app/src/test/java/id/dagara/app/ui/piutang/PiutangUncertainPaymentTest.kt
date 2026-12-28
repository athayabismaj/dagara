package id.dagara.app.ui.piutang

import id.dagara.app.data.local.database.PendingSubmissionRecord
import id.dagara.app.data.local.database.PendingSubmissionStatus
import id.dagara.app.ui.piutang.ReceivableTestServer.PaymentAnswer
import id.dagara.app.ui.produk.form.FakeStore
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Pembayaran piutang yang hasilnya belum pasti tidak boleh tercatat dua kali, apa pun yang diketik pengguna sesudahnya. */
@OptIn(ExperimentalCoroutinesApi::class)
class PiutangUncertainPaymentTest {
    private val dispatcher = StandardTestDispatcher()
    private val server = ReceivableTestServer(0).apply {
        debtors = listOf(ReceivableTestServer.Debtor("cust-1", "Pak Budi", 1_000L, listOf("TRX-001", "TRX-002")))
    }
    private var store = FakeStore()
    private var keys = 0
    private var cashReceived = 0

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun aReusedKey_stopsSendingAndPointsToTheHistory() = runTest(dispatcher) {
        server.paymentAnswer = PaymentAnswer.error(409, "IDEMPOTENCY_KEY_REUSED")
        val vm = open()
        vm.onAmountChanged("400")
        submit(vm)
        assertEquals("Pembayaran ini mungkin sudah tersimpan. Lihat pembayarannya dulu sebelum mencatat lagi.", vm.uiState.value.historyNotice)
        assertEquals("tidak ditulis dua kali", null, vm.uiState.value.submitError)
        assertEquals(false, vm.uiState.value.isUncertain)
        assertEquals(400L, vm.uiState.value.enteredAmount)
        assertEquals("tidak mengirim sendiri", 1, server.sentPayments.size)
        assertTrue(store.records.isEmpty())

        server.paymentAnswer = PaymentAnswer()
        submit(vm)
        assertEquals(null, vm.uiState.value.historyNotice)
        assertEquals(2, server.sentPayments.map { it.getValue("idempotencyKey") }.toSet().size)
    }

    @Test
    fun anUnreadableRecord_pointsToTheHistory() = runTest(dispatcher) {
        val scope = "receivable-pay:cust-1:batch"
        store.records[scope] = PendingSubmissionRecord(scope, "k", "rusak", status = PendingSubmissionStatus.IN_FLIGHT, createdAt = 1L, updatedAt = 1L)
        assertEquals("Isi pembayaran sebelumnya tidak terbaca. Lihat pembayarannya dulu sebelum mencatat lagi.", open().uiState.value.historyNotice)
    }

    /** Membuka halaman bayar; memanggilnya lagi sama dengan membuka ulang aplikasi. */
    private fun TestScope.open(noteId: String? = null): PiutangBayarViewModel = PiutangBayarViewModel(
        customerId = "cust-1",
        initialReceivableId = noteId,
        receivableRepository = server.repository,
        pendingSubmissionStore = store,
        todayProvider = { LocalDate.of(2026, 12, 27) },
        keyGenerator = { "kunci-${++keys}" },
        onCashReceived = { cashReceived++ },
    ).also { advanceUntilIdle() }

    private fun TestScope.submit(vm: PiutangBayarViewModel) {
        vm.submit()
        advanceUntilIdle()
        // Retrofit melempar galat jaringan lewat thread lain, jadi hasilnya ditunggu.
        val deadline = System.nanoTime() + 5_000_000_000L
        while (vm.uiState.value.isSubmitting && System.nanoTime() < deadline) {
            Thread.sleep(1)
            advanceUntilIdle()
        }
        check(!vm.uiState.value.isSubmitting) { "Kiriman tidak selesai" }
    }

    private val unclearAnswers = listOf(
        "jawaban hilang, tersimpan" to PaymentAnswer.lost(saves = true),
        "jawaban hilang, tidak tersimpan" to PaymentAnswer.lost(saves = false),
        "500 berkode, tersimpan" to PaymentAnswer.error(500, "INTERNAL_SERVER_ERROR", saves = true),
        "503 berkode" to PaymentAnswer.error(503, "SERVICE_UNAVAILABLE"),
        "408" to PaymentAnswer.error(408, "REQUEST_TIMEOUT"),
        "masih diproses" to PaymentAnswer.error(409, "CONFLICT", saves = true),
    )

    @Test
    fun changingTheFormAfterAnUnclearAnswer_neverCreatesASecondPayment() = runTest(dispatcher) {
        for ((name, answer) in unclearAnswers) {
            for (isReopened in listOf(false, true)) {
                store = FakeStore()
                server.payments.clear()
                server.sentPayments.clear()
                server.paymentAnswer = answer
                var vm = open()
                vm.onAmountChanged("400")
                submit(vm)

                if (isReopened) vm = open(noteId = "TRX-002")
                server.paymentAnswer = PaymentAnswer()
                vm.onAmountChanged("500")
                vm.onMethodChanged(PiutangPaymentMethod.TRANSFER)
                vm.toggleInvoice("TRX-001")
                submit(vm)
                assertEquals("$name, dibuka ulang=$isReopened", 400L, server.paidTotal)
                assertEquals("$name: kiriman kedua sama persis", server.sentPayments[0], server.sentPayments[1])
            }
        }
    }

    @Test
    fun refusalBeforeTheServerLooksUpTheKey_keepsThePaymentUnclear() = runTest(dispatcher) {
        for ((status, code) in listOf(401 to "UNAUTHORIZED", 403 to "FORBIDDEN", 429 to "RATE_LIMITED", 426 to "APP_UPDATE_REQUIRED")) {
            store = FakeStore()
            server.payments.clear()
            server.paymentAnswer = PaymentAnswer.lost(saves = true)
            val vm = open()
            vm.onAmountChanged("400")
            submit(vm)
            server.paymentAnswer = PaymentAnswer.error(status, code)
            submit(vm)
            server.paymentAnswer = PaymentAnswer()
            vm.onAmountChanged("500")
            submit(vm)
            assertEquals(code, 400L, server.paidTotal)
        }
    }

    @Test
    fun paymentLeftByTheReleasedVersion_isStillSentWithItsOwnKeyAndContent() = runTest(dispatcher) {
        // Bentuk ini ditulis oleh versi 1a484e73 (main) dan tidak boleh berubah.
        store.records[RELEASED_SCOPE] = PendingSubmissionRecord(
            scope = RELEASED_SCOPE, idempotencyKey = "rcv-batch-lama", intentJson = RELEASED_JSON,
            status = PendingSubmissionStatus.AMBIGUOUS, createdAt = 1L, updatedAt = 1L,
        )
        val vm = open()
        submit(vm)
        val sent = server.sentPayments.single()
        assertEquals("rcv-batch-lama", sent.getValue("idempotencyKey").jsonPrimitive.content)
        assertEquals("400", sent.getValue("amount").jsonPrimitive.content)
        assertEquals("titip", sent.getValue("notes").jsonPrimitive.content)
        assertTrue(store.records.isEmpty())
    }

    @Test
    fun recordFormat_isTheReleasedOne() = runTest(dispatcher) {
        server.paymentAnswer = PaymentAnswer.lost(saves = false)
        val vm = open(noteId = "TRX-001")
        vm.onAmountChanged("400")
        vm.onNotesChanged("titip ")
        submit(vm)
        val record = store.records.values.single()
        assertEquals(RELEASED_SCOPE, record.scope)
        assertEquals("rcv-batch-kunci-1", record.idempotencyKey)
        assertEquals(RELEASED_JSON, record.intentJson)
    }

    private companion object {
        const val RELEASED_SCOPE = "receivable-pay:cust-1:batch"
        const val RELEASED_JSON =
            """{"customerId":"cust-1","amount":400,"method":"tunai","reference":"","notes":"titip","receivableIds":["TRX-001"]}"""
    }
}
