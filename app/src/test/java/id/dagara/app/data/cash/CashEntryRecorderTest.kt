package id.dagara.app.data.cash

import android.app.Application
import id.dagara.app.data.local.cashexpense.CashMovementType
import id.dagara.app.data.local.cashexpense.CashMovementType.CASH_IN
import id.dagara.app.data.local.cashexpense.CashMovementType.CASH_OUT
import id.dagara.app.data.model.CashEntry
import id.dagara.app.data.model.expectedCash
import id.dagara.app.ui.checkout.CheckoutPhone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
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

/** Kas masuk, kas keluar, dan pembatalannya: satu kejadian = satu catatan, dan daftarnya tidak pernah kembar. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CashEntryRecorderTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private inner class Drawer(test: TestScope) {
        val server = FakeShiftServer { phone.now }
        val phone: CheckoutPhone = CheckoutPhone(test, shiftServer = server)
        val recorder get() = phone.cashEntryRecorder!!
        val activities get() = phone.shiftActivities!!
        var shiftId = 0L

        suspend fun open() = apply {
            phone.open()
            server.addShift(300_000)
            reload()
        }

        suspend fun reload() {
            val shift = server.shifts.first()
            val remote = (phone.shiftRepository.getSessionById(shift.id) as id.dagara.app.data.repository.RepositoryResult.Success).data
            shiftId = phone.sessions.mirrorRemoteSession(remote, phone.now).localId
        }

        suspend fun record(type: CashMovementType, amount: Long, category: String = "Lainnya", note: String = "", isOffline: Boolean = false) =
            recorder.record(shiftId, type, amount, category, note, isOffline)

        suspend fun rows(isFresh: Boolean = true): List<Pair<Long, ShiftActivityStatus>> {
            if (isFresh) assertTrue(activities.refresh(shiftId))
            return activities.read(shiftId, recorder.uncertain()).map { it.entry.amount to it.status }
        }

        suspend fun expected() = phone.shiftService.readShift(shiftId)!!.session.expectedCash?.toLong()
        fun reconnect() { server.isDown = false }
        fun close() = phone.close()
    }

    @Test fun `kas masuk dan keluar langsung ke server, catatan kosong tidak ditampilkan dua kali`() = runTest(dispatcher) {
        val drawer = Drawer(this).open()
        assertEquals(CashEntryResult.OnServer, drawer.record(CASH_IN, 50_000, "Ongkos kirim"))
        drawer.phone.now += 60_000
        assertEquals(CashEntryResult.OnServer, drawer.record(CASH_OUT, 20_000, "Konsumsi toko", "Air galon"))
        assertEquals("Ongkos kirim", drawer.server.shifts.single().cashIns.single().description)
        drawer.activities.refresh(drawer.shiftId)
        val rows = drawer.activities.read(drawer.shiftId)
        assertEquals("terbaru di atas", listOf("Konsumsi toko" to "Air galon", "Ongkos kirim" to ""), rows.map { it.entry.category to it.entry.note })
        drawer.close()
    }

    @Test fun `jawaban hilang untuk ketiga jenis, diperiksa lagi tetap satu catatan`() = runTest(dispatcher) {
        for ((call, type) in listOf("expense" to CASH_OUT, "cash-in" to CASH_IN)) {
            val drawer = Drawer(this).open()
            drawer.server.losesAnswerOf += call
            val sent = drawer.record(type, 20_000) as CashEntryResult.Uncertain
            assertEquals("yang kedua ditahan", sent.entry, (drawer.record(type, 99_000) as CashEntryResult.Uncertain).entry)
            drawer.reconnect()
            assertEquals("yang belum pasti tampil sendiri, bukan sebagai baris", emptyList<Any>(), drawer.rows())
            assertEquals(CashEntryResult.OnServer, drawer.recorder.checkAgain(drawer.recorder.uncertain()!!))
            assertNull(drawer.recorder.uncertain())
            assertEquals(listOf(20_000L to ShiftActivityStatus.ON_SERVER), drawer.rows())

            val entry = drawer.activities.read(drawer.shiftId).single().entry
            drawer.server.losesAnswerOf += if (type == CASH_OUT) "void-expense" else "void-cash-in"
            assertTrue(drawer.recorder.cancel("srv-shift-1", entry, "Salah catat") is CashEntryResult.Uncertain)
            drawer.reconnect()
            assertEquals(CashEntryResult.OnServer, drawer.recorder.checkAgain(drawer.recorder.uncertain()!!))
            assertEquals(listOf(20_000L to ShiftActivityStatus.CANCELLED), drawer.rows())
            drawer.reload()
            assertEquals("yang batal tidak dihitung", 300_000L, drawer.expected())
            drawer.close()
        }
    }

    @Test fun `belum pasti lalu 401, 429, CONFLICT, atau 503 tidak membuang kuncinya`() = runTest(dispatcher) {
        for ((status, code) in listOf(401 to "UNAUTHORIZED", 429 to "RATE_LIMITED", 409 to "CONFLICT", 503 to "SERVICE_UNAVAILABLE")) {
            val drawer = Drawer(this).open()
            drawer.server.losesAnswerOf += "cash-in"
            drawer.record(CASH_IN, 20_000)
            drawer.reconnect()
            drawer.server.answers["cash-in"] = FakeShiftServer.refusal(status, code)
            assertTrue("$status", drawer.recorder.checkAgain(drawer.recorder.uncertain()!!) is CashEntryResult.Uncertain)
            assertEquals(CashEntryResult.OnServer, drawer.recorder.checkAgain(drawer.recorder.uncertain()!!))
            assertEquals("$status", 1, drawer.server.shifts.single().cashIns.size)
            drawer.close()
        }
    }

    @Test fun `melebihi isi laci ditolak dengan angka dari server`() = runTest(dispatcher) {
        val drawer = Drawer(this).open()
        assertEquals("Kas di laci hanya Rp 300.000.", (drawer.record(CASH_OUT, 400_000) as CashEntryResult.Refused).message)
        assertEquals("Kas di laci hanya Rp 300.000.", (drawer.record(CASH_OUT, 400_000, isOffline = true) as CashEntryResult.Refused).message)
        assertNull(drawer.recorder.uncertain())
        drawer.close()
    }

    @Test fun `sudah dibatalkan dari perangkat lain dianggap selesai`() = runTest(dispatcher) {
        val drawer = Drawer(this).open()
        drawer.record(CASH_OUT, 20_000)
        drawer.activities.refresh(drawer.shiftId)
        val entry: CashEntry = drawer.activities.read(drawer.shiftId).single().entry
        assertEquals(CashEntryResult.OnServer, drawer.recorder.cancel("srv-shift-1", entry, "Salah catat"))
        assertEquals(CashEntryResult.OnServer, drawer.recorder.cancel("srv-shift-1", entry, "Salah lagi"))
        assertEquals("Salah catat", drawer.server.shifts.single().expenses.single().void!!.reason)
        drawer.close()
    }

    @Test fun `ternyata tidak pernah sampai dan shiftnya sudah ditutup, catatannya menyusul ke shift itu sekali`() = runTest(dispatcher) {
        val drawer = Drawer(this).open()
        drawer.server.answers["expense"] = FakeShiftServer.refusal(503, "SERVICE_UNAVAILABLE")
        val sent = drawer.record(CASH_OUT, 20_000, "Bensin armada") as CashEntryResult.Uncertain
        drawer.phone.now += 60_000
        drawer.server.closeByOwner(closingCash = 280_000)
        drawer.reload()
        assertEquals(CashEntryResult.OnPhone(), drawer.recorder.checkAgain(sent.entry))
        assertNull(drawer.recorder.uncertain())
        repeat(3) { drawer.phone.engine!!.runOnce("kasir-1") }
        assertEquals(listOf("Bensin armada" to 20_000L), drawer.server.shifts.single().expenses.map { it.category to it.amount })
        assertEquals(listOf(20_000L to ShiftActivityStatus.ON_SERVER), drawer.rows())
        drawer.close()
    }

    @Test fun `catatan HP yang jawabannya hilang tampil sekali, dan daftar server tersimpan untuk saat offline`() = runTest(dispatcher) {
        val drawer = Drawer(this).open()
        drawer.record(CASH_IN, 10_000)
        drawer.record(CASH_OUT, 5_000, isOffline = true)
        assertEquals(listOf(5_000L to ShiftActivityStatus.NOT_SENT, 10_000L to ShiftActivityStatus.ON_SERVER), drawer.rows().sortedBy { it.first })
        drawer.server.losesAnswerOf += "sync-expense"
        drawer.phone.engine!!.runOnce("kasir-1")
        drawer.reconnect()
        val seen = listOf(5_000L to ShiftActivityStatus.ON_SERVER, 10_000L to ShiftActivityStatus.ON_SERVER)
        assertEquals("sudah di server, HP belum tahu", seen, drawer.rows().sortedBy { it.first })
        drawer.server.isDown = true
        assertEquals("offline memakai yang tersimpan", seen, drawer.rows(isFresh = false).sortedBy { it.first })
        drawer.close()
    }

    @Test fun `ditutup pemilik, HP tahu siapa dan kapan sampai shift baru dibuka`() = runTest(dispatcher) {
        val drawer = Drawer(this).open()
        drawer.phone.now += 3_600_000
        drawer.server.closeByOwner(closingCash = 300_000, isCounted = false)
        drawer.reload()
        val last = LastShiftReader(drawer.phone.database, drawer.phone.shiftRepository, drawer.phone.sessions)
        val shown = last.read("kasir-1")!!
        assertEquals("Budi" to drawer.phone.now, shown.closedByOther!!.closedBy to shown.closedAt)
        assertEquals("belum dihitung bukan kas cocok", null to null, shown.countedCash to shown.difference)
        drawer.server.addShift(100_000)
        drawer.phone.sessions.mirrorRemoteSession((drawer.phone.shiftRepository.getActiveSession() as id.dagara.app.data.repository.RepositoryResult.Success).data!!, drawer.phone.now)
        assertNull(ShiftCopyStore(drawer.phone.database.pendingSubmissionDao()).closedByOther("kasir-1"))
        drawer.close()
    }
}
