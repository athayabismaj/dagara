package id.dagara.app.ui.piutang

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.local.database.PendingSubmissionStore
import id.dagara.app.data.model.ReceivablePaymentHistory
import id.dagara.app.data.model.ReverseReceivablePaymentCommand
import id.dagara.app.data.payments.DebtPaymentType
import id.dagara.app.data.payments.uncertainDebtPayments
import id.dagara.app.data.repository.ReceivableRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.UserRepository
import id.dagara.app.data.repository.findCustomersWithUnpaidNote
import id.dagara.app.data.repository.getAllCustomerSummaries
import id.dagara.app.data.repository.getAllReceivables
import id.dagara.app.data.repository.getAllUsers
import id.dagara.app.data.repository.v1.ReportsRepository
import id.dagara.app.data.repository.v1.V1ReceivableRepository
import id.dagara.app.ui.common.SubmissionIdempotencyTracker
import id.dagara.app.ui.keuangan.shared.KeuanganPeriodPreset
import id.dagara.app.ui.keuangan.shared.UncertainPaymentNotice
import id.dagara.app.ui.keuangan.shared.resolvePeriodRange
import id.dagara.app.ui.keuangan.shared.withName
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * ViewModel halaman Piutang pelanggan bertab Tagihan | Pembayaran.
 *
 * - Umur tagihan (`GET /reports/receivables/aging`) dimuat untuk pemilik maupun kasir (`RECEIVABLES_VIEW`).
 * - Tab Pembayaran hanya dimuat bila `capabilities.canViewPaymentsTab`.
 * - Daftar penerima dari `UserRepository` hanya dipanggil bila `capabilities.canLoadMembers`.
 * - Pembatalan pembayaran dijaga `capabilities.canManageReceivables`, menangani `RECEIVABLE_PAYMENT_NOT_LATEST`
 *   (tampilkan nota penghalang dari `details.blockingItems`) dan `RECEIVABLE_PAYMENT_PART_OF_BATCH`
 *   (buka pembayaran induknya).
 */
