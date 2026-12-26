package id.dagara.app.ui.checkout

import id.dagara.app.data.sync.runSuspendCatching
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

/**
 * Menutup pesanan yang terjual. Penjualan (atau pengurangan stoknya), keranjang tanpa pesanan itu, dan penghapusan catatan
 * belum pasti sah dalam satu transaksi: aplikasi yang mati di mana pun menyisakan satu nota atau pesanan utuh, bukan keduanya.
 */
internal class OrderClosing(
    private val uiState: MutableStateFlow<CheckoutUiState>,
    private val drafts: CheckoutCartDraftCoordinator?,
    private val uncertainOrders: CheckoutUncertainOrders,
    private val completedSales: CompletedSaleStore,
) {
    /**
     * [commit] menjalankan penyimpanannya dan memanggil `writeRest` di dalam transaksi yang sama. `false` berarti tidak ada
     * yang tersimpan dan pesanan tidak berubah. Tidak ikut batal saat layar ditutup, supaya layar selalu tahu hasilnya.
     */
    suspend fun close(
        orderId: String,
        commit: suspend (writeRest: suspend (CompletedSale?) -> Unit) -> Boolean,
    ): Boolean = withContext(NonCancellable) {
        val closeWith: suspend (suspend (CheckoutUiState) -> Boolean) -> Boolean = { writeDraft ->
            var sold: CompletedSale? = null
            val committed = commit { sale ->
                sold = sale
                check(writeDraft(uiState.value.withOrderSold(orderId, sale))) { SAVE_FAILED_MESSAGE }
                check(uncertainOrders.deleteRecord(orderId)) { SAVE_FAILED_MESSAGE }
                if (sale != null && orderId == uiState.value.activeOrderId) check(completedSales.save(sale)) { SAVE_FAILED_MESSAGE }
            }
            if (committed) {
                uncertainOrders.forget(orderId)
                uiState.update { it.withOrderSold(orderId, sold) }
            }
            committed
        }
        drafts?.whileClosingOrder(closeWith) ?: closeWith { true }
    }

    /** Untuk penyimpanan yang melempar kegagalannya. */
    suspend fun closeOrFalse(orderId: String, write: suspend (writeRest: suspend (CompletedSale?) -> Unit) -> Unit): Boolean =
        close(orderId) { writeRest -> runSuspendCatching { write(writeRest) }.isSuccess }

    private companion object {
        const val SAVE_FAILED_MESSAGE = "HP gagal menyimpan penjualan ini. Pesanan tidak berubah, coba lagi."
    }
}
