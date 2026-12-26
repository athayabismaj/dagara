package id.dagara.app.ui.syncreviews

import id.dagara.app.data.repository.v1.OwnerSyncReviewActionResult
import id.dagara.app.data.repository.v1.SyncReviewCashImpact
import id.dagara.app.data.repository.v1.SyncReviewRecordedTime
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncReviewTextsTest {
    private fun accept(kind: String = "CHECKOUT", cash: Long = 330_000L) = acceptConsequences(sampleSyncReview(kind = kind, cash = cash))

    @Test
    fun saleConsequencesNameRevenueDateStockAndOnlyCashPart() {
        val lines = accept(cash = 100_000L)
        assertEquals("Omzet 23 Des 2026 bertambah dari nota Rp 330.000.", lines[0])
        assertEquals("Stok barang di nota ini berkurang.", lines[1])
        assertEquals("Kas shift 23 Des 2026 bertambah Rp 100.000 uang tunai.", lines[2])
        assertEquals("Kas shift 23 Des 2026 tidak berubah, karena tidak ada uang tunai yang masuk.", accept(cash = 0L)[2])
    }

    @Test
    fun otherKindsSayRevenueAndStockStay() {
        assertEquals("Kas shift 23 Des 2026 berkurang Rp 330.000.", accept("CASH_EXPENSE")[1])
        assertEquals("Kas shift 23 Des 2026 bertambah Rp 330.000 uang tunai.", accept("CASH_IN")[1])
        listOf("CASH_EXPENSE", "CASH_IN", "CASH_SESSION_OPEN", "CASH_SESSION_CLOSE").forEach {
            assertEquals("Omzet dan stok tidak berubah.", accept(it)[0])
        }
    }

    @Test
    fun dateNoteOnlyAppearsWhenServerReplacesPhoneTime() {
        val date = LocalDate.of(2026, 12, 24)
        assertNull(recordedDateNote(SyncReviewRecordedTime(date, "x")))
        assertTrue(recordedDateNote(SyncReviewRecordedTime(date, "x", "1 Feb 2027, 10.00", true))!!.contains("1 Feb 2027"))
        assertTrue(recordedDateNote(SyncReviewRecordedTime(date, "x", null, true))!!.contains("tidak terbaca"))
        assertEquals("Belum diketahui", recordedDateText(null))
    }

    @Test
    fun dismissTextsMentionCashOnlyWhenThereWasCash() {
        assertTrue(dismissConsequences(sampleSyncReview()).any { it.contains("selisih kas") })
        assertFalse(dismissConsequences(sampleSyncReview(cash = 0L)).any { it.contains("selisih kas") })
        assertEquals("Kas masuk Rp 330.000 tidak dicatat di shift itu.", dismissConsequences(sampleSyncReview(kind = "CASH_IN")).first())
        assertTrue(dismissConsequences(sampleSyncReview(kind = "CASH_SESSION_OPEN")).last().contains("satu per satu"))
    }

    @Test
    fun resultUsesServerNumbersInsteadOfServerNotes() {
        val base = OwnerSyncReviewActionResult(sampleSyncReview(status = "ACCEPTED"), null, emptyList(), null)
        assertEquals(
            listOf(
                "Nota disimpan dengan nomor baru TRX-1-S1. Nomor lama TRX-1 tetap bisa dicari.",
                "Masuk ke shift susulan SFT-9. Uang di shift itu belum dihitung.",
            ),
            decisionResultLines(base.copy(receiptNumber = "TRX-1-S1", originalReceiptNumber = "TRX-1", recoveredSessionNumber = "SFT-9")),
        )
        val impact = SyncReviewCashImpact(330_000L, 0L, 0L, 330_000L, "expected cash sesi kas")
        assertEquals(listOf("Uang tunai Rp 330.000 tidak masuk kas shift."), decisionResultLines(base.copy(cashImpact = impact)))
        val cashIn = SyncReviewCashImpact(0L, 0L, 150_000L, 150_000L, "x")
        assertEquals(listOf("Kas masuk Rp 150.000 tidak menambah kas shift."), decisionResultLines(base.copy(cashImpact = cashIn)))
    }

    @Test
    fun reasonLengthCountsCharactersLikeTheServer() {
        assertFalse(canSendDismiss("🧱🧱🧱"))
        assertTrue(canSendDismiss("🧱🧱🧱🧱🧱"))
        assertFalse(canSendDismiss("  ab  "))
    }
}
