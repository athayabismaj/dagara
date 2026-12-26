package id.dagara.app.ui.cash

import android.app.Application
import id.dagara.app.data.cash.FakeShiftServer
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Satu kali Tutup shift = satu penutupan, dan shift berikutnya selalu bisa dibuka. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CloseShiftOnceTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun ShiftPhone.assertClosedOnce(closingCash: Long) {
        val shift = server.shifts.first()
        assertEquals("tutup shift tepat sekali", 1, shift.closeCount)
        assertEquals(closingCash, shift.closingCash)
        assertTrue("pemilik tidak mendapat tinjauan yang tidak perlu: ${server.reviews}", server.reviews.isEmpty())
    }

    @Test fun `jawaban Tutup shift hilang, tidak ditutup dua kali dan shift berikutnya tetap bisa dibuka`() = runTest(dispatcher) {
        val phone = ShiftPhone(this).also { it.open() }
        phone.openShift("300000")
        phone.server.losesAnswerOf += "sync-close"
        phone.closeShift("300000")
        assertFalse(phone.shift.uiState.value.hasActiveSession)
        assertNull(phone.shift.uiState.value.errorMessage)

        phone.pass(minutes = 5)
        phone.openShift("500000")
        phone.sellCash()
        phone.reconnect()
        phone.syncAll()

        phone.assertClosedOnce(300_000)
        assertEquals(listOf(300_000L, 500_000L), phone.server.shifts.map { it.openingCash })
        assertEquals(1, phone.server.shifts.last().saleIds.size)
        assertTrue(phone.unsent().isEmpty())
        phone.close()
    }

    @Test fun `aplikasi dibuka lagi setelah jawabannya hilang, shift yang sudah ditutup tidak muncul lagi`() = runTest(dispatcher) {
        val phone = ShiftPhone(this).also { it.open() }
        phone.openShift("300000")
        phone.server.losesAnswerOf += "sync-close"
        phone.closeShift("300000")
        phone.reconnect()
        phone.restart()
        assertFalse(phone.shift.uiState.value.hasActiveSession)
        assertFalse(phone.kasir.app.uiState.value.hasActiveCashSession)
        phone.syncAll()
        phone.assertClosedOnce(300_000)
        assertTrue(phone.unsent().isEmpty())
        phone.close()
    }

    @Test fun `Tutup shift diketuk dua kali hanya mengirim satu`() = runTest(dispatcher) {
        val phone = ShiftPhone(this).also { it.open() }
        phone.openShift("300000")
        phone.shift.onClosingCashChanged("290000")
        phone.shift.closeSession()
        phone.shift.closeSession()
        advanceUntilIdle()
        assertEquals(1, phone.server.calls.count { it == "sync-close" })
        phone.assertClosedOnce(290_000)
        assertNull(phone.shift.uiState.value.errorMessage)
        assertEquals("selisih dari server", -10_000L, phone.shift.uiState.value.lastClosedSession?.difference?.toLong())

        phone.loseConnection()
        phone.restart()
        assertFalse("tidak muncul lagi saat offline", phone.shift.uiState.value.hasActiveSession)
        phone.close()
    }

    @Test fun `shift sudah ditutup pemilik, hasilnya ditampilkan dan tidak ditutup lagi`() = runTest(dispatcher) {
        val phone = ShiftPhone(this).also { it.open() }
        phone.openShift("300000")
        phone.server.closeByOwner(closingCash = 280_000)
        phone.closeShift("300000")
        phone.syncAll()
        phone.assertClosedOnce(280_000)
        val shown = phone.shift.uiState.value
        assertEquals("yang tampil adalah hitungan pemilik", 280_000L, shown.lastClosedSession?.closingCash?.toLong())
        assertFalse(shown.hasActiveSession)
        assertTrue(phone.unsent().isEmpty())
        phone.close()
    }

    @Test fun `penjualan yang belum terkirim masuk dulu, baru shiftnya ditutup`() = runTest(dispatcher) {
        val phone = ShiftPhone(this).also { it.open() }
        phone.openShift("300000")
        phone.loseConnection()
        phone.sellCash()
        phone.server.isDown = false
        phone.kasir.connectivity.online = true
        phone.server.answers["sync-checkout"] = FakeShiftServer.refusal(500, "INTERNAL_ERROR")
        phone.closeShift("370000")
        phone.syncAll()

        val shift = phone.server.shifts.single()
        assertEquals(listOf(1, 1), listOf(shift.saleIds.size, shift.closeCount))
        assertEquals("kas seharusnya saat ditutup sudah termasuk penjualannya", 370_000L, shift.expectedAtClose)
        phone.close()
    }
}
