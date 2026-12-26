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

internal sealed interface PrintOutcome {
    data object Printed : PrintOutcome

    /** Dicetak lewat dialog Android, yang harus dibuka dari layar. */
    data object NeedsAndroidDialog : PrintOutcome
    data object NotConfigured : PrintOutcome
    data class Failed(val reason: String) : PrintOutcome
}

internal sealed interface PrintStatus {
    data object Idle : PrintStatus
    data object Printing : PrintStatus
    data object Printed : PrintStatus
    data object NotConfigured : PrintStatus
    data class Failed(val reason: String) : PrintStatus
}

internal data class PembayaranBerhasilUiState(
    val orderId: String? = null,
    val receipt: SaleReceipt? = null,
    val isLoading: Boolean = false,
    val print: PrintStatus = PrintStatus.Idle,
    /** Buka dialog cetak Android untuk nota ini. */
    val androidPrint: CashTransactionDetail? = null,
)

/**
 * Nota di balik "Pembayaran berhasil". Penjualannya sudah tersimpan sebelum lembar ini ada, jadi gagal memuat atau mencetak di
 * sini tidak pernah mengubah penjualannya.
 */
internal class PembayaranBerhasilViewModel(
    private val loadReceipt: suspend (receiptId: String) -> SaleReceipt?,
    private val printReceipt: suspend (CashTransactionDetail) -> PrintOutcome,
) : ViewModel() {
    private val state = MutableStateFlow(PembayaranBerhasilUiState())
    val uiState: StateFlow<PembayaranBerhasilUiState> = state.asStateFlow()
    private var loading: Job? = null

    /** Dipanggil lagi saat layar diputar atau penjualan offline terkirim; hasil cetak yang tampil tetap. */
    fun show(sale: CompletedSale) {
        if (state.value.orderId != sale.orderId) state.value = PembayaranBerhasilUiState(orderId = sale.orderId)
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
        val current = state.value
        val detail = current.receipt?.detail ?: return
        if (current.print == PrintStatus.Printing) return
        state.update { it.copy(print = PrintStatus.Printing) }
        viewModelScope.launch {
            val outcome = runSuspendCatching { printReceipt(detail) }.getOrElse { PrintOutcome.Failed(PRINTER_UNREACHABLE) }
            // Kasir mungkin sudah menekan Transaksi baru; hasilnya milik nota yang lama.
            state.update { if (it.orderId == current.orderId) it.withOutcome(outcome, detail) else it }
        }
    }

    fun onAndroidPrintOpened() = state.update { it.copy(androidPrint = null) }

    private fun PembayaranBerhasilUiState.withOutcome(outcome: PrintOutcome, detail: CashTransactionDetail) = when (outcome) {
        PrintOutcome.Printed -> copy(print = PrintStatus.Printed)
        PrintOutcome.NeedsAndroidDialog -> copy(print = PrintStatus.Idle, androidPrint = detail)
        PrintOutcome.NotConfigured -> copy(print = PrintStatus.NotConfigured)
        is PrintOutcome.Failed -> copy(print = PrintStatus.Failed(outcome.reason))
    }
}

private const val PRINTER_UNREACHABLE = "Printer tidak menjawab."
