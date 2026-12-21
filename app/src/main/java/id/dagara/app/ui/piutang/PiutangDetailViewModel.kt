package id.dagara.app.ui.piutang

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.model.BatchReversalBlockerItem
import id.dagara.app.data.model.Receivable
import id.dagara.app.data.model.ReceivablePaymentHistory
import id.dagara.app.data.model.ReverseReceivablePaymentCommand
import id.dagara.app.data.repository.CustomerRepository
import id.dagara.app.data.repository.ReceivableRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.v1.V1ReceivableRepository
import id.dagara.app.data.sync.OfflineStatusRepository
import id.dagara.app.ui.keuangan.shared.TagihanDetailSegment
import id.dagara.app.ui.common.SubmissionIdempotencyTracker
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

typealias PiutangDetailSegment = TagihanDetailSegment

@Immutable
data class PiutangDetailUiState(
    val customerId: String = "",
    val customerName: String = "",
    val customerPhone: String = "",
    val creditLimit: BigDecimal = BigDecimal.ZERO,
    val receivables: List<Receivable> = emptyList(),
    val payments: List<ReceivablePaymentHistory> = emptyList(),
    val activeSegment: PiutangDetailSegment = PiutangDetailSegment.NOTA,
    val loading: Boolean = true,
    val error: String? = null,
    val isOnline: Boolean = true,
    val cachedAtMillis: Long = System.currentTimeMillis(),
    val today: LocalDate = LocalDate.now(),
    val capabilities: PiutangCapabilities = PiutangCapabilities(),

    // Lembar
    val selectedNote: Receivable? = null,
    val selectedPayment: ReceivablePaymentHistory? = null,
    val detailLoading: Boolean = false,
    val cancelTarget: ReceivablePaymentHistory? = null,
    val isCancelling: Boolean = false,
    val cancelError: String? = null,
    val cancelBlockers: List<BatchReversalBlockerItem> = emptyList(),
    val whatsAppOpen: Boolean = false,
    val feedbackMessage: String? = null,
) {
    val activeInvoices: List<Receivable>
        get() = sortReceivablesFifo(receivables)

    val visiblePayments: List<ReceivablePaymentHistory>
        get() = payments.filter { !it.entryType.equals("REVERSAL", ignoreCase = true) }

    val totalRemaining: Long
        get() = activeInvoices.sumOf { it.remainingAmount.toLong().coerceAtLeast(0L) }

    val totalPaid: Long
        get() = receivables.sumOf { it.paidAmount.toLong().coerceAtLeast(0L) }

    val overdueInvoices: List<Receivable>
        get() = activeInvoices.filter { daysOverdue(it.dueDate, today) > 0L }

    val overdueAmount: Long
        get() = overdueInvoices.sumOf { it.remainingAmount.toLong().coerceAtLeast(0L) }

    val nearestDueDate: String?
        get() = activeInvoices.firstOrNull()?.dueDate
}

