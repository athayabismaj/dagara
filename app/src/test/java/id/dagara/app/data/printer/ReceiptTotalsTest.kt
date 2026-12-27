package id.dagara.app.data.printer

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.local.database.CachedTransactionItemPayload
import id.dagara.app.data.local.database.HistoryCacheJson
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.CashTransactionItem
import id.dagara.app.data.model.DocumentBusinessProfile
import id.dagara.app.ui.salestransactions.ReceiptSummaryCard
import id.dagara.app.ui.salestransactions.TransactionReceiptPrintAdapter
import id.dagara.app.ui.salestransactions.WhatsAppReceiptHelper
import id.dagara.app.ui.salestransactions.buildReceiptShareText
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.transaksi.detail.buildReceiptWhatsAppMessage
import id.dagara.app.ui.transaksi.detail.components.buildPaymentRows
import id.dagara.app.ui.transaksi.faktur.buildInvoiceA5Data
import java.io.File
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private fun rp(value: Long) = BigDecimal.valueOf(value)

/** Cetak, WhatsApp, bagikan, PDF, faktur, detail, dan pratinjau membaca angka yang tercatat, bukan harga x jumlah. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h2400dp-mdpi")
class ReceiptTotalsTest {
    @get:Rule val composeRule = createComposeRule()

    /** 10 roll isi 5,85 meter, Rp 12.349 per meter: server menghitung 722.417, sedangkan harga x jumlah 722.420. */
    private val cable = CashTransactionItem("p1", "Kabel", "u2", "roll", BigDecimal("10"), rp(72_242), rp(722_417), discountAmount = rp(0))

    private fun note(
        items: List<CashTransactionItem> = listOf(cable),
        gross: Long, itemDiscount: Long = 0, noteDiscount: Long = 0, totalDiscount: Long = itemDiscount + noteDiscount,
        rounding: Long = 0, total: Long,
    ) = CashTransactionDetail(
        id = "t1", receiptId = "TRX-1", sessionId = "s1", customerId = null, customerName = null, type = "sale", status = "PAID",
        paymentMethods = listOf("CASH"), grossSubtotal = rp(gross), itemDiscountTotal = rp(itemDiscount),
        transactionDiscountAmount = rp(noteDiscount), totalDiscountAmount = rp(totalDiscount), roundingAmount = rp(rounding),
        total = rp(total), paidAmount = rp(total), amountTendered = rp(total), changeAmount = BigDecimal.ZERO,
        createdAt = "2026-10-29T10:15:00Z", items = items,
    )

    private var shown by mutableStateOf<CashTransactionDetail?>(null)
    private var isShown = false

    private fun preview(tx: CashTransactionDetail): List<String> {
        if (!isShown) {
            isShown = true
            composeRule.setContent {
                DagaraTheme { Column(Modifier.verticalScroll(rememberScrollState())) { shown?.let { ReceiptSummaryCard(it, null) } } }
            }
        }
        shown = tx
        composeRule.waitForIdle()
        val texts = composeRule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)).fetchSemanticsNodes()
            .map { node -> node.config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString("") }
        return texts.pairLabels()
    }

    private fun pdf(tx: CashTransactionDetail): List<String> {
        val texts = mutableListOf<String>()
        val canvas = object : Canvas(Bitmap.createBitmap(420, 595, Bitmap.Config.ARGB_8888)) {
            override fun drawText(text: String, x: Float, y: Float, paint: Paint) {
                texts += text
            }
        }
        TransactionReceiptPrintAdapter(ApplicationProvider.getApplicationContext(), tx).drawInvoice(canvas, 420f, 595f)
        return texts.pairLabels()
    }

    /** Label dan angkanya ditulis sebagai dua teks berurutan. */
    private fun List<String>.pairLabels() = mapIndexed { index, text -> "$text ${getOrNull(index + 1).orEmpty()}" }

    private fun documents(tx: CashTransactionDetail): Map<String, List<String>> = mapOf(
        "cetak" to String(ReceiptEscPosFormatter.buildReceiptBytes(tx), Charsets.ISO_8859_1).lines(),
        "WhatsApp kasir" to WhatsAppReceiptHelper.buildWhatsAppReceiptText(tx).lines(),
        "WhatsApp dokumen" to buildReceiptWhatsAppMessage(tx, DocumentBusinessProfile()).lines(),
        "bagikan" to buildReceiptShareText(tx).lines(),
        "PDF" to pdf(tx),
        "faktur" to buildInvoiceA5Data(tx, DocumentBusinessProfile()).amountRows.map { "${it.label} ${it.value}" },
        "detail" to buildPaymentRows(tx).first.map { "${it.first} ${it.second}" },
        "pratinjau" to preview(tx),
    )

    private val amount = Regex("""\d{1,3}(?:\.\d{3})*""")

    /** Angka terakhir pada baris yang diawali [label], mis. "Subtotal      : Rp 722.417". */
    private fun List<String>.amountsOf(label: String): List<String> =
        filter { it.trim().startsWith(label, ignoreCase = true) }.mapNotNull { line -> amount.findAll(line).lastOrNull()?.value }

    private fun assertNoDiscount(tx: CashTransactionDetail, subtotal: String) = documents(tx).forEach { (name, lines) ->
        val text = lines.joinToString("\n")
        assertFalse("$name\n$text", text.contains("diskon", ignoreCase = true))
        assertFalse("$name memakai harga x jumlah\n$text", text.contains("722.420"))
        assertEquals("$name\n$text", subtotal, lines.amountsOf("Subtotal").last())
    }

    @Test fun `selisih pembulatan harga satuan tidak menjadi diskon`() =
        assertNoDiscount(note(gross = 722_417, rounding = 83, total = 722_500), "722.417")

    @Test fun `nota lama tanpa subtotal server memakai subtotal barang`() =
        assertNoDiscount(note(listOf(cable.copy(discountAmount = null)), gross = 0, rounding = 83, total = 722_500), "722.417")

    @Test fun `nota lama yang totalnya lebih kecil tidak diberi diskon tebakan`() =
        assertNoDiscount(note(gross = 0, rounding = 83, total = 700_000), "722.417")

    @Test fun `diskon nota lama yang sudah terpotong di barang tidak dipotong dua kali`() =
        assertNoDiscount(note(gross = 0, totalDiscount = 10_000, rounding = 83, total = 722_500), "722.417")

    @Test fun `diskon yang tercatat sama di semua bentuk struk`() {
        val item = cable.copy(subtotal = rp(717_417), discountAmount = rp(5_000))
        listOf(
            note(listOf(item), gross = 722_417, itemDiscount = 5_000, noteDiscount = 2_000, total = 715_417),
            note(listOf(item), gross = 0, itemDiscount = 5_000, noteDiscount = 2_000, total = 715_417),
        ).forEach { tx ->
            documents(tx).forEach { (name, lines) ->
                val text = "$name\n${lines.joinToString("\n")}"
                assertEquals(text, "722.417", lines.amountsOf("Subtotal").last())
                if (name == "detail") {
                    assertEquals(text, listOf("7.000"), lines.amountsOf("Diskon"))
                } else {
                    assertEquals(text, listOf("5.000"), lines.amountsOf("Diskon item"))
                    assertEquals(text, listOf("2.000"), lines.amountsOf("Diskon nota"))
                }
            }
            assertTrue(composeRule.onAllNodesWithText("(Diskon -Rp 5.000)", substring = true).fetchSemanticsNodes().isNotEmpty())
        }
    }

    @Test fun `simpanan nota dari versi lama tetap terbaca dan diskon barisnya tidak diketahui`() {
        val old = """{"productId":"p1","productName":"Kabel","unitId":"u2","quantity":"10","priceAtTransaction":"72242","subtotal":"722417"}"""
        assertNull(HistoryCacheJson.decodeFromString<CachedTransactionItemPayload>(old).discountAmount)
    }

    /** Subtotal nota selalu dibaca dari [receiptTotals]; harga x jumlah tidak boleh muncul lagi di struk mana pun. */
    @Test fun `tidak ada struk yang menghitung ulang harga kali jumlah`() {
        val main = listOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }
        val recomputed = main.walkTopDown().filter { it.extension == "kt" }
            .filter { Regex("""priceAtTransaction\s*(\.multiply|\*)""").containsMatchIn(it.readText()) }.map { it.name }.toList()
        // Payload penjualan offline membekukan angka kasir, bukan struk.
        assertEquals(listOf("LocalCheckoutSyncPayloadMapper.kt"), recomputed)
    }
}
