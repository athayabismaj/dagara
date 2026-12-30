package id.dagara.app.ui.checkout.controller

import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.firstStockShortage
import id.dagara.app.ui.checkout.withActiveOrderParked
import id.dagara.app.ui.checkout.withParkedOrderResumed
import id.dagara.app.ui.checkout.withQuantitiesFittedToStock
import id.dagara.app.ui.checkout.CheckoutNotices
import id.dagara.app.ui.components.notifications.Notif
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
    private val notify: (Notif) -> Unit,
) {
    fun openHoldCartDialog() {
        if (uiState.value.cartItems.isEmpty()) {
            notify(CheckoutNotices.NOTHING_TO_PARK)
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

    /** `true` bila ada barang yang stoknya kurang dan kasir sudah diberi tahu. */
    fun resumeHeldCart(heldCartId: String): Boolean {
        if (!canSwitchOrder() || !allowParkedOrderChange(heldCartId)) return false
        onCartReplaced()
        uiState.update { it.withParkedOrderResumed(heldCartId) }
        val short = uiState.value.firstStockShortage()
        uiState.update { it.withQuantitiesFittedToStock() }
        saveDraft()
        short?.let { notify(CheckoutNotices.stockLimited(it, uiState.value.isOfflineMode)) }
        return short != null
    }

    fun deleteHeldCart(heldCartId: String) {
        if (!allowParkedOrderChange(heldCartId)) return
        uiState.update { current ->
            current.copy(
                heldCarts = current.heldCarts.filterNot { it.id == heldCartId }
            )
        }
        saveDraft()
    }

    private fun allowParkedOrderChange(heldCartId: String): Boolean {
        if (!isUncertain(heldCartId)) return true
        notify(CheckoutNotices.UNCERTAIN_LOCKED)
        return false
    }

    /** Selama kiriman berjalan, pesanan di keranjang tidak boleh ditukar. */
    fun canSwitchOrder(): Boolean {
        if (!uiState.value.isLoading) return true
        notify(CheckoutNotices.SENDING)
        return false
    }
}
