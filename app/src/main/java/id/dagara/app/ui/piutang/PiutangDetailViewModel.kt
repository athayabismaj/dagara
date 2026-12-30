package id.dagara.app.ui.piutang

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.local.database.PendingSubmissionStore
import id.dagara.app.data.model.PaymentPartOfBatchInfo
import id.dagara.app.data.model.Receivable
import id.dagara.app.data.model.ReceivablePaymentHistory
import id.dagara.app.data.payments.receivableCancelSubmitter
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.CustomerRepository
import id.dagara.app.data.repository.ReceivableRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.getAllPaymentsOf
import id.dagara.app.data.repository.getAllReceivables
import id.dagara.app.data.repository.getIdsReturnedOutsideDrawer
import id.dagara.app.data.repository.loadFailureText
import id.dagara.app.data.sync.OfflineStatusRepository
import id.dagara.app.ui.components.notifications.Notif
import id.dagara.app.ui.keuangan.shared.CANNOT_OPEN_NOW
import id.dagara.app.ui.keuangan.shared.CANNOT_OPEN_OFFLINE
import id.dagara.app.ui.keuangan.shared.CancelledPayment
import id.dagara.app.ui.keuangan.shared.TagihanDetailSegment
import id.dagara.app.ui.keuangan.shared.openingBatchNotif
import id.dagara.app.ui.piutang.batal.CashSource
import id.dagara.app.ui.piutang.batal.InstallmentCancelController
import id.dagara.app.ui.piutang.batal.InstallmentCancelState
import id.dagara.app.ui.piutang.batal.isCash
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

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
    /** Pemuatan terakhir gagal, jadi yang tampil adalah data [cachedAtMillis]. */
    val isStale: Boolean = false,
    val today: LocalDate = LocalDate.now(),
    val capabilities: PiutangCapabilities = PiutangCapabilities(),

    // Lembar
    val selectedNote: Receivable? = null,
    val selectedPayment: ReceivablePaymentHistory? = null,
    val detailLoading: Boolean = false,
    val cancel: InstallmentCancelState? = null,
    /** Pembayaran batal yang uangnya dikembalikan bukan dari laci. */
    val outsideDrawerIds: Set<String> = emptySet(),
    val whatsAppOpen: Boolean = false,
    /** Pop up notif yang belum dikirim. */
    val notice: Notif? = null,
    /** Akibat pembatalan pada kas, menetap sampai ditutup. */
    val cashNote: String? = null,
    /** Sebagian data masih yang lama karena muat ulang gagal. */
    val staleData: Boolean = false,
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
    private val todayProvider: () -> LocalDate,
    private val keyGenerator: () -> String = { UUID.randomUUID().toString() },
    private val pendingSubmissionStore: PendingSubmissionStore? = null,
    private val cashReconciliationRepository: CashReconciliationRepository? = null,
    startsAtPayments: Boolean = false,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        PiutangDetailUiState(
            customerId = customerId,
            today = todayProvider(),
            capabilities = capabilities,
            isOnline = offlineStatusRepository?.isOnline() ?: true,
            activeSegment = if (startsAtPayments && capabilities.canViewPaymentsTab) PiutangDetailSegment.PEMBAYARAN else PiutangDetailSegment.NOTA,
        )
    )
    val uiState: StateFlow<PiutangDetailUiState> = _uiState.asStateFlow()

    private val cancelController = InstallmentCancelController(
        scope = viewModelScope,
        submitter = receivableCancelSubmitter(receivableRepository, pendingSubmissionStore, keyGenerator),
        shifts = cashReconciliationRepository,
        onChange = { cancel -> _uiState.update { it.copy(cancel = cancel) } },
        onCancelled = ::onPaymentCancelled,
        onOpenBatch = ::openBatchOf,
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
            _uiState.update { it.copy(loading = true, error = null, today = todayProvider()) }
            try {
                val notesResult = receivableRepository.getAllReceivables(customerId)
                val paymentsResult = if (capabilities.canViewPaymentsTab) receivableRepository.getAllPaymentsOf(customerId) else null
                val previous = _uiState.value
                val invoices = (notesResult as? RepositoryResult.Success)?.data?.rows ?: previous.receivables
                val paymentsList = (paymentsResult as? RepositoryResult.Success)?.data?.rows ?: previous.payments
                val failure = notesResult.loadFailureText() ?: paymentsResult?.loadFailureText()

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
                        receivables = invoices,
                        payments = paymentsList,
                        loading = false,
                        isStale = failure != null && invoices.isNotEmpty(),
                        error = notesResult.loadFailureText().takeIf { invoices.isEmpty() },
                        staleData = failure != null && invoices.isNotEmpty(),
                        cachedAtMillis = if (failure == null) System.currentTimeMillis() else it.cachedAtMillis,
                    )
                }
                if (capabilities.canManageReceivables && paymentsList.any { it.isReversed && it.isCash }) {
                    val outside = receivableRepository.getIdsReturnedOutsideDrawer(customerId, dateFrom = null)
                    if (outside is RepositoryResult.Success) _uiState.update { it.copy(outsideDrawerIds = outside.data) }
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
                cancel = null,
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
                when (val result = receivableRepository.getReceivablePaymentDetail(paymentId)) {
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
        _uiState.update { it.copy(selectedPayment = null, detailLoading = false) }
    }

    fun openCancelDialog(payment: ReceivablePaymentHistory) {
        if (capabilities.canManageReceivables && !payment.isReversed) cancelController.open(payment)
    }

    fun dismissCancelDialog() = cancelController.close()

    fun chooseCashSource(source: CashSource) = cancelController.choose(source)

    fun reloadCashSources() = cancelController.reloadShifts()

    fun confirmCancelPayment(reason: String) = cancelController.confirm(reason)

    fun checkCancelAgain() = cancelController.checkAgain()

    private fun onPaymentCancelled(outcome: CancelledPayment) {
        _uiState.update { it.copy(selectedPayment = null, notice = outcome.notif, cashNote = outcome.cashNote) }
        load()
    }

    private fun openBatchOf(batch: PaymentPartOfBatchInfo) = openPaymentDetailById(
        paymentId = batch.batchId,
        opening = openingBatchNotif(batch.paymentNumber),
    )

    fun notify(notif: Notif) {
        _uiState.update { it.copy(notice = notif) }
    }

    fun dismissFeedback() {
        _uiState.update { it.copy(notice = null) }
    }

    fun dismissCashNote() {
        _uiState.update { it.copy(cashNote = null) }
    }

    fun dismissStaleData() {
        _uiState.update { it.copy(staleData = false) }
    }

    companion object {

        fun factory(
            customerId: String,
            startsAtPayments: Boolean,
            receivableRepository: ReceivableRepository,
            customerRepository: CustomerRepository?,
            offlineStatusRepository: OfflineStatusRepository?,
            capabilities: PiutangCapabilities,
            pendingSubmissionStore: PendingSubmissionStore?,
            cashReconciliationRepository: CashReconciliationRepository?,
            today: () -> LocalDate,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                PiutangDetailViewModel(
                    customerId = customerId,
                    startsAtPayments = startsAtPayments,
                    receivableRepository = receivableRepository,
                    customerRepository = customerRepository,
                    offlineStatusRepository = offlineStatusRepository,
                    capabilities = capabilities,
                    pendingSubmissionStore = pendingSubmissionStore,
                    cashReconciliationRepository = cashReconciliationRepository,
                    todayProvider = today,
                ) as T
        }
    }
}
