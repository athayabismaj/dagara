package id.dagara.app.ui.kasir.shift

import android.app.Application
import id.dagara.app.data.cash.ActiveShift
import id.dagara.app.data.cash.ActiveShiftFinder
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.cash
import id.dagara.app.data.model.expectedCash
import id.dagara.app.data.model.isMatching
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Shift Rp 300.000. Satu penjualan tunai Rp 70.000 dibuat offline, dan jawaban servernya tidak pernah sampai. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class DoubleCountTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private suspend fun ShiftPhone.localId() = database.cashSessionDao().getLatestByStatus("OPEN")!!.localId

    /** Mengambil angka server seperti saat halaman dibuka, tanpa memastikan data yang jawabannya hilang. */
    private suspend fun ShiftPhone.copyFromServer(): CashSession {
        val finder = ActiveShiftFinder(kasir.shiftRepository, kasir.sessions, null, { "01" })
        assertTrue(finder.find("kasir-1") is ActiveShift.OnServer)
        return read()
    }

    private suspend fun ShiftPhone.read() = kasir.shiftService.readShift(localId())!!.session

    private suspend fun ShiftPhone.sellOffline() {
        server.addShift(300_000)
        open()
        pass(1)
        loseConnection()
        sellCash()
    }

    /** Server menyimpan [endpoint], jawabannya hilang, lalu internet kembali. */
    private suspend fun ShiftPhone.sendAndLoseAnswer(endpoint: String = "sync-checkout") {
        closeShiftPage()
        reconnect()
        pass(1)
        server.losesAnswerOf += endpoint
        kasir.engine!!.runOnce("kasir-1")
        assertTrue(server.isDown)
        pass(1)
        reconnect()
    }

    private fun CashSession.assertCash(expected: Long) {
        assertEquals(expected, expectedCash!!.toLong())
        assertEquals("rincian", expected, cash!!.expected.toLong())
    }

    @Test fun `penjualan yang sudah di server tetapi HP belum tahu tidak dihitung dua kali`() = runTest(dispatcher) {
        val phone = ShiftPhone(this).also { it.sellOffline() }
        phone.read().assertCash(370_000)
        phone.sendAndLoseAnswer()
        assertEquals(370_000L, phone.server.active!!.expectedCash)

        val unsure = phone.copyFromServer()
        assertTrue(unsure.isMatching)
        assertNull("bukan 440.000", unsure.expectedCash)
        assertNull(unsure.systemCash)
        assertNull(unsure.cash)

        phone.pass(1)
        assertTrue(phone.kasir.shiftMatcher!!.settle(phone.localId()))
        phone.read().assertCash(370_000)
        assertEquals("tidak menjadi dua penjualan", 1, phone.server.active!!.saleIds.size)
        phone.close()
    }

    @Test fun `kas keluar yang jawabannya hilang juga tidak dikurangi dua kali`() = runTest(dispatcher) {
        val phone = ShiftPhone(this).also { it.server.addShift(300_000); it.open() }
        phone.pass(1)
        phone.loseConnection()
        phone.openShiftPage()
        phone.cashOut("50000")
        phone.sendAndLoseAnswer("sync-expense")
        assertTrue(phone.copyFromServer().isMatching)
        phone.pass(1)
        assertTrue(phone.kasir.shiftMatcher!!.settle(phone.localId()))
        phone.read().assertCash(250_000)
        phone.close()
    }

    @Test fun `internet putus lagi sebelum pasti, angkanya tetap tidak ditebak`() = runTest(dispatcher) {
        val phone = ShiftPhone(this).also { it.sellOffline() }
        phone.sendAndLoseAnswer()
        phone.copyFromServer()
        phone.loseConnection()
        assertEquals(false, phone.kasir.shiftMatcher!!.settle(phone.localId()))
        assertTrue(phone.read().isMatching)
        phone.close()
    }

    @Test fun `kiriman yang hilang setelah angka server diambil tetap dihitung sekali`() = runTest(dispatcher) {
        val phone = ShiftPhone(this).also { it.sellOffline() }
        phone.sendAndLoseAnswer()
        phone.loseConnection()
        phone.read().assertCash(370_000)
        phone.close()
    }

    @Test fun `kiriman yang pasti tidak berangkat tidak membuat angkanya ragu`() = runTest(dispatcher) {
        val phone = ShiftPhone(this).also { it.sellOffline() }
        phone.reconnect()
        phone.server.refusesConnection = true
        phone.kasir.engine!!.runOnce("kasir-1")
        phone.server.refusesConnection = false
        phone.pass(1)
        phone.copyFromServer().assertCash(370_000)
        phone.close()
    }

    @Test fun `aplikasi mati saat mengirim meninggalkan jejak`() = runTest(dispatcher) {
        val phone = ShiftPhone(this).also { it.sellOffline() }
        phone.sendAndLoseAnswer()
        // Proses mati sebelum hasil kirimannya sempat ditulis: hanya penanda sebelum berangkat yang tersisa.
        val item = phone.unsent().single()
        phone.database.syncQueueDao().update(item.copy(retryCount = 0, httpStatus = null, lastErrorCode = null))
        assertTrue(phone.copyFromServer().isMatching)
        phone.close()
    }

    @Test fun `penjualan yang sedang ditinjau dihitung di HP, dan sekali setelah pemilik menerimanya`() = runTest(dispatcher) {
        val phone = ShiftPhone(this).also { it.sellOffline() }
        phone.reconnect()
        phone.server.sendsToReview = true
        phone.kasir.engine!!.runOnce("kasir-1")
        phone.pass(1)
        phone.copyFromServer()
        phone.pass(1)
        phone.kasir.engine!!.refreshReviews("kasir-1")
        phone.read().assertCash(370_000)

        phone.pass(1)
        phone.server.decideReviews(isAccepted = true)
        assertEquals(370_000L, phone.server.active!!.expectedCash)
        assertTrue("HP belum tahu keputusannya", phone.copyFromServer().isMatching)
        phone.pass(1)
        assertTrue(phone.kasir.shiftMatcher!!.settle(phone.localId()))
        phone.read().assertCash(370_000)
        phone.close()
    }

    @Test fun `terkirim di sela angka server diambil dicocokkan dulu`() = runTest(dispatcher) {
        val phone = ShiftPhone(this).also { it.sellOffline() }
        val askedAt = phone.kasir.now
        phone.reconnect()
        phone.pass(1)
        phone.kasir.engine!!.runOnce("kasir-1")
        phone.pass(1)
        val fromServer = (phone.kasir.shiftRepository.getActiveSession() as id.dagara.app.data.repository.RepositoryResult.Success).data!!
        phone.kasir.sessions.mirrorRemoteSession(fromServer, askedAt)
        assertTrue(phone.read().isMatching)
        phone.pass(1)
        assertTrue(phone.kasir.shiftMatcher!!.settle(phone.localId()))
        phone.read().assertCash(370_000)
        phone.close()
    }

    @Test fun `tutup shift selagi belum pasti tidak menulis selisih`() = runTest(dispatcher) {
        val phone = ShiftPhone(this).also { it.sellOffline() }
        phone.sendAndLoseAnswer()
        phone.copyFromServer()
        phone.loseConnection()
        val id = phone.localId()
        phone.kasir.shiftService.closeLocalSession(id, java.math.BigDecimal(370_000), null)
        val closed = phone.kasir.shiftService.readShift(id)!!.session
        assertTrue(closed.isMatching)
        assertNull(closed.difference)
        assertNull(closed.expectedCash)

        phone.reconnect()
        phone.syncAll()
        assertEquals(370_000L, phone.server.shifts.single().closingCash)
        assertEquals(1, phone.server.shifts.single().closeCount)
        phone.close()
    }
}
