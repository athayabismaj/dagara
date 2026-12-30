package id.dagara.app.ui.piutang

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.local.database.PendingSubmissionStore
import id.dagara.app.data.model.PaymentPartOfBatchInfo
import id.dagara.app.data.model.ReceivablePaymentHistory
import id.dagara.app.data.payments.DebtPaymentType
import id.dagara.app.data.payments.receivableCancelSubmitter
import id.dagara.app.data.payments.uncertainDebtPayments
import id.dagara.app.data.payments.uncertainInstallmentCancellations
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.ReceivableRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.UserRepository
import id.dagara.app.data.repository.findCustomersWithUnpaidNote
import id.dagara.app.data.repository.getAllCustomerSummaries
import id.dagara.app.data.repository.getAllReceivables
import id.dagara.app.data.repository.getAllUsers
import id.dagara.app.data.repository.getIdsReturnedOutsideDrawer
import id.dagara.app.data.repository.v1.ReportsRepository
import id.dagara.app.ui.components.notifications.Notif
import id.dagara.app.ui.keuangan.shared.CANNOT_OPEN_NOW
import id.dagara.app.ui.keuangan.shared.CANNOT_OPEN_OFFLINE
import id.dagara.app.ui.keuangan.shared.CancelledPayment
import id.dagara.app.ui.keuangan.shared.KeuanganPeriodPreset
import id.dagara.app.ui.keuangan.shared.UncertainPaymentNotice
import id.dagara.app.ui.keuangan.shared.openingBatchNotif
import id.dagara.app.ui.keuangan.shared.resolvePeriodRange
import id.dagara.app.ui.keuangan.shared.withName
import id.dagara.app.ui.piutang.batal.CashSource
import id.dagara.app.ui.piutang.batal.InstallmentCancelController
import id.dagara.app.ui.piutang.batal.isCash
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.UUID

