package id.dagara.app.ui.kasir.berhasil

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.sync.runSuspendCatching
import id.dagara.app.ui.checkout.CompletedSale
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Isi nota untuk dicetak dan dikirim. */
internal data class SaleReceipt(
    val detail: CashTransactionDetail,
    /** Masih hanya ada di HP ini. */
    val isUnsent: Boolean,
    val cachedAtMillis: Long? = null,
    val customerPhone: String? = null,
)

internal data class PembayaranBerhasilUiState(
    val orderId: String? = null,
    val receipt: SaleReceipt? = null,
    val isLoading: Boolean = false,
    val print: SalePrint = SalePrint(),
)

/**
 * Nota di balik "Pembayaran berhasil". Penjualannya sudah tersimpan sebelum lembar ini ada, jadi gagal memuat atau mencetak di
 * sini tidak pernah mengubah penjualannya.
 */
internal class PembayaranBerhasilViewModel(
    private val loadReceipt: suspend (receiptId: String) -> SaleReceipt?,
    private val printer: SalePrints,
) : ViewModel() {
    private val state = MutableStateFlow(PembayaranBerhasilUiState())
    val uiState: StateFlow<PembayaranBerhasilUiState> = state.asStateFlow()
    private var loading: Job? = null
    private var shown: CompletedSale? = null

    init {
        viewModelScope.launch { printer.prints.collect { prints -> state.update { it.copy(print = prints.of(it.orderId)) } } }
    }

    /** Dipanggil lagi saat layar diputar atau penjualan offline terkirim; hasil cetak yang tampil tetap. */
    fun show(sale: CompletedSale) {
        shown = sale
        if (state.value.orderId != sale.orderId) {
            state.value = PembayaranBerhasilUiState(orderId = sale.orderId, print = printer.prints.value.of(sale.orderId))
            printer.watch(sale)
        }
        val receiptId = sale.receiptId ?: return
        if (state.value.receipt?.isUnsent == false) return
        loading?.cancel()
        loading = viewModelScope.launch {
            state.update { it.copy(isLoading = it.receipt == null) }
            val loaded = runSuspendCatching { loadReceipt(receiptId) }.getOrNull()
            state.update { if (it.orderId == sale.orderId) it.copy(isLoading = false, receipt = loaded ?: it.receipt) else it }
        }
    }

    fun print() {
        val sale = shown ?: return
        state.value.receipt?.let { printer.print(sale, it.detail) }
    }

    fun onAndroidPrintOpened() {
        state.value.orderId?.let(printer::onAndroidPrintOpened)
    }

    private fun Map<String, SalePrint>.of(orderId: String?) = this[orderId] ?: SalePrint()
}
