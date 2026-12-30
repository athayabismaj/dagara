package id.dagara.app.ui.hutang

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.local.database.PendingSubmissionStore
import id.dagara.app.data.model.PaymentPartOfBatchInfo
import id.dagara.app.data.model.SupplierPayable
import id.dagara.app.data.model.SupplierPaymentEntry
import id.dagara.app.data.payments.supplierCancelSubmitter
import id.dagara.app.data.repository.PurchasingRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.getAllPayables
import id.dagara.app.data.repository.getAllPaymentsTo
import id.dagara.app.data.repository.loadFailureText
import id.dagara.app.ui.components.notifications.Notif
import id.dagara.app.ui.hutang.batal.SupplierCancelController
import id.dagara.app.ui.hutang.batal.SupplierCancelState
import id.dagara.app.ui.keuangan.shared.CANNOT_OPEN_NOW
import id.dagara.app.ui.keuangan.shared.CANNOT_OPEN_OFFLINE
import id.dagara.app.ui.keuangan.shared.CancelledPayment
import id.dagara.app.ui.keuangan.shared.openingBatchNotif
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.UUID

@Immutable
data class HutangDetailUiState(
    val supplierId: String = "",
    val supplierName: String = "",
    val payables: List<SupplierPayable> = emptyList(),
    val payments: List<SupplierPaymentEntry> = emptyList(),
    val activeSegment: HutangDetailSegment = HutangDetailSegment.NOTA,
    val loading: Boolean = true,
    val error: String? = null,
    val today: LocalDate = LocalDate.now(),
    val capabilities: HutangCapabilities = HutangCapabilities(canManagePayables = true),

    // Lembar
    val selectedNote: SupplierPayable? = null,
    val selectedPayment: SupplierPaymentEntry? = null,
    val detailLoading: Boolean = false,
    val cancel: SupplierCancelState? = null,
    /** Pop up notif yang belum dikirim. */
    val notice: Notif? = null,
    /** Sebagian data masih yang lama karena muat ulang gagal. */
    val staleData: Boolean = false,
) {
    val activeInvoices: List<SupplierPayable>
        get() = sortPayablesFifo(payables)

    val visiblePayments: List<SupplierPaymentEntry>
        get() = payments.filter { !it.entryType.equals("REVERSAL", ignoreCase = true) }

    val totalRemaining: Long
        get() = activeInvoices.sumOf { it.remainingAmount.toLong().coerceAtLeast(0L) }

    val totalPaid: Long
        get() = payables.sumOf { it.paidAmount.toLong().coerceAtLeast(0L) }

    val overdueInvoices: List<SupplierPayable>
        get() = activeInvoices.filter { it.isOverdueOn(today) }

    val overdueAmount: Long
        get() = overdueInvoices.sumOf { it.remainingAmount.toLong().coerceAtLeast(0L) }
}

