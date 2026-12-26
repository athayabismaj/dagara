package id.dagara.app.data.printer

import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.CashSessionAdjustment
import id.dagara.app.data.model.ShiftEstimate
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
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
    "Uang awal" to "Rp 300.000", "Penjualan tunai" to "+Rp 1.250.000", "Cicilan piutang tunai" to "+Rp 200.000",
    "Kas masuk" to "+Rp 150.000", "Kas keluar" to "-Rp 75.000", "Uang dikembalikan" to "-Rp 50.000", "Kas seharusnya" to "Rp 1.775.000",
)

private val WIB = ZoneId.of("Asia/Jakarta")

private fun slip(session: CashSession, paperSize: String = "58mm", zone: ZoneId = WIB) =
    String(ShiftSlipFormatter.slipBytes(session, "Toko Dagara", paperSize, zone, Instant.parse("2026-12-07T14:00:00Z")), Charsets.ISO_8859_1)

private fun whatsApp(session: CashSession, zone: ZoneId = WIB) = ShiftSlipFormatter.whatsAppText(session, "Toko Dagara", zone)

private fun CashSession.inBoth(check: (String) -> Unit) = listOf(slip(this), slip(this, "80mm"), whatsApp(this)).forEach(check)

private fun String.flat() = replace(Regex("\\s+"), " ")

class ShiftSlipFormatterTest {
    @Test fun `tiap bagian kas ditulis terpisah di slip`() = listOf("58mm", "80mm").forEach { paper ->
        val rows = slip(closedShift, paper).lines()
        lines.forEach { (label, amount) ->
            val row = rows.indexOfFirst { label in it }
            // Yang tidak muat sebaris di 58 mm turun ke baris berikutnya, tidak dipotong.
            assertTrue("$label di $paper", (rows[row] + rows[row + 1].takeIf { it.startsWith(" ") }.orEmpty()).trimEnd().endsWith(amount))
        }
    }

    @Test fun `WhatsApp memakai angka yang sama`() {
        val rows = whatsApp(closedShift).replace("*", "").lines()
        lines.forEach { (label, amount) -> assertTrue(label, "$label: $amount" in rows) }
        assertEquals(listOf("Toko Dagara", "Slip tutup shift"), rows.take(2))
    }

    @Test fun `rincian yang tidak berjumlah pas tidak ditulis sebagian`() = closedShift.copy(systemCash = rupiah(1_880_000)).inBoth { text ->
        assertTrue(text.contains("Belum termuat"))
        assertTrue(text.contains("Rp 1.880.000"))
        assertFalse(text.contains("1.250.000"))
    }

    @Test fun `shift yang belum dihitung dan berubah setelah ditutup diberi keterangan`() {
        val change = CashSessionAdjustment("2026-12-08T09:00:00+07:00", null, "checkout_sync", rupiah(900_000), rupiah(1_775_000), rupiah(0), rupiah(0))
        closedShift.copy(isRecovered = true, isCashCounted = false, adjustmentsAfterClose = listOf(change)).inBoth { text ->
            assertTrue(text.contains("Shift susulan"))
            assertTrue(text.contains("Belum dihitung"))
            assertTrue(text.flat().contains("semula Rp 900.000"))
            assertFalse(text.contains("Kas cocok"))
        }
        assertFalse(slip(closedShift).flat().contains("berubah setelah shift ditutup"))
    }

    @Test fun `shift yang masih berjalan tidak menulis kas dihitung dan selisih`() =
        closedShift.copy(status = "OPEN", closedAt = null, closingCash = null, difference = null).inBoth { text ->
            assertTrue(text.contains("belum ditutup"))
            assertTrue(text.contains("Rp 1.775.000"))
            listOf("Slip tutup shift", "Kas dihitung", "Selisih", "Kas cocok").forEach { assertFalse(it, text.contains(it)) }
        }

    @Test fun `uang dikembalikan tidak ditulis bila tidak ada`() =
        closedShift.copy(totalCashOutReversal = BigDecimal.ZERO, systemCash = rupiah(1_825_000)).inBoth { assertFalse(it.contains("Uang dikembalikan")) }

    @Test fun `selisih ditulis dengan kata yang sama seperti di layar`() {
        closedShift.inBoth { assertTrue(it.contains("Kas cocok")) }
        closedShift.copy(difference = rupiah(20_000)).inBoth { assertTrue(it.contains("Lebih Rp 20.000")) }
        closedShift.copy(difference = rupiah(-7_000)).inBoth { assertTrue(it.contains("Kurang Rp 7.000")) }
    }

    @Test fun `perkiraan tidak memastikan selisih`() =
        closedShift.copy(estimate = ShiftEstimate(serverCopyAt = 1L), difference = rupiah(-7_000)).inBoth { text ->
            assertTrue(text.contains("Perkiraan"))
            assertTrue(text.contains("Belum pasti"))
            assertTrue(text.flat().contains("Penjualan online setelah"))
            assertFalse(text.contains("7.000"))
        }

    @Test fun `selama mencocokkan tidak ada angka kas yang ditulis`() = closedShift.copy(estimate = ShiftEstimate(1L, isMatching = true)).inBoth { text ->
        assertTrue(text.contains("Sedang mencocokkan"))
        assertFalse(text.contains("1.775.000 ") || text.lines().any { "Kas seharusnya" in it && "Rp" in it })
        assertFalse(text.contains("Kas cocok"))
    }

    @Test fun `jam mengikuti zona usaha dan penutup shift disebut`() {
        val byOwner = closedShift.copy(closedByUserId = "p1", closedByName = "Budi")
        val text = whatsApp(byOwner, ZoneId.of("Asia/Makassar"))
        assertTrue(text, text.contains("Buka: 7 Des 2026, 09.00"))
        assertTrue(text.contains("Tutup: 7 Des 2026, 18.00"))
        assertTrue(text.contains("Ditutup oleh: Budi"))
        assertFalse(whatsApp(closedShift.copy(closedByUserId = "k1", closedByName = "Ahmad")).contains("Ditutup oleh"))
    }
}
