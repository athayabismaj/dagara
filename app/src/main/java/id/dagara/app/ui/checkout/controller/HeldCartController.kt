package id.dagara.app.ui.checkout.controller

import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.UNCERTAIN_ORDER_LOCKED_MESSAGE
import id.dagara.app.ui.checkout.withActiveOrderParked
import id.dagara.app.ui.checkout.withParkedOrderResumed
import id.dagara.app.ui.checkout.withQuantitiesFittedToStock
import id.dagara.app.ui.common.UiText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Menahan keranjang, membuka daftar parkir, dan memuat pesanan kembali. */
internal class HeldCartController(
    private val uiState: MutableStateFlow<CheckoutUiState>,
    private val scope: CoroutineScope,
    private val isUncertain: (orderId: String) -> Boolean,
    /** Isi keranjang akan diganti seluruhnya; jawaban pindaian yang masih ditunggu tidak boleh masuk. */
    private val onCartReplaced: () -> Unit,
    private val saveDraft: () -> Unit,
    /** Menunggu keranjang dan pesanan belum pasti selesai dibaca dari HP. */
    private val awaitRestored: suspend () -> Unit,
    private val setError: (UiText) -> Unit,
) {
    fun openHoldCartDialog() {
        if (uiState.value.cartItems.isEmpty()) {
            setError(UiText.DynamicString("Keranjang kosong, tidak ada transaksi untuk ditahan."))
            return
        }
        uiState.update { it.copy(isHoldCartDialogOpen = true) }
    }

    fun dismissHoldCartDialog() {
        uiState.update { it.copy(isHoldCartDialogOpen = false) }
    }

    fun holdCurrentCart(note: String) {
        if (!canSwitchOrder()) return
        onCartReplaced()
        uiState.update { it.withActiveOrderParked(note) }
        saveDraft()
    }

    fun openHeldCartsSheet() {
        uiState.update { it.copy(isHeldCartsSheetOpen = true) }
    }

    /** Tampilkan pesanan yang belum pasti di daftar parkir; yang masih di keranjang diparkir dulu, tetap terkunci. */
    fun openUncertainOrders() {
        scope.launch {
            awaitRestored()
            if (uiState.value.run { activeOrderId in uncertainOrderIds && !isLoading }) holdCurrentCart("")
            openHeldCartsSheet()
        }
    }

    fun dismissHeldCartsSheet() {
        uiState.update { it.copy(isHeldCartsSheetOpen = false) }
    }

    fun resumeHeldCart(heldCartId: String) {
        if (!canSwitchOrder() || !allowParkedOrderChange(heldCartId)) return
        onCartReplaced()
        uiState.update { it.withParkedOrderResumed(heldCartId).withQuantitiesFittedToStock() }
        saveDraft()
    }

    fun deleteHeldCart(heldCartId: String) {
        if (!allowParkedOrderChange(heldCartId)) return
        uiState.update { current ->
            current.copy(
                heldCarts = current.heldCarts.filterNot { it.id == heldCartId },
                quickFeedbackMessage = "Transaksi diparkir dihapus."
            )
        }
        saveDraft()
    }

    private fun allowParkedOrderChange(heldCartId: String): Boolean {
        if (!isUncertain(heldCartId)) return true
        setError(UiText.DynamicString(UNCERTAIN_ORDER_LOCKED_MESSAGE))
        return false
    }

    /** Selama kiriman berjalan, pesanan di keranjang tidak boleh ditukar. */
    private fun canSwitchOrder(): Boolean {
        if (!uiState.value.isLoading) return true
        setError(UiText.DynamicString("Tunggu sebentar, pesanan ini sedang dikirim."))
        return false
    }
}
