package id.dagara.app.ui.transaksi.detail

import id.dagara.app.data.transactions.ReversalType
import id.dagara.app.data.transactions.ReversalType.REFUND
import id.dagara.app.data.transactions.ReversalType.VOID
import id.dagara.app.data.transactions.TransactionReversalSubmitter
import id.dagara.app.ui.transaksi.detail.ReversalTestServer.Companion.note
import id.dagara.app.ui.transaksi.detail.ReversalTestServer.Companion.refusal
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Batalkan dan refund yang jawabannya hilang, dari detail struk kasir. */
@OptIn(ExperimentalCoroutinesApi::class)
class UncertainReversalTest {
    private val phone = PhoneStore()
    private val server = ReversalTestServer(note("a", "cash" to 60_000, "transfer" to 40_000), note("b", "cash" to 25_000))
    private var drawer = 0

    @Test
    fun `R-3 an answer that says nothing about the lost one keeps it locked`() = bothTypes { type ->
        server.loseNextAnswer = true
        val page = open("a", type)
        page.submit("Salah barang", approval = "ok-1")
        assertTrue(page.isUncertain)
        listOf(
            refusal(500, "INTERNAL_SERVER_ERROR"), refusal(401, "UNAUTHORIZED"), refusal(429, "RATE_LIMITED"), refusal(409, "CONFLICT"),
        ).forEach { answer ->
            server.refusals += answer
            page.checkAgain()
            assertTrue("$type ${answer.code}", page.isUncertain)
        }
        page.checkAgain()
        assertFalse(page.isUncertain)
        assertEquals("isi dan kuncinya tidak pernah berubah", 1, server.calls.toSet().size)
        assertEquals(6, server.calls.size)
        assertEquals(1, drawer)
    }

    @Test
    fun `R-3 a coded 500 on the first try is uncertain`() = bothTypes { type ->
        server.refusals += refusal(500, "INTERNAL_SERVER_ERROR")
        val page = open("a", type)
        page.submit("Salah barang", approval = "ok-1")
        assertTrue(page.isUncertain)
    }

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

    @Test
    fun `R-5 a reused key stays until the note itself says what happened`() = bothTypes { type ->
        server.loseNextAnswer = true
        val page = open("a", type)
        page.submit("Salah barang", approval = "ok-1")
        server.refusals += refusal(409, "IDEMPOTENCY_KEY_REUSED")
        server.detailAnswer = refusal(503, "HTTP_503")
        page.checkAgain()
        assertTrue(page.isUncertain)

        server.refusals += refusal(409, "IDEMPOTENCY_KEY_REUSED")
        server.detailAnswer = null
        page.checkAgain()
        assertFalse(page.isUncertain)
        assertEquals(1, server.calls.toSet().size)
        assertEquals(1, drawer)
    }

    @Test
    fun `R-6 a reversal that turns out saved is reported and opens the drawer once`() = bothTypes { type ->
        server.loseNextAnswer = true
        open("a", type).submit("Salah barang", approval = "ok-1")
        assertEquals(0, drawer)

        val reopened = open("a", type)
        assertFalse(reopened.isUncertain)
        assertTrue(reopened.message, reopened.message.contains("Rp 60.000 tunai") && reopened.message.contains("Rp 40.000 transfer"))
        assertEquals(1, drawer)
        open("a", type)
        assertEquals(1, drawer)
        assertTrue(phone.records.isEmpty())
    }

    @Test
    fun `R-6 a reversal done by someone else does not open the drawer`() = bothTypes { type ->
        server.dropNextRequest = true
        open("a", type).submit("Salah barang", approval = "ok-1")
        server.notes["a"] = server.notes.getValue("a").copy(status = if (type == VOID) "VOIDED" else "REFUNDED")

        val reopened = open("a", type)
        assertFalse(reopened.isUncertain)
        assertTrue(reopened.message.isNotBlank())
        assertEquals(0, drawer)
    }

    @Test
    fun `R-7 an expired approval means nothing was saved, so the form opens again`() = bothTypes { type ->
        server.dropNextRequest = true
        val page = open("a", type)
        page.submit("Salah barang", approval = "ok-1")
        server.expiredApprovals += "ok-1"
        page.checkAgain()
        assertFalse(page.isUncertain)
        assertTrue(phone.records.isEmpty())
        assertEquals("Salah barang", page.form?.reason)
        assertTrue(page.error, page.error.startsWith("Kiriman sebelumnya tidak tersimpan."))

        page.submit("Salah jumlah", approval = "ok-2")
        val sent = server.calls.last()
        assertEquals("Salah jumlah", sent.reason)
        assertEquals("ok-2", sent.approvalId)
        assertNotEquals(server.calls.first().key, sent.key)
        assertEquals(1, drawer)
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
