package id.dagara.app.data.printer

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.CashTransactionItem
import id.dagara.app.data.model.DocumentBusinessProfile
import id.dagara.app.ui.checkout.CartItem
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.kasir.bayar.BayarActions
import id.dagara.app.ui.kasir.bayar.BayarScreen
import id.dagara.app.ui.kasir.keranjang.components.KeranjangRincian
import id.dagara.app.ui.kasir.keranjang.rincianRows
import id.dagara.app.ui.salestransactions.ReceiptSummaryCard
import id.dagara.app.ui.salestransactions.WhatsAppReceiptHelper
import id.dagara.app.ui.salestransactions.buildReceiptShareText
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.transaksi.detail.buildReceiptWhatsAppMessage
import id.dagara.app.ui.transaksi.detail.components.buildPaymentRows
import id.dagara.app.ui.transaksi.faktur.buildInvoiceA5Data
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val OUTSIDE = "(di luar total)"

private fun money(value: String) = BigDecimal(value)

/** 5 sak x Rp 65.000 = Rp 325.000, ongkir Rp 35.000 hanya tercatat di catatan. */
private fun note(total: String = "325000", tax: String = "0", taxMode: String? = null, rounding: String = "0", discount: String = "0", fee: String = "35.000") =
    CashTransactionDetail(
        id = "t1", receiptId = "TRX-1", sessionId = "s1", customerId = null, customerName = null, type = "sale", status = "PAID",
        paymentMethods = listOf("CASH"), total = money(total), paidAmount = money(total), amountTendered = money("400000"),
        changeAmount = money("400000") - money(total), createdAt = "2026-10-29T10:15:00Z",
        notes = "[PENGIRIMAN] Ongkir: Rp $fee | Alamat: Jl. Sukajadi No. 12",
        taxEnabled = taxMode != null, taxMode = taxMode, taxAmount = money(tax), taxRate = money("10"), roundingAmount = money(rounding),
        transactionDiscountAmount = money(discount), totalDiscountAmount = money(discount),
        items = listOf(CashTransactionItem("p1", "Semen", "u1", "Sak", money("5"), money("65000"), money("325000"))),
    )

/** Semua dokumen teks yang memuat ongkir, supaya aturan yang sama diperiksa di setiap tempat. */
private fun documents(tx: CashTransactionDetail): Map<String, List<String>> = mapOf(
    "struk 58mm" to String(ReceiptEscPosFormatter.buildReceiptBytes(tx), Charsets.ISO_8859_1).lines(),
    "struk 80mm" to String(ReceiptEscPosFormatter.buildReceiptBytes(tx, paperSize = "80mm"), Charsets.ISO_8859_1).lines(),
    "bagikan" to buildReceiptShareText(tx).lines(),
    "WhatsApp kasir" to WhatsAppReceiptHelper.buildWhatsAppReceiptText(tx).lines(),
    "WhatsApp dokumen" to buildReceiptWhatsAppMessage(tx, DocumentBusinessProfile()).lines(),
    "faktur" to buildInvoiceA5Data(tx, DocumentBusinessProfile()).let { it.amountRows + it.paymentRows }.map { "${it.label} ${it.value}" },
    "detail struk" to buildPaymentRows(tx).first.map { "${it.first} ${it.second}" },
)

