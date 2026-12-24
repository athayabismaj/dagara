package id.dagara.app.ui.hutang

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.model.BatchReversalBlockerItem
import id.dagara.app.data.model.SupplierPayable
import id.dagara.app.data.model.SupplierPaymentEntry
import id.dagara.app.data.repository.PurchasingRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.v1.V1PurchasingRepository
import id.dagara.app.ui.common.SubmissionIdempotencyTracker
import id.dagara.app.ui.keuangan.shared.formatBlockingItemsMessage
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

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
    val cancelTarget: SupplierPaymentEntry? = null,
    val isCancelling: Boolean = false,
    val cancelError: String? = null,
    val cancelBlockers: List<BatchReversalBlockerItem> = emptyList(),
    val feedbackMessage: String? = null,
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
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        HutangDetailUiState(
            supplierId = supplierId,
            today = todayProvider(),
            capabilities = capabilities,
        )
    )
    val uiState: StateFlow<HutangDetailUiState> = _uiState.asStateFlow()

    private val reverseTracker = SubmissionIdempotencyTracker<String>(
        prefix = "sup-rev",
        keyGenerator = keyGenerator,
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
                val invoices = mutableListOf<SupplierPayable>()
                var page = 1
                var totalPages = 1
                var invoiceError: String? = null
                while (page <= totalPages && page <= MAX_AUTO_PAGES) {
                    when (
                        val result = purchasingRepository.getPayables(
                            page = page,
                            limit = PAGE_LIMIT,
                            supplierId = supplierId,
                            status = null,
                            dueFilter = null,
                            number = null,
                            search = null,
                        )
                    ) {
                        is RepositoryResult.Success -> {
                            invoices.addAll(result.data.data)
                            totalPages = result.data.totalPages.coerceAtLeast(1)
                            if (result.data.data.isEmpty()) break
                            page++
                        }
                        is RepositoryResult.Error -> {
                            invoiceError = result.message
                            break
                        }
                        is RepositoryResult.Exception -> {
                            invoiceError = "Koneksi ke server gagal."
                            break
                        }
                    }
                }

                val paymentsList = mutableListOf<SupplierPaymentEntry>()
                var pPage = 1
                var pTotalPages = 1
                while (pPage <= pTotalPages && pPage <= MAX_AUTO_PAGES) {
                    when (
                        val pResult = purchasingRepository.getSupplierPaymentsFiltered(
                            page = pPage,
                            limit = PAGE_LIMIT,
                            supplierId = supplierId,
                            entryType = "PAYMENT",
                        )
                    ) {
                        is RepositoryResult.Success -> {
                            paymentsList.addAll(pResult.data.data)
                            pTotalPages = pResult.data.totalPages.coerceAtLeast(1)
                            if (pResult.data.data.isEmpty()) break
                            pPage++
                        }
                        else -> break
                    }
                }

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
                        payables = invoices.distinctBy { inv -> inv.id },
                        payments = paymentsList.distinctBy { p -> p.id },
                        loading = false,
                        error = if (invoices.isEmpty()) invoiceError else null,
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
                cancelTarget = null,
                cancelError = null,
                cancelBlockers = emptyList(),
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

    private fun openPaymentDetailById(paymentId: String, toastMessage: String? = null) {
        _uiState.update {
            it.copy(
                detailLoading = true,
                cancelTarget = null,
                cancelError = null,
                cancelBlockers = emptyList(),
                feedbackMessage = toastMessage ?: it.feedbackMessage,
            )
        }
        viewModelScope.launch {
            try {
                when (val result = purchasingRepository.getSupplierPaymentDetail(paymentId)) {
                    is RepositoryResult.Success -> _uiState.update {
                        it.copy(selectedPayment = result.data, detailLoading = false)
                    }
                    is RepositoryResult.Error -> _uiState.update {
                        it.copy(detailLoading = false, feedbackMessage = result.message)
                    }
                    is RepositoryResult.Exception -> _uiState.update {
                        it.copy(detailLoading = false, feedbackMessage = "Gagal memuat pembayaran induk.")
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            }
        }
    }

    fun closePaymentDetail() {
        reverseTracker.onDialogDismissed()
        _uiState.update {
            it.copy(
                selectedPayment = null,
                detailLoading = false,
                cancelTarget = null,
                cancelError = null,
                cancelBlockers = emptyList(),
            )
        }
    }

    fun openCancelDialog(payment: SupplierPaymentEntry) {
        if (!capabilities.canManagePayables || payment.isReversed) return
        _uiState.update { it.copy(cancelTarget = payment, cancelError = null, cancelBlockers = emptyList()) }
    }

    fun dismissCancelDialog() {
        reverseTracker.onDialogDismissed()
        _uiState.update { it.copy(cancelTarget = null, cancelError = null, cancelBlockers = emptyList()) }
    }

    fun confirmCancelPayment(reasonRaw: String) {
        val target = _uiState.value.cancelTarget ?: return
        if (!capabilities.canManagePayables || _uiState.value.isCancelling) return
        val reason = reasonRaw.trim()
        if (reason.length < 5) {
            _uiState.update { it.copy(cancelError = "Alasan pembatalan minimal 5 karakter.", cancelBlockers = emptyList()) }
            return
        }
        val key = reverseTracker.resolveKey("${target.id}|$reason")
        viewModelScope.launch {
            _uiState.update { it.copy(isCancelling = true, cancelError = null, cancelBlockers = emptyList()) }
            try {
                when (
                    val result = purchasingRepository.reverseSupplierPayment(
                        paymentId = target.id,
                        reason = reason,
                        idempotencyKey = key,
                    )
                ) {
                    is RepositoryResult.Success -> {
                        reverseTracker.onSuccess()
                        _uiState.update {
                            it.copy(
                                isCancelling = false,
                                cancelTarget = null,
                                selectedPayment = null,
                                cancelError = null,
                                cancelBlockers = emptyList(),
                                feedbackMessage = "Pembayaran dibatalkan.",
                            )
                        }
                        load()
                    }
                    is RepositoryResult.Error -> {
                        reverseTracker.onError(result.code, result.message)
                        when (result.code) {
                            "SUPPLIER_PAYMENT_PART_OF_BATCH" -> {
                                val batchInfo = V1PurchasingRepository.parsePaymentPartOfBatch(result.details)
                                if (batchInfo != null) {
                                    val label = batchInfo.paymentNumber.ifBlank { "induk" }
                                    _uiState.update {
                                        it.copy(isCancelling = false, cancelTarget = null, cancelError = null, cancelBlockers = emptyList())
                                    }
                                    openPaymentDetailById(
                                        paymentId = batchInfo.batchId,
                                        toastMessage = "Pembayaran ini bagian dari pembayaran gabungan $label. Membuka pembayaran induknya.",
                                    )
                                } else {
                                    _uiState.update {
                                        it.copy(
                                            isCancelling = false,
                                            cancelError = "Pembayaran ini bagian dari pembayaran gabungan. Batalkan lewat pembayaran induknya.",
                                        )
                                    }
                                }
                            }
                            "SUPPLIER_PAYMENT_NOT_LATEST" -> {
                                val blockers = V1PurchasingRepository.parseBatchReversalBlockers(result.details)
                                _uiState.update {
                                    it.copy(
                                        isCancelling = false,
                                        cancelError = formatBlockingItemsMessage(blockers),
                                        cancelBlockers = blockers,
                                    )
                                }
                            }
                            else -> _uiState.update {
                                it.copy(isCancelling = false, cancelError = result.message, cancelBlockers = emptyList())
                            }
                        }
                    }
                    is RepositoryResult.Exception -> {
                        reverseTracker.onException()
                        _uiState.update {
                            it.copy(isCancelling = false, cancelError = "Koneksi ke server gagal. Periksa jaringan lalu coba lagi.")
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            }
        }
    }

    fun showFeedback(message: String) {
        _uiState.update { it.copy(feedbackMessage = message) }
    }

    fun dismissFeedback() {
        _uiState.update { it.copy(feedbackMessage = null) }
    }

    companion object {
        private const val PAGE_LIMIT = 100
        private const val MAX_AUTO_PAGES = 10

        fun factory(
            supplierId: String,
            purchasingRepository: PurchasingRepository,
            capabilities: HutangCapabilities,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                HutangDetailViewModel(
                    supplierId = supplierId,
                    purchasingRepository = purchasingRepository,
                    capabilities = capabilities,
                ) as T
        }
    }
}
