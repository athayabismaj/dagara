package id.dagara.app.ui.transaksi.detail

import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.TransactionPaymentDetail
import id.dagara.app.ui.keuangan.shared.dateIn
import id.dagara.app.ui.keuangan.shared.formatTimeDot
import id.dagara.app.ui.transaksi.detail.components.buildInfoRows
import id.dagara.app.ui.transaksi.detail.components.buildPaymentRows
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId
import java.util.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Angka dan waktu di Detail struk; dipakai pemilik dan kasir. */
class DetailFiguresTest {
    private val phoneZone = TimeZone.getDefault()

    @After fun restoreZone() = TimeZone.setDefault(phoneZone)

    private fun payment(method: String, amount: Long, source: String = "CHECKOUT") =
        TransactionPaymentDetail(id = "$method-$amount", method = method, amount = BigDecimal(amount), paymentSource = source, paidAt = "2026-12-27T01:00:00Z")

    private fun note(total: Long, paid: Long, tendered: Long = 0, change: Long = 0, status: String = "PAID", vararg payments: TransactionPaymentDetail) = CashTransactionDetail(
        id = "t1", receiptId = "TRX-1", sessionId = "s1", customerId = "c1", customerName = "Budi", type = "SALE", status = status,
        paymentMethods = payments.map { it.method }.distinct(), payments = payments.toList(), grossSubtotal = BigDecimal(total), total = BigDecimal(total),
        paidAmount = BigDecimal(paid), amountTendered = BigDecimal(tendered), changeAmount = BigDecimal(change), createdAt = "2026-12-27T01:00:00Z", items = emptyList(),
    )

    private fun rows(note: CashTransactionDetail) = buildPaymentRows(note).first.dropWhile { it.first != "Total" }.drop(1)

    @Test fun `DP tunai menyebut sisa piutangnya`() = assertEquals(
        listOf("Uang diterima" to "Rp 150.000", "Kembalian" to "Rp 50.000", "Sisa piutang" to "Rp 500.000"),
        rows(note(600_000, 100_000, tendered = 150_000, change = 50_000, status = "PARTIAL", payment("cash", 100_000))),
    )

    @Test fun `bayar campur dirinci per cara bayar`() = assertEquals(
        listOf("Tunai" to "Rp 60.000", "Transfer" to "Rp 40.000", "Uang diterima" to "Rp 100.000", "Kembalian" to "Rp 40.000"),
        rows(note(100_000, 100_000, tendered = 100_000, change = 40_000, "PAID", payment("cash", 60_000), payment("transfer", 40_000))),
    )

    @Test fun `cicilan tidak dihitung sebagai pembayaran saat penjualan`() = assertEquals(
        listOf("Dibayar" to "Rp 100.000", "Cicilan piutang" to "Rp 200.000", "Sisa piutang" to "Rp 300.000"),
        rows(note(600_000, 300_000, status = "PARTIAL", payments = arrayOf(payment("transfer", 100_000)))),
    )

    @Test fun `nota yang dibatalkan tidak lagi punya sisa piutang`() =
        assertNull(rows(note(600_000, 100_000, tendered = 100_000, status = "VOIDED", payments = arrayOf(payment("cash", 100_000)))).toMap()["Sisa piutang"])

    @Test fun `refund menyebut uang yang kembali, bukan total notanya`() {
        val refunded = note(600_000, 100_000, status = "REFUNDED", payments = arrayOf(payment("cash", 100_000)))
        assertEquals("Rp 100.000 sudah dikembalikan ke pembeli.", refunded.copy(refundedAmount = BigDecimal(100_000)).heroFooter())
        assertEquals("Transaksi ini sudah direfund. Tidak ada uang yang dikembalikan.", refunded.copy(refundedAmount = BigDecimal.ZERO).heroFooter())
        assertEquals("Transaksi ini sudah direfund penuh.", refunded.heroFooter())
    }

    @Test fun `tanggal dan jam memakai zona usaha walau HP di zona lain`() {
        TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))
        val jayapura = ZoneId.of("Asia/Jayapura")
        // 00.30 tanggal 27 di toko, masih tanggal 26 di HP dan di Jakarta.
        val at = "2026-12-26T10:30:00-05:00"
        assertEquals(LocalDate.of(2026, 12, 27), dateIn(jayapura, at))
        assertEquals("00.30", formatTimeDot(at, jayapura))
        val sale = note(1_000, 1_000).copy(createdAt = at)
        assertEquals("Hari ini, 00.30", buildInfoRows(sale, LocalDate.of(2026, 12, 27), jayapura).toMap()["Tanggal"])
        assertEquals("tanggal tanpa jam tidak digeser", LocalDate.of(2026, 12, 26), dateIn(jayapura, "2026-12-26"))
    }
}
