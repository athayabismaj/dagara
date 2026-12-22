package id.dagara.app.ui.common

import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.CashTransactionItem
import id.dagara.app.data.model.DocumentBusinessProfile
import id.dagara.app.ui.transaksi.detail.ReceiptPaymentSummary
import id.dagara.app.ui.transaksi.detail.UNKNOWN_BALANCE_CONNECT_INTERNET_LABEL
import id.dagara.app.ui.transaksi.detail.buildReceiptWhatsAppMessage
import id.dagara.app.ui.transaksi.detail.formatReceiptTimestamp
import id.dagara.app.ui.transaksi.detail.resolveReceiptPaymentSummary
import java.math.BigDecimal
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentWhatsAppTest {

    @Test
    fun parsesIndonesianPhoneVariantsAndRejectsForeignCountryCodes() {
        val fromZero = parseIndonesianPhone("0812-3456-7890")
        assertTrue(fromZero is IndonesianPhoneValidation.Valid)
        assertEquals("81234567890", (fromZero as IndonesianPhoneValidation.Valid).localDigits)
        assertEquals("+62 81234567890", fromZero.displayFormatted)
        assertEquals("WhatsApp dibuka untuk +62 81234567890", formatWhatsAppOpenedToast(fromZero.displayFormatted))

        val from62 = parseIndonesianPhone("+62 812 3456 7890")
        assertTrue(from62 is IndonesianPhoneValidation.Valid)
        assertEquals("81234567890", (from62 as IndonesianPhoneValidation.Valid).localDigits)

        val from8 = parseIndonesianPhone("812345678")
        assertTrue(from8 is IndonesianPhoneValidation.Valid) // tepat 9 angka

        val tooShort = parseIndonesianPhone("81234567")
        assertTrue(tooShort is IndonesianPhoneValidation.TooShort) // 8 angka -> nonaktif

        // Koreksi 7: nomor kode negara selain +62 tidak boleh diubah jadi +62.
        val singapore = parseIndonesianPhone("+65 9123 4567")
        assertTrue(singapore is IndonesianPhoneValidation.ForeignCountryCode)
        assertEquals("+65 9123 4567", toIndonesianPhoneInputValue("+65 9123 4567"))

        val intlZeroZero = parseIndonesianPhone("0012025550123")
        assertTrue(intlZeroZero is IndonesianPhoneValidation.ForeignCountryCode)
        assertEquals("0012025550123", toIndonesianPhoneInputValue("0012025550123"))
    }

    @Test
    fun receiptMessageUsesDynamicTaxAndOmitsTaxWhenDisabled() {
        val profile = DocumentBusinessProfile(storeName = "TB Maju Jaya", branchLabel = "Cabang Barat")
        val withTax = baseTx(
            taxEnabled = true,
            taxLabel = "PB1",
            taxRate = BigDecimal("10"),
            taxAmount = BigDecimal("10000"),
            taxMode = "EXCLUDE",
            total = BigDecimal("110000"),
            paidAmount = BigDecimal("110000"),
            amountTendered = BigDecimal("120000"),
            changeAmount = BigDecimal("10000"),
        )
        val taxMsg = buildReceiptWhatsAppMessage(withTax, profile)
        assertTrue(taxMsg.contains("*TB Maju Jaya*"))
        assertTrue(taxMsg.contains("Cabang Barat"))
        assertTrue(taxMsg.contains("PB1 10% Rp 10.000"))
        assertFalse(taxMsg.contains("11%"))
        assertTrue(taxMsg.contains("Tunai Rp 120.000 · Kembalian Rp 10.000"))

        val noTax = baseTx(
            taxEnabled = false,
            taxAmount = BigDecimal.ZERO,
            total = BigDecimal("100000"),
            paidAmount = BigDecimal("100000"),
        )
        val noTaxMsg = buildReceiptWhatsAppMessage(noTax, DocumentBusinessProfile())
        assertFalse(noTaxMsg.contains("PPN"))
        assertFalse(noTaxMsg.contains("DPP"))
        assertFalse(noTaxMsg.contains("Terima kasih")) // storeName kosong -> tidak ada teks usaha tetap
    }

    @Test
    fun voidedAndRefundedOmitPaidRemainingAndTransferPrompt() {
        val voided = baseTx(
            status = "VOIDED",
            total = BigDecimal("150000"),
            paidAmount = BigDecimal("50000"),
            receivableRemainingAmount = BigDecimal("100000"),
        )
        val voidMsg = buildReceiptWhatsAppMessage(voided, DocumentBusinessProfile(storeName = "TB Demo"))
        assertTrue(voidMsg.contains("*Total Rp 150.000*"))
        assertTrue(voidMsg.contains("Status: *DIBATALKAN*"))
        assertFalse(voidMsg.contains("Dibayar"))
        assertFalse(voidMsg.contains("Sisa"))
        assertFalse(voidMsg.contains("transfer", ignoreCase = true))

        val refunded = baseTx(
            status = "REFUNDED",
            total = BigDecimal("200000"),
            paidAmount = BigDecimal("200000"),
        )
        val refundMsg = buildReceiptWhatsAppMessage(refunded, DocumentBusinessProfile(storeName = "TB Demo"))
        assertTrue(refundMsg.contains("*Total Rp 200.000*"))
        assertTrue(refundMsg.contains("Status: *DIREFUND*"))
        assertFalse(refundMsg.contains("Dibayar"))
        assertFalse(refundMsg.contains("Kembalian"))
    }

    @Test
    fun unsettledTempoUsesRemainingFromServerAndFallsBackToDataPerWhenMissing() {
        val profile = DocumentBusinessProfile(storeName = "TB Demo")
        // DP awal 100.000 + cicilan 150.000 => sisa 250.000 => Dibayar harus 250.000 (total - sisa).
        val partialKnown = baseTx(
            paymentMethods = listOf("TEMPO"),
            total = BigDecimal("500000"),
            paidAmount = BigDecimal("100000"),
            receivableId = "rec-1",
            receivableRemainingAmount = BigDecimal("250000"),
        )
        val knownMsg = buildReceiptWhatsAppMessage(partialKnown, profile)
        assertTrue(knownMsg.contains("Dibayar Rp 250.000 · Sisa Rp 250.000"))

        // Koreksi 6: sisa piutang tidak tersedia dan belum lunas -> jangan menebak dari paidAmount awal.
        val unknownBalance = baseTx(
            paymentMethods = listOf("TEMPO"),
            total = BigDecimal("500000"),
            paidAmount = BigDecimal("100000"),
            receivableId = "rec-1",
            receivableStatus = "PARTIAL",
            receivableRemainingAmount = null,
        )
        val cachedAtIso = "2026-12-23T04:45:00Z" // berbeda dari createdAt (2026-12-22T02:15:00Z)
        val cachedAtMillis = Instant.parse(cachedAtIso).toEpochMilli()
        val expectedCachedText = formatReceiptTimestamp(cachedAtIso)
        val createdAtText = formatReceiptTimestamp(unknownBalance.createdAt)
        val cachedMsg = buildReceiptWhatsAppMessage(
            unknownBalance,
            profile,
            isLocalUnsynced = false,
            cachedAtMillis = cachedAtMillis,
        )
        val cachedSummary = resolveReceiptPaymentSummary(
            unknownBalance,
            isLocalUnsynced = false,
            cachedAtMillis = cachedAtMillis,
        )
        assertTrue(cachedSummary is ReceiptPaymentSummary.UnsettledUnknownBalance)
        val cachedLabel = (cachedSummary as ReceiptPaymentSummary.UnsettledUnknownBalance).dataAsOfLabel
        assertEquals("Data per $expectedCachedText", cachedLabel)
        assertFalse("Label tidak boleh memakai waktu struk dibuat", cachedLabel.contains(createdAtText))
        assertTrue("Pesan WA harus memuat waktu simpan cache", cachedMsg.contains("Data per $expectedCachedText"))
        assertFalse(cachedMsg.contains("Dibayar Rp 100.000"))
        assertFalse(cachedMsg.contains("Sisa Rp 400.000"))

        // Bila waktu simpan cache tidak diketahui -> tulis pesan sambungkan internet, bukan waktu struk dibuat.
        val unknownTimeMsg = buildReceiptWhatsAppMessage(
            unknownBalance,
            profile,
            offlineDataLabel = null,
            isLocalUnsynced = false,
            cachedAtMillis = null,
        )
        assertTrue(unknownTimeMsg.contains(UNKNOWN_BALANCE_CONNECT_INTERNET_LABEL))
        assertFalse(unknownTimeMsg.contains("Data per"))
        assertFalse(unknownTimeMsg.contains("Dibayar Rp 100.000"))
    }

    @Test
    fun localUnsyncedTempoAndDpShowExactPaidAndRemaining() {
        val profile = DocumentBusinessProfile(storeName = "TB Demo")
        val localDp = baseTx(
            paymentMethods = listOf("TEMPO"),
            total = BigDecimal("500000"),
            paidAmount = BigDecimal("150000"),
            receivableId = null,
            receivableRemainingAmount = null,
        )
        val dpMsg = buildReceiptWhatsAppMessage(
            localDp,
            profile,
            isLocalUnsynced = true,
            cachedAtMillis = null,
        )
        assertTrue(dpMsg.contains("Dibayar Rp 150.000 · Sisa Rp 350.000"))
        assertFalse(dpMsg.contains("Data per"))
        assertFalse(dpMsg.contains(UNKNOWN_BALANCE_CONNECT_INTERNET_LABEL))

        val localPureTempo = baseTx(
            paymentMethods = listOf("TEMPO"),
            total = BigDecimal("500000"),
            paidAmount = BigDecimal.ZERO,
            receivableId = null,
            receivableRemainingAmount = null,
        )
        val tempoMsg = buildReceiptWhatsAppMessage(
            localPureTempo,
            profile,
            isLocalUnsynced = true,
        )
        assertTrue(tempoMsg.contains("Dibayar Rp 0 · Sisa Rp 500.000"))
    }

    private fun baseTx(
        status: String = "COMPLETED",
        paymentMethods: List<String> = listOf("CASH"),
        taxEnabled: Boolean = false,
        taxLabel: String? = "PPN",
        taxRate: BigDecimal = BigDecimal.ZERO,
        taxAmount: BigDecimal = BigDecimal.ZERO,
        taxMode: String? = "EXCLUDE",
        total: BigDecimal = BigDecimal("100000"),
        paidAmount: BigDecimal = total,
        amountTendered: BigDecimal = total,
        changeAmount: BigDecimal = BigDecimal.ZERO,
        receivableId: String? = null,
        receivableStatus: String? = null,
        receivableRemainingAmount: BigDecimal? = null,
    ) = CashTransactionDetail(
        id = "tx-1",
        receiptId = "TRX-22122026-01-001",
        sessionId = "ses-1",
        customerId = "cust-1",
        customerName = "Budi",
        cashierName = "Rina",
        paymentMethods = paymentMethods,
        type = "SALE",
        status = status,
        grossSubtotal = BigDecimal("100000"),
        totalDiscountAmount = BigDecimal.ZERO,
        taxEnabled = taxEnabled,
        taxMode = taxMode,
        taxRate = taxRate,
        taxLabel = taxLabel,
        taxAmount = taxAmount,
        total = total,
        paidAmount = paidAmount,
        amountTendered = amountTendered,
        changeAmount = changeAmount,
        createdAt = "2026-12-22T02:15:00Z",
        receivableId = receivableId,
        receivableStatus = receivableStatus,
        receivableRemainingAmount = receivableRemainingAmount,
        items = listOf(
            CashTransactionItem(
                productId = "p-1",
                productName = "Semen Gresik 40kg",
                unitId = "u-1",
                unitName = "zak",
                quantity = BigDecimal("2"),
                priceAtTransaction = BigDecimal("50000"),
                subtotal = BigDecimal("100000"),
            ),
        ),
    )
}
