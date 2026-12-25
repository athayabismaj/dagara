package id.dagara.app.ui.checkout

import org.junit.Assert.assertEquals
import org.junit.Test

/** Hanya penolakan yang jelas dari server yang berarti pesanan tidak tersimpan. */
class CheckoutOutcomePolicyTest {
    @Test fun `penolakan setelah kunci dicari selalu pasti`() {
        listOf("STOCK_INSUFFICIENT", "PRICE_CHANGED", "SESSION_NOT_OPEN", "CREDIT_LIMIT_EXCEEDED", "stock_insufficient").forEach {
            assertEquals(it, CheckoutOutcome.NOT_SAVED, checkoutOutcome(it, isRecheck = false))
            assertEquals(it, CheckoutOutcome.NOT_SAVED, checkoutOutcome(it, isRecheck = true))
        }
    }

    @Test fun `pemeriksaan isi kiriman hanya pasti pada kiriman pertama`() {
        listOf("VALIDATION_ERROR", "INVALID_RECEIPT_ISSUED_AT", "INVALID_RECEIPT_NUMBER_FORMAT").forEach {
            assertEquals(it, CheckoutOutcome.NOT_SAVED, checkoutOutcome(it, isRecheck = false))
            assertEquals(it, CheckoutOutcome.CHECK_RECEIPT, checkoutOutcome(it, isRecheck = true))
        }
    }

    @Test fun `selain itu belum pasti`() {
        listOf(
            "INTERNAL_SERVER_ERROR", "SERVICE_UNAVAILABLE", "HTTP_500", "HTTP_502", "HTTP_400", "UNAUTHORIZED", "FORBIDDEN",
            "RATE_LIMITED", "CONFLICT", "NETWORK_TIMEOUT", "INVALID_RESPONSE", "EMPTY_BODY", "KODE_BARU", "",
        ).forEach { assertEquals(it, CheckoutOutcome.UNCERTAIN, checkoutOutcome(it, isRecheck = false)) }
    }
}
