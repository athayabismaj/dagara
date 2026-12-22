package id.dagara.app.ui.piutang

import id.dagara.app.data.model.BatchReversalBlockerItem
import id.dagara.app.data.model.Receivable
import id.dagara.app.data.repository.v1.AgingBuckets
import id.dagara.app.data.repository.v1.AgingReport
import java.math.BigDecimal
import java.time.LocalDate
import id.dagara.app.data.remote.dto.ReceiptBankAccountDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PiutangModelsTest {

    @Test
    fun agingMergeCombines61To90AndOver90IntoOver60() {
        val report = AgingReport(
            asOfDate = "2026-12-19",
            timezone = "Asia/Jakarta",
            totals = AgingBuckets(
                current = 1_000_000L,
                days1To30 = 500_000L,
                days31To60 = 300_000L,
                days61To90 = 200_000L,
                over90 = 150_000L,
                totalOutstanding = 2_150_000L,
                documentCount = 5L,
            ),
            parties = emptyList(),
        )
        val buckets = report.toAgingCardBuckets()
        assertEquals(1_000_000L, buckets.current)
        assertEquals(500_000L, buckets.days1To30)
        assertEquals(300_000L, buckets.days31To60)
        assertEquals(350_000L, buckets.over60)
        assertEquals(2_150_000L, buckets.total)
    }

    @Test
    fun sortReceivablesFifoUsesDueDateThenDebtDateThenId() {
        val rLate = invoice(id = "r-3", due = "2026-12-10", debt = "2026-11-01", remaining = 100_000)
        val rTieB = invoice(id = "r-b", due = "2026-12-01", debt = "2026-11-05", remaining = 100_000)
        val rTieA = invoice(id = "r-a", due = "2026-12-01", debt = "2026-11-05", remaining = 100_000)
        val rEarlierDebt = invoice(id = "r-0", due = "2026-12-01", debt = "2026-11-01", remaining = 100_000)
        val rPaid = invoice(id = "r-paid", due = "2026-10-01", debt = "2026-09-01", remaining = 0)

        val sorted = sortReceivablesFifo(listOf(rLate, rTieB, rPaid, rTieA, rEarlierDebt))
        assertEquals(listOf("r-0", "r-a", "r-b", "r-3"), sorted.map { it.id })
    }

    @Test
    fun fifoAllocationPreviewComputesFullPartialUnpaidAndUnselected() {
        val today = LocalDate.of(2026, 12, 19)
        val n1 = invoice(id = "n1", due = "2026-12-01", debt = "2026-11-01", remaining = 100_000)
        val n2 = invoice(id = "n2", due = "2026-12-05", debt = "2026-11-02", remaining = 200_000)
        val n3 = invoice(id = "n3", due = "2026-12-25", debt = "2026-12-01", remaining = 300_000)
        val nSkip = invoice(id = "n4", due = "2026-12-28", debt = "2026-12-02", remaining = 400_000)

        val preview = computeFifoAllocationPreview(
            unpaidSorted = listOf(n1, n2, n3, nSkip),
            selectedIds = setOf("n1", "n2", "n3"),
            enteredAmount = 150_000L,
            today = today,
        )

        assertEquals(600_000L, preview.totalSelectedRemaining)
        assertEquals(300_000L, preview.overdueSelectedRemaining)
        assertEquals(450_000L, preview.remainingAfterPayment)
        assertEquals(100_000L, preview.allocatedById["n1"])
        assertEquals(50_000L, preview.allocatedById["n2"])
        assertEquals(0L, preview.allocatedById["n3"])
        assertEquals(0L, preview.allocatedById["n4"])
        assertEquals(FifoNotePreviewStatus.LUNAS, preview.statusById["n1"])
        assertEquals(FifoNotePreviewStatus.SEBAGIAN, preview.statusById["n2"])
        assertEquals(FifoNotePreviewStatus.BELUM_TERBAYAR, preview.statusById["n3"])
        assertEquals(FifoNotePreviewStatus.TIDAK_DIBAYAR, preview.statusById["n4"])
    }

    @Test
    fun whatsAppMessagesAndBoldParserStripAsterisks() {
        val inv = invoice(id = "r1", due = "2026-11-26", debt = "2026-11-12", remaining = 65_601)
            .copy(receivableNumber = "TRX-12112026-02-002")

        val ringkas = buildPiutangWhatsAppMessage(
            customerName = "UD Sinar Abadi",
            storeName = "Toko Bangunan Demo",
            totalRemaining = 65_601L,
            unpaidInvoices = listOf(inv),
            nearestDueDate = "2026-11-26",
            format = WhatsAppMessageFormat.RINGKAS,
        )
        assertTrue(ringkas.contains("Rp 65.601"))
        assertTrue(ringkas.contains("1 nota belum lunas"))
        assertTrue(ringkas.contains("26 Nov 2026"))

        val rinci = buildPiutangWhatsAppMessage(
            customerName = "UD Sinar Abadi",
            storeName = "Toko Bangunan Demo",
            totalRemaining = 65_601L,
            unpaidInvoices = listOf(inv),
            nearestDueDate = "2026-11-26",
            format = WhatsAppMessageFormat.RINCIAN_NOTA,
        )
        assertTrue(rinci.contains("*PENGINGAT TAGIHAN*"))
        assertTrue(rinci.contains("*TRX-12112026-02-002*"))
        assertTrue(rinci.contains("Pembayaran bisa langsung di kasir atau lewat transfer."))
        assertTrue(ringkas.contains("Pembayaran bisa langsung di kasir atau lewat transfer."))
        val rendered = parseWhatsAppFormattedText(rinci)
        assertFalse(rendered.text.contains("*"))
        assertTrue(rendered.spanStyles.isNotEmpty())
        assertTrue(rendered.text.contains("TRX-12112026-02-002"))

        val withBank = buildPiutangWhatsAppMessage(
            customerName = "UD Sinar Abadi",
            storeName = "Toko Bangunan Demo",
            totalRemaining = 65_601L,
            unpaidInvoices = listOf(inv),
            nearestDueDate = "2026-11-26",
            format = WhatsAppMessageFormat.RINGKAS,
            bankAccounts = listOf(
                ReceiptBankAccountDto(
                    id = "b1",
                    bankName = "BCA",
                    accountNumber = "1234567890",
                    accountHolder = "PT Demo",
                    sortOrder = 0,
                ),
            ),
        )
        assertTrue(withBank.contains("BCA 1234567890 a.n. PT Demo"))
    }

    @Test
    fun blockingItemsFormatterUsesPlainIndonesian() {
        val single = formatBlockingItemsMessage(
            listOf(
                BatchReversalBlockerItem(
                    documentNumber = "TRX-01122026-01-001",
                    latestPaymentNumber = "RCP-21122026-006",
                )
            )
        )
        assertTrue(single.contains("TRX-01122026-01-001"))
        assertTrue(single.contains("RCP-21122026-006"))
        assertTrue(single.contains("Batalkan pembayaran yang lebih baru dulu"))

        val multi = formatBlockingItemsMessage(
            listOf(
                BatchReversalBlockerItem(documentNumber = "TRX-1", latestPaymentNumber = "RCP-2"),
                BatchReversalBlockerItem(documentNumber = "TRX-2", latestPaymentNumber = "RCP-3"),
            )
        )
        assertTrue(multi.contains("2 nota"))
    }

    private fun invoice(id: String, due: String, debt: String, remaining: Long): Receivable = Receivable(
        id = id,
        customerId = "cust-1",
        customerName = "UD Sinar Abadi",
        transactionId = null,
        source = "SALE",
        amount = BigDecimal.valueOf(remaining),
        paidAmount = BigDecimal.ZERO,
        remainingAmount = BigDecimal.valueOf(remaining),
        debtDate = debt,
        dueDate = due,
        status = if (remaining > 0) "UNPAID" else "PAID",
        legacyInvoiceNumber = null,
        notes = null,
        createdBy = "owner",
        isActive = true,
        createdAt = "${debt}T08:00:00Z",
    )
}