class HutangDetailViewModel(
    private val supplierId: String,
    private val purchasingRepository: PurchasingRepository,
    private val capabilities: HutangCapabilities = HutangCapabilities(canManagePayables = true),
    private val todayProvider: () -> LocalDate = { LocalDate.now() },
    private val keyGenerator: () -> String = { UUID.randomUUID().toString() },
    private val pendingSubmissionStore: PendingSubmissionStore? = null,
    startsAtPayments: Boolean = false,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        HutangDetailUiState(
            supplierId = supplierId,
            today = todayProvider(),
            capabilities = capabilities,
            activeSegment = if (startsAtPayments) HutangDetailSegment.PEMBAYARAN else HutangDetailSegment.NOTA,
        )
    )
    val uiState: StateFlow<HutangDetailUiState> = _uiState.asStateFlow()

    private val cancelController = SupplierCancelController(
        scope = viewModelScope,
        submitter = supplierCancelSubmitter(purchasingRepository, pendingSubmissionStore, keyGenerator),
        onChange = { cancel -> _uiState.update { it.copy(cancel = cancel) } },
        onCancelled = ::onPaymentCancelled,
        onOpenBatch = ::openBatchOf,
    )

    private var loadJob: Job? = null

    init {
        if (capabilities.canManagePayables) {
            load()
        }
    }

    /** Kembali dari layar lain (misalnya setelah nota pembelian dibatalkan): tagihan ikut segar. */
    fun refreshOnResume() {
        if (capabilities.canManagePayables && loadJob?.isActive != true) load()
    }

    fun load() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.update { it.copy(loading = true, error = null) }
            try {
                val notesResult = purchasingRepository.getAllPayables(supplierId)
                val paymentsResult = purchasingRepository.getAllPaymentsTo(supplierId)
                val previous = _uiState.value
                val invoices = (notesResult as? RepositoryResult.Success)?.data?.rows ?: previous.payables
                val paymentsList = (paymentsResult as? RepositoryResult.Success)?.data?.rows ?: previous.payments
                val failure = notesResult.loadFailureText() ?: paymentsResult.loadFailureText()

                var supName = invoices.firstOrNull()?.supplierName.orEmpty()
                    .ifBlank { paymentsList.firstOrNull()?.supplierName.orEmpty() }
                if (supName.isBlank()) {
                    when (val supRes = purchasingRepository.getSupplierById(supplierId)) {
                        is RepositoryResult.Success -> supName = supRes.data.name
                        else -> Unit
                    }
                }

                _uiState.update {
                    it.copy(
                        supplierName = supName.ifBlank { "Supplier" },
                        payables = invoices,
                        payments = paymentsList,
                        loading = false,
                        error = notesResult.loadFailureText().takeIf { invoices.isEmpty() },
                        staleData = failure != null && invoices.isNotEmpty(),
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            }
        }
    }

    fun selectSegment(segment: HutangDetailSegment) {
        _uiState.update { it.copy(activeSegment = segment) }
    }

    fun openNoteDetail(payable: SupplierPayable) {
        _uiState.update { it.copy(selectedNote = payable) }
    }

    fun closeNoteDetail() {
        _uiState.update { it.copy(selectedNote = null) }
    }

    fun openPaymentDetail(payment: SupplierPaymentEntry) {
        _uiState.update {
            it.copy(
                selectedPayment = payment,
                detailLoading = true,
                cancel = null,
            )
        }
        viewModelScope.launch {
            try {
                when (val result = purchasingRepository.getSupplierPaymentDetail(payment.id)) {
                    is RepositoryResult.Success -> _uiState.update { current ->
                        if (current.selectedPayment?.id == payment.id) {
                            current.copy(selectedPayment = result.data, detailLoading = false)
                        } else current
                    }
                    else -> _uiState.update { it.copy(detailLoading = false) }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            }
        }
    }

    private fun openPaymentDetailById(paymentId: String, opening: Notif? = null) {
        _uiState.update {
            it.copy(
                detailLoading = true,
                cancel = null,
                notice = opening ?: it.notice,
            )
        }
        viewModelScope.launch {
            try {
                when (val result = purchasingRepository.getSupplierPaymentDetail(paymentId)) {
                    is RepositoryResult.Success -> _uiState.update {
                        it.copy(selectedPayment = result.data, detailLoading = false)
                    }
                    is RepositoryResult.Error -> _uiState.update {
                        it.copy(detailLoading = false, notice = CANNOT_OPEN_NOW)
                    }
                    is RepositoryResult.Exception -> _uiState.update {
                        it.copy(detailLoading = false, notice = CANNOT_OPEN_OFFLINE)
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            }
        }
    }

    fun closePaymentDetail() {
        cancelController.close()
        _uiState.update {
            it.copy(
                selectedPayment = null,
                detailLoading = false,
                cancel = null,
            )
        }
    }

    fun openCancelDialog(payment: SupplierPaymentEntry) {
        if (capabilities.canManagePayables && !payment.isReversed) cancelController.open(payment)
    }

    fun dismissCancelDialog() = cancelController.close()

    fun confirmCancelPayment(reason: String) = cancelController.confirm(reason)

    fun checkCancelAgain() = cancelController.checkAgain()

    private fun onPaymentCancelled(outcome: CancelledPayment) {
        _uiState.update { it.copy(selectedPayment = null, notice = outcome.notif) }
        load()
    }

    private fun openBatchOf(batch: PaymentPartOfBatchInfo) {
        openPaymentDetailById(batch.batchId, openingBatchNotif(batch.paymentNumber))
    }

    fun notify(notif: Notif) {
        _uiState.update { it.copy(notice = notif) }
    }

    fun dismissFeedback() {
        _uiState.update { it.copy(notice = null) }
    }

    fun dismissStaleData() {
        _uiState.update { it.copy(staleData = false) }
    }

    companion object {

        fun factory(
            supplierId: String,
            startsAtPayments: Boolean,
            purchasingRepository: PurchasingRepository,
            capabilities: HutangCapabilities,
            today: () -> LocalDate,
            pendingSubmissionStore: PendingSubmissionStore? = null,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                HutangDetailViewModel(
                    supplierId = supplierId,
                    startsAtPayments = startsAtPayments,
                    purchasingRepository = purchasingRepository,
                    capabilities = capabilities,
                    todayProvider = today,
                    pendingSubmissionStore = pendingSubmissionStore,
                ) as T
        }
    }
}
