package id.dagara.app.ui.checkout

import id.dagara.app.data.remote.PreDispatchIOException
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.common.UiText
import java.math.BigDecimal
import java.net.UnknownHostException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CheckoutExtractedHelpersTest {

    private fun err(code: String, message: String = "pesan server") =
        RepositoryResult.Error(code = code, message = message)

    @Test
    fun `error mapping uses code and falls back to server message`() {
        assertEquals(
            "Persetujuan telah kedaluwarsa. Minta persetujuan baru.",
            (err("MANAGER_APPROVAL_EXPIRED").toCheckoutUiText() as UiText.DynamicString).value,
        )
        assertEquals("pesan server", (err("SOMETHING_ELSE").toCheckoutUiText() as UiText.DynamicString).value)
    }

    @Test
    fun `ambiguous and pre-dispatch classification`() {
        assertTrue(err("HTTP_503").isAmbiguousCheckoutFailure())
        assertTrue(err("NETWORK_TIMEOUT").isAmbiguousCheckoutFailure())
        assertFalse(err("VALIDATION_ERROR").isAmbiguousCheckoutFailure())
        assertTrue(err("CONNECTION_FAILED").isPreDispatchOfflineFallback())
        assertFalse(err("NETWORK_TIMEOUT").isPreDispatchOfflineFallback())
        assertTrue(isPreDispatchOfflineFallbackThrowable(RuntimeException(UnknownHostException("x"))))
        assertTrue(isPreDispatchOfflineFallbackThrowable(PreDispatchIOException(java.io.IOException("x"))))
        assertFalse(isPreDispatchOfflineFallbackThrowable(IllegalStateException("x")))
    }

    @Test
    fun `customer note combines customer and delivery info`() {
        val state = CheckoutUiState(
            isDeliveryEnabled = true,
            deliveryFee = BigDecimal("15000"),
            deliveryAddress = " Jl. Mawar ",
        )
        assertEquals(
            "Pelanggan: Budi • [PENGIRIMAN] Ongkir: Rp 15000 | Alamat: Jl. Mawar",
            checkoutCustomerNote(state, "Budi"),
        )
        assertNull(checkoutCustomerNote(CheckoutUiState(), ""))
    }

    @Test
    fun `builder fails fast on empty cart or missing lookup`() = runTest {
        val empty = CheckoutLocalCommandAssembler(lookupService = null).build(CheckoutUiState())
        assertEquals("Keranjang masih kosong.", (empty as LocalCheckoutCommandBuildResult.Failed).reason)
        val noLookup = CheckoutLocalCommandAssembler(lookupService = null).build(
            CheckoutUiState(cartItems = listOf(CartItem("p1", "Semen", BigDecimal("50000"), 1))),
        )
        assertEquals("Lookup data lokal belum tersedia.", (noLookup as LocalCheckoutCommandBuildResult.Failed).reason)
    }
}
