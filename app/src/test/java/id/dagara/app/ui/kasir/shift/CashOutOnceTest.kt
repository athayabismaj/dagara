package id.dagara.app.ui.kasir.shift

import android.app.Application
import id.dagara.app.data.cash.FakeShiftServer
import id.dagara.app.data.local.cashexpense.CashMovementType
import id.dagara.app.data.local.entity.PendingSubmissionEntity
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.data.model.expectedCash
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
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

/** Satu kali kas keluar = satu catatan, di shift saat tombolnya ditekan. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CashOutOnceTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun ShiftPhone.expenses(shift: Int = 0) = server.shifts[shift].expenses.map { it.amount }

    @Test fun `jawaban hilang lalu isiannya diubah, yang dikirim ulang tetap catatan pertama`() = runTest(dispatcher) {
        val phone = ShiftPhone(this).also { it.open() }
        phone.openShift("300000")
        phone.server.losesAnswerOf += "expense"
        phone.cashOut("20000")
        assertEquals("belum pasti, laci belum dibuka", 0, phone.drawerOpened)

        phone.reconnect()
        phone.cashOut("25000", note = "Bensin")
        assertEquals("tetap satu catatan", listOf(20_000L), phone.expenses())
        assertEquals(1, phone.drawerOpened)
        phone.syncAll()
        assertEquals(listOf(20_000L), phone.expenses())
        phone.close()
    }

    @Test fun `aplikasi mati saat belum pasti, setelah dibuka lagi catatannya masih menunggu diperiksa`() = runTest(dispatcher) {
        val phone = ShiftPhone(this).also { it.open() }
        phone.openShift("300000")
        phone.server.losesAnswerOf += "expense"
        phone.cashOut("20000")
        phone.pass(minutes = 80 * 60)
        phone.reconnect()
        phone.restart()
        phone.cashOut("20000", note = "Air galon toko")
        assertEquals(listOf(20_000L), phone.expenses())

        phone.cashOut("5000", note = "Parkir")
        assertEquals("setelah beres, catatan baru bisa dibuat", listOf(20_000L, 5_000L), phone.expenses())
        phone.close()
    }

    @Test fun `shift berganti sebelum diperiksa, catatannya tetap di shift semula`() = runTest(dispatcher) {
        val phone = ShiftPhone(this).also { it.open() }
        phone.openShift("300000")
        phone.server.losesAnswerOf += "expense"
        phone.cashOut("20000")
        phone.reconnect()
        phone.server.closeByOwner(closingCash = 280_000)
        phone.restart()
        phone.openShift("100000")
        phone.cashOut("20000")
        assertEquals(listOf(20_000L), phone.expenses(shift = 0))
        assertEquals("tidak masuk ke shift lain", emptyList<Long>(), phone.expenses(shift = 1))
        phone.close()
    }

    @Test fun `setelah belum pasti, jawaban yang bukan kepastian tidak membuang kuncinya`() = runTest(dispatcher) {
        for ((status, code) in listOf(401 to "UNAUTHORIZED", 429 to "RATE_LIMITED", 409 to "CONFLICT", 503 to "SERVICE_UNAVAILABLE")) {
            val phone = ShiftPhone(this).also { it.open() }
            phone.openShift("300000")
            phone.server.losesAnswerOf += "expense"
            phone.cashOut("20000")
            phone.reconnect()
            phone.server.answers["expense"] = FakeShiftServer.refusal(status, code)
            phone.cashOut("20000")
            phone.reconnect()
            phone.cashOut("20000")
            assertEquals("$status $code", listOf(20_000L), phone.expenses())
            assertEquals("$status $code: laci dibuka sekali", 1, phone.drawerOpened)
            phone.close()
        }
    }

    @Test fun `kas masuk tersimpan sekali walau jawabannya hilang`() = runTest(dispatcher) {
        val phone = ShiftPhone(this).also { it.server.addShift(300_000); it.open() }
        phone.server.losesAnswerOf += "cash-in"
        phone.cashOut("50000", type = CashMovementType.CASH_IN)
        assertEquals("Kas masuk", phone.state.uncertain?.title)
        assertEquals(0, phone.drawerOpened)
        phone.reconnect()
        phone.cashOut("50000", type = CashMovementType.CASH_IN)
        assertEquals(listOf(50_000L), phone.server.active!!.cashIns.map { it.amount })
        assertEquals(1, phone.drawerOpened)
        assertEquals(350_000L, phone.running!!.expectedCash!!.toLong())
        phone.close()
    }

    @Test fun `diketuk dua kali hanya mencatat satu`() = runTest(dispatcher) {
        val phone = ShiftPhone(this).also { it.open() }
        phone.openShift("300000")
        phone.fillEntry("20000")
        phone.shift.onAction(KasShiftAction.SaveEntry)
        phone.shift.onAction(KasShiftAction.SaveEntry)
        advanceUntilIdle()
        assertEquals(1, phone.server.calls.count { it == "expense" })
        assertEquals(listOf(20_000L), phone.expenses())
        assertEquals(1, phone.drawerOpened)
        phone.close()
    }

    @Test fun `penjualan tunai belum terkirim, kas keluar ikut antrean supaya tidak ditolak keliru`() = runTest(dispatcher) {
        val phone = ShiftPhone(this).also { it.open() }
        phone.openShift("0")
        phone.loseConnection()
        phone.sellCash()
        phone.server.isDown = false
        phone.kasir.connectivity.online = true
        phone.server.answers["sync-checkout"] = FakeShiftServer.refusal(500, "INTERNAL_ERROR")
        phone.cashOut("50000")
        assertNull(phone.problem)
        assertEquals("tidak dikirim mendahului penjualannya", 0, phone.server.calls.count { it == "expense" })
        assertEquals(1, phone.unsent(SyncEntityType.CASH_EXPENSE).size)
        phone.syncAll()
        assertEquals(listOf(50_000L), phone.expenses())
        assertTrue(phone.unsent().isEmpty())
        phone.close()
    }

    @Test fun `pasti belum tersimpan, isiannya bisa diubah lagi`() = runTest(dispatcher) {
        val phone = ShiftPhone(this).also { it.open() }
        phone.openShift("300000")
        phone.cashOut("400000")
        assertEquals("ditolak server karena melebihi isi laci", emptyList<Long>(), phone.expenses())
        phone.cashOut("40000")
        assertEquals(listOf(40_000L), phone.expenses())
        assertEquals(1, phone.drawerOpened)
        phone.close()
    }

    @Test fun `catatan belum pasti dari versi lama dikenali dan diselesaikan dengan kunci yang sama`() = runTest(dispatcher) {
        val phone = ShiftPhone(this).also { it.open() }
        phone.openShift("300000")
        val shift = phone.server.shifts.single()
        phone.server.expenseSentByOldVersion(shift, key = "kunci-lama", amount = 15_000, category = "Air / Galon", description = "Galon | 2")
        phone.database.pendingSubmissionDao().upsert(
            PendingSubmissionEntity(
                ownerUserId = "kasir-1", scope = "v1-cash-expense:${shift.id}", idempotencyKey = "kunci-lama",
                intentJson = "amount=15000|category=Air / Galon|description=Galon | 2", status = "IN_FLIGHT",
                createdAt = phone.kasir.now, updatedAt = phone.kasir.now,
            )
        )
        phone.restart()
        phone.cashOut("99000")
        assertEquals(listOf(15_000L), phone.expenses())
        assertTrue(phone.database.pendingSubmissionDao().getByScopePrefix("kasir-1", "v1-cash").isEmpty())
        phone.close()
    }
}
