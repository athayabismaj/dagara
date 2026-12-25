package id.dagara.app.ui.checkout

import id.dagara.app.data.validation.ServerTextLimit
import id.dagara.app.data.validation.utf8Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CheckoutNoteLimitTest {
    private fun CheckoutUiState.address(value: String) = withDeliveryText(value) { copy(deliveryAddress = it) }
    private fun CheckoutUiState.instructions(value: String) = withDeliveryText(value) { copy(deliverySpecialInstructions = it) }

    private fun CheckoutUiState.noteBytes() = checkoutCustomerNote(this, customerSearchQuery.trim())!!.utf8Size()

    @Test
    fun normalDeliveryDataIsUntouched() {
        val state = CheckoutUiState(isDeliveryEnabled = true).address("Jl. Mawar 3").instructions("Titip satpam 🙏")
        assertEquals("Jl. Mawar 3", state.deliveryAddress)
        assertEquals("Titip satpam 🙏", state.deliverySpecialInstructions)
    }

    @Test
    fun combinedNoteNeverPassesTheServerLimit() {
        val state = CheckoutUiState(isDeliveryEnabled = true, customerSearchQuery = "Pak Budi")
            .address("Jl. Kenanga ".repeat(60))
            .instructions("🧱".repeat(400))
        assertTrue(state.noteBytes() in (ServerTextLimit.TRANSACTION_NOTES - 3)..ServerTextLimit.TRANSACTION_NOTES)
        assertTrue(state.deliverySpecialInstructions.all { it.isSurrogate() })
    }
}
