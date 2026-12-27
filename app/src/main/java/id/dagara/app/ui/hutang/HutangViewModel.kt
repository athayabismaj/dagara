package id.dagara.app.ui.hutang

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.local.database.PendingSubmissionStore
import id.dagara.app.data.model.SupplierPaymentEntry
import id.dagara.app.data.payments.DebtPaymentType
import id.dagara.app.data.payments.uncertainDebtPayments
import id.dagara.app.data.repository.PurchasingRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.UserRepository
import id.dagara.app.data.repository.getAllUsers
import id.dagara.app.data.repository.v1.ReportsRepository
import id.dagara.app.data.repository.v1.V1PurchasingRepository
import id.dagara.app.ui.common.SubmissionIdempotencyTracker
import id.dagara.app.ui.keuangan.shared.KeuanganPeriodPreset
import id.dagara.app.ui.keuangan.shared.TagihanPaymentMethodFilter
import id.dagara.app.ui.keuangan.shared.TagihanPaymentStatusFilter
import id.dagara.app.ui.keuangan.shared.TagihanPersonOption
import id.dagara.app.ui.keuangan.shared.TagihanSort
import id.dagara.app.ui.keuangan.shared.TagihanStatusFilter
import id.dagara.app.ui.keuangan.shared.TagihanDueFilter
import id.dagara.app.ui.keuangan.shared.UncertainPaymentNotice
import id.dagara.app.ui.keuangan.shared.formatBlockingItemsMessage
import id.dagara.app.ui.keuangan.shared.resolvePeriodRange
import id.dagara.app.ui.keuangan.shared.toAgingCardBuckets
import id.dagara.app.ui.keuangan.shared.withName
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * ViewModel halaman Hutang supplier bertab Tagihan | Pembayaran.
 *
 * - Umur tagihan: `GET /api/v1/reports/payables/aging` (`days61To90 + over90` digabung ke "Lebih 60 hari").
 * - Tab Pembayaran: `GET /api/v1/purchasing/supplier-payments` (mendukung `search` & `createdByUserId`).
 * - Batalkan pembayaran menangani `SUPPLIER_PAYMENT_NOT_LATEST` (`details.blockingItems`) dan
 *   `SUPPLIER_PAYMENT_PART_OF_BATCH` (membuka pembayaran induknya).
 */
