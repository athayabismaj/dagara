package id.dagara.app.data.printer

import android.app.Application
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.CashTransactionItem
import id.dagara.app.data.model.DocumentBusinessProfile
import id.dagara.app.data.model.PaymentReference
import id.dagara.app.data.model.TransactionPaymentDetail
import id.dagara.app.ui.salestransactions.WhatsAppReceiptHelper
import id.dagara.app.ui.salestransactions.buildReceiptShareText
import id.dagara.app.ui.transaksi.detail.buildReceiptWhatsAppMessage
import id.dagara.app.ui.transaksi.detail.components.buildInfoRows
import id.dagara.app.ui.transaksi.detail.components.buildPaymentRows
import id.dagara.app.ui.transaksi.faktur.buildInvoiceA5Data
import id.dagara.app.ui.transaksi.formatSaleMethodsLabel
import java.math.BigDecimal
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Cara bayar di struk: rekening tujuan yang bisa dimengerti pembeli, dan nota lama dengan lebih dari dua cara bayar. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ReceiptPaymentLinesTest {
    @Test fun `rekening dan nomor transfer tertulis terpisah`() {
        val tx = note(line("TRANSFER", "325000", "BCA 7890 · 12345"))
        textDocuments(tx).forEach { (name, text) ->
            assertTrue("$name\n$text", text.contains("ke BCA 7890") && text.contains("Ref: 12345"))
            assertFalse("$name: pemisahnya tidak ikut tercetak", text.contains("7890 ·"))
        }
    }

    @Test fun `rekening tanpa nomor transfer tidak disebut referensi`() {
        textDocuments(note(line("TRANSFER", "325000", "BCA 7890"))).forEach { (name, text) ->
            assertTrue("$name\n$text", text.contains("ke BCA 7890"))
            assertFalse("$name\n$text", text.contains("Ref"))
        }
    }

    @Test fun `referensi lama tetap tercetak seperti semula`() {
        for (old in listOf("TRX998877", "0012", "budi 12 des · bca", "a/n Budi 5")) {
            assertEquals(PaymentReference(null, old), PaymentReference.parse(old))
        }
        assertNull(PaymentReference.parse("  "))
        assertTrue(textDocuments(note(line("TRANSFER", "325000", "TRX998877"))).getValue("struk").contains("    Ref: TRX998877"))
    }

    @Test fun `rekening dan referensi terpanjang tetap muat di kolom server`() {
        val account = PaymentReference.accountLabel("B".repeat(60), "123-456-7890")
        val room = PaymentReference.roomFor(account, 100)
        val saved = PaymentReference.join(account, "9".repeat(room))!!
        assertEquals(100, saved.length)
        assertEquals("BCA 7890", PaymentReference.accountLabel("BCA", "123-456-7890"))
        assertEquals("rekening bank bernama angka tetap terbaca", "ke Bank Jatim 7890", PaymentReference.parse(PaymentReference.accountLabel("Bank Jatim 2", "4567890"))!!.parts.single())
        assertNull(PaymentReference.join("", " "))
    }

    // Nota lama dengan lebih dari dua cara bayar

    @Test fun `nota lama dengan empat cara bayar tampil lengkap di riwayat struk dan dokumen`() {
        val tx = note(
            line("CASH", "25000"), line("TRANSFER", "100000", "TF-1"), line("TRANSFER", "150000", "TF-2"), line("QRIS", "50000"),
        )
        textDocuments(tx).forEach { (name, text) ->
            for (part in listOf("Tunai", "Transfer", "QRIS", "25.000", "100.000", "150.000", "50.000", "TF-1", "TF-2")) {
                assertTrue("$name tanpa $part\n$text", text.contains(part))
            }
        }
        assertEquals("Tunai + Transfer + QRIS", formatSaleMethodsLabel(tx.paymentMethods))
        assertEquals("Tunai + Transfer + QRIS", buildInfoRows(tx, LocalDate.of(2026, 12, 26)).toMap()["Metode"])
        assertEquals("Tunai + Transfer + QRIS", buildInvoiceA5Data(tx, DocumentBusinessProfile()).paymentMethodText.replace(", ", " + "))
        assertTrue(buildReceiptWhatsAppMessage(tx, DocumentBusinessProfile()).contains("325.000"))
        assertEquals("Rp 325.000", buildPaymentRows(tx).first.toMap()["Total"])
    }

    private fun textDocuments(tx: CashTransactionDetail) = mapOf(
        "struk" to String(ReceiptEscPosFormatter.buildReceiptBytes(tx), Charsets.ISO_8859_1),
        "bagikan" to buildReceiptShareText(tx),
        "WhatsApp" to WhatsAppReceiptHelper.buildWhatsAppReceiptText(tx),
    )

    private fun line(method: String, amount: String, reference: String? = null) =
        TransactionPaymentDetail(id = "$method$amount", method = method, amount = BigDecimal(amount), reference = reference, paidAt = "2026-10-29T10:15:00Z")

    private fun note(vararg lines: TransactionPaymentDetail) = CashTransactionDetail(
        id = "t1", receiptId = "TRX-1", sessionId = "s1", customerId = null, customerName = null, type = "sale", status = "PAID",
        paymentMethods = lines.map { it.method }.distinct(), payments = lines.toList(),
        total = BigDecimal("325000"), paidAmount = BigDecimal("325000"), amountTendered = BigDecimal("325000"), changeAmount = BigDecimal.ZERO,
        createdAt = "2026-10-29T10:15:00Z",
        items = listOf(CashTransactionItem("p1", "Semen", "u1", "Sak", BigDecimal("5"), BigDecimal("65000"), BigDecimal("325000"))),
    )
}
