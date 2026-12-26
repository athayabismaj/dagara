package id.dagara.app.ui.cash

import android.app.Application
import id.dagara.app.data.cash.FakeShiftServer
import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.v1.SyncResponseDataDto
import java.math.BigDecimal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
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
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Response

/** Satu kali Buka shift = satu shift, dan kasir selalu bisa langsung berjualan. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class OneShiftTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private suspend fun ShiftPhone.assertOneShiftWith(sales: Int) {
        assertEquals("tepat satu shift di server", 1, server.shifts.size)
        assertEquals("tepat satu shift di HP", 1, openLocalShifts().size)
        assertEquals(server.shifts.single().id, openLocalShifts().single().serverId)
        val fromPhone = sales - onlineSales
        assertEquals("semua penjualan masuk ke shift itu", fromPhone, server.shifts.single().saleIds.size)
        assertEquals(fromPhone * 70_000L, server.shifts.single().cashSales)
        assertTrue("tidak ada yang tertinggal di HP", unsent().isEmpty())
    }

    @Test fun `jawaban Buka shift hilang, kasir langsung berjualan dan shiftnya tetap satu`() = runTest(dispatcher) {
        val phone = ShiftPhone(this).also { it.open() }
        phone.server.losesAnswerOf += "sync-open"
        phone.openShift("300000")
        assertEquals("shift sudah tersimpan di server walau jawabannya hilang", 1, phone.server.shifts.size)

        assertTrue(phone.shift.uiState.value.hasActiveSession)
        assertNull(phone.shift.uiState.value.errorMessage)
        phone.sellCash()
        phone.sellCash()
        assertEquals("dua penjualan tersimpan di HP", 2, phone.kasir.localSales())

        phone.reconnect()
        phone.syncAll()
        phone.assertOneShiftWith(sales = 2)
        phone.close()
    }

    @Test fun `halaman dibuka lagi sebelum antrean jalan, shift yang sama dikenali`() = runTest(dispatcher) {
        val phone = ShiftPhone(this).also { it.open() }
        phone.server.losesAnswerOf += "sync-open"
        phone.openShift("300000")
        phone.sellCash()
        phone.reconnect()

        phone.restart()
        assertEquals(phone.server.shifts.single().id, phone.shift.uiState.value.activeSession?.id)
        assertEquals("satu baris untuk satu shift", 1, phone.openLocalShifts().size)
        phone.syncAll()
        phone.assertOneShiftWith(sales = 1)
        phone.close()
    }

    @Test fun `shift offline tetap terlihat begitu internet kembali`() = runTest(dispatcher) {
        val phone = ShiftPhone(this).also { it.open() }
        phone.loseConnection()
        phone.openShift("300000")
        phone.sellCash()

        phone.reconnect()
        phone.server.answers["sync-open"] = FakeShiftServer.refusal(500, "INTERNAL_ERROR")
        phone.restart()
        assertTrue("Kas shift tidak boleh menulis belum dibuka", phone.shift.uiState.value.hasActiveSession)
        assertTrue("Kasir tetap bisa berjualan", phone.kasir.app.uiState.value.hasActiveCashSession)
        phone.sellCash()
        phone.openShift("500000")

        phone.syncAll()
        phone.assertOneShiftWith(sales = 2)
        assertEquals(300_000L, phone.server.shifts.single().openingCash)
        phone.close()
    }

    @Test fun `Buka shift diketuk dua kali hanya mengirim satu`() = runTest(dispatcher) {
        val phone = ShiftPhone(this).also { it.open() }
        phone.shift.onOpeningCashChanged("300000")
        phone.shift.openSession()
        phone.shift.openSession()
        advanceUntilIdle()
        assertEquals(1, phone.server.calls.count { it == "sync-open" })
        phone.assertOneShiftWith(sales = 0)
        phone.close()
    }

    @Test fun `jawaban hilang lalu shift ditutup tanpa internet, tetap satu shift yang sudah tertutup`() = runTest(dispatcher) {
        val phone = ShiftPhone(this).also { it.open() }
        phone.server.losesAnswerOf += "sync-open"
        phone.openShift("300000")
        phone.sellCash()
        phone.closeShift("370000")
        assertFalse(phone.shift.uiState.value.hasActiveSession)

        phone.reconnect()
        phone.syncAll()
        val shift = phone.server.shifts.single()
        assertEquals(listOf(1, 1), listOf(shift.saleIds.size, shift.closeCount))
        assertEquals(370_000L, shift.closingCash)
        assertTrue(phone.unsent().isEmpty())
        phone.close()
    }

    @Test fun `shift masih terbuka di perangkat lain, tidak ada shift baru di HP maupun server`() = runTest(dispatcher) {
        val phone = ShiftPhone(this).also { it.open() }
        phone.server.addShift(100_000, terminal = "02")
        phone.openShift("300000")
        assertEquals("Shift SHF-1 masih terbuka di perangkat 02. Tutup dulu di sana.", phone.shift.uiState.value.errorMessage)
        assertEquals(1, phone.server.shifts.size)
        assertTrue(phone.unsent().isEmpty())
        phone.close()
    }

    @Test fun `perangkat lain membuka shift di saat yang sama, pembukaan di HP ini ditarik kembali`() = runTest(dispatcher) {
        val phone = ShiftPhone(this).also { it.open() }
        phone.server.addShift(100_000, terminal = "02")
        phone.server.answers["active"] = Response.success(ApiEnvelope(data = null))
        phone.openShift("300000")
        assertEquals("Shift SHF-1 masih terbuka di perangkat 02. Tutup dulu di sana.", phone.shift.uiState.value.errorMessage)
        assertTrue(phone.unsent().isEmpty())
        assertTrue("tidak ada shift yang menggantung di HP", phone.openLocalShifts().none { it.serverId == null })
        phone.close()
    }

    @Test fun `HP belum terdaftar, pembukaan ditolak dan tidak menggantung di antrean`() = runTest(dispatcher) {
        val phone = ShiftPhone(this).also { it.open() }
        phone.server.answers["sync-open"] = FakeShiftServer.refusal(403, "TERMINAL_NOT_REGISTERED")
        phone.openShift("300000")
        assertFalse(phone.shift.uiState.value.hasActiveSession)
        assertNotNull(phone.shift.uiState.value.errorMessage)
        assertTrue(phone.unsent().isEmpty())
        assertNull(phone.kasir.shiftService.openShiftOf("kasir-1"))
        phone.close()
    }

    @Test fun `pembukaan ditinjau pemilik, kasir tetap berjualan`() = runTest(dispatcher) {
        val phone = ShiftPhone(this).also { it.open() }
        phone.server.answers["sync-open"] =
            Response.success(202, ApiEnvelope(data = SyncResponseDataDto("IN_REVIEW", reasonCode = "OFFLINE_TIME_IN_FUTURE")))
        phone.openShift("300000")
        assertTrue(phone.shift.uiState.value.hasActiveSession)
        phone.sellCash()
        assertEquals(1, phone.kasir.localSales())
        assertEquals("penjualan tidak boleh masuk ke shift lain", 0, phone.onlineSales)
        assertEquals(1, phone.openLocalShifts().size)
        phone.close()
    }

    /** Akibat bug lama: shift di server ditambah shift offline yang dibuka karena shift pertama tidak dikenali. */
    @Test fun `shift ganda yang telanjur ada di HP saat pembaruan, semua penjualannya tetap terkirim`() = runTest(dispatcher) {
        val phone = ShiftPhone(this).also { it.open() }
        phone.server.addShift(300_000)
        phone.kasir.app.refreshCashSessionOnResume()
        advanceUntilIdle()
        val onServer = phone.openLocalShifts().single()
        // Keadaan yang ditinggalkan versi lama: shift kedua dibuka offline selagi yang pertama tidak dikenali.
        phone.loseConnection()
        phone.database.cashSessionDao().upsert(onServer.copy(status = "CLOSED"))
        phone.kasir.shiftService.openLocalSession("kasir-1", BigDecimal("500000"))
        val second = phone.openLocalShifts().single().localId
        phone.sellCash()
        phone.database.cashSessionDao().upsert(onServer)
        phone.restart()
        assertEquals("penjualan versi lama ada di shift kedua", 1, phone.database.transactionDao().getByCashSession(second).size)

        phone.sellCash()
        assertEquals("yang baru masuk ke shift yang dikenal server", 1, phone.database.transactionDao().getByCashSession(onServer.localId).size)
        phone.reconnect()
        phone.syncAll()
        assertEquals("shift kedua dan penjualannya menunggu, tidak dibuang", 2, phone.unsent().size)

        phone.restart()
        phone.closeShift("370000")
        phone.restart()
        assertTrue("shift kedua muncul untuk ditutup", phone.shift.uiState.value.hasActiveSession)
        phone.syncAll()
        phone.restart()
        phone.closeShift("570000")
        phone.syncAll()

        assertTrue("tidak ada yang tertinggal", phone.unsent().isEmpty())
        assertEquals(2, phone.server.shifts.size)
        assertEquals("dua penjualan sampai, masing-masing sekali", 2, phone.server.shifts.sumOf { it.saleIds.size })
        assertTrue(phone.server.shifts.none { it.isOpen })
        phone.close()
    }
}
