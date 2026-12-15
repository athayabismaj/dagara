package id.dagara.app.ui.common

import id.dagara.app.data.local.database.CachedStoreConfig
import id.dagara.app.data.local.database.CachedTerminalConfig
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.CashTransactionItem
import id.dagara.app.data.printer.CashSessionSummaryFormatter
import id.dagara.app.data.printer.DeliveryOrderFormatter
import id.dagara.app.data.printer.PriceTagItem
import id.dagara.app.data.printer.PriceTagLabelFormatter
import id.dagara.app.data.printer.ReceiptEscPosFormatter
import id.dagara.app.ui.salestransactions.WhatsAppReceiptHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.math.BigDecimal

class StoreIdentityNoHardcodeTest {

    @Test
    fun `app src main contains no hardcoded store or sample identity strings`() {
        val workingDir = File(System.getProperty("user.dir") ?: ".")
        val srcMain = listOf(
            File(workingDir, "app/src/main"),
            File(workingDir, "src/main"),
        ).firstOrNull { it.isDirectory }
            ?: error("Could not locate src/main from ${workingDir.absolutePath}")

        val forbiddenPatterns = listOf(
            "Barokah",
            "TRM-01",
            "Budi Santoso",
            "0123-456-789",
        )
        val extensions = setOf("kt", "kts", "java", "xml")
        val hits = mutableListOf<String>()

        srcMain.walkTopDown()
            .filter { it.isFile && it.extension.lowercase() in extensions }
            .forEach { file ->
                file.readLines().forEachIndexed { idx, line ->
                    for (pattern in forbiddenPatterns) {
                        if (line.contains(pattern, ignoreCase = true)) {
                            hits += "${file.relativeTo(srcMain)}:${idx + 1} matches '$pattern'"
                        }
                    }
                }
            }

        assertTrue(
            "Found hardcoded identity strings in app/src/main:\n${hits.joinToString("\n")}",
            hits.isEmpty(),
        )
    }

    @Test
    fun `app branding and cached identity helpers handle configured and blank states`() {
        val configured = CachedStoreConfig(
            storeName = "Toko Baja Maju",
            address = "Jl. Industri No. 10",
            phone = "031-777888",
            receiptHeader = "Toko Baja Maju",
            receiptFooter = "Terima kasih",
        )
        assertEquals("Toko Baja Maju", configured.displayStoreName())
        assertEquals("TOKO BAJA MAJU", configured.displayReceiptTitle())
        assertEquals("", configured.displayReceiptSubtitle())
        assertEquals("Jl. Industri No. 10 • 031-777888", configured.displayContactLine())

        val withSeparateHeader = configured.copy(receiptHeader = "Bahan Bangunan Lengkap")
        assertEquals("Bahan Bangunan Lengkap", withSeparateHeader.displayReceiptSubtitle())

        val blankStore = CachedStoreConfig()
        assertEquals("", blankStore.displayStoreName())
        assertEquals("", blankStore.displayReceiptTitle())
        assertEquals("", blankStore.displayReceiptSubtitle())
        assertEquals("", blankStore.displayContactLine())

        val unregisteredTerminal = CachedTerminalConfig()
        assertEquals("Belum terdaftar", unregisteredTerminal.displayTerminalCode())
        assertEquals("Toko Baja Maju", unregisteredTerminal.displayTerminalLabel("Toko Baja Maju"))
        assertEquals("Belum terdaftar", unregisteredTerminal.displayTerminalLabel(""))

        val registeredTerminal = CachedTerminalConfig(
            terminalCode = "KSR-02",
            label = "Kasir Depan",
        )
        assertEquals("KSR-02", registeredTerminal.displayTerminalCode())
        assertEquals("Kasir Depan", registeredTerminal.displayTerminalLabel("Toko Baja Maju"))
    }

    @Test
    fun `formatters use configured store name and omit cleanly when blank`() {
        val tx = CashTransactionDetail(
            id = "tx-1",
            receiptId = "TRX-001",
            sessionId = "s-1",
            customerId = null,
            customerName = "Pelanggan Umum",
            cashierName = "Kasir Pagi",
            paymentMethods = listOf("TUNAI"),
            type = "PENJUALAN",
            status = "LUNAS",
            total = BigDecimal("100000"),
            paidAmount = BigDecimal("100000"),
            amountTendered = BigDecimal("100000"),
            changeAmount = BigDecimal.ZERO,
            createdAt = "2026-12-01T08:00:00Z",
            items = listOf(
                CashTransactionItem(
                    productId = "p-1",
                    productName = "Semen 50kg",
                    unitId = "sak",
                    quantity = BigDecimal("2"),
                    priceAtTransaction = BigDecimal("50000"),
                    subtotal = BigDecimal("100000"),
                ),
            ),
        )
        val session = CashSession(
            id = "ses-1",
            userId = "u-1",
            userName = "Kasir Pagi",
            openedAt = "2026-12-01T01:00:00Z",
            closedAt = "2026-12-01T09:00:00Z",
            openingCash = BigDecimal("500000"),
            closingCash = BigDecimal("600000"),
            systemCash = BigDecimal("600000"),
            difference = BigDecimal.ZERO,
            totalExpenses = BigDecimal.ZERO,
            totalCashIn = BigDecimal("100000"),
            notes = null,
            status = "CLOSED",
        )

        val configuredEscPos = String(
            ReceiptEscPosFormatter.buildReceiptBytes(tx, storeName = "Toko Bangunan Prima"),
            Charsets.ISO_8859_1,
        )
        assertTrue(configuredEscPos.contains("TOKO BANGUNAN PRIMA"))

        val blankEscPos = String(
            ReceiptEscPosFormatter.buildReceiptBytes(tx, storeName = ""),
            Charsets.ISO_8859_1,
        )
        assertFalse(blankEscPos.contains("TB TERMINAL"))
        assertFalse(blankEscPos.contains("Barokah", ignoreCase = true))

        val blankDoEscPos = String(
            DeliveryOrderFormatter.buildDeliveryOrderBytes(tx, storeName = ""),
            Charsets.ISO_8859_1,
        )
        assertFalse(blankDoEscPos.contains("TB TERMINAL"))

        val waReceipt = WhatsAppReceiptHelper.buildWhatsAppReceiptText(tx, storeName = "Toko Bangunan Prima")
        assertTrue(waReceipt.contains("*Toko Bangunan Prima*"))
        val blankWaReceipt = WhatsAppReceiptHelper.buildWhatsAppReceiptText(tx, storeName = "")
        assertFalse(blankWaReceipt.contains("TB TERMINAL"))

        val shiftText = CashSessionSummaryFormatter.buildShiftSettlementWhatsAppText(session, storeName = "")
        assertTrue(shiftText.startsWith("*LAPORAN TUTUP SHIFT KASIR*"))
        assertFalse(shiftText.contains("TB TERMINAL", ignoreCase = false))

        val priceTagBytes = String(
            PriceTagLabelFormatter.buildPriceTagBytes(
                productName = "Paku Beton",
                sku = "SKU-01",
                price = BigDecimal("15000"),
                storeName = "",
            ),
            Charsets.ISO_8859_1,
        )
        assertFalse(priceTagBytes.contains("TB TERMINAL"))

        val testReceiptBytes = String(
            ReceiptEscPosFormatter.buildTestReceipt(storeName = ""),
            Charsets.ISO_8859_1,
        )
        assertTrue(testReceiptBytes.contains("Dicetak dengan Dagara"))
        assertFalse(testReceiptBytes.contains("TB Terminal", ignoreCase = true))
        assertFalse(testReceiptBytes.contains("Aplikasi Dagara POS"))
    }
}
