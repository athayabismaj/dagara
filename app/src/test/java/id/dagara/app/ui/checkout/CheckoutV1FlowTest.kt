package id.dagara.app.ui.checkout

import id.dagara.app.data.local.receipt.AllocatedReceiptNumber
import id.dagara.app.data.model.CheckoutDiscount
import id.dagara.app.data.model.CheckoutPreview
import id.dagara.app.data.model.CheckoutSubmitCommand
import id.dagara.app.data.model.CheckoutSubmitItem
import id.dagara.app.data.model.DiscountType
import id.dagara.app.data.repository.v1.PriceChangeNotice
import java.math.BigDecimal
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CheckoutV1FlowTest {
    private val command = CheckoutSubmitCommand(
        idempotencyKey = "idem-1",
        items = listOf(CheckoutSubmitItem("p-1", BigDecimal.ONE)),
        paymentMethod = "tunai",
        amountPaid = "10000",
        receiptNumber = "TRX-09122026-01-007",
        receiptIssuedAt = "2026-12-09T10:00:00+07:00",
    )

    private fun allocation(number: String) = AllocatedReceiptNumber(number, "01", "09122026", 9, 0L, "2026-12-09T10:01:00+07:00")

    @Test
    fun receiptConflict_reissuesNewNumber_withSameIdempotencyKey() = runBlocking {
        var recoveredFrom: String? = null
        val reissued = reissueReceiptAfterConflict(
            command,
            recover = { recoveredFrom = it },
            allocate = { allocation("TRX-09122026-01-009") },
        )!!
        assertEquals("TRX-09122026-01-007", recoveredFrom)
        assertEquals("idem-1", reissued.idempotencyKey)
        assertEquals("TRX-09122026-01-009", reissued.receiptNumber)
        assertEquals("2026-12-09T10:01:00+07:00", reissued.receiptIssuedAt)
    }

    @Test
    fun receiptConflict_withoutNewNumber_givesUp() = runBlocking {
        assertNull(reissueReceiptAfterConflict(command, recover = {}, allocate = { null }))
        assertNull(reissueReceiptAfterConflict(command, recover = {}, allocate = { allocation("TRX-09122026-01-007") }))
        assertNull(reissueReceiptAfterConflict(command, recover = { error("offline") }, allocate = { error("offline") }))
    }

    @Test
    fun catalogDiscount_isNotSentAsManualDiscount() {
        val promo = CheckoutDiscount(DiscountType.FIXED_AMOUNT, BigDecimal("3000"))
        val manual = CheckoutDiscount(DiscountType.PERCENTAGE, BigDecimal("5"))
        val result = resolveOnlineCheckoutItems(
            listOf(
                CartItem("p-1", "Semen", BigDecimal("65000"), 2, discountRequest = promo, isMasterDiscountApplied = true),
                CartItem("p-2", "Pasir", BigDecimal("10000"), 1, discountRequest = manual),
            )
        ) as OnlineCheckoutItemsResult.Success
        assertNull(result.items[0].discountRequest)
        assertEquals(manual, result.items[1].discountRequest)
    }

    @Test
    fun previewCommand_carriesPaymentTypeAndCash() {
        val items = listOf(CheckoutSubmitItem("p-1", BigDecimal.ONE))
        val cash = CheckoutUiState().buildPreviewCommand(items, PaymentMethod.TUNAI)
        assertEquals("PAID", cash.paymentType)
        assertTrue(cash.hasCashPayment)
        val credit = CheckoutUiState().buildPreviewCommand(items, PaymentMethod.HUTANG)
        assertEquals("CREDIT", credit.paymentType)
        val split = CheckoutUiState(
            isSplitPaymentEnabled = true,
            splitPaymentLines = listOf(SplitPaymentLineUi(method = PaymentMethod.TRANSFER), SplitPaymentLineUi(method = PaymentMethod.QRIS)),
        ).buildPreviewCommand(items, PaymentMethod.TUNAI)
        assertEquals("PAID" to false, split.paymentType to split.hasCashPayment)
    }

    @Test
    fun authoritativePreview_keepsTypedCashAmount() {
        val preview = CheckoutPreview(
            checkoutAttemptId = "a", discountFingerprint = "", items = emptyList(),
            grossSubtotal = BigDecimal("187500"), itemDiscountTotal = BigDecimal.ZERO,
            transactionDiscountAmount = BigDecimal.ZERO, totalDiscountAmount = BigDecimal.ZERO,
            effectiveDiscountPercent = BigDecimal.ZERO, netTotal = BigDecimal("187500"),
            cashierDiscountLimitPercent = BigDecimal.TEN, approvalRequired = false, expiresAt = "",
        )
        val typed = CheckoutUiState().typedCash("200000")
            .withAuthoritativePreview(preview)
        assertEquals("200000", typed.amountPaidInput)
        val empty = CheckoutUiState(selectedPaymentMethod = PaymentMethod.TUNAI, amountPaidInput = "")
            .withAuthoritativePreview(preview)
        assertEquals("187500", empty.amountPaidInput)
        val short = CheckoutUiState().typedCash("150000").withAuthoritativePreview(preview)
        assertEquals("uang kurang tetap terlihat kurang", "150000", short.amountPaidInput)
        val transfer = CheckoutUiState(selectedPaymentMethod = PaymentMethod.TRANSFER, amountPaidInput = "1")
            .withAuthoritativePreview(preview)
        assertEquals("187500", transfer.amountPaidInput)
    }

    @Test
    fun authoritativePreview_usesServerTotalIncludingTaxAndRounding() {
        // Demo: 2 x 9.500 = 19.000, PPN 11% eksklusif = 2.090, pembulatan tunai -90 → total server 21.000.
        val preview = CheckoutPreview(
            checkoutAttemptId = "a", discountFingerprint = "", items = emptyList(),
            grossSubtotal = BigDecimal("19000"), itemDiscountTotal = BigDecimal.ZERO,
            transactionDiscountAmount = BigDecimal.ZERO, totalDiscountAmount = BigDecimal.ZERO,
            effectiveDiscountPercent = BigDecimal.ZERO, netTotal = BigDecimal("19000"),
            cashierDiscountLimitPercent = BigDecimal.TEN, approvalRequired = false, expiresAt = "",
            serverTotal = 21000L,
        )
        val cash = CheckoutUiState(selectedPaymentMethod = PaymentMethod.TUNAI, amountPaidInput = "20000")
            .withAuthoritativePreview(preview)
        assertEquals(0, BigDecimal("21000").compareTo(cash.finalTotal))
        assertEquals("21000", cash.amountPaidInput)
        val transfer = CheckoutUiState(selectedPaymentMethod = PaymentMethod.TRANSFER)
            .withAuthoritativePreview(preview)
        assertEquals("21000", transfer.amountPaidInput)
    }

    private fun preview(net: String, total: Long) = CheckoutPreview(
        checkoutAttemptId = "a", discountFingerprint = "", items = emptyList(),
        grossSubtotal = BigDecimal(net), itemDiscountTotal = BigDecimal.ZERO,
        transactionDiscountAmount = BigDecimal.ZERO, totalDiscountAmount = BigDecimal.ZERO,
        effectiveDiscountPercent = BigDecimal.ZERO, netTotal = BigDecimal(net),
        cashierDiscountLimitPercent = BigDecimal.TEN, approvalRequired = false, expiresAt = "",
        serverTotal = total,
    )

    @Test
    fun priceChangedBetweenShownAndFinalPreview_blocksSubmitWithNotice() {
        // Kasir melihat 2 x 9.500 (total 21.000); owner menaikkan harga ke 11.000 sebelum bayar ditekan.
        val notice = detectPriceChangeBeforeSubmit(BigDecimal("21000"), preview("22000", 24500L))
        assertEquals(PriceChangeNotice(expectedTotal = 21000L, actualTotal = 24500L), notice)
    }

    /** Pembeli yang sudah membayar lewat QRIS harus membayar jumlah yang sama persis dengan yang tampil. */
    @Test
    fun evenASmallDifference_blocksSubmit_andSameTotalDoesNot() {
        assertEquals(PriceChangeNotice(21000L, 21090L), detectPriceChangeBeforeSubmit(BigDecimal("21000"), preview("19000", 21090L)))
        assertNull(detectPriceChangeBeforeSubmit(BigDecimal("21000.00"), preview("19000", 21000L)))
    }
}
