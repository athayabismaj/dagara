package id.dagara.app.ui.checkout

import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CheckoutStateResetTest {

    @Test
    fun resetAfterCheckout_keepsOfflineModeDiscountLimitAndLock_clearsPaymentInput() {
        val before = CheckoutUiState(
            isOfflineMode = true,
            cashierDiscountLimitPct = BigDecimal("10.00"),
            isScreenLocked = true,
            lockPinInput = "1122",
            amountPaidInput = "200000",
            activeQuotationId = "q-1",
            taxEnabled = true,
        )

        val after = before.resetAfterSuccessfulCheckout()

        // Status offline harus bertahan: aliran status koneksi tidak memancarkan ulang nilai yang sama.
        assertTrue(after.isOfflineMode)
        assertEquals(BigDecimal("10.00"), after.cashierDiscountLimitPct)
        assertTrue(after.isScreenLocked)
        assertTrue(after.taxEnabled)
        assertEquals("", after.lockPinInput)
        assertEquals("", after.amountPaidInput)
        assertNull(after.activeQuotationId)
    }
}
