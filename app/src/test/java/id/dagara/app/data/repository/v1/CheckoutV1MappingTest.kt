package id.dagara.app.data.repository.v1

import id.dagara.app.data.model.CheckoutPaymentLine
import id.dagara.app.data.remote.v1.CheckoutPaymentRequestDto
import id.dagara.app.data.remote.v1.CheckoutPreviewDto
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CheckoutV1MappingTest {
    private fun details(raw: String): JsonObject = Json.parseToJsonElement(raw) as JsonObject

    @Test
    fun cashSale_sendsTenderedAmount_soServerComputesChange() {
        val plan = CheckoutV1PaymentMapper.plan("tunai", "200000", null, expectedTotal = 187_500).getOrThrow()
        assertEquals("PAID", plan.paymentType)
        assertEquals(listOf(CheckoutPaymentRequestDto("CASH", 200_000)), plan.payments)
        assertTrue(plan.hasCashPayment)
    }

    @Test
    fun transferAndQris_sendServerTotalExactly() {
        val transfer = CheckoutV1PaymentMapper.plan("transfer", "187000", null, expectedTotal = 187_500).getOrThrow()
        assertEquals(listOf(CheckoutPaymentRequestDto("TRANSFER", 187_500)), transfer.payments)
        assertFalse(transfer.hasCashPayment)
        val qris = CheckoutV1PaymentMapper.plan("qris", "1", null, expectedTotal = 50_000).getOrThrow()
        assertEquals("QRIS", qris.payments.single().method)
    }

    @Test
    fun splitPaid_keepsLinesAndReferences() {
        val plan = CheckoutV1PaymentMapper.plan(
            paymentMethod = "",
            amountPaid = "300000",
            payments = listOf(
                CheckoutPaymentLine("transfer", "100000", " BCA-123 "),
                CheckoutPaymentLine("tunai", "200000.00"),
            ),
            expectedTotal = 280_000,
        ).getOrThrow()
        assertEquals("PAID", plan.paymentType)
        assertEquals(
            listOf(CheckoutPaymentRequestDto("TRANSFER", 100_000, "BCA-123"), CheckoutPaymentRequestDto("CASH", 200_000)),
            plan.payments,
        )
    }

    @Test
    fun downPayment_singleMethodIsCashDeposit() {
        val plan = CheckoutV1PaymentMapper.plan("dp", "100000", null, expectedTotal = 500_000).getOrThrow()
        assertEquals("DOWN_PAYMENT", plan.paymentType)
        assertEquals(listOf(CheckoutPaymentRequestDto("CASH", 100_000)), plan.payments)
    }

    @Test
    fun credit_hasNoPayments() {
        val plan = CheckoutV1PaymentMapper.plan("hutang", "0", null, expectedTotal = 500_000).getOrThrow()
        assertEquals("CREDIT", plan.paymentType)
        assertTrue(plan.payments.isEmpty())
    }

    @Test
    fun fractionalOrUnknownPayment_isRejected() {
        assertTrue(CheckoutV1PaymentMapper.plan("tunai", "100.50", null, null).isFailure)
        assertTrue(CheckoutV1PaymentMapper.plan("cek", "100", null, null).isFailure)
    }

    @Test
    fun previewHints_followPaymentChoice() {
        assertEquals("PAID" to true, CheckoutV1PaymentMapper.previewHints("tunai", null))
        assertEquals("PAID" to false, CheckoutV1PaymentMapper.previewHints("transfer", null))
        assertEquals("CREDIT" to false, CheckoutV1PaymentMapper.previewHints("hutang", null))
        assertEquals("DOWN_PAYMENT" to true, CheckoutV1PaymentMapper.previewHints("dp", null))
        assertEquals("PAID" to false, CheckoutV1PaymentMapper.previewHints("", listOf("transfer", "qris")))
        assertEquals("DOWN_PAYMENT" to true, CheckoutV1PaymentMapper.previewHints("dp", listOf("transfer", "tunai")))
    }

    @Test
    fun preview_usesServerTotalAsExpectedTotal() {
        val preview = CheckoutPreviewDto(
            checkoutAttemptId = "att-1",
            grossSubtotal = 200_000,
            totalDiscount = 20_000,
            taxAmount = 19_800,
            totalBeforeRounding = 199_800,
            roundingAmount = 200,
            total = 200_000,
            approvalRequired = true,
        ).toCheckoutPreview()
        assertEquals(200_000L, preview.serverTotal)
        assertEquals(180_000L, preview.netTotal.toLong())
        assertEquals(200_000L, preview.estimatedTotalWithCashRounding.toLong())
        assertTrue(preview.approvalRequired)
        assertEquals("att-1", preview.checkoutAttemptId)
    }

    @Test
    fun errorMessages_comeFromCodeAndDetails() {
        val price = details("""{"expectedTotal":650000,"actualTotal":700000,"preview":{}}""")
        assertEquals(PriceChangeNotice(650_000, 700_000), CheckoutV1Errors.priceChange("PRICE_CHANGED", price))
        assertNull(CheckoutV1Errors.priceChange("STOCK_INSUFFICIENT", price))
        assertEquals(
            "Harga berubah di server. Total baru Rp 700.000 (sebelumnya Rp 650.000).",
            CheckoutV1Errors.message("PRICE_CHANGED", price, "x"),
        )

        val stock = details("""{"items":[{"productId":"p-1","available":"2","requested":"5"}]}""")
        assertEquals(
            "Stok tidak mencukupi: Semen 50kg (tersedia 2, diminta 5).",
            CheckoutV1Errors.message("STOCK_INSUFFICIENT", stock, "x") { if (it == "p-1") "Semen 50kg" else null },
        )

        val credit = details("""{"creditLimit":1000000,"outstanding":900000,"newReceivable":200000,"projectedTotal":1100000}""")
        assertEquals(
            "Batas kredit pelanggan terlampaui: limit Rp 1.000.000, piutang berjalan Rp 900.000, piutang baru Rp 200.000.",
            CheckoutV1Errors.message("CREDIT_LIMIT_EXCEEDED", credit, "x"),
        )
        assertEquals(
            "Sesi kas tidak terbuka di terminal ini. Buka sesi kas lalu coba lagi.",
            CheckoutV1Errors.message("SESSION_NOT_OPEN", null, "x"),
        )
        // Pesan server tidak pernah dipakai untuk mengambil keputusan; kode lain → fallback apa adanya.
        assertEquals("pesan server", CheckoutV1Errors.message("SOMETHING_ELSE", null, "pesan server"))
    }
}
