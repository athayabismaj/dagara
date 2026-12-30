package id.dagara.app.ui.hutang

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.local.database.PendingSubmissionStore
import id.dagara.app.data.model.PaymentPartOfBatchInfo
import id.dagara.app.data.model.SupplierPaymentEntry
import id.dagara.app.data.payments.DebtPaymentType
import id.dagara.app.data.payments.supplierCancelSubmitter
import id.dagara.app.data.payments.uncertainDebtPayments
import id.dagara.app.data.payments.uncertainInstallmentCancellations
import id.dagara.app.data.repository.PurchasingRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.UserRepository
import id.dagara.app.data.repository.getAllUsers
import id.dagara.app.data.repository.v1.ReportsRepository
import id.dagara.app.ui.components.notifications.Notif
import id.dagara.app.ui.hutang.batal.SupplierCancelController
import id.dagara.app.ui.keuangan.shared.CANNOT_OPEN_NOW
import id.dagara.app.ui.keuangan.shared.CANNOT_OPEN_OFFLINE
import id.dagara.app.ui.keuangan.shared.CancelledPayment
import id.dagara.app.ui.keuangan.shared.KeuanganPeriodPreset
import id.dagara.app.ui.keuangan.shared.TagihanDueFilter
import id.dagara.app.ui.keuangan.shared.TagihanPaymentMethodFilter
import id.dagara.app.ui.keuangan.shared.TagihanPaymentStatusFilter
import id.dagara.app.ui.keuangan.shared.TagihanPersonOption
import id.dagara.app.ui.keuangan.shared.TagihanStatusFilter
import id.dagara.app.ui.keuangan.shared.UncertainPaymentNotice
import id.dagara.app.ui.keuangan.shared.openingBatchNotif
import id.dagara.app.ui.keuangan.shared.resolvePeriodRange
import id.dagara.app.ui.keuangan.shared.toAgingCardBuckets
import id.dagara.app.ui.keuangan.shared.withName
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.UUID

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

    private val cancelController = SupplierCancelController(
        scope = viewModelScope,
        submitter = supplierCancelSubmitter(purchasingRepository, pendingSubmissionStore, keyGenerator),
        onChange = { cancel -> _uiState.update { it.copy(cancel = cancel) } },
        onCancelled = ::onPaymentCancelled,
        onOpenBatch = ::openBatchOf,
    )

    private var tagihanJob: Job? = null
    private var agingJob: Job? = null
    private var uncertainJob: Job? = null
    private var paymentsJob: Job? = null
    private var actorsJob: Job? = null

    private var tagihanLoaded = false
    private var paymentsLoaded = false
    private var actorsLoaded = false

    private var tagihanGen = 0L
    private var agingGen = 0L
    private var paymentsGen = 0L
    private var actorsGen = 0L
    private var uncertainGen = 0L

    init {
        HutangTabMemory.lastTab = effectiveInitialTab
        if (capabilities.canManagePayables) {
            when (effectiveInitialTab) {
                HutangTab.TAGIHAN -> {
                    loadSuppliers()
                    loadUncertainPayments()
                    loadAging()
                }
                HutangTab.PEMBAYARAN -> {
                    loadUncertainPayments()
                    loadPayments()
                    if (capabilities.canLoadMembers) {
                        loadActors()
                    }
                }
            }
        }
    }

    fun selectTab(tab: HutangTab) {
        HutangTabMemory.lastTab = tab
        _uiState.update { it.copy(activeTab = tab) }
        if (!capabilities.canManagePayables) return
        when (tab) {
            HutangTab.TAGIHAN -> {
                if (!tagihanLoaded && tagihanJob?.isActive != true) {
                    loadSuppliers()
                }
                if (reportsRepository != null && !_uiState.value.agingLoaded && agingJob?.isActive != true) {
                    loadAging()
                }
            }
            HutangTab.PEMBAYARAN -> {
                if (!paymentsLoaded && paymentsJob?.isActive != true) {
                    loadPayments()
                }
                if (capabilities.canLoadMembers && !actorsLoaded && actorsJob?.isActive != true) {
                    loadActors()
                }
            }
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
        _uiState.update { it.copy(today = todayProvider()) }
        when (_uiState.value.activeTab) {
            HutangTab.TAGIHAN -> {
                invalidatePayments()
                loadSuppliers()
                loadUncertainPayments()
                loadAging()
            }
            HutangTab.PEMBAYARAN -> {
                invalidateTagihan()
                loadUncertainPayments()
                loadPayments()
                if (capabilities.canLoadMembers && !actorsLoaded && actorsJob?.isActive != true) {
                    loadActors()
                }
            }
        }
    }

    /** Kembali dari layar lain (misalnya setelah nota pembelian dibatalkan): tab aktif & catatan belum pasti ikut segar. */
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
            val payments = store.uncertainDebtPayments(DebtPaymentType.SUPPLIER)
            if (gen != uncertainGen) return@launch
            _uiState.update { state ->
                state.copy(uncertainPayments = payments.map { UncertainPaymentNotice(it, known[it.payment.partyId]) })
            }
            val cancellations = store.uncertainInstallmentCancellations(DebtPaymentType.SUPPLIER)
            if (gen != uncertainGen) return@launch
            _uiState.update { it.copy(uncertainCancellations = cancellations) }
            if (payments.isEmpty()) return@launch
            tagihanJob?.join()
            if (gen != uncertainGen) return@launch
            for (notice in _uiState.value.uncertainPayments.filter { it.partyName == null }) {
                val partyId = notice.payment.payment.partyId
                val name = _uiState.value.suppliers.firstOrNull { it.supplierId == partyId }?.supplierName
                    ?: (purchasingRepository.getSupplierById(partyId) as? RepositoryResult.Success)?.data?.name
                if (gen != uncertainGen) return@launch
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
        if (shouldReload || !paymentsLoaded) {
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

    /** Dari pemberitahuan di daftar, juga setelah aplikasi ditutup. */
    fun openUncertainCancellation(paymentId: String) {
        viewModelScope.launch {
            when (val result = purchasingRepository.getSupplierPaymentDetail(paymentId)) {
                is RepositoryResult.Success -> cancelController.open(result.data)
                else -> notify(CANNOT_OPEN_OFFLINE)
            }
        }
    }

    fun dismissCancelDialog() {
        cancelController.close()
        loadUncertainPayments()
    }

    fun confirmCancelPayment(reason: String) = cancelController.confirm(reason)

    fun checkCancelAgain() = cancelController.checkAgain()

    private fun onPaymentCancelled(outcome: CancelledPayment) {
        _uiState.update { it.copy(selectedPayment = null, notice = outcome.notif) }
        refresh()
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

    private fun loadSuppliers() {
        tagihanJob?.cancel()
        val gen = ++tagihanGen
        tagihanLoaded = false
        tagihanJob = viewModelScope.launch {
            _uiState.update { it.copy(tagihanLoading = true, tagihanError = null, today = todayProvider()) }
            try {
                val result = purchasingRepository.getPayableSupplierSummaries()
                if (gen != tagihanGen) return@launch
                when (result) {
                    is RepositoryResult.Success -> {
                        tagihanLoaded = true
                        _uiState.update {
                            it.copy(suppliers = result.data, tagihanLoading = false, tagihanError = null)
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
            _uiState.update { it.copy(agingLoading = true, agingError = null, agingLoaded = false) }
            try {
                val result = repo.getPayablesAgingReport()
                if (gen != agingGen) return@launch
                when (result) {
                    is RepositoryResult.Success -> _uiState.update {
                        it.copy(
                            agingBuckets = result.data.toAgingCardBuckets(),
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
                val fullyLoaded = (distinct.size.toLong() >= total || (page - 1) >= totalPages) &&
                    filter.method == TagihanPaymentMethodFilter.SEMUA &&
                    filter.actorUserId == null &&
                    serverSearch == null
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
            } catch (cancelled: CancellationException) {
                throw cancelled
            }
        }
    }

    private fun loadActors() {
        val repo = userRepository ?: return
        actorsJob?.cancel()
        val gen = ++actorsGen
        actorsLoaded = false
        actorsJob = viewModelScope.launch {
            try {
                val result = repo.getAllUsers()
                if (gen != actorsGen) return@launch
                when (result) {
                    is RepositoryResult.Success -> {
                        actorsLoaded = true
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
