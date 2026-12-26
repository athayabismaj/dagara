package id.dagara.app.ui.checkout.controller

import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.recalculateCheckoutState
import id.dagara.app.ui.checkout.withDeliveryText
import id.dagara.app.ui.common.parseWholeRupiahInput
import id.dagara.app.ui.common.sanitizeWholeRupiahInput
import java.math.BigDecimal
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** Isian "Kirim dengan armada". Ongkos kirimnya di luar total dan ikut sebagai catatan nota. */
internal class DeliveryController(
    private val uiState: MutableStateFlow<CheckoutUiState>,
    private val allowChange: () -> Boolean,
) {
    fun toggleDelivery(enabled: Boolean) {
        if (!allowChange()) return
        uiState.update { state ->
            state.copy(isDeliveryEnabled = enabled).recalculateCheckoutState(
                items = state.cartItems,
                discount = state.transactionDiscount
            )
        }
    }

    fun updateDeliveryFee(feeInput: String) {
        if (!allowChange()) return
        val sanitized = sanitizeWholeRupiahInput(feeInput)
        val feeAmount = parseWholeRupiahInput(sanitized) ?: BigDecimal.ZERO
        uiState.update { state ->
            state.copy(
                deliveryFeeInput = sanitized,
                deliveryFee = feeAmount,
            ).recalculateCheckoutState(
                items = state.cartItems,
                discount = state.transactionDiscount
            )
        }
    }

    fun updateDeliveryAddress(address: String) {
        if (!allowChange()) return
        uiState.update { it.withDeliveryText(address) { text -> copy(deliveryAddress = text) } }
    }

    fun updateDeliveryCourier(courier: String) {
        if (!allowChange()) return
        uiState.update { it.withDeliveryText(courier) { text -> copy(deliveryCourier = text) } }
    }

    fun updateDeliveryFleet(fleet: String) {
        if (!allowChange()) return
        uiState.update { it.withDeliveryText(fleet) { text -> copy(deliveryFleet = text) } }
    }

    fun updateDeliveryRecipientPhone(phone: String) {
        if (!allowChange()) return
        uiState.update { it.withDeliveryText(phone) { text -> copy(deliveryRecipientPhone = text) } }
    }

    fun updateDeliveryVehiclePlate(plate: String) {
        if (!allowChange()) return
        uiState.update { it.withDeliveryText(plate) { text -> copy(deliveryVehiclePlate = text) } }
    }

    fun updateDeliverySpecialInstructions(instructions: String) {
        if (!allowChange()) return
        uiState.update { it.withDeliveryText(instructions) { text -> copy(deliverySpecialInstructions = text) } }
    }
}