class HutangViewModel(
    private val purchasingRepository: PurchasingRepository,
    private val reportsRepository: ReportsRepository?,
    private val userRepository: UserRepository? = null,
    private val capabilities: HutangCapabilities = HutangCapabilities(canManagePayables = true),
    initialTab: HutangTab? = null,
    private val todayProvider: () -> LocalDate = { LocalDate.now() },
    private val keyGenerator: () -> String = { UUID.randomUUID().toString() },
    private val pendingSubmissionStore: PendingSubmissionStore? = null,
) : ViewModel() {

    private val effectiveInitialTab: HutangTab = initialTab ?: HutangTabMemory.lastTab

    private val _uiState = MutableStateFlow(
        HutangUiState(
            activeTab = effectiveInitialTab,
            capabilities = capabilities,
            today = todayProvider(),
            paymentFilter = HutangPaymentFilterState(
                startDate = todayProvider().withDayOfMonth(1),
                endDate = todayProvider(),
            ),
        )
    )
    val uiState: StateFlow<HutangUiState> = _uiState.asStateFlow()

    private val reverseIdempotencyTracker = SubmissionIdempotencyTracker<String>(
        prefix = "sup-rev",
        keyGenerator = keyGenerator,
    )

    private var tagihanJob: Job? = null
    private var agingJob: Job? = null
    private var uncertainJob: Job? = null
    private var paymentsJob: Job? = null

    init {
        HutangTabMemory.lastTab = effectiveInitialTab
        if (capabilities.canManagePayables) {
            loadSuppliers()
            loadUncertainPayments()
            loadAging()
            loadPayments()
            if (capabilities.canLoadMembers) {
                loadActors()
            }
        }
    }

    fun selectTab(tab: HutangTab) {
        HutangTabMemory.lastTab = tab
        _uiState.update { it.copy(activeTab = tab) }
        if (tab == HutangTab.PEMBAYARAN && _uiState.value.allPeriodPayments.isEmpty() && !_uiState.value.paymentsLoading) {
            loadPayments()
        }
    }

    fun openSearch() {
        _uiState.update { it.copy(searchOpen = true) }
    }

    fun closeSearch() {
        val hadQuery = _uiState.value.query.isNotBlank()
        _uiState.update { it.copy(searchOpen = false, query = "") }
        if (hadQuery && _uiState.value.activeTab == HutangTab.PEMBAYARAN && !_uiState.value.paymentsFullyLoaded) {
            loadPayments()
        }
    }

    fun updateQuery(query: String) {
        _uiState.update { it.copy(query = query) }
        if (_uiState.value.activeTab == HutangTab.PEMBAYARAN && !_uiState.value.paymentsFullyLoaded) {
            loadPayments()
        }
    }

    fun refresh() {
        if (!capabilities.canManagePayables) return
        loadSuppliers()
        loadUncertainPayments()
        loadAging()
        loadPayments()
    }

    /** Kembali dari layar lain (misalnya setelah nota pembelian dibatalkan): angka hutang ikut segar. */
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
            val payments = store.uncertainDebtPayments(DebtPaymentType.SUPPLIER)
            _uiState.update { state ->
                state.copy(uncertainPayments = payments.map { UncertainPaymentNotice(it, known[it.payment.partyId]) })
            }
            if (payments.isEmpty()) return@launch
            tagihanJob?.join()
            for (notice in _uiState.value.uncertainPayments.filter { it.partyName == null }) {
                val partyId = notice.payment.payment.partyId
                val name = _uiState.value.suppliers.firstOrNull { it.supplierId == partyId }?.supplierName
                    ?: (purchasingRepository.getSupplierById(partyId) as? RepositoryResult.Success)?.data?.name
                if (!name.isNullOrBlank()) _uiState.update { it.copy(uncertainPayments = it.uncertainPayments.withName(partyId, name)) }
            }
        }
    }

    fun retryAging() {
        loadAging()
    }

    fun retryTagihan() {
        loadSuppliers()
    }

    fun applyTagihanFilter(filter: HutangTagihanFilterState) {
        _uiState.update { it.copy(tagihanFilter = filter) }
    }

    fun resetTagihanFilter() {
        _uiState.update { it.copy(tagihanFilter = HutangTagihanFilterState()) }
    }

    fun removeTagihanChip(key: String) {
        val current = _uiState.value.tagihanFilter
        val next = when (key) {
            "status" -> current.copy(status = TagihanStatusFilter.SEMUA)
            "due" -> current.copy(due = TagihanDueFilter.SEMUA)
            else -> current
        }
        _uiState.update { it.copy(tagihanFilter = next) }
    }

    fun applyPaymentFilter(filter: HutangPaymentFilterState) {
        val old = _uiState.value.paymentFilter
        val shouldReload = old.period != filter.period ||
            old.startDate != filter.startDate ||
            old.endDate != filter.endDate ||
            old.actorUserId != filter.actorUserId ||
            old.method != filter.method
        _uiState.update { it.copy(paymentFilter = filter) }
        if (shouldReload) {
            loadPayments()
        }
    }

    fun resetPaymentFilter() {
        val today = todayProvider()
        applyPaymentFilter(
            HutangPaymentFilterState(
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
            "method" -> f.copy(method = TagihanPaymentMethodFilter.SEMUA)
            "status" -> f.copy(status = TagihanPaymentStatusFilter.SEMUA)
            "actor" -> f.copy(actorUserId = null, actorName = null)
            else -> f
        }
        applyPaymentFilter(next)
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

    fun openCancelDialog(payment: SupplierPaymentEntry) {
        if (!capabilities.canManagePayables || payment.isReversed) return
        _uiState.update {
            it.copy(cancelTarget = payment, cancelError = null, cancelBlockers = emptyList())
        }
    }

    fun dismissCancelDialog() {
        reverseIdempotencyTracker.onDialogDismissed()
        _uiState.update { it.copy(cancelTarget = null, cancelError = null, cancelBlockers = emptyList()) }
    }

    fun confirmCancelPayment(reasonRaw: String) {
        val target = _uiState.value.cancelTarget ?: return
        if (!capabilities.canManagePayables || _uiState.value.isCancelling) return
        val reason = reasonRaw.trim()
        if (reason.length < 5) {
            _uiState.update {
                it.copy(cancelError = "Alasan pembatalan minimal 5 karakter.", cancelBlockers = emptyList())
            }
            return
        }
        val idempotencyKey = reverseIdempotencyTracker.resolveKey("${target.id}|$reason")
        viewModelScope.launch {
            _uiState.update { it.copy(isCancelling = true, cancelError = null, cancelBlockers = emptyList()) }
            try {
                when (
                    val result = purchasingRepository.reverseSupplierPayment(
                        paymentId = target.id,
                        reason = reason,
                        idempotencyKey = idempotencyKey,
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

    fun showFeedback(message: String) {
        _uiState.update { it.copy(feedbackMessage = message) }
    }

    fun dismissFeedback() {
        _uiState.update { it.copy(feedbackMessage = null) }
    }

    private fun loadSuppliers() {
        tagihanJob?.cancel()
        tagihanJob = viewModelScope.launch {
            _uiState.update { it.copy(tagihanLoading = true, tagihanError = null) }
            try {
                when (val result = purchasingRepository.getPayableSupplierSummaries()) {
                    is RepositoryResult.Success -> _uiState.update {
                        it.copy(suppliers = result.data, tagihanLoading = false, tagihanError = null)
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
            _uiState.update { it.copy(agingLoading = true, agingError = null) }
            try {
                when (val result = repo.getPayablesAgingReport()) {
                    is RepositoryResult.Success -> _uiState.update {
                        it.copy(
                            agingBuckets = result.data.toAgingCardBuckets(),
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
        val (start, end) = resolvePeriodRange(filter.period, filter.startDate, filter.endDate, _uiState.value.today)
        val serverSearch = _uiState.value.query.trim().takeIf(String::isNotBlank)
        paymentsJob = viewModelScope.launch {
            _uiState.update { it.copy(paymentsLoading = true, paymentsError = null) }
            try {
                val collected = mutableListOf<SupplierPaymentEntry>()
                var page = 1
                var totalPages = 1
                var total = 0L
                while (page <= totalPages && page <= MAX_AUTO_PAGES) {
                    when (
                        val result = purchasingRepository.getSupplierPaymentsFiltered(
                            page = page,
                            limit = PAGE_LIMIT,
                            method = filter.method.apiValue,
                            createdByUserId = filter.actorUserId,
                            entryType = "PAYMENT",
                            search = serverSearch,
                            startDate = start?.toString(),
                            endDate = end?.toString(),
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
                val fullyLoaded = (distinct.size.toLong() >= total || (page - 1) >= totalPages) &&
                    filter.method == TagihanPaymentMethodFilter.SEMUA &&
                    filter.actorUserId == null &&
                    serverSearch == null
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

    private fun loadActors() {
        val repo = userRepository ?: return
        viewModelScope.launch {
            try {
                when (val result = repo.getAllUsers()) {
                    is RepositoryResult.Success -> {
                        val list = result.data.rows
                            .map { user ->
                                TagihanPersonOption(
                                    userId = user.userId.ifBlank { user.id },
                                    name = user.name,
                                    isActive = user.isActive,
                                )
                            }
                            .sortedBy { it.name.lowercase() }
                        _uiState.update { it.copy(actors = list) }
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

        fun factory(
            purchasingRepository: PurchasingRepository,
            reportsRepository: ReportsRepository?,
            userRepository: UserRepository?,
            capabilities: HutangCapabilities,
            initialTab: HutangTab?,
            pendingSubmissionStore: PendingSubmissionStore?,
            today: () -> LocalDate,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                HutangViewModel(
                    purchasingRepository = purchasingRepository,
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