/**
 * ViewModel halaman Piutang pelanggan bertab Tagihan | Pembayaran.
 *
 * - Umur tagihan (`GET /reports/receivables/aging`) dimuat untuk pemilik maupun kasir (`RECEIVABLES_VIEW`).
 * - Tab Pembayaran hanya dimuat bila `capabilities.canViewPaymentsTab`.
 * - Daftar penerima dari `UserRepository` hanya dipanggil bila `capabilities.canLoadMembers`.
 * - Pembatalan pembayaran dijaga `capabilities.canManageReceivables` dan dikerjakan [InstallmentCancelController].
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
    /** Shift yang terbuka, untuk memilih dari laci mana uang dikembalikan. Hanya dipakai pemilik. */
    private val cashReconciliationRepository: CashReconciliationRepository? = null,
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

    private val cancelController = InstallmentCancelController(
        scope = viewModelScope,
        submitter = receivableCancelSubmitter(receivableRepository, pendingSubmissionStore, keyGenerator),
        shifts = cashReconciliationRepository,
        onChange = { cancel -> _uiState.update { it.copy(cancel = cancel) } },
        onCancelled = ::onPaymentCancelled,
        onOpenBatch = ::openBatchOf,
    )

    private var tagihanJob: Job? = null
    private var agingJob: Job? = null
    private var uncertainJob: Job? = null
    private var noteSearchJob: Job? = null
    private var paymentsJob: Job? = null
    private var receiversJob: Job? = null

    private var tagihanLoaded = false
    private var paymentsLoaded = false
    private var receiversLoaded = false

    private var tagihanGen = 0L
    private var agingGen = 0L
    private var paymentsGen = 0L
    private var receiversGen = 0L
    private var uncertainGen = 0L

    init {
        PiutangTabMemory.lastTab = effectiveInitialTab
        when (effectiveInitialTab) {
            PiutangTab.TAGIHAN -> {
                loadCustomers()
                loadUncertainPayments()
                loadAging()
            }
            PiutangTab.PEMBAYARAN -> {
                loadUncertainPayments()
                if (capabilities.canViewPaymentsTab) {
                    loadPayments()
                    if (capabilities.canLoadMembers) {
                        loadReceivers()
                    }
                }
            }
        }
    }

    fun selectTab(tab: PiutangTab) {
        if (tab == PiutangTab.PEMBAYARAN && !capabilities.canViewPaymentsTab) return
        PiutangTabMemory.lastTab = tab
        _uiState.update { it.copy(activeTab = tab) }
        when (tab) {
            PiutangTab.TAGIHAN -> {
                if (!tagihanLoaded && tagihanJob?.isActive != true) {
                    loadCustomers()
                }
                if (reportsRepository != null && !_uiState.value.agingLoaded && agingJob?.isActive != true) {
                    loadAging()
                }
            }
            PiutangTab.PEMBAYARAN -> {
                if (!paymentsLoaded && paymentsJob?.isActive != true) {
                    loadPayments()
                }
                if (capabilities.canLoadMembers && !receiversLoaded && receiversJob?.isActive != true) {
                    loadReceivers()
                }
            }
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
        _uiState.update { it.copy(today = todayProvider()) }
        when (_uiState.value.activeTab) {
            PiutangTab.TAGIHAN -> {
                invalidatePayments()
                loadCustomers()
                loadUncertainPayments()
                loadAging()
            }
            PiutangTab.PEMBAYARAN -> {
                invalidateTagihan()
                loadUncertainPayments()
                if (capabilities.canViewPaymentsTab) {
                    loadPayments()
                    if (capabilities.canLoadMembers && !receiversLoaded && receiversJob?.isActive != true) {
                        loadReceivers()
                    }
                }
            }
        }
    }

    /** Kembali dari layar lain (misalnya setelah membayar): tab aktif & catatan belum pasti ikut segar. */
    fun refreshOnResume() {
        refresh()
    }

    private fun invalidateTagihan() {
        tagihanJob?.cancel()
        ++tagihanGen
        tagihanLoaded = false
        agingJob?.cancel()
        ++agingGen
        _uiState.update { it.copy(tagihanLoading = false, agingLoading = false, agingLoaded = false) }
    }

    private fun invalidatePayments() {
        paymentsJob?.cancel()
        ++paymentsGen
        paymentsLoaded = false
        _uiState.update { it.copy(paymentsLoading = false) }
    }

    /** Pembayaran yang belum pasti di HP ini. Namanya dari daftar; yang sudah lunas tidak ada di daftar, jadi ditanyakan ke server. */
    private fun loadUncertainPayments() {
        val store = pendingSubmissionStore ?: return
        uncertainJob?.cancel()
        val gen = ++uncertainGen
        uncertainJob = viewModelScope.launch {
            val known = _uiState.value.uncertainPayments.associate { it.payment.payment.partyId to it.partyName }
            val payments = store.uncertainDebtPayments(DebtPaymentType.RECEIVABLE)
            if (gen != uncertainGen) return@launch
            _uiState.update { state ->
                state.copy(uncertainPayments = payments.map { UncertainPaymentNotice(it, known[it.payment.partyId]) })
            }
            if (capabilities.canManageReceivables) {
                val cancellations = store.uncertainInstallmentCancellations(DebtPaymentType.RECEIVABLE)
                if (gen != uncertainGen) return@launch
                _uiState.update { it.copy(uncertainCancellations = cancellations) }
            }
            if (payments.isEmpty()) return@launch
            tagihanJob?.join()
            if (gen != uncertainGen) return@launch
            for (notice in _uiState.value.uncertainPayments.filter { it.partyName == null }) {
                val partyId = notice.payment.payment.partyId
                val name = _uiState.value.customers.firstOrNull { it.customerId == partyId }?.customerName
                    ?: (receivableRepository.getReceivables(page = 1, limit = 1, customerId = partyId) as? RepositoryResult.Success)
                        ?.data?.data?.firstOrNull()?.customerName
                if (gen != uncertainGen) return@launch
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
                        it.copy(
                            selectedPayment = result.data,
                            detailLoading = false,
                        )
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

    /** Dari pemberitahuan di daftar. Pembayarannya dibaca dulu supaya lembarnya menampilkan data server. */
    fun openUncertainCancellation(paymentId: String) {
        viewModelScope.launch {
            when (val result = receivableRepository.getReceivablePaymentDetail(paymentId)) {
                is RepositoryResult.Success -> cancelController.open(result.data)
                else -> notify(CANNOT_OPEN_OFFLINE)
            }
        }
    }

    fun dismissCancelDialog() {
        cancelController.close()
        loadUncertainPayments()
    }

    fun chooseCashSource(source: CashSource) = cancelController.choose(source)

    fun reloadCashSources() = cancelController.reloadShifts()

    fun confirmCancelPayment(reason: String) = cancelController.confirm(reason)

    fun checkCancelAgain() = cancelController.checkAgain()

    private fun onPaymentCancelled(outcome: CancelledPayment) {
        _uiState.update { it.copy(selectedPayment = null, notice = outcome.notif, cashNote = outcome.cashNote) }
        refresh()
    }

    private fun openBatchOf(batch: PaymentPartOfBatchInfo) = openPaymentDetailById(
        paymentId = batch.batchId,
        opening = openingBatchNotif(batch.paymentNumber),
    )

    fun openQuickBill() {
        // Lembarnya sendiri yang meminta rincian pelanggan yang tampil. Rincian lama dibuang karena bisa sudah dicicil.
        _uiState.update { it.copy(quickBillOpen = true, quickBillInvoicesByCustomer = emptyMap(), quickBillFailedCustomerId = null) }
        if (!tagihanLoaded && tagihanJob?.isActive != true) {
            loadCustomers()
        }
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

    fun notify(notif: Notif) {
        _uiState.update { it.copy(notice = notif) }
    }

    fun dismissFeedback() {
        _uiState.update { it.copy(notice = null) }
    }

    fun dismissCashNote() {
        _uiState.update { it.copy(cashNote = null) }
    }

    private fun loadCustomers() {
        tagihanJob?.cancel()
        val gen = ++tagihanGen
        tagihanLoaded = false
        tagihanJob = viewModelScope.launch {
            _uiState.update { it.copy(tagihanLoading = true, tagihanError = null, today = todayProvider()) }
            try {
                val result = receivableRepository.getAllCustomerSummaries()
                if (gen != tagihanGen) return@launch
                when (result) {
                    is RepositoryResult.Success -> {
                        tagihanLoaded = true
                        _uiState.update {
                            it.copy(
                                customers = result.data.rows,
                                customerCount = result.data.total,
                                customersLoadedAt = System.currentTimeMillis(),
                                tagihanLoading = false,
                                tagihanError = null,
                            )
                        }
                    }
                    is RepositoryResult.Error -> _uiState.update {
                        it.copy(tagihanLoading = false, tagihanError = result.message)
                    }
                    is RepositoryResult.Exception -> _uiState.update {
                        it.copy(tagihanLoading = false, tagihanError = "Belum berhasil dimuat. Coba lagi.")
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
        val gen = ++agingGen
        agingJob = viewModelScope.launch {
            _uiState.update { it.copy(agingLoading = true, agingError = null, agingLoaded = false, serverTotal = null) }
            try {
                val result = repo.getReceivablesAgingReport()
                if (gen != agingGen) return@launch
                when (result) {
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
                        it.copy(agingLoading = false, agingError = "Umur tagihan belum bisa dimuat.", agingLoaded = false)
                    }
                    is RepositoryResult.Exception -> _uiState.update {
                        it.copy(agingLoading = false, agingError = "Umur tagihan belum bisa dimuat.", agingLoaded = false)
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            }
        }
    }

    private fun loadPayments() {
        paymentsJob?.cancel()
        val gen = ++paymentsGen
        paymentsLoaded = false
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
                    val result = receivableRepository.getReceivablePaymentsFiltered(
                        page = page,
                        limit = PAGE_LIMIT,
                        entryType = "PAYMENT",
                        dateFrom = start?.toString(),
                        dateTo = end?.toString(),
                    )
                    if (gen != paymentsGen) return@launch
                    when (result) {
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
                                it.copy(paymentsLoading = false, paymentsError = "Belum berhasil dimuat. Coba lagi.")
                            }
                            return@launch
                        }
                    }
                }
                val distinct = collected.distinctBy { it.id }
                val fullyLoaded = distinct.size.toLong() >= total || (page - 1) >= totalPages
                paymentsLoaded = true
                _uiState.update {
                    it.copy(
                        allPeriodPayments = distinct,
                        paymentsTotalFromServer = total,
                        paymentsFullyLoaded = fullyLoaded,
                        paymentsLoading = false,
                        paymentsError = null,
                    )
                }
                loadOutsideDrawerIds(distinct, start, gen)
            } catch (cancelled: CancellationException) {
                throw cancelled
            }
        }
    }

    private suspend fun loadOutsideDrawerIds(payments: List<ReceivablePaymentHistory>, start: LocalDate?, gen: Long) {
        if (!capabilities.canManageReceivables || payments.none { it.isReversed && it.isCash }) return
        val result = receivableRepository.getIdsReturnedOutsideDrawer(customerId = null, dateFrom = start?.toString())
        if (gen != paymentsGen) return
        if (result is RepositoryResult.Success) _uiState.update { it.copy(outsideDrawerIds = result.data) }
    }

    private fun loadReceivers() {
        val repo = userRepository ?: return
        receiversJob?.cancel()
        val gen = ++receiversGen
        receiversLoaded = false
        receiversJob = viewModelScope.launch {
            try {
                val result = repo.getAllUsers()
                if (gen != receiversGen) return@launch
                when (result) {
                    is RepositoryResult.Success -> {
                        receiversLoaded = true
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
            cashReconciliationRepository: CashReconciliationRepository?,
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
                    cashReconciliationRepository = cashReconciliationRepository,
                    todayProvider = today,
                ) as T
        }
    }
}
