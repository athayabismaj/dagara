package id.dagara.app.ui.cash

import android.app.Application
import id.dagara.app.data.cash.ServerShift
import id.dagara.app.data.cash.ShiftCopyRefresher
import id.dagara.app.data.local.database.PendingSubmissionScopes
import id.dagara.app.data.local.entity.LocalPaymentEntity
import id.dagara.app.data.local.entity.LocalTransactionEntity
import id.dagara.app.data.local.model.ScaledDecimal2
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.ShiftCashPart
import id.dagara.app.data.model.cash
import id.dagara.app.data.printer.CashSessionSummaryFormatter
import id.dagara.app.data.repository.v1.toCashSession
import id.dagara.app.ui.kasharian.expectedCashAmount
import java.time.ZoneOffset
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

/**
 * Contoh di rencana. Server jam 10.00: 300.000 + 1.250.000 + 200.000 + 150.000 − 75.000 − 50.000 = 1.775.000. Di HP belum terkirim:
 * penjualan tunai 85.000 dan 40.000, kas keluar 20.000. Kas seharusnya 1.880.000.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ShiftCashTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private val parts = mapOf(
        ShiftCashPart.OPENING to 300_000L, ShiftCashPart.CASH_SALES to 1_375_000L, ShiftCashPart.RECEIVABLE to 200_000L,
        ShiftCashPart.CASH_IN to 150_000L, ShiftCashPart.CASH_OUT to 95_000L, ShiftCashPart.RETURNED to 50_000L,
    )

    private suspend fun ShiftPhone.openExampleShift(): ServerShift {
        val shift = server.addShift(300_000).apply { cashSales = 1_250_000; receivableCash = 200_000; otherCashIn = 150_000; returnedCash = 50_000 }
        server.expenseSentByOldVersion(shift, "lama", 75_000, "Air galon", "Air galon")
        open()
        return shift
    }

    private suspend fun ShiftPhone.localShiftId() = database.cashSessionDao().getLatestByStatus("OPEN")!!.localId

    private suspend fun ShiftPhone.saveSale(total: Long, status: SyncStatus = SyncStatus.PENDING, syncedAt: Long? = null) {
        val amount = ScaledDecimal2.ofWhole(total)
        val saleId = database.transactionDao().upsert(
            LocalTransactionEntity(
                clientGeneratedId = "sale-$total-$status", transactionCode = "TRX-$total", cashSessionLocalId = localShiftId(), cashierUserId = "kasir-1",
                status = "PAID", total = amount, paidAmount = amount, syncStatus = status, syncedAt = syncedAt, createdAt = kasir.now,
            )
        )
        database.paymentDao().upsert(LocalPaymentEntity(clientGeneratedId = "pay-$total-$status", transactionLocalId = saleId, method = "CASH", amount = amount))
    }

    /** Offline: dua penjualan tunai dan satu kas keluar yang dicatat lewat layar. */
    private suspend fun ShiftPhone.workOffline() {
        loseConnection()
        saveSale(85_000)
        saveSale(40_000)
        openShiftPage()
        cashOut("20000")
    }

    private fun CashSession.amounts() = cash?.lines?.associate { it.part to it.amount.toLong() }

    private fun CashSession.slip() = String(CashSessionSummaryFormatter.buildShiftSettlementBytes(this, paperSize = "80mm"), Charsets.ISO_8859_1)

    /** Angka yang sama di layar, Rincian, slip, dan WhatsApp. */
    private fun ShiftPhone.assertShows1880(expectedLabel: String) {
        val state = shift.uiState.value
        val session = state.activeSession!!
        assertEquals("layar", 1_880_000L, state.systemCash.toLong())
        assertEquals("rincian", parts, session.amounts())
        assertEquals(parts, state.shiftSummary()!!.drawer!!.lines.associate { it.part to it.amount.toLong() })
        listOf(session.slip(), CashSessionSummaryFormatter.buildShiftSettlementWhatsAppText(session)).forEach { text ->
            assertTrue(text, text.lines().first { expectedLabel in it }.contains("Rp 1.880.000"))
            listOf("1.375.000", "200.000", "150.000", "95.000", "50.000").forEach { assertTrue(it, text.contains("Rp $it")) }
        }
    }

    @Test fun `online dan semua terkirim memakai angka server apa adanya`() = runTest(dispatcher) {
        val phone = ShiftPhone(this).also { it.openExampleShift() }
        val session = phone.shift.uiState.value.activeSession!!
        assertEquals(1_775_000L, session.systemCash!!.toLong())
        assertEquals(1_775_000L, session.cash!!.expected.toLong())
        assertNull("bukan perkiraan", session.estimate)
        phone.close()
    }

    @Test fun `offline angka server terakhir ditambah data HP`() = runTest(dispatcher) {
        val phone = ShiftPhone(this).also { it.openExampleShift() }
        phone.workOffline()
        phone.assertShows1880("Perkiraan")
        val note = phone.shift.uiState.value.shiftDataNote()!!
        assertTrue(note, note.startsWith("2 penjualan (Rp 125.000) dan 1 kas keluar belum masuk server. Penjualan online setelah "))
        phone.close()
    }

    @Test fun `online selagi datanya belum terkirim memakai angka yang sama`() = runTest(dispatcher) {
        val phone = ShiftPhone(this).also { it.openExampleShift() }
        phone.workOffline()
        phone.reconnect()
        phone.restart()
        assertFalse(phone.shift.uiState.value.isUsingLocalActiveSession)
        phone.assertShows1880("Perkiraan")
        assertEquals("2 penjualan (Rp 125.000) dan 1 kas keluar belum masuk server.", phone.shift.uiState.value.shiftDataNote())
        assertEquals("kas keluar yang belum terkirim tetap terlihat", 2, phone.shift.uiState.value.cashMovements.size)
        phone.close()
    }

    @Test fun `tutup shift offline memakai 1880000, bukan menghitung ulang dari data HP`() = runTest(dispatcher) {
        val phone = ShiftPhone(this).also { it.openExampleShift() }
        phone.workOffline()
        phone.closeShift("1870000", note = "Kembalian kurang")
        val closed = phone.shift.uiState.value.lastClosedSession!!
        assertEquals(listOf(1_880_000L, 1_870_000L, -10_000L), listOf(closed.systemCash, closed.closingCash, closed.difference).map { it!!.toLong() })
        assertEquals(parts, closed.amounts())
        assertTrue(closed.slip().lines().first { "Selisih" in it }.contains("Belum pasti"))
        phone.close()
    }

    @Test fun `halaman pemilik membaca angka server yang sama`() = runTest(dispatcher) {
        val phone = ShiftPhone(this)
        val shift = phone.openExampleShift()
        shift.cashSales += 125_000
        phone.server.expenseSentByOldVersion(shift, "baru", 20_000, "Air galon", "Air galon")
        val owner = phone.server.cashApi.get(shift.id).body()!!.data!!.toCashSession(ZoneOffset.UTC)
        assertEquals(1_880_000L, owner.expectedCashAmount())
        assertEquals(parts, owner.amounts())
        phone.close()
    }

    @Test fun `shift dari versi lama menulis total saja, rinciannya tidak ditulis 0`() = runTest(dispatcher) {
        val phone = ShiftPhone(this).also { it.openExampleShift() }
        // Versi lama hanya menyimpan total dari server, tanpa rincian dan tanpa nomor shift.
        phone.database.pendingSubmissionDao().deleteByScopePrefix(PendingSubmissionScopes.SHIFT_COPY_PREFIX)
        phone.database.cashSessionDao().getLatestByStatus("OPEN")!!.let { phone.database.cashSessionDao().upsert(it.copy(sessionNumber = null)) }
        phone.workOffline()
        val state = phone.shift.uiState.value
        assertEquals(1_880_000L, state.systemCash.toLong())
        assertNotNull("perkiraan", state.activeSession!!.estimate)
        assertNull(state.activeSession!!.cash)
        assertNull(state.shiftSummary())
        assertTrue(state.activeSession!!.slip().contains("Belum termuat"))

        phone.closeShift("1870000")
        assertEquals(-10_000L, phone.shift.uiState.value.lastClosedSession!!.difference!!.toLong())
        phone.close()
    }

    @Test fun `kembali online rincian shift versi lama lengkap lagi`() = runTest(dispatcher) {
        val phone = ShiftPhone(this).also { it.openExampleShift() }
        phone.database.pendingSubmissionDao().deleteByScopePrefix(PendingSubmissionScopes.SHIFT_COPY_PREFIX)
        phone.workOffline()
        phone.reconnect()
        phone.restart()
        phone.assertShows1880("Perkiraan")
        phone.close()
    }

    @Test fun `kas keluar offline dibatasi uang di laci`() = runTest(dispatcher) {
        val phone = ShiftPhone(this).also { it.openExampleShift() }
        phone.workOffline()
        phone.cashOut("2000000")
        assertEquals("Kas di laci hanya Rp 1.880.000.", phone.shift.uiState.value.errorMessage)
        phone.cashOut("1880000")
        assertNull(phone.shift.uiState.value.errorMessage)
        assertEquals(0L, phone.shift.uiState.value.systemCash.toLong())
        phone.close()
    }

    @Test fun `batas laci dilewati selama ada data yang ditinjau pemilik`() = runTest(dispatcher) {
        val phone = ShiftPhone(this).also { it.openExampleShift() }
        phone.loseConnection()
        phone.saveSale(85_000, SyncStatus.IN_REVIEW)
        phone.openShiftPage()
        assertEquals("uangnya sudah di laci", 1_860_000L, phone.shift.uiState.value.systemCash.toLong())
        phone.cashOut("2000000")
        assertNull(phone.shift.uiState.value.errorMessage)
        phone.close()
    }

    @Test fun `penjualan yang diputuskan tidak dicatat dan yang sudah masuk angka server tidak dihitung`() = runTest(dispatcher) {
        val phone = ShiftPhone(this).also { it.openExampleShift() }
        phone.loseConnection()
        phone.saveSale(85_000, SyncStatus.DISMISSED)
        phone.saveSale(40_000, SyncStatus.SYNCED, syncedAt = phone.kasir.now - 1)
        phone.openShiftPage()
        assertEquals(1_775_000L, phone.shift.uiState.value.systemCash.toLong())
        assertTrue(phone.shift.uiState.value.shiftDataNote()!!.startsWith("Penjualan online setelah "))
        phone.close()
    }

    @Test fun `penjualan yang terkirim setelah angka server diambil tidak hilang saat koneksi putus lagi`() = runTest(dispatcher) {
        val phone = ShiftPhone(this).also { it.openExampleShift() }
        phone.pass(minutes = 5)
        phone.loseConnection()
        phone.saveSale(85_000, SyncStatus.SYNCED, syncedAt = phone.kasir.now)
        phone.openShiftPage()
        assertEquals(1_860_000L, phone.shift.uiState.value.systemCash.toLong())
        phone.close()
    }

    @Test fun `ringkasan yang gagal tidak membuat angka shift tinggal sebagian`() = runTest(dispatcher) {
        val phone = ShiftPhone(this)
        phone.server.answers["summary"] = id.dagara.app.data.cash.FakeShiftServer.refusal(500, "INTERNAL_ERROR")
        phone.openExampleShift()
        assertEquals(1_775_000L, phone.shift.uiState.value.shiftSummary()!!.drawer!!.expected.toLong())
        assertFalse("satu permintaan saja", "summary" in phone.server.calls)
        phone.close()
    }

    @Test fun `shift yang ditutup paksa pemilik disalin dengan hitungan dan jam server`() = runTest(dispatcher) {
        val phone = ShiftPhone(this).also { it.openExampleShift() }
        phone.pass(minutes = 30)
        phone.server.closeByOwner(1_700_000)
        phone.pass(minutes = 60)
        phone.openShiftPage()
        assertFalse(phone.shift.uiState.value.hasActiveSession)
        val copy = phone.database.cashSessionDao().getByServerId("srv-shift-1")!!
        assertEquals("CLOSED", copy.status)
        assertEquals(1_700_000L, copy.actualCash?.toBigDecimal()?.toLong())
        assertEquals("jam tutup dari server", phone.kasir.now - 60 * 60_000L, copy.closedAt)
        phone.close()
    }

    @Test fun `uang laci yang berubah di server memperbarui perkiraan offline`() = runTest(dispatcher) {
        val phone = ShiftPhone(this)
        val shift = phone.openExampleShift()
        val refresher = ShiftCopyRefresher(this, phone.kasir.shiftRepository, phone.kasir.sessions, isCashier = { true })
        shift.cashSales += 500_000
        refresher.refresh()
        advanceUntilIdle()
        phone.loseConnection()
        phone.openShiftPage()
        assertEquals(2_275_000L, phone.shift.uiState.value.systemCash.toLong())
        phone.close()
    }
}
