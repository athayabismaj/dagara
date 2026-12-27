package id.dagara.app.ui.transaksi.detail

import id.dagara.app.data.transactions.ReversalType
import id.dagara.app.data.transactions.ReversalType.REFUND
import id.dagara.app.data.transactions.ReversalType.VOID
import id.dagara.app.data.transactions.TransactionReversalSubmitter
import id.dagara.app.ui.transaksi.detail.ReversalTestServer.Companion.note
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Batalkan dan refund yang jawabannya hilang, dari detail struk kasir. */
@OptIn(ExperimentalCoroutinesApi::class)
class UncertainReversalTest {
    private val phone = PhoneStore()
    private val server = ReversalTestServer(note("a", "cash" to 60_000, "transfer" to 40_000), note("b", "cash" to 25_000))
    private var drawer = 0

    @Test
    fun `R-4 every note keeps its own record`() = bothTypes { type ->
        server.dropNextRequest = true
        open("a", type).submit("Salah barang", approval = "ok-1")
        server.dropNextRequest = true
        open("b", type).submit("Salah jumlah", approval = "ok-2")
        val (first, second) = server.calls
        assertEquals("b", second.transactionId)

        val a = open("a", type)
        assertTrue(a.isUncertain)
        a.checkAgain()
        val b = open("b", type)
        assertTrue(b.isUncertain)
        b.checkAgain()
        assertEquals(listOf(first, second), server.calls.drop(2))
        assertTrue(phone.records.isEmpty())
        assertEquals(2, drawer)
    }

    private fun bothTypes(check: suspend TestScope.(ReversalType) -> Unit) = listOf(VOID, REFUND).forEach { type ->
        phone.records.clear()
        server.calls.clear()
        server.expiredApprovals.clear()
        server.notes["a"] = note("a", "cash" to 60_000, "transfer" to 40_000)
        server.notes["b"] = note("b", "cash" to 25_000)
        drawer = 0
        runTest { check(type) }
    }

    /** Membuka detail struk seperti setelah aplikasi dimatikan: hanya isi [phone] yang tersisa. */
    private fun TestScope.open(noteId: String, type: ReversalType): Page {
        val controller = ReversalController(
            scope = this,
            submitter = TransactionReversalSubmitter(server, phone),
            actorRole = "KASIR",
            onCashReturned = { drawer++ },
        )
        launch { controller.onNoteLoaded(server.notes.getValue(noteId)) }
        advanceUntilIdle()
        return Page(this, controller, noteId, type)
    }

    private class Page(
        private val scope: TestScope,
        private val controller: ReversalController,
        private val noteId: String,
        private val type: ReversalType,
    ) {
        val isUncertain get() = controller.state.value.uncertain != null
        val form get() = controller.state.value.form
        val error get() = controller.state.value.error.orEmpty()
        val message get() = controller.state.value.done?.message().orEmpty()

        fun submit(reason: String, approval: String) {
            controller.open(type)
            controller.setReason(reason)
            controller.submit()
            controller.onApprovalGranted(ReversalTestServer.approval(approval, type.approvalAction, noteId))
            scope.advanceUntilIdle()
        }

        fun checkAgain() {
            controller.submit()
            scope.advanceUntilIdle()
        }
    }
}