class PiutangViewModel(
    private val receivableRepository: ReceivableRepository,
    private val reportsRepository: ReportsRepository?,
    private val userRepository: UserRepository? = null,
    private val capabilities: PiutangCapabilities = PiutangCapabilities(),
    initialTab: PiutangTab? = null,
    private val todayProvider: () -> LocalDate,
    private val keyGenerator: () -> String = { UUID.randomUUID().toString() },
    private val pendingSubmissionStore: PendingSubmissionStore? = null,
) : ViewModel() {

    private val effectiveInitialTab: PiutangTab = when {
        !capabilities.canViewPaymentsTab -> PiutangTab.TAGIHAN
        initialTab != null -> initialTab
        else -> PiutangTabMemory.lastTab
    }

    private val _uiState = MutableStateFlow(
        PiutangUiState(
            activeTab = effectiveInitialTab,
            capabilities = capabilities,
            today = todayProvider(),
            paymentFilter = PiutangPaymentFilterState(
                startDate = todayProvider().withDayOfMonth(1),
                endDate = todayProvider(),
            ),
        )
    )
    val uiState: StateFlow<PiutangUiState> = _uiState.asStateFlow()

    private val reverseIdempotencyTracker = SubmissionIdempotencyTracker<String>(
        prefix = "rcv-rev",
        keyGenerator = keyGenerator,
    )

    private var tagihanJob: Job? = null
    private var agingJob: Job? = null
    private var uncertainJob: Job? = null
    private var noteSearchJob: Job? = null
    private var paymentsJob: Job? = null

    init {
        PiutangTabMemory.lastTab = effectiveInitialTab
        loadCustomers()
        loadUncertainPayments()
        loadAging()
        if (capabilities.canViewPaymentsTab) {
            loadPayments()
            if (capabilities.canLoadMembers) {
                loadReceivers()
            }
        }
    }

    fun selectTab(tab: PiutangTab) {
        if (tab == PiutangTab.PEMBAYARAN && !capabilities.canViewPaymentsTab) return
        PiutangTabMemory.lastTab = tab
        _uiState.update { it.copy(activeTab = tab) }
        if (tab == PiutangTab.PEMBAYARAN && _uiState.value.allPeriodPayments.isEmpty() && !_uiState.value.paymentsLoading) {
            loadPayments()
        }
    }

    fun openSearch() {
        _uiState.update { it.copy(searchOpen = true) }
    }

    fun closeSearch() {
        updateQuery("")
        _uiState.update { it.copy(searchOpen = false) }
    }

    fun updateQuery(query: String) {
        _uiState.update { it.copy(query = query) }
        searchByNoteNumber(query.trim())
    }

    /** Nomor nota tidak ada di ringkasan pelanggan, jadi dicari server. Bila gagal, hasil nama, kode, dan telepon tetap tampil. */
    private fun searchByNoteNumber(query: String) {
        noteSearchJob?.cancel()
        if (query.length < MIN_NOTE_SEARCH_LENGTH) return
        noteSearchJob = viewModelScope.launch {
            delay(NOTE_SEARCH_DELAY_MS)
            val result = receivableRepository.findCustomersWithUnpaidNote(query)
            if (result is RepositoryResult.Success) {
                _uiState.update { it.copy(noteMatches = PiutangNoteMatches(query, result.data)) }
            }
        }
    }

    fun refresh() {
        loadCustomers()
        loadUncertainPayments()
        loadAging()
        if (capabilities.canViewPaymentsTab) {
            loadPayments()
        }
    }

    /** Kembali dari layar lain (misalnya setelah membayar): angka piutang ikut segar. */
    fun refreshOnResume() {
        if (listOf(tagihanJob, agingJob, paymentsJob).any { it?.isActive == true }) return loadUncertainPayments()
        refresh()
    }

    /** Pembayaran yang belum pasti di HP ini. Namanya dari daftar; yang sudah lunas tidak ada di daftar, jadi ditanyakan ke server. */
    private fun loadUncertainPayments() {
        val store = pendingSubmissionStore ?: return
        uncertainJob?.cancel()
        uncertainJob = viewModelScope.launch {
            val known = _uiState.value.uncertainPayments.associate { it.payment.payment.partyId to it.partyName }
            val payments = store.uncertainDebtPayments(DebtPaymentType.RECEIVABLE)
            _uiState.update { state ->
                state.copy(uncertainPayments = payments.map { UncertainPaymentNotice(it, known[it.payment.partyId]) })
            }
            if (payments.isEmpty()) return@launch
            tagihanJob?.join()
            for (notice in _uiState.value.uncertainPayments.filter { it.partyName == null }) {
                val partyId = notice.payment.payment.partyId
                val name = _uiState.value.customers.firstOrNull { it.customerId == partyId }?.customerName
                    ?: (receivableRepository.getReceivables(page = 1, limit = 1, customerId = partyId) as? RepositoryResult.Success)
                        ?.data?.data?.firstOrNull()?.customerName
                if (!name.isNullOrBlank()) _uiState.update { it.copy(uncertainPayments = it.uncertainPayments.withName(partyId, name)) }
            }
        }
    }

    fun retryAging() {
        loadAging()
    }

    fun applyTagihanFilter(filter: PiutangTagihanFilterState) {
        _uiState.update { it.copy(tagihanFilter = filter) }
    }

    fun resetTagihanFilter() {
        _uiState.update { it.copy(tagihanFilter = PiutangTagihanFilterState()) }
    }

    fun removeTagihanChip(key: String) {
        val current = _uiState.value.tagihanFilter
        val next = when (key) {
            "status" -> current.copy(status = PiutangStatusFilter.SEMUA)
            "due" -> current.copy(due = PiutangDueFilter.SEMUA)
            else -> current
        }
        _uiState.update { it.copy(tagihanFilter = next) }
    }

    fun applyPaymentFilter(filter: PiutangPaymentFilterState) {
        val old = _uiState.value.paymentFilter
        val periodChanged = old.period != filter.period ||
            old.startDate != filter.startDate ||
            old.endDate != filter.endDate
        _uiState.update { it.copy(paymentFilter = filter) }
        if (periodChanged && capabilities.canViewPaymentsTab) {
            loadPayments()
        }
    }

    fun resetPaymentFilter() {
        val today = todayProvider()
        applyPaymentFilter(
            PiutangPaymentFilterState(
                period = KeuanganPeriodPreset.BULAN_INI,
                startDate = today.withDayOfMonth(1),
                endDate = today,
            )
        )
    }

    fun showAllPaymentDates() {
        applyPaymentFilter(_uiState.value.paymentFilter.copy(period = KeuanganPeriodPreset.SEMUA))
    }

    fun removePaymentChip(key: String) {
        val f = _uiState.value.paymentFilter
        val today = todayProvider()
        val next = when (key) {
            "period" -> f.copy(
                period = KeuanganPeriodPreset.BULAN_INI,
                startDate = today.withDayOfMonth(1),
                endDate = today,
            )
            "method" -> f.copy(method = PiutangPaymentMethodFilter.SEMUA)
            "status" -> f.copy(status = PiutangPaymentStatusFilter.SEMUA)
            "receiver" -> f.copy(receiverUserId = null, receiverName = null)
            else -> f
        }
        applyPaymentFilter(next)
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
                        it.copy(
                            selectedPayment = result.data,
                            detailLoading = false,
                        )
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
        reverseIdempotencyTracker.onDialogDismissed()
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
        _uiState.update {
            it.copy(
                cancelTarget = payment,
                cancelError = null,
                cancelBlockers = emptyList(),
            )
        }
    }

    fun dismissCancelDialog() {
        reverseIdempotencyTracker.onDialogDismissed()
        _uiState.update {
            it.copy(
                cancelTarget = null,
                cancelError = null,
                cancelBlockers = emptyList(),
            )
        }
    }

    fun confirmCancelPayment(reasonRaw: String) {
        val target = _uiState.value.cancelTarget ?: return
        if (!capabilities.canManageReceivables || _uiState.value.isCancelling) return
        val reason = reasonRaw.trim()
        if (reason.length < 5) {
            _uiState.update {
                it.copy(cancelError = "Alasan pembatalan minimal 5 karakter.", cancelBlockers = emptyList())
            }
            return
        }
        val intentKey = "${target.id}|$reason"
        val idempotencyKey = reverseIdempotencyTracker.resolveKey(intentKey)

        viewModelScope.launch {
            _uiState.update { it.copy(isCancelling = true, cancelError = null, cancelBlockers = emptyList()) }
            try {
                when (
                    val result = receivableRepository.reverseReceivablePayment(
                        ReverseReceivablePaymentCommand(
                            paymentId = target.id,
                            reason = reason,
                            idempotencyKey = idempotencyKey,
                        )
                    )
                ) {
                    is RepositoryResult.Success -> {
                        reverseIdempotencyTracker.onSuccess()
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
                        refresh()
                    }
                    is RepositoryResult.Error -> {
                        reverseIdempotencyTracker.onError(result.code, result.message)
                        when (result.code) {
                            "RECEIVABLE_PAYMENT_PART_OF_BATCH" -> {
                                val batchInfo = V1ReceivableRepository.parsePaymentPartOfBatch(result.details)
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
                                it.copy(
                                    isCancelling = false,
                                    cancelError = result.message,
                                    cancelBlockers = emptyList(),
                                )
                            }
                        }
                    }
                    is RepositoryResult.Exception -> {
                        reverseIdempotencyTracker.onException()
                        _uiState.update {
                            it.copy(
                                isCancelling = false,
                                cancelError = "Koneksi ke server gagal. Periksa jaringan lalu coba lagi.",
                                cancelBlockers = emptyList(),
                            )
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            }
        }
    }

    fun openQuickBill() {
        // Lembarnya sendiri yang meminta rincian pelanggan yang tampil. Rincian lama dibuang karena bisa sudah dicicil.
        _uiState.update { it.copy(quickBillOpen = true, quickBillInvoicesByCustomer = emptyMap(), quickBillFailedCustomerId = null) }
    }

    fun closeQuickBill() {
        _uiState.update { it.copy(quickBillOpen = false) }
    }

    fun loadQuickBillInvoices(customerId: String) {
        if (_uiState.value.quickBillInvoicesByCustomer.containsKey(customerId)) return
        viewModelScope.launch {
            _uiState.update { it.copy(quickBillLoadingCustomerId = customerId, quickBillFailedCustomerId = null) }
            try {
                val result = receivableRepository.getAllReceivables(customerId)
                _uiState.update { current ->
                    val stillLoading = current.quickBillLoadingCustomerId.takeUnless { it == customerId }
                    when (result) {
                        is RepositoryResult.Success -> current.copy(
                            quickBillInvoicesByCustomer = current.quickBillInvoicesByCustomer +
                                (customerId to sortReceivablesFifo(result.data.rows)),
                            quickBillLoadingCustomerId = stillLoading,
                        )
                        else -> current.copy(
                            quickBillLoadingCustomerId = stillLoading,
                            quickBillFailedCustomerId = customerId,
                        )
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

    private fun loadCustomers() {
        tagihanJob?.cancel()
        tagihanJob = viewModelScope.launch {
            _uiState.update { it.copy(tagihanLoading = true, tagihanError = null, today = todayProvider()) }
            try {
                when (val result = receivableRepository.getAllCustomerSummaries()) {
                    is RepositoryResult.Success -> _uiState.update {
                        it.copy(
                            customers = result.data.rows,
                            customerCount = result.data.total,
                            customersLoadedAt = System.currentTimeMillis(),
                            tagihanLoading = false,
                            tagihanError = null,
                        )
                    }
                    is RepositoryResult.Error -> _uiState.update {
                        it.copy(tagihanLoading = false, tagihanError = result.message)
                    }
                    is RepositoryResult.Exception -> _uiState.update {
                        it.copy(tagihanLoading = false, tagihanError = "Koneksi ke server gagal.")
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            }
        }
    }

    private fun loadAging() {
        val repo = reportsRepository ?: run {
            _uiState.update { it.copy(agingLoading = false) }
            return
        }
        agingJob?.cancel()
        agingJob = viewModelScope.launch {
            _uiState.update { it.copy(agingLoading = true, agingError = null, serverTotal = null) }
            try {
                when (val result = repo.getReceivablesAgingReport()) {
                    is RepositoryResult.Success -> _uiState.update {
                        it.copy(
                            agingBuckets = result.data.toAgingCardBuckets(),
                            serverTotal = result.data.totals.let { totals ->
                                PiutangServerTotal(totals.totalOutstanding, totals.documentCount)
                            },
                            agingLoading = false,
                            agingError = null,
                            agingLoaded = true,
                        )
                    }
                    is RepositoryResult.Error -> _uiState.update {
                        it.copy(agingLoading = false, agingError = "Umur tagihan belum bisa dimuat.")
                    }
                    is RepositoryResult.Exception -> _uiState.update {
                        it.copy(agingLoading = false, agingError = "Umur tagihan belum bisa dimuat.")
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            }
        }
    }

    private fun loadPayments() {
        paymentsJob?.cancel()
        val filter = _uiState.value.paymentFilter
        val (start, end) = resolvePeriodRange(filter.period, filter.startDate, filter.endDate, todayProvider())
        paymentsJob = viewModelScope.launch {
            _uiState.update { it.copy(paymentsLoading = true, paymentsError = null) }
            try {
                val collected = mutableListOf<ReceivablePaymentHistory>()
                var page = 1
                var totalPages = 1
                var total = 0L
                while (page <= totalPages && page <= MAX_AUTO_PAGES) {
                    when (
                        val result = receivableRepository.getReceivablePaymentsFiltered(
                            page = page,
                            limit = PAGE_LIMIT,
                            entryType = "PAYMENT",
                            dateFrom = start?.toString(),
                            dateTo = end?.toString(),
                        )
                    ) {
                        is RepositoryResult.Success -> {
                            collected.addAll(result.data.data)
                            total = result.data.total
                            totalPages = result.data.totalPages.coerceAtLeast(1)
                            if (result.data.data.isEmpty()) break
                            page++
                        }
                        is RepositoryResult.Error -> {
                            _uiState.update { it.copy(paymentsLoading = false, paymentsError = result.message) }
                            return@launch
                        }
                        is RepositoryResult.Exception -> {
                            _uiState.update {
                                it.copy(paymentsLoading = false, paymentsError = "Koneksi ke server gagal.")
                            }
                            return@launch
                        }
                    }
                }
                val distinct = collected.distinctBy { it.id }
                val fullyLoaded = distinct.size.toLong() >= total || (page - 1) >= totalPages
                _uiState.update {
                    it.copy(
                        allPeriodPayments = distinct,
                        paymentsTotalFromServer = total,
                        paymentsFullyLoaded = fullyLoaded,
                        paymentsLoading = false,
                        paymentsError = null,
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            }
        }
    }

    private fun loadReceivers() {
        val repo = userRepository ?: return
        viewModelScope.launch {
            try {
                when (val result = repo.getAllUsers()) {
                    is RepositoryResult.Success -> {
                        val list = result.data.rows
                            .map { user ->
                                PiutangReceiverOption(
                                    userId = user.userId.ifBlank { user.id },
                                    name = user.name,
                                    isActive = user.isActive,
                                )
                            }
                            .sortedBy { it.name.lowercase() }
                        _uiState.update { it.copy(receivers = list) }
                    }
                    else -> Unit
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            }
        }
    }

    companion object {
        internal const val PAGE_LIMIT = 100
        internal const val MAX_AUTO_PAGES = 10
        private const val MIN_NOTE_SEARCH_LENGTH = 3
        private const val NOTE_SEARCH_DELAY_MS = 300L

        fun factory(
            receivableRepository: ReceivableRepository,
            reportsRepository: ReportsRepository?,
            userRepository: UserRepository?,
            capabilities: PiutangCapabilities,
            initialTab: PiutangTab?,
            pendingSubmissionStore: PendingSubmissionStore?,
            today: () -> LocalDate,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                PiutangViewModel(
                    receivableRepository = receivableRepository,
                    reportsRepository = reportsRepository,
                    userRepository = userRepository,
                    capabilities = capabilities,
                    initialTab = initialTab,
                    pendingSubmissionStore = pendingSubmissionStore,
                    todayProvider = today,
                ) as T
        }
    }
}
