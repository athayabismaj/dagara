package id.dagara.app.ui.checkout.controller

import id.dagara.app.ui.checkout.CheckoutUiState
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
    /** Yang sudah diketahui langsung terisi: armada pertama toko, serta alamat dan nomor HP pelanggan. */
    fun toggleDelivery(enabled: Boolean, fleetOptions: List<String> = emptyList()) {
        if (!allowChange()) return
        uiState.update { state ->
            if (!enabled) return@update state.copy(isDeliveryEnabled = false, errorEvent = null)
            state.copy(
                isDeliveryEnabled = true,
                deliveryFleet = state.deliveryFleet.ifBlank { fleetOptions.firstOrNull().orEmpty() },
                deliveryAddress = state.deliveryAddress.ifBlank { state.selectedCustomer?.address.orEmpty() },
                deliveryRecipientPhone = state.deliveryRecipientPhone.ifBlank { state.selectedCustomer?.phone.orEmpty() },
                errorEvent = null,
            )
        }
    }

    fun updateDeliveryFee(feeInput: String) {
        if (!allowChange()) return
        val sanitized = sanitizeWholeRupiahInput(feeInput)
        val feeAmount = parseWholeRupiahInput(sanitized) ?: BigDecimal.ZERO
        uiState.update { state ->
            state.copy(deliveryFeeInput = sanitized, deliveryFee = feeAmount, errorEvent = null)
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
