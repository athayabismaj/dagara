package id.dagara.app.ui.checkout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CheckoutFase2FeaturesTest {

    @Test
    fun qrisUiState_tracksQrisAndScannerVisibility() {
        val initial = CheckoutUiState()
        assertFalse(initial.isQrisDialogOpen)
        assertFalse(initial.isCameraScannerOpen)

        val qrisOpen = initial.copy(isQrisDialogOpen = true, selectedPaymentMethod = PaymentMethod.QRIS)
        assertTrue(qrisOpen.isQrisDialogOpen)
        assertEquals(PaymentMethod.QRIS, qrisOpen.selectedPaymentMethod)

        val scannerOpen = initial.copy(isCameraScannerOpen = true)
        assertTrue(scannerOpen.isCameraScannerOpen)
    }

    @Test
    fun paymentMethod_qrisValuesAreCorrect() {
        assertEquals("qris", PaymentMethod.QRIS.apiValue())
        assertEquals("QRIS", PaymentMethod.QRIS.displayName())
    }
}