private fun List<String>.indexOfTotal() = indexOfFirst { it.contains("total", true) && !it.contains("subtotal", true) && !it.contains(OUTSIDE) }

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ReceiptDeliveryFeeTest {
    @Test fun `ongkir tampil di bawah total dan tidak memunculkan diskon di semua dokumen`() = documents(note()).forEach { (name, lines) ->
        val text = lines.joinToString("\n")
        assertFalse("$name: diskon palsu\n$text", text.contains("diskon", ignoreCase = true))
        assertFalse("$name: ongkir seolah ditambahkan\n$text", Regex("\\+ ?Rp ?35\\.000").containsMatchIn(text))
        assertEquals("$name: sekali\n$text", 1, lines.count { it.contains(OUTSIDE) })
        assertTrue("$name: di bawah total\n$text", lines.indexOfFirst { it.contains(OUTSIDE) } > lines.indexOfTotal())
        assertTrue("$name: jumlah ongkir\n$text", text.contains(Regex("Rp ?35\\.000")))
        assertTrue("$name: total tetap\n$text", lines[lines.indexOfTotal()].contains("325.000"))
    }

    @Test fun `kembalian dan sisa tempo tidak berubah karena ongkir`() {
        documents(note()).forEach { (name, lines) ->
            assertTrue(name, lines.any { it.contains("Kembalian") && it.contains("75.000") })
        }
        val credit = note().copy(paymentMethods = listOf("dp"), paidAmount = money("125000"), amountTendered = BigDecimal.ZERO, changeAmount = BigDecimal.ZERO, status = "PARTIAL")
        documents(credit).filterKeys { it.startsWith("struk") || it == "detail struk" }.forEach { (name, lines) ->
            assertTrue("$name\n${lines.joinToString("\n")}", lines.any { it.contains("Sisa") && it.contains("200.000") })
        }
    }

    @Test fun `diskon asli tetap tampil dengan nilainya sendiri`() =
        documents(note(total = "305000", discount = "20000")).forEach { (name, lines) ->
            val discount = lines.filter { it.contains("diskon", ignoreCase = true) }
            if (name != "WhatsApp dokumen") assertTrue("$name $discount", discount.single().contains("20.000"))
            assertEquals(name, 1, lines.count { it.contains(OUTSIDE) })
        }

    @Test fun `pajak dan pembulatan tidak memunculkan diskon`() =
        documents(note(total = "357000", tax = "32500", taxMode = "EXCLUDE", rounding = "-500")).forEach { (name, lines) ->
            assertFalse("$name\n${lines.joinToString("\n")}", lines.any { it.contains("diskon", ignoreCase = true) })
            assertEquals(name, 1, lines.count { it.contains(OUTSIDE) })
        }

    @Test fun `nota lama yang totalnya memang memuat ongkir tetap dirinci sebagai bagian total`() =
        documents(note(total = "360000")).forEach { (name, lines) ->
            val text = lines.joinToString("\n")
            assertFalse("$name\n$text", text.contains(OUTSIDE))
            assertFalse("$name\n$text", text.contains("diskon", ignoreCase = true))
            val fee = lines.indexOfFirst { it.contains("ongkos kirim", ignoreCase = true) }
            assertTrue("$name\n$text", fee in 0 until lines.indexOfTotal())
        }

    @Test fun `ongkir ditulis tanpa titik maupun dengan pecahan nol terbaca sama`() = listOf("35.000", "35000", "35000.00", "35.000,00").forEach { fee ->
        documents(note(fee = fee)).forEach { (name, lines) -> assertTrue("$name $fee", lines.any { it.contains(Regex("Rp ?35\\.000")) }) }
    }

    @Test fun `nota tanpa pengiriman tidak menyebut ongkir`() = documents(note().copy(notes = null)).forEach { (name, lines) ->
        assertFalse(name, lines.any { it.contains("ongkos", ignoreCase = true) })
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h1800dp-mdpi")
class DeliveryFeeScreenTest {
    @get:Rule val composeRule = createComposeRule()

    private val state = CheckoutUiState(isDeliveryEnabled = true, deliveryFee = money("35000"))

    private fun assertOutsideTotal() {
        composeRule.onNodeWithText("Ongkos kirim $OUTSIDE").assertExists()
        composeRule.onNodeWithText("Rp 35.000").assertExists()
        composeRule.onNodeWithText("+Rp 35.000").assertDoesNotExist()
    }

    @Test fun `keranjang`() {
        composeRule.setContent { DagaraTheme { Column { KeranjangRincian(state.rincianRows(0L), actions = null, LightDagaraColors) } } }
        assertOutsideTotal()
    }

    @Test fun `pembayaran`() {
        val cart = listOf(CartItem("1", "Semen", money("64000"), 1))
        composeRule.setContent { DagaraTheme { BayarScreen(state.copy(cartItems = cart), BayarActions(), storeName = "", fleetOptions = emptyList(), qrisImage = null) } }
        assertOutsideTotal()
    }

    @Test fun `struk di layar`() {
        composeRule.setContent { DagaraTheme { Column(Modifier.verticalScroll(rememberScrollState())) { ReceiptSummaryCard(note(), null) } } }
        assertOutsideTotal()
        composeRule.onNodeWithText("Diskon Nota").assertDoesNotExist()
    }
}
