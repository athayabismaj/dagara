package id.dagara.app.ui.kasir.shift

import android.app.Application
import id.dagara.app.data.cash.FakeShiftServer
import id.dagara.app.data.cash.ShiftActivityStatus
import id.dagara.app.data.local.cashexpense.CashMovementType.CASH_IN
import id.dagara.app.data.local.cashexpense.CashMovementType.CASH_OUT
import id.dagara.app.data.local.database.RoomPendingSubmissionStore
import id.dagara.app.data.local.entity.LocalCashSessionEntity
import id.dagara.app.data.local.model.ScaledDecimal2
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.model.expectedCash
import id.dagara.app.data.model.isEstimate
import id.dagara.app.data.model.isMatching
import id.dagara.app.data.payments.DebtPayment
import id.dagara.app.data.payments.DebtPaymentSubmitter
import id.dagara.app.data.payments.DebtPaymentType
import id.dagara.app.data.printer.PrinterErrorReason
import id.dagara.app.data.printer.PrinterResult
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.sync.OfflineSessionAgeSeverity
import id.dagara.app.ui.checkout.cement
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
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
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class KasShiftViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun onPhone(block: suspend ShiftPhone.() -> Unit) = runTest(dispatcher) {
        val phone = ShiftPhone(this)
        phone.block()
        phone.close()
    }

    private suspend fun ShiftPhone.start(cash: String = "300000") {
        open()
        openShift(cash)
        assertTrue(isShiftOpen)
    }

    private val ShiftPhone.expected get() = running?.expectedCash?.toLong()
    private val ShiftPhone.lastClosed get() = (state.page as KasShiftPage.Closed).last

    // region Buka shift

    @Test fun `uang awal kosong tidak membuka shift, dan 0 diminta kepastian`() = onPhone {
        open()
        act(KasShiftAction.OpenShift)
        assertNull(state.question)
        act(KasShiftAction.OpeningCash("0"), KasShiftAction.OpenShift)
        assertEquals(KasShiftQuestion.OPEN_WITHOUT_CASH, state.question)
        assertTrue(server.shifts.isEmpty())
        act(KasShiftAction.DismissQuestion)
        assertFalse(isShiftOpen)
        act(KasShiftAction.OpenShift, KasShiftAction.Answer)
        assertEquals(0L, server.shifts.single().openingCash)
        assertEquals(0L, expected)
    }

    @Test fun `isian rupiah menerima titik ribuan dan tidak melipatgandakan sen`() {
        listOf("20000", "20.000", "20000,00", "20.000,0").forEach { assertEquals(it, "20000", rupiahDigits(it)) }
        assertEquals("0", rupiahDigits("0"))
        assertEquals("", rupiahDigits(""))
        assertEquals("1500", rupiahDigits("1.500,50"))
        assertNotNull(rupiahDigits("9".repeat(40)).toLongOrNull())
    }

    @Test fun `hanya kasir yang bisa membuka shift`() = onPhone {
        open()
        openShiftPage(canOpenShift = false)
        openShift("100000")
        assertTrue(server.shifts.isEmpty())
        assertTrue(openLocalShifts().isEmpty())
    }

    @Test fun `belum tahu ada shift atau tidak, Buka shift tidak ditawarkan`() = onPhone {
        open()
        server.addShift(300_000)
        server.answers["active"] = FakeShiftServer.refusal(500, "INTERNAL_ERROR")
        openShiftPage()
        assertTrue(state.page is KasShiftPage.Failed)
        act(KasShiftAction.Reload)
        assertEquals(300_000L, expected)
    }

    @Test fun `server mati sebelum mengirim, shift dibuka di HP tanpa permintaan yang sia-sia`() = onPhone {
        open()
        server.isDown = true
        server.calls.clear()
        openShift("100000")
        assertTrue(isShiftOpen)
        assertEquals(1, unsent(SyncEntityType.CASH_SESSION).size)
        assertFalse("sync-open" in server.calls)
        cashOut("15000")
        assertFalse("expense" in server.calls)
        assertEquals(1, unsent(SyncEntityType.CASH_EXPENSE).size)
    }

    @Test fun `shift kasir lain di HP yang sama tidak terlihat dan tidak menghalangi`() = onPhone {
        open()
        loseConnection()
        openShift("100000")
        val first = openLocalShifts().single().localId
        pass(minutes = 73 * 60)
        openShiftPage(cashierId = "kasir-b")
        assertFalse(isShiftOpen)
        assertNull(state.ageAlert)
        openShift("150000")
        assertEquals(150_000L, expected)
        assertTrue(state.running!!.localId != first)
    }

    @Test fun `peringatan umur shift offline muncul di 48 dan 66 jam, hilang setelah terkirim`() = onPhone {
        open()
        loseConnection()
        openShift("100000")
        pass(minutes = 47 * 60)
        act(KasShiftAction.Reload)
        assertNull(state.ageAlert)
        pass(minutes = 60)
        act(KasShiftAction.Reload)
        assertEquals(OfflineSessionAgeSeverity.WARNING, state.ageAlert!!.severity)
        pass(minutes = 18 * 60)
        act(KasShiftAction.Reload)
        assertEquals(OfflineSessionAgeSeverity.CRITICAL, state.ageAlert!!.severity)
        reconnect()
        restart()
        assertNull(state.ageAlert)
    }

    @Test fun `shift offline tidak ikut tertutup saat server menjawab tidak ada shift`() = onPhone {
        start()
        val synced = openLocalShifts().single()
        server.closeByOwner(300_000)
        val offlineId = database.cashSessionDao().upsert(
            LocalCashSessionEntity(
                clientGeneratedId = "offline-open", cashierUserId = "kasir-1", status = "OPEN", openedAt = kasir.now,
                startingCash = ScaledDecimal2.ofWhole(75_000), syncStatus = SyncStatus.PENDING,
            )
        )
        restart()
        assertEquals("CLOSED", database.cashSessionDao().getByLocalId(synced.localId)!!.status)
        assertEquals("OPEN", database.cashSessionDao().getByLocalId(offlineId)!!.status)
        assertEquals(offlineId, state.running!!.localId)
    }

    // endregion

    // region Kas masuk, kas keluar, batalkan catatan

    @Test fun `kas masuk dan keluar membuka laci masing-masing sekali, membatalkannya tidak`() = onPhone {
        start()
        cashOut("50000", type = CASH_IN)
        cashOut("20000", "Air galon")
        assertEquals(330_000L, expected)
        assertEquals(2, drawerOpened)
        val key = state.running!!.activities.first { it.entry.type == CASH_OUT }.key
        act(KasShiftAction.ShowActivity(key), KasShiftAction.ShowCancel(key), KasShiftAction.CancelReason("x x"), KasShiftAction.CancelActivity)
        assertEquals("alasan terlalu pendek", 330_000L, expected)
        act(KasShiftAction.CancelReason("Salah jumlah"), KasShiftAction.CancelActivity)
        assertNull(state.sheet)
        assertEquals("Salah jumlah", server.active!!.expenses.single().void!!.reason)
        assertEquals(350_000L, expected)
        assertEquals("koreksi catatan tidak membuka laci", 2, drawerOpened)
        assertEquals(ShiftActivityStatus.CANCELLED, state.activity(key)!!.status)
    }

    @Test fun `ditolak server tidak dicatat di HP dan laci tetap tertutup`() = onPhone {
        start()
        server.answers["expense"] = FakeShiftServer.refusal(400, "VALIDATION_ERROR")
        cashOut("15000")
        assertNotNull(problem)
        assertTrue("lembarnya tetap terbuka", state.sheet is KasShiftSheet.Entry)
        assertTrue(unsent().isEmpty())
        assertEquals(0, drawerOpened)
        act(KasShiftAction.SaveEntry)
        assertEquals(1, drawerOpened)
    }

    @Test fun `putus sebelum berangkat, tercatat di HP dan laci terbuka sekali`() = onPhone {
        start()
        server.refusesConnection = true
        cashOut("20000")
        assertEquals(1, unsent(SyncEntityType.CASH_EXPENSE).size)
        assertEquals(1, drawerOpened)
        assertNull(state.uncertain)
        assertEquals("Belum terkirim ikut dihitung", 280_000L, expected)
    }

    @Test fun `selama ada yang belum pasti, catatan baru ditahan dan diingatkan sebelum tutup shift`() = onPhone {
        start()
        server.losesAnswerOf += "expense"
        cashOut("20000")
        act(KasShiftAction.ShowEntry)
        assertNull(state.sheet)
        act(KasShiftAction.CloseShift)
        val items = (state.sheet as KasShiftSheet.Unfinished).items
        assertEquals(listOf(UnfinishedItem.Kind.CASH_ENTRY), items.map { it.kind })
        assertTrue(items.single().message, items.single().message.contains("Rp 20.000"))
    }

    @Test fun `cicilan tunai yang belum pasti diingatkan sebelum tutup shift, transfer tidak`() = onPhone {
        start()
        val store = RoomPendingSubmissionStore(database.pendingSubmissionDao(), ownerUserIdProvider = { "kasir-1" })
        suspend fun leaveUncertain(customerId: String, method: String) {
            val payment = DebtPayment(DebtPaymentType.RECEIVABLE, customerId, 50_000L, method, "", "", listOf("n-1"))
            DebtPaymentSubmitter<Unit>(DebtPaymentType.RECEIVABLE, customerId, store) { _, _ -> RepositoryResult.Error("NETWORK_ERROR", "putus") }.send(payment)
        }
        leaveUncertain("cust-1", "transfer")
        settle()
        assertEquals(0, state.uncertainInstallmentCount)
        leaveUncertain("cust-2", "tunai")
        settle()
        act(KasShiftAction.CloseShift)
        val item = (state.sheet as KasShiftSheet.Unfinished).items.single()
        assertEquals(UnfinishedItem.Kind.INSTALLMENT to "1 cicilan piutang tunai belum pasti", item.kind to item.title)
    }

    @Test fun `catatan HP dan server satu daftar tanpa kembar`() = onPhone {
        start()
        cashOut("50000", type = CASH_IN)
        pass(1)
        loseConnection()
        cashOut("20000")
        val rows = { state.running!!.activities.map { it.entry.amount to it.status } }
        assertEquals(listOf(20_000L to ShiftActivityStatus.NOT_SENT, 50_000L to ShiftActivityStatus.ON_SERVER), rows())
        reconnect()
        syncAll()
        act(KasShiftAction.Reload)
        assertEquals(listOf(20_000L to ShiftActivityStatus.ON_SERVER, 50_000L to ShiftActivityStatus.ON_SERVER), rows())
    }

    @Test fun `aktivitas gagal dimuat tidak menghapus daftar yang ada`() = onPhone {
        start()
        cashOut("20000")
        server.answers["expenses"] = FakeShiftServer.refusal(500, "INTERNAL_ERROR")
        act(KasShiftAction.Reload)
        assertTrue(state.running!!.isActivityStale)
        assertEquals(1, state.running!!.activities.size)
        act(KasShiftAction.Reload)
        assertFalse(state.running!!.isActivityStale)
    }

    // endregion

    // region Tutup shift

    @Test fun `kas dihitung kosong bukan 0, dan 0 diminta kepastian`() = onPhone {
        start("0")
        fillClosing("")
        act(KasShiftAction.ConfirmClose)
        assertNull(state.question)
        assertEquals(0, server.shifts.single().closeCount)
        act(KasShiftAction.EditClose(CloseForm("0")), KasShiftAction.ConfirmClose)
        assertEquals(KasShiftQuestion.COUNTED_ZERO, state.question)
        assertEquals(0, server.shifts.single().closeCount)
        act(KasShiftAction.Answer)
        assertEquals(0L, server.shifts.single().closingCash)
        assertNotNull(closed)
    }

    @Test fun `ada selisih, penyebabnya wajib`() = onPhone {
        start()
        fillClosing("290000", note = " ")
        act(KasShiftAction.ConfirmClose)
        assertEquals(0, server.shifts.single().closeCount)
        act(KasShiftAction.EditClose(CloseForm("290000", "Kembalian kurang")), KasShiftAction.ConfirmClose)
        assertEquals(1, server.shifts.single().closeCount)
        assertEquals("Sari", closed!!.userName)
        act(KasShiftAction.DismissSheet)
        assertEquals(290_000L to -10_000L, lastClosed!!.let { it.countedCash to it.difference })
    }

    @Test fun `kas cocok bisa ditutup tanpa catatan`() = onPhone {
        start()
        closeShift("300000", note = "")
        assertEquals(1, server.shifts.single().closeCount)
    }

    @Test fun `angkanya berubah tepat sebelum ditutup, kasir diminta memeriksa lagi`() = onPhone {
        start()
        fillClosing("300000", note = "")
        server.active!!.receivableCash = 50_000
        act(KasShiftAction.ConfirmClose)
        assertEquals(0, server.shifts.single().closeCount)
        assertNotNull(state.error)
        assertEquals("angka baru sudah tampil", 350_000L, expected)
        assertEquals("isian tidak hilang", "300000", (state.sheet as KasShiftSheet.Close).form.counted)
        act(KasShiftAction.EditClose(CloseForm("350000")), KasShiftAction.ConfirmClose)
        assertEquals(350_000L, server.shifts.single().closingCash)
    }

    @Test fun `yang belum terkirim diingatkan, tetap bisa ditutup, dan masuk ke shift itu`() = onPhone {
        start()
        loseConnection()
        sellCash()
        cashOut("20000")
        act(KasShiftAction.CloseShift)
        val item = (state.sheet as KasShiftSheet.Unfinished).items.single()
        assertEquals(UnfinishedItem.Kind.NOT_SENT to "1 penjualan dan 1 kas keluar belum terkirim", item.kind to item.title)
        act(KasShiftAction.CloseAnyway, KasShiftAction.EditClose(CloseForm("350000")), KasShiftAction.ConfirmClose)
        assertTrue(closed!!.isEstimate)
        openShift("100000")
        reconnect()
        syncAll()
        val (first, second) = server.shifts
        assertEquals(listOf(1, 1, 0), listOf(first.saleIds.size, first.expenses.size, second.expenses.size))
        assertEquals(350_000L, first.expectedAtClose)
    }

    @Test fun `hasil tutup shift menjadi pasti setelah semuanya terkirim`() = onPhone {
        start()
        loseConnection()
        sellCash()
        closeShift("370000")
        assertTrue(closed!!.isEstimate)
        reconnect()
        syncAll()
        act(KasShiftAction.Reload)
        assertFalse("${closed!!.estimate}", closed!!.isEstimate)
        assertNotNull(closed!!.sessionNumber)
    }

    @Test fun `pemilik menutup selagi kasir menghitung, dijelaskan siapa dan kapan`() = onPhone {
        start()
        fillClosing("300000")
        pass(5)
        server.closeByOwner(280_000)
        val closedAt = kasir.now
        pass(5)
        act(KasShiftAction.ConfirmClose)
        val notice = (state.sheet as KasShiftSheet.ClosedByOther).notice
        assertEquals("Budi" to closedAt, notice.closedBy to notice.closedAt)
        assertEquals(1, server.shifts.single().closeCount)
        act(KasShiftAction.DismissSheet)
        openShift("100000")
        assertEquals(100_000L, expected)
        assertEquals("pemberitahuannya selesai", null, state.sheet)
    }

    @Test fun `ditutup pemilik selagi keranjang berisi, Kasir menyebutkannya dan isinya tetap ada`() = onPhone {
        start()
        kasir.app.refreshCashSessionOnResume()
        settle()
        kasir.app.addProduct(cement())
        settle()
        server.closeByOwner(300_000)
        kasir.app.refreshCashSessionOnResume()
        settle()
        val sale = { kasir.app.uiState.value }
        assertFalse(sale().hasActiveCashSession)
        assertTrue(sale().shiftClosedText, sale().shiftClosedText!!.startsWith("Ditutup Budi hari ini, "))
        assertEquals(1, sale().cartItems.size)

        act(KasShiftAction.Reload)
        assertEquals("Budi", lastClosed!!.closedByOther!!.closedBy)
        openShift("100000")
        kasir.app.refreshCashSessionOnResume()
        settle()
        assertTrue(sale().hasActiveCashSession)
        assertNull(sale().shiftClosedText)
        assertEquals("keranjang dilanjutkan di shift baru", 1, sale().cartItems.size)
    }

    @Test fun `lembar shift lama tertutup sendiri saat shiftnya berganti`() = onPhone {
        start()
        act(KasShiftAction.ShowEntry)
        server.closeByOwner(300_000)
        act(KasShiftAction.Reload)
        assertNull(state.sheet)
        assertNotNull(lastClosed!!.closedByOther)
    }

    @Test fun `server menolak penutupan, shift tetap terbuka`() = onPhone {
        start()
        fillClosing("300000")
        server.answers["get"] = FakeShiftServer.refusal(400, "VALIDATION_ERROR")
        act(KasShiftAction.ConfirmClose)
        assertNotNull(state.error)
        assertEquals("OPEN", openLocalShifts().single().status)
    }

    // endregion

    // region Angka

    @Test fun `belum bisa dipastikan ditulis mencocokkan, lalu angkanya benar`() = onPhone {
        server.addShift(300_000)
        open()
        pass(1)
        loseConnection()
        sellCash()
        reconnect()
        pass(1)
        server.losesAnswerOf += "sync-checkout"
        kasir.engine!!.runOnce("kasir-1")
        pass(1)
        // Server terjangkau lagi, tetapi kiriman ulangnya belum berhasil.
        server.repeatsAnswers = true
        server.answers["sync-checkout"] = FakeShiftServer.refusal(500, "INTERNAL_ERROR")
        server.isDown = false
        act(KasShiftAction.Reload)
        assertTrue(running!!.isMatching)
        assertNull(running!!.expectedCash)
        assertTrue(state.running!!.hasMatchingFailed)
        server.answers.clear()
        pass(61)
        act(KasShiftAction.Reload)
        assertFalse(running!!.isMatching)
        assertEquals(370_000L, expected)
    }

    @Test fun `pilihan ikon mata bertahan saat halaman dibuka lagi`() = onPhone {
        start()
        act(KasShiftAction.ToggleAmounts)
        assertTrue(state.areAmountsHidden)
        openShiftPage()
        assertTrue(state.areAmountsHidden)
    }

    // endregion

    @Test fun `slip dicetak dari shift yang tampil, dan printer yang belum diatur ditawarkan`() = onPhone {
        start()
        act(KasShiftAction.PrintSlip)
        assertEquals(running!!.id, printed.single().id)
        assertFalse(state.message!!.isError)
        printResult = PrinterResult.Error("", PrinterErrorReason.NOT_CONFIGURED)
        act(KasShiftAction.PrintSlip)
        assertEquals(KasShiftQuestion.PRINTER_NOT_SET, state.question)
        assertEquals("mencetak slip tidak membuka laci", 0, drawerOpened)
    }
}
