package id.dagara.app.ui.checkout

import org.junit.Assert.assertEquals
import org.junit.Test

class CheckoutFase2FeaturesTest {
    /** Nilai ini tersimpan di keranjang dan dikirim ke server, jadi tidak boleh berubah. */
    @Test
    fun paymentMethod_apiValuesAreStable() {
        assertEquals(
            listOf("tunai", "transfer", "qris", "hutang", "dp", "campur"),
            PaymentMethod.entries.map { it.apiValue() },
        )
    }
}
