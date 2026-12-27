package id.dagara.app.ui.piutang.bukti

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.model.CustomerDebt
import id.dagara.app.data.model.ReceivablePaymentHistory
import id.dagara.app.data.model.ReceivablePaymentProof
import id.dagara.app.data.printer.PrinterErrorReason
import id.dagara.app.data.printer.PrinterResult
import id.dagara.app.data.repository.ReceivableRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.getAllReceivables
import id.dagara.app.data.sync.runSuspendCatching
import id.dagara.app.ui.kasir.shared.printProblemText
import id.dagara.app.ui.piutang.sortReceivablesFifo
import java.math.BigDecimal
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
internal data class BuktiBayarMessage(val text: String, val isError: Boolean = false)

/** Printer yang hanya bisa dipakai lewat jendela cetak Android. */
@Immutable
internal data class AndroidProofPrint(val payment: ReceivablePaymentHistory, val isReprint: Boolean)

@Immutable
internal data class BuktiBayarUiState(
    val paymentId: String? = null,
    val proof: ReceivablePaymentProof? = null,
    val debt: CustomerDebt? = null,
    val isLoading: Boolean = false,
    val isPrinting: Boolean = false,
    val wasPrinted: Boolean = false,
    val message: BuktiBayarMessage? = null,
    val isPrinterMissing: Boolean = false,
    val androidPrint: AndroidProofPrint? = null,
) {
    val isReady: Boolean get() = proof != null && debt != null
    val hasLoadFailed: Boolean get() = paymentId != null && !isLoading && !isReady
}

/** Bukti satu pembayaran piutang. Gagal mengambil atau mencetaknya tidak mengubah pembayaran yang sudah tersimpan. */
internal class BuktiBayarViewModel(
    private val repository: ReceivableRepository,
    private val print: suspend (ReceivablePaymentProof, CustomerDebt) -> PrinterResult,
    private val isReprint: suspend (paymentNumber: String) -> Boolean,
) : ViewModel() {
    private val state = MutableStateFlow(BuktiBayarUiState())
    val uiState: StateFlow<BuktiBayarUiState> = state.asStateFlow()
    private var job: Job? = null

    fun show(paymentId: String, printsNow: Boolean = false) {
        if (state.value.paymentId == paymentId) return
        state.value = BuktiBayarUiState(paymentId = paymentId)
        load(printsNow)
    }

    fun reload() {
        if (state.value.hasLoadFailed) load(printsNow = false)
    }

    fun close() {
        // Kertas yang sedang keluar diselesaikan; yang dihentikan hanya pemuatannya.
        if (!state.value.isPrinting) job?.cancel()
        state.value = BuktiBayarUiState()
    }

    fun onPrintClicked() {
        val current = state.value
        if (current.isPrinting || !current.isReady) return
        job = viewModelScope.launch { printLoaded() }
    }

    fun onAndroidPrintOpened() = state.update { it.copy(androidPrint = null) }

    private fun load(printsNow: Boolean) {
        val id = state.value.paymentId ?: return
        job?.cancel()
        state.update { it.copy(isLoading = true) }
        job = viewModelScope.launch {
            val loaded = runSuspendCatching { read(id) }.getOrNull()
            state.update { if (it.paymentId == id) it.copy(isLoading = false, proof = loaded?.first, debt = loaded?.second) else it }
            if (loaded != null && printsNow) printLoaded()
        }
    }

    /** Sisa di kuitansi server hanya untuk nota yang dibayar, jadi sisa seluruh piutang dibaca dari daftar notanya. */
    private suspend fun read(id: String): Pair<ReceivablePaymentProof, CustomerDebt>? = coroutineScope {
        val proof = (repository.getReceivablePaymentReceipt(id) as? RepositoryResult.Success)?.data ?: return@coroutineScope null
        val reprint = async { isReprint(proof.payment.paymentNumber) }
        val notes = (repository.getAllReceivables(proof.payment.customerId) as? RepositoryResult.Success)?.data?.rows
        val wasPrinted = reprint.await()
        state.update { if (it.paymentId == id) it.copy(wasPrinted = wasPrinted) else it }
        if (notes == null) return@coroutineScope null
        val unpaid = sortReceivablesFifo(notes)
        proof to CustomerDebt(unpaid.fold(BigDecimal.ZERO) { sum, note -> sum + note.remainingAmount }, unpaid.firstOrNull()?.dueDate)
    }

    private suspend fun printLoaded() {
        val id = state.value.paymentId
        val proof = state.value.proof ?: return
        val debt = state.value.debt ?: return
        state.update { it.copy(isPrinting = true, message = null, isPrinterMissing = false) }
        val result = runSuspendCatching { print(proof, debt) }.getOrElse { PrinterResult.Error("", PrinterErrorReason.OTHER) }
        val reason = (result as? PrinterResult.Error)?.reason
        val reprint = isReprint(proof.payment.paymentNumber)
        state.update {
            if (it.paymentId != id) return@update it
            it.copy(
                isPrinting = false,
                wasPrinted = reprint || reason == PrinterErrorReason.SYSTEM_ONLY,
                isPrinterMissing = reason == PrinterErrorReason.NOT_CONFIGURED,
                androidPrint = AndroidProofPrint(proof.payment, reprint).takeIf { reason == PrinterErrorReason.SYSTEM_ONLY },
                message = when (reason) {
                    null -> BuktiBayarMessage("Bukti dikirim ke printer.")
                    PrinterErrorReason.SYSTEM_ONLY -> null
                    PrinterErrorReason.WRITE_FAILED -> BuktiBayarMessage("${printProblemText(reason)} Periksa kertasnya dulu sebelum mencetak lagi.", isError = true)
                    else -> BuktiBayarMessage(printProblemText(reason), isError = true)
                },
            )
        }
    }
}
