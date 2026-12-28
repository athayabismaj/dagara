package id.dagara.app.ui.transaksi.detail

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.cash.CashierShift
import id.dagara.app.data.local.database.PendingSubmissionRecord
import id.dagara.app.data.local.database.PendingSubmissionScopes
import id.dagara.app.data.local.database.PendingSubmissionStatus
import id.dagara.app.data.local.database.PendingSubmissionStore
import id.dagara.app.data.local.database.RoomPendingSubmissionStore
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.model.RefundDisposition
import id.dagara.app.data.model.TransactionPaymentDetail
import id.dagara.app.data.transactions.ReversalType
import id.dagara.app.data.transactions.ReversalType.REFUND
import id.dagara.app.data.transactions.ReversalType.VOID
import id.dagara.app.data.transactions.TransactionReversalSubmitter
import id.dagara.app.data.transactions.uncertainReversals
import id.dagara.app.ui.transaksi.detail.ReversalTestServer.Companion.approval
import id.dagara.app.ui.transaksi.detail.ReversalTestServer.Companion.note
import id.dagara.app.ui.transaksi.detail.ReversalTestServer.Companion.refusal
import java.math.BigDecimal
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Batalkan dan refund: siapa yang boleh, apa yang dikirim, dan kapan laci terbuka. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ReversalControllerTest {
    private val server = ReversalTestServer(note("a", "cash" to 100_000))
    private val phone = PhoneStore()
    private var drawer = 0
    private var reloads = 0

    @Test
    fun `the owner sends right away`() = runTest {
        val page = open("OWNER")
        page.open(VOID)
        page.setReason("Salah memilih barang")
        page.submit()
        advanceUntilIdle()
        assertNull(server.calls.single().approvalId)
        assertNull(page.state.value.form)
        assertEquals(VOID, page.state.value.done?.type)
    }

    @Test
    fun `the cashier waits for an approval of this action on this note`() = runTest {
        ReversalType.entries.forEach { type ->
            server.notes["a"] = note("a", "cash" to 100_000)
            server.calls.clear()
            val page = open("KASIR")
            page.open(type)
            page.setReason("Salah memilih barang")
            page.submit()
            assertTrue(page.state.value.isAwaitingApproval)
            page.onApprovalGranted(approval("ok-1", ReversalType.entries.first { it != type }.approvalAction, "a"))
            advanceUntilIdle()
            assertTrue(server.calls.isEmpty())
            assertNotNull(page.state.value.error)

            page.submit()
            page.onApprovalGranted(approval("ok-1", type.approvalAction, "other"))
            advanceUntilIdle()
            assertTrue(server.calls.isEmpty())

            page.submit()
            page.onApprovalGranted(approval("ok-1", type.approvalAction, "a"))
            advanceUntilIdle()
            assertEquals("ok-1", server.calls.single().approvalId)
        }
    }

    @Test
    fun `a refund sends what happens to the goods`() = runTest {
        val page = open("OWNER")
        page.open(REFUND)
        page.setDisposition(RefundDisposition.DAMAGED)
        page.setReason("Barang diterima rusak")
        page.submit()
        advanceUntilIdle()
        assertEquals(RefundDisposition.DAMAGED, page.state.value.refund?.returnDisposition)
        assertEquals("RFD-1", page.state.value.refund?.refundNumber)
    }

    @Test
    fun `a double tap sends once, and a short reason is not sent`() = runTest {
        ReversalType.entries.forEach { type ->
            server.notes["a"] = note("a", "cash" to 100_000)
            server.calls.clear()
            val page = open("OWNER")
            page.open(type)
            page.setReason(" x  ")
            page.submit()
            assertNotNull(page.state.value.error)
            page.setReason("Salah memilih barang")
            page.submit()
            page.submit()
            assertTrue(page.state.value.isSending)
            advanceUntilIdle()
            assertEquals(1, server.calls.size)
        }
    }

    @Test
    fun `the form is locked while uncertain, also after closing it`() = runTest {
        val page = open("OWNER")
        server.loseNextAnswer = true
        page.open(REFUND)
        page.setReason("Alasan awal")
        page.submit()
        advanceUntilIdle()
        page.setReason("Alasan lain")
        page.setDisposition(RefundDisposition.DAMAGED)
        page.close()
        page.open(VOID)
        assertEquals(ReversalForm(REFUND, "Alasan awal"), page.state.value.form)
        page.submit()
        advanceUntilIdle()
        assertEquals(1, server.calls.toSet().size)
        assertEquals(REFUND, page.state.value.done?.type)
    }

    @Test
    fun `the drawer opens only when a cashier returns cash`() = runTest {
        fun paid(method: String, source: String = "CHECKOUT") =
            TransactionPaymentDetail("pay-$method", method, BigDecimal("100000"), paymentSource = source, paidAt = "2026-09-01T00:00:00Z")
        listOf(
            Triple("KASIR", listOf(paid("CASH")), 1),
            Triple("KASIR", listOf(paid("TRANSFER"), paid("CASH")), 1),
            Triple("KASIR", listOf(paid("TRANSFER")), 0),
            Triple("KASIR", listOf(paid("QRIS")), 0),
            Triple("KASIR", emptyList(), 0),
            // Cicilan bukan uang penjualan yang dikembalikan server.
            Triple("KASIR", listOf(paid("CASH", source = "RECEIVABLE_PAYMENT")), 0),
            // Yang dilakukan pemilik terjadi di luar laci shift kasir.
            Triple("OWNER", listOf(paid("CASH")), 0),
        ).forEach { (role, payments, opened) ->
            ReversalType.entries.forEach { type ->
                server.notes["a"] = note("a").copy(payments = payments)
                drawer = 0
                val page = open(role)
                page.open(type)
                page.setReason("Barang rusak")
                page.submit()
                advanceUntilIdle()
                if (role == "KASIR") {
                    assertEquals("belum disetujui, uang belum keluar", 0, drawer)
                    page.onApprovalGranted(approval("ok-1", type.approvalAction, "a"))
                    advanceUntilIdle()
                }
                assertEquals("$role $type ${payments.map { it.method }}", opened, drawer)
            }
        }
    }

    @Test
    fun `R-8 a cashier confirms the cash first when the drawer is short`() = runTest {
        ReversalType.entries.forEach { type ->
            server.notes["a"] = note("a", "cash" to 60_000, "transfer" to 40_000)
            server.calls.clear()
            val page = open("KASIR", shift = CashierShift.Open("shift-1", drawerCash = BigDecimal("45000")))
            page.open(type)
            page.setReason("Salah barang")
            advanceUntilIdle()
            assertEquals(DrawerShortage(inDrawer = BigDecimal("45000"), missing = BigDecimal("15000")), page.state.value.drawerShortage)
            page.submit()
            assertFalse("belum dicentang", page.state.value.isAwaitingApproval)
            assertNotNull(page.state.value.error)
            page.setCashReady(true)
            page.submit()
            page.onApprovalGranted(approval("ok-1", type.approvalAction, "a"))
            advanceUntilIdle()
            assertEquals(1, server.calls.size)
        }
    }

    @Test
    fun `R-8 no warning when the drawer is enough, unknown, or not the cashier's`() = runTest {
        listOf(
            "KASIR" to CashierShift.Open("shift-1", BigDecimal("100000")),
            "KASIR" to CashierShift.Open("shift-1", drawerCash = null),
            "KASIR" to CashierShift.Unknown,
            "OWNER" to CashierShift.Open("shift-1", BigDecimal.ZERO),
        ).forEach { (role, shift) ->
            val page = open(role, shift = shift)
            page.open(REFUND)
            advanceUntilIdle()
            assertNull("$role $shift", page.state.value.drawerShortage)
        }
    }

    @Test
    fun `a note already final elsewhere is told by code and details, not by the message`() = runTest {
        val page = open("OWNER")
        server.notes["a"] = server.notes.getValue("a").copy(status = "REFUNDED")
        page.open(VOID)
        page.setReason("Salah barang")
        page.submit()
        advanceUntilIdle()
        assertEquals(ReversalDone(REFUND, returned = emptyList(), isByOther = true), page.state.value.done)

        server.notes["a"] = note("a", "cash" to 100_000)
        val other = open("OWNER")
        server.refusals += refusal(400, "VALIDATION_ERROR", "Transaksi sudah pernah direfund")
        other.open(REFUND)
        other.setReason("Salah barang")
        other.submit()
        advanceUntilIdle()
        assertNull(other.state.value.done)
        assertEquals("Transaksi sudah pernah direfund", other.state.value.error)
    }

    @Test
    fun `nothing is sent when the phone cannot keep a record`() = runTest {
        val fullPhone = object : PendingSubmissionStore by phone {
            override suspend fun save(record: PendingSubmissionRecord) = false
        }
        val page = open("OWNER", fullPhone)
        page.open(VOID)
        page.setReason("Salah barang")
        page.submit()
        advanceUntilIdle()
        assertTrue(server.calls.isEmpty())
        assertNotNull(page.state.value.error)
        assertFalse(page.state.value.isSending)
    }

    @Test
    fun `a record of the old version moves to its own note, and an unreadable one is dropped`() = runTest {
        phone.save(record(PendingSubmissionScopes.CASHIER_VOID, """{"transactionId":"b","reason":"Salah barang","managerApprovalId":"ok-1"}"""))
        phone.save(record(VOID.scope("a"), "rusak"))
        assertNull(open("KASIR").state.value.uncertain)
        assertEquals(setOf(VOID.scope("b")), phone.records.keys)
        val moved = phone.uncertainReversals().single()
        assertEquals("k-${PendingSubmissionScopes.CASHIER_VOID}", moved.idempotencyKey)
        assertEquals("ok-1", moved.reversal.managerApprovalId)
    }

    @Test
    fun `the record survives in the database of the phone`() = runTest {
        val database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), TbTerminalDatabase::class.java)
            .allowMainThreadQueries().setQueryExecutor(Runnable::run).setTransactionExecutor(Runnable::run).build()
        fun store() = RoomPendingSubmissionStore(database.pendingSubmissionDao(), ownerUserIdProvider = { "kasir-1" })
        val page = open("OWNER", store())
        server.loseNextAnswer = true
        page.open(REFUND)
        page.setReason("Salah beli barang")
        page.submit()
        advanceUntilIdle()

        val reopened = open("OWNER", store())
        assertEquals(PendingSubmissionStatus.AMBIGUOUS, store().load(REFUND.scope("a"))?.status)
        assertEquals("Salah beli barang", reopened.state.value.uncertain?.reversal?.reason)
        reopened.submit()
        advanceUntilIdle()
        assertEquals(1, server.calls.toSet().size)
        assertTrue(store().uncertainReversals().isEmpty())
        database.close()
    }

    private fun record(scope: String, intent: String) =
        PendingSubmissionRecord(scope, "k-$scope", intent, status = PendingSubmissionStatus.AMBIGUOUS, createdAt = 1L, updatedAt = 1L)

    /** Nota dimuat seperti sebelum statusnya berubah di server, supaya pemeriksaan otomatis tidak ikut campur. */
    @Test
    fun `a reused key on an unchanged note points to the note and claims nothing`() = runTest {
        for (type in listOf(VOID, REFUND)) {
            for (isRecheck in listOf(false, true)) {
                server.calls.clear()
                val page = open("OWNER")
                page.open(type)
                page.setReason("Salah memilih barang")
                if (isRecheck) {
                    server.dropNextRequest = true
                    page.submit()
                    advanceUntilIdle()
                }
                server.refusals += refusal(409, "IDEMPOTENCY_KEY_REUSED")
                page.submit()
                advanceUntilIdle()
                val state = page.state.value
                assertTrue("$type periksa lagi=$isRecheck", state.needsNoteCheck)
                assertNull(state.error)
                assertNull(state.uncertain)
                assertEquals("Salah memilih barang", state.form?.reason)
                assertEquals("tidak mengirim sendiri", if (isRecheck) 2 else 1, server.calls.size)
                assertTrue(phone.records.isEmpty())

                val reloadsBefore = reloads
                page.openNote()
                assertNull(page.state.value.form)
                assertFalse(page.state.value.needsNoteCheck)
                assertEquals(reloadsBefore + 1, reloads)
            }
        }
        assertEquals(0, drawer)
    }

    private fun TestScope.open(role: String, store: PendingSubmissionStore = phone, shift: CashierShift = CashierShift.Unknown): ReversalController {
        val controller = ReversalController(this, TransactionReversalSubmitter(server, store), role, readShift = { shift }, onCashReturned = { drawer++ }, onOutdated = { reloads++ })
        launch { controller.onNoteLoaded(server.notes.getValue("a").copy(status = "PAID")) }
        advanceUntilIdle()
        return controller
    }
}
