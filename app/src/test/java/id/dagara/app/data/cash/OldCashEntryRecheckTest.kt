package id.dagara.app.data.cash

import id.dagara.app.data.local.cashexpense.CashMovementType
import id.dagara.app.data.model.CashEntry
import id.dagara.app.data.repository.CashEntryRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.produk.form.FakeStore
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Setelah server melupakan kuncinya, "shift sudah ditutup" tidak lagi berarti kas itu belum tercatat. */
class OldCashEntryRecheckTest {
    private val store = FakeStore()
    private var nowMillis = 1_000L
    private var answer: RepositoryResult<CashEntry> = RepositoryResult.Exception(IOException("terputus"))
    private val server = object : CashEntryRepository {
        override suspend fun record(shiftId: String, type: CashMovementType, idempotencyKey: String, amount: Long, category: String, description: String) = answer
        override suspend fun cancel(shiftId: String, type: CashMovementType, entryId: String, idempotencyKey: String, reason: String) = answer
        override suspend fun entries(shiftId: String) = RepositoryResult.Success(emptyList<CashEntry>())
    }
    private val submitter = CashEntrySubmitter(store, server, clockMillis = { nowMillis }, newKey = { "k-1" })

    private suspend fun recheckAfterDays(days: Long): CashEntrySendResult {
        val sent = submitter.record("s-1", CashMovementType.CASH_OUT, 20_000, "Air", "Galon") as CashEntrySendResult.Uncertain
        nowMillis += days * 86_400_000L
        answer = RepositoryResult.Error("SESSION_NOT_OPEN", "Shift sudah ditutup", httpStatus = 409)
        return submitter.checkAgain(sent.entry)
    }

    @Test fun `selama kuncinya diingat, kas yang belum tercatat menyusul lewat antrean`() = runTest {
        assertTrue(recheckAfterDays(29) is CashEntrySendResult.ShiftClosed)
    }

    @Test fun `sesudahnya tidak dikirim lewat antrean, pengguna melihat aktivitas kas dulu`() = runTest {
        val refused = recheckAfterDays(31) as CashEntrySendResult.Refused
        assertEquals("Lihat Aktivitas kas shift ini dulu sebelum mencatat lagi.", refused.message)
        assertNull(submitter.uncertain())
    }
}
