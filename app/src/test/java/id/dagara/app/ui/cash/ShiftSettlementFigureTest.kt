package id.dagara.app.ui.cash

import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.CashSessionAdjustment
import id.dagara.app.data.model.ShiftEstimate
import id.dagara.app.data.printer.CashSessionSummaryFormatter
import java.math.BigDecimal
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private fun rupiah(value: Long) = BigDecimal.valueOf(value)

/** Contoh kas shift dari server: 300.000 + 1.250.000 + 200.000 + 150.000 - 75.000 - 50.000 = 1.775.000. */
private val closedShift = CashSession(
    id = "ses-1", userId = "k1", userName = "Ahmad", openedAt = "2026-12-07T08:00:00+07:00", closedAt = "2026-12-07T17:00:00+07:00",
    openingCash = rupiah(300_000), closingCash = rupiah(1_775_000), systemCash = rupiah(1_775_000), difference = BigDecimal.ZERO,
    totalExpenses = rupiah(75_000), totalReceivableCash = rupiah(200_000), totalManualCashIn = rupiah(150_000), notes = null, status = "CLOSED",
    totalCashSales = rupiah(1_250_000), totalCashOutReversal = rupiah(50_000),
    totalSales = rupiah(2_500_000), totalNonCashSales = rupiah(900_000), netCashSales = rupiah(1_200_000),
)

/** Tulisan dan jumlah yang harus sama di slip dan WhatsApp. */
private val lines = listOf(
    "Uang awal" to "Rp 300.000", "Penjualan tunai" to "Rp 1.250.000", "Cicilan piutang tunai" to "+ Rp 200.000",
    "Kas masuk" to "+ Rp 150.000", "Kas keluar" to "- Rp 75.000", "Uang dikembalikan" to "- Rp 50.000", "Kas seharusnya" to "Rp 1.775.000",
)

private fun slip(session: CashSession, paperSize: String = "58mm") =
    String(CashSessionSummaryFormatter.buildShiftSettlementBytes(session, paperSize = paperSize), Charsets.ISO_8859_1)

private fun String.lineWith(label: String): String = lines().first { label in it }

class ShiftSettlementTextTest {
    @Test fun `cicilan piutang dan kas masuk ditulis terpisah di slip`() = listOf("58mm", "80mm").forEach { paper ->
        val text = slip(closedShift, paper)
        // Yang tidak muat sebaris di 58 mm turun ke baris berikutnya, tidak dipotong.
        val rows = text.lines()
        lines.forEach { (label, amount) ->
            val row = rows.indexOfFirst { label in it }
            assertTrue("$label di $paper", (rows[row] + rows[row + 1].takeIf { it.startsWith(" ") }.orEmpty()).trimEnd().endsWith(amount))
        }
    }

    @Test fun `laporan WhatsApp memakai angka yang sama`() {
        val text = CashSessionSummaryFormatter.buildShiftSettlementWhatsAppText(closedShift)
        lines.forEach { (label, amount) -> assertTrue(label, text.lineWith(label).endsWith(": $amount")) }
    }

    @Test fun `rincian yang tidak berjumlah pas tidak ditulis sebagian`() {
        val session = closedShift.copy(systemCash = rupiah(1_880_000))
        listOf(slip(session), CashSessionSummaryFormatter.buildShiftSettlementWhatsAppText(session)).forEach { text ->
            assertTrue(text.contains("Belum termuat"))
            assertTrue(text.contains("Rp 1.880.000"))
            assertFalse(text.contains("1.250.000"))
        }
    }

    @Test fun `shift susulan yang belum dihitung tidak pernah ditulis pas`() {
        val change = CashSessionAdjustment("2026-12-08T09:00:00+07:00", null, "checkout_sync", rupiah(900_000), rupiah(1_775_000), rupiah(0), rupiah(0))
        val session = closedShift.copy(isRecovered = true, isCashCounted = false, adjustmentsAfterClose = listOf(change))
        val whatsApp = CashSessionSummaryFormatter.buildShiftSettlementWhatsAppText(session)
        listOf(slip(session), whatsApp).forEach { text ->
            assertTrue(text.contains("Shift susulan"))
            assertTrue(text.contains("Belum dihitung"))
            assertTrue(text.contains("semula Rp 900.000"))
            assertFalse(text.contains("SESUAI"))
        }
        assertFalse(slip(closedShift).contains("berubah setelah shift ditutup"))
    }

    @Test fun `slip shift yang masih berjalan tidak menulis kas dihitung dan selisih`() {
        val text = slip(closedShift.copy(status = "OPEN", closedAt = null, closingCash = null, difference = null))
        assertTrue(text.contains("BELUM DITUTUP"))
        assertTrue(text.lineWith("Kas seharusnya").contains("Rp 1.775.000"))
        listOf("TUTUP SHIFT", "Kas dihitung", "Selisih", "PAS").forEach { assertFalse(it, text.contains(it)) }
    }

    @Test fun `uang dikembalikan tidak ditulis bila tidak ada`() {
        val session = closedShift.copy(totalCashOutReversal = BigDecimal.ZERO, systemCash = rupiah(1_825_000))
        assertFalse(slip(session).contains("Uang dikembalikan"))
        assertFalse(CashSessionSummaryFormatter.buildShiftSettlementWhatsAppText(session).contains("Uang dikembalikan"))
    }

    @Test fun `shift yang ditutup offline hanya perkiraan dan selisihnya tidak dipastikan`() {
        val session = closedShift.copy(estimate = ShiftEstimate(serverCopyAt = 1L), difference = rupiah(-7_000))
        val whatsApp = CashSessionSummaryFormatter.buildShiftSettlementWhatsAppText(session)
        listOf(slip(session), whatsApp).forEach { text ->
            assertTrue(text.contains("Perkiraan"))
            assertTrue(text.contains("Belum pasti"))
            assertTrue(text.replace(Regex("\\s+"), " ").contains("Penjualan online setelah"))
            assertFalse(text.contains("7.000"))
            assertFalse(text.contains("KURANG"))
        }
    }
}