class PiutangDetailViewModel(
    private val customerId: String,
    private val receivableRepository: ReceivableRepository,
    private val customerRepository: CustomerRepository? = null,
    private val offlineStatusRepository: OfflineStatusRepository? = null,
    private val capabilities: PiutangCapabilities = PiutangCapabilities(),
    private val todayProvider: () -> LocalDate = { LocalDate.now() },
    private val keyGenerator: () -> String = { UUID.randomUUID().toString() },
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        PiutangDetailUiState(
            customerId = customerId,
            today = todayProvider(),
            capabilities = capabilities,
            isOnline = offlineStatusRepository?.isOnline() ?: true,
        )
    )
    val uiState: StateFlow<PiutangDetailUiState> = _uiState.asStateFlow()

    private val reverseTracker = SubmissionIdempotencyTracker<String>(
        prefix = "rcv-rev",
        keyGenerator = keyGenerator,
    )

    private var loadJob: Job? = null

    init {
        observeConnectivity()
        load()
    }

    private fun observeConnectivity() {
        val repo = offlineStatusRepository ?: return
        viewModelScope.launch {
            repo.status.collect { status ->
                _uiState.update { it.copy(isOnline = status.isOnline) }
            }
        }
    }

    fun load() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.update { it.copy(loading = true, error = null) }
            try {
                val invoices = mutableListOf<Receivable>()
                var page = 1
                var totalPages = 1
                var invoiceError: String? = null
                while (page <= totalPages && page <= MAX_AUTO_PAGES) {
                    when (
                        val result = receivableRepository.getReceivables(
                            page = page,
                            limit = PAGE_LIMIT,
                            customerId = customerId,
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

                val paymentsList = mutableListOf<ReceivablePaymentHistory>()
                if (capabilities.canViewPaymentsTab) {
                    var pPage = 1
                    var pTotalPages = 1
                    while (pPage <= pTotalPages && pPage <= MAX_AUTO_PAGES) {
                        when (
                            val pResult = receivableRepository.getReceivablePaymentsFiltered(
                                page = pPage,
                                limit = PAGE_LIMIT,
                                customerId = customerId,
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
                }

                var custName = invoices.firstOrNull()?.customerName.orEmpty()
                    .ifBlank { paymentsList.firstOrNull()?.customerName.orEmpty() }
                var custPhone = invoices.firstOrNull()?.customerPhone.orEmpty()
                var creditLimit = BigDecimal.ZERO
                customerRepository?.let { repo ->
                    when (val custRes = repo.getCustomerById(customerId)) {
                        is RepositoryResult.Success -> {
                            if (custName.isBlank()) custName = custRes.data.name
                            if (custPhone.isBlank()) custPhone = custRes.data.phone.orEmpty()
                            creditLimit = custRes.data.creditLimit
                        }
                        else -> Unit
                    }
                }

                _uiState.update {
                    it.copy(
                        customerName = custName.ifBlank { "Pelanggan" },
                        customerPhone = custPhone,
                        creditLimit = creditLimit,
                        receivables = invoices.distinctBy { inv -> inv.id },
                        payments = paymentsList.distinctBy { p -> p.id },
                        loading = false,
                        error = if (invoices.isEmpty()) invoiceError else null,
                        cachedAtMillis = System.currentTimeMillis(),
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            }
        }
    }

    fun selectSegment(segment: PiutangDetailSegment) {
        _uiState.update { it.copy(activeSegment = segment) }
    }

    fun openNoteDetail(receivable: Receivable) {
        _uiState.update { it.copy(selectedNote = receivable) }
    }

    fun closeNoteDetail() {
        _uiState.update { it.copy(selectedNote = null) }
    }

    fun openWhatsApp() {
        _uiState.update { it.copy(whatsAppOpen = true) }
    }

    fun closeWhatsApp() {
        _uiState.update { it.copy(whatsAppOpen = false) }
    }

    fun openPaymentDetail(payment: ReceivablePaymentHistory) {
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
                when (val result = receivableRepository.getReceivablePaymentDetail(payment.id)) {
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
                when (val result = receivableRepository.getReceivablePaymentDetail(paymentId)) {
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

    fun openCancelDialog(payment: ReceivablePaymentHistory) {
        if (!capabilities.canManageReceivables || payment.isReversed) return
        _uiState.update { it.copy(cancelTarget = payment, cancelError = null, cancelBlockers = emptyList()) }
    }

    fun dismissCancelDialog() {
        reverseTracker.onDialogDismissed()
        _uiState.update { it.copy(cancelTarget = null, cancelError = null, cancelBlockers = emptyList()) }
    }

    fun confirmCancelPayment(reasonRaw: String) {
        val target = _uiState.value.cancelTarget ?: return
        if (!capabilities.canManageReceivables || _uiState.value.isCancelling) return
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
                    val result = receivableRepository.reverseReceivablePayment(
                        ReverseReceivablePaymentCommand(target.id, reason, key)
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
                            "RECEIVABLE_PAYMENT_PART_OF_BATCH" -> {
                                val batchInfo = V1ReceivableRepository.parsePaymentPartOfBatch(result.details)
                                if (batchInfo != null) {
                                    _uiState.update { it.copy(isCancelling = false, cancelTarget = null, cancelError = null, cancelBlockers = emptyList()) }
                                    openPaymentDetailById(
                                        batchInfo.batchId,
                                        "Pembayaran ini bagian dari pembayaran gabungan ${batchInfo.paymentNumber}. Membuka pembayaran induknya.",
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
                            "RECEIVABLE_PAYMENT_NOT_LATEST", "PAYMENT_NOT_LATEST" -> {
                                val blockers = V1ReceivableRepository.parseBatchReversalBlockers(result.details)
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
            customerId: String,
            receivableRepository: ReceivableRepository,
            customerRepository: CustomerRepository?,
            offlineStatusRepository: OfflineStatusRepository?,
            capabilities: PiutangCapabilities,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                PiutangDetailViewModel(
                    customerId = customerId,
                    receivableRepository = receivableRepository,
                    customerRepository = customerRepository,
                    offlineStatusRepository = offlineStatusRepository,
                    capabilities = capabilities,
                ) as T
        }
    }
}
