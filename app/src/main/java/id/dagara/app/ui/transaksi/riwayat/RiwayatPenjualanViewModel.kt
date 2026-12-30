package id.dagara.app.ui.transaksi.riwayat

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.local.dao.TransactionDao
import id.dagara.app.data.local.database.OfflineHistoryFilter
import id.dagara.app.data.local.database.OfflineHistorySortOrder
import id.dagara.app.data.local.database.OfflineTransactionHistoryLoader
import id.dagara.app.data.local.database.decorateOfflineHistoryLabelForRange
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.model.CashTransaction
import id.dagara.app.data.model.HistoryDailyTotal
import id.dagara.app.data.model.HistoryListSummary
import id.dagara.app.data.remote.ServerUnavailabilityClassifier
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.sync.OfflineStatusRepository
import id.dagara.app.data.sync.runSuspendCatching
import id.dagara.app.data.sync.v1.OfflineItemSyncResult
import id.dagara.app.data.sync.v1.OfflineSyncActions
import id.dagara.app.ui.common.viewModelFactory
import id.dagara.app.ui.keuangan.shared.KeuanganPeriodPreset
import id.dagara.app.ui.keuangan.shared.resolvePeriodRange
import id.dagara.app.ui.offline.LocalPendingTransactionUi
import id.dagara.app.ui.offline.toLocalPendingTransactionUi
import id.dagara.app.ui.transaksi.SalesHistoryFilterDraft
import id.dagara.app.ui.transaksi.SalesHistorySort
import id.dagara.app.ui.transaksi.components.FilterPreviewState
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
internal data class RiwayatPenjualanUiState(
    val items: List<CashTransaction> = emptyList(),
    val localPendingTransactions: List<LocalPendingTransactionUi> = emptyList(),
    val summary: HistoryListSummary? = null,
    val dailyTotals: Map<String, HistoryDailyTotal> = emptyMap(),
    val totalCount: Long? = null,
    val page: Int = 1,
    val totalPages: Int = 1,
    val hasMore: Boolean = false,
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val isRefreshing: Boolean = false,
    val error: String? = null,
    val loadMoreError: String? = null,
    val isOfflineData: Boolean = false,
    val offlineDataLabel: String? = null,
    val query: String = "",
    val period: KeuanganPeriodPreset = KeuanganPeriodPreset.BULAN_INI,
    val customStart: LocalDate = LocalDate.now(ZoneId.of("Asia/Jakarta")).withDayOfMonth(1),
    val customEnd: LocalDate = LocalDate.now(ZoneId.of("Asia/Jakarta")),
    val today: LocalDate = LocalDate.now(ZoneId.of("Asia/Jakarta")),
    val filter: SalesHistoryFilterDraft = SalesHistoryFilterDraft(),
    val previewState: FilterPreviewState = FilterPreviewState.Idle,
    val localSyncMessage: String? = null,
    /** Menentukan warna pesan di atas; tidak ditebak dari teksnya. */
    val localSyncSucceeded: Boolean = false,
    val isBulkSyncing: Boolean = false,
    val bulkSyncProgressMessage: String? = null,
)

internal class RiwayatPenjualanViewModel(
    private val repository: CashReconciliationRepository,
    private val transactionDao: TransactionDao? = null,
    private val offlineSyncActions: OfflineSyncActions? = null,
    private val offlineHistoryLoader: OfflineTransactionHistoryLoader? = null,
    private val offlineStatusRepository: OfflineStatusRepository? = null,
    private val ownerUserIdProvider: (() -> String?)? = null,
    private val todayProvider: () -> LocalDate = { LocalDate.now(ZoneId.of("Asia/Jakarta")) },
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        RiwayatPenjualanUiState(
            today = todayProvider(),
            customStart = todayProvider().withDayOfMonth(1),
            customEnd = todayProvider(),
        )
    )
    val uiState: StateFlow<RiwayatPenjualanUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null
    private var previewJob: Job? = null
    private var activeLoadJob: Job? = null
    private var initialTotal: Long? = null
    private var loadGeneration = 0L

    init {
        observeLocalPending()
        reloadFromStart(isRefresh = false)
    }

    private fun observeLocalPending() {
        val dao = transactionDao ?: return
        viewModelScope.launch {
            val ownerId = ownerUserIdProvider?.invoke()?.trim()?.takeIf(String::isNotBlank)
            val flow = if (ownerId != null) {
                dao.observeUnsyncedTransactionsWithErrorForUser(
                    pending = SyncStatus.PENDING,
                    syncing = SyncStatus.SYNCING,
                    failed = SyncStatus.FAILED,
                    conflict = SyncStatus.CONFLICT,
                    entityType = SyncEntityType.TRANSACTION,
                    cashierUserId = ownerId,
                    limit = 10,
                )
            } else {
                dao.observeUnsyncedTransactionsWithError(
                    pending = SyncStatus.PENDING,
                    syncing = SyncStatus.SYNCING,
                    failed = SyncStatus.FAILED,
                    conflict = SyncStatus.CONFLICT,
                    entityType = SyncEntityType.TRANSACTION,
                    limit = 10,
                )
            }
            flow.collect { pending ->
                _uiState.update { state ->
                    state.copy(localPendingTransactions = pending.map { it.toLocalPendingTransactionUi() })
                }
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(query = query) }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(300L)
            reloadFromStart(isRefresh = false)
        }
    }

    fun applyPeriod(period: KeuanganPeriodPreset, start: LocalDate, end: LocalDate) {
        _uiState.update { it.copy(period = period, customStart = start, customEnd = end) }
        reloadFromStart(isRefresh = false)
    }

    fun seeAllDates() {
        _uiState.update { it.copy(period = KeuanganPeriodPreset.SEMUA) }
        reloadFromStart(isRefresh = false)
    }

    fun applyFilter(filter: SalesHistoryFilterDraft) {
        previewJob?.cancel()
        _uiState.update { it.copy(filter = filter, previewState = FilterPreviewState.Idle) }
        reloadFromStart(isRefresh = false)
    }

    fun removeFilterChip(key: String) {
        _uiState.update { it.copy(filter = it.filter.removeChip(key)) }
        reloadFromStart(isRefresh = false)
    }

    fun resetFilters() {
        _uiState.update { it.copy(filter = SalesHistoryFilterDraft(), query = "") }
        reloadFromStart(isRefresh = false)
    }

    fun previewFilterCount(draft: SalesHistoryFilterDraft) {
        previewJob?.cancel()
        previewJob = viewModelScope.launch {
            _uiState.update { it.copy(previewState = FilterPreviewState.Loading) }
            delay(300L)
            if (isOfflineNow()) {
                _uiState.update { it.copy(previewState = FilterPreviewState.Unavailable) }
                return@launch
            }
            val s = _uiState.value
            val (startDate, endDate) = resolvePeriodRange(s.period, s.customStart, s.customEnd, s.today)
            val result = repository.getTransactions(
                page = 1,
                limit = 1,
                sessionId = null,
                search = s.query.trim().takeIf(String::isNotBlank),
                paymentMethod = draft.paymentMethod.apiValue,
                status = draft.status.apiValue,
                startDate = startDate?.toString(),
                endDate = endDate?.toString(),
                flags = draft.reviewFlag.apiValue?.let(::listOf),
                sort = draft.sort.apiValue,
                includeSummary = false,
            )
            _uiState.update {
                when (result) {
                    is RepositoryResult.Success -> it.copy(previewState = FilterPreviewState.Count(result.data.total))
                    else -> it.copy(previewState = FilterPreviewState.Unavailable)
                }
            }
        }
    }

    fun cancelFilterPreview() {
        previewJob?.cancel()
        _uiState.update { it.copy(previewState = FilterPreviewState.Idle) }
    }

    fun refresh() = reloadFromStart(isRefresh = true)

    fun dismissError() = _uiState.update { it.copy(error = null, loadMoreError = null, localSyncMessage = null) }

    fun loadNextPage() {
        val state = _uiState.value
        if (state.isLoading || state.isLoadingMore || state.isRefreshing || !state.hasMore || state.isOfflineData) return
        val nextPage = state.page + 1
        val gen = loadGeneration
        activeLoadJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true, loadMoreError = null) }
            val (startDate, endDate) = resolvePeriodRange(state.period, state.customStart, state.customEnd, state.today)
            val result = repository.getTransactions(
                page = nextPage,
                limit = PAGE_SIZE,
                sessionId = null,
                search = state.query.trim().takeIf(String::isNotBlank),
                paymentMethod = state.filter.paymentMethod.apiValue,
                status = state.filter.status.apiValue,
                startDate = startDate?.toString(),
                endDate = endDate?.toString(),
                flags = state.filter.reviewFlag.apiValue?.let(::listOf),
                sort = state.filter.sort.apiValue,
                includeSummary = true,
            )
            if (gen != loadGeneration) return@launch
            when (result) {
                is RepositoryResult.Success -> {
                    val pageData = result.data
                    val expectedTotal = initialTotal
                    // Koreksi a: jika meta.total berubah di halaman berikutnya, muat ulang diam-diam dari halaman 1
                    // tanpa menghapus daftar yang tampil dan tanpa melempar posisi gulir.
                    if (expectedTotal != null && pageData.total != expectedTotal) {
                        silentReloadThroughPage(targetPage = nextPage, generation = gen)
                        return@launch
                    }
                    val merged = (_uiState.value.items + pageData.data).distinctBy { it.id }
                    val mergedDaily = _uiState.value.dailyTotals + pageData.dailyTotals.orEmpty().associateBy { it.date }
                    _uiState.update {
                        it.copy(
                            items = merged,
                            summary = pageData.summary ?: it.summary,
                            dailyTotals = mergedDaily,
                            totalCount = pageData.total,
                            page = pageData.page,
                            totalPages = pageData.totalPages,
                            hasMore = pageData.page < pageData.totalPages,
                            isLoadingMore = false,
                            loadMoreError = null,
                        )
                    }
                }
                is RepositoryResult.Error -> _uiState.update {
                    it.copy(isLoadingMore = false, loadMoreError = result.message)
                }
                is RepositoryResult.Exception -> _uiState.update {
                    it.copy(isLoadingMore = false, loadMoreError = "Gagal memuat transaksi berikutnya.")
                }
            }
        }
    }

    private suspend fun silentReloadThroughPage(targetPage: Int, generation: Long) {
        val state = _uiState.value
        val (startDate, endDate) = resolvePeriodRange(state.period, state.customStart, state.customEnd, state.today)
        val collected = mutableListOf<CashTransaction>()
        val dailyMap = mutableMapOf<String, HistoryDailyTotal>()
        var latestSummary: HistoryListSummary? = null
        var latestTotal = 0L
        var latestTotalPages = 1
        var loadedPage = 1

        for (p in 1..targetPage) {
            val res = repository.getTransactions(
                page = p,
                limit = PAGE_SIZE,
                sessionId = null,
                search = state.query.trim().takeIf(String::isNotBlank),
                paymentMethod = state.filter.paymentMethod.apiValue,
                status = state.filter.status.apiValue,
                startDate = startDate?.toString(),
                endDate = endDate?.toString(),
                flags = state.filter.reviewFlag.apiValue?.let(::listOf),
                sort = state.filter.sort.apiValue,
                includeSummary = true,
            )
            if (generation != loadGeneration) return
            when (res) {
                is RepositoryResult.Success -> {
                    collected += res.data.data
                    res.data.dailyTotals.orEmpty().forEach { dailyMap[it.date] = it }
                    if (res.data.summary != null) latestSummary = res.data.summary
                    latestTotal = res.data.total
                    latestTotalPages = res.data.totalPages
                    loadedPage = res.data.page
                    if (p >= latestTotalPages) break
                }
                else -> {
                    _uiState.update { it.copy(isLoadingMore = false, loadMoreError = "Gagal menyegarkan daftar.") }
                    return
                }
            }
        }
        initialTotal = latestTotal
        _uiState.update {
            it.copy(
                items = collected.distinctBy { tx -> tx.id },
                summary = latestSummary,
                dailyTotals = dailyMap,
                totalCount = latestTotal,
                page = loadedPage,
                totalPages = latestTotalPages,
                hasMore = loadedPage < latestTotalPages,
                isLoadingMore = false,
                loadMoreError = null,
            )
        }
    }

    private fun reloadFromStart(isRefresh: Boolean) {
        activeLoadJob?.cancel()
        val gen = ++loadGeneration
        val today = todayProvider()
        activeLoadJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    today = today,
                    isLoading = !isRefresh,
                    isRefreshing = isRefresh,
                    isLoadingMore = false,
                    error = null,
                    loadMoreError = null,
                )
            }
            val s = _uiState.value
            val (startDate, endDate) = resolvePeriodRange(s.period, s.customStart, s.customEnd, today)
            if (isOfflineNow() && offlineHistoryLoader != null) {
                loadOffline(s, startDate?.toString(), endDate?.toString())
                return@launch
            }
            val result = repository.getTransactions(
                page = 1,
                limit = PAGE_SIZE,
                sessionId = null,
                search = s.query.trim().takeIf(String::isNotBlank),
                paymentMethod = s.filter.paymentMethod.apiValue,
                status = s.filter.status.apiValue,
                startDate = startDate?.toString(),
                endDate = endDate?.toString(),
                flags = s.filter.reviewFlag.apiValue?.let(::listOf),
                sort = s.filter.sort.apiValue,
                includeSummary = true,
            )
            if (gen != loadGeneration) return@launch
            when (result) {
                is RepositoryResult.Success -> {
                    val pageData = result.data
                    initialTotal = pageData.total
                    _uiState.update {
                        it.copy(
                            items = pageData.data.distinctBy { tx -> tx.id },
                            summary = pageData.summary,
                            dailyTotals = pageData.dailyTotals.orEmpty().associateBy { dt -> dt.date },
                            totalCount = pageData.total,
                            page = pageData.page,
                            totalPages = pageData.totalPages,
                            hasMore = pageData.page < pageData.totalPages,
                            isLoading = false,
                            isRefreshing = false,
                            isOfflineData = false,
                            offlineDataLabel = null,
                            error = null,
                        )
                    }
                }
                is RepositoryResult.Error -> {
                    if (ServerUnavailabilityClassifier.isServerUnavailable(result) && offlineHistoryLoader != null) {
                        loadOffline(s, startDate?.toString(), endDate?.toString())
                    } else {
                        _uiState.update {
                            it.copy(isLoading = false, isRefreshing = false, error = result.message)
                        }
                    }
                }
                is RepositoryResult.Exception -> {
                    if (offlineHistoryLoader != null) {
                        loadOffline(s, startDate?.toString(), endDate?.toString())
                    } else {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                isRefreshing = false,
                                error = "Riwayat penjualan belum bisa dimuat. Periksa internet, lalu coba lagi.",
                            )
                        }
                    }
                }
            }
        }
    }

    private suspend fun loadOffline(
        s: RiwayatPenjualanUiState,
        startDate: String?,
        endDate: String?,
    ) {
        val loader = offlineHistoryLoader ?: return
        val sort = when (s.filter.sort) {
            SalesHistorySort.TERBARU -> OfflineHistorySortOrder.NEWEST
            SalesHistorySort.NOMINAL_TERBESAR -> OfflineHistorySortOrder.HIGHEST_AMOUNT
            SalesHistorySort.NO_STRUK -> OfflineHistorySortOrder.RECEIPT_ASC
        }
        val res = runSuspendCatching {
            loader.loadList(
                OfflineHistoryFilter(
                    query = s.query.trim(),
                    statusFilter = s.filter.status.label,
                    paymentMethodFilter = s.filter.paymentMethod.label,
                    startDate = startDate,
                    endDate = endDate,
                    selectedPreset = if (s.period.name == "SEMUA") "Semua" else s.period.label,
                    sortOrder = sort,
                    page = 1,
                    limit = PAGE_SIZE,
                )
            )
        }.getOrNull() ?: return _uiState.update {
            it.copy(
                isLoading = false,
                isRefreshing = false,
                isOfflineData = true,
                summary = null,
                dailyTotals = emptyMap(),
                error = "Data offline belum tersedia.",
            )
        }
        val label = decorateOfflineHistoryLabelForRange(
            baseLabel = res.offlineDataLabel,
            selectedPreset = if (s.period.name == "SEMUA") "Semua" else s.period.label,
            startDate = startDate,
        )
        initialTotal = res.page.total
        _uiState.update {
            it.copy(
                items = res.page.data.distinctBy { tx -> tx.id },
                summary = null, // JANGAN tampilkan / hitung nominal saat offline
                dailyTotals = emptyMap(),
                totalCount = res.page.total,
                page = 1,
                totalPages = 1,
                hasMore = false,
                isLoading = false,
                isRefreshing = false,
                isOfflineData = true,
                offlineDataLabel = label,
                error = null,
            )
        }
    }

    fun syncLocalTransaction(localId: Long) {
        val actions = offlineSyncActions ?: return
        viewModelScope.launch {
            val result = actions.syncEntity(SyncEntityType.TRANSACTION, localId)
            val msg = when (result) {
                OfflineItemSyncResult.Synced -> "Transaksi terkirim."
                OfflineItemSyncResult.InReview -> "Transaksi menunggu keputusan pemilik."
                is OfflineItemSyncResult.Pending -> result.message
                is OfflineItemSyncResult.Failed -> result.message
            }
            _uiState.update { it.copy(localSyncMessage = msg, localSyncSucceeded = result is OfflineItemSyncResult.Synced) }
            if (result is OfflineItemSyncResult.Synced) reloadFromStart(isRefresh = true)
        }
    }

    fun syncAllLocalTransactions() {
        val actions = offlineSyncActions ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBulkSyncing = true, bulkSyncProgressMessage = "Mengirim transaksi…") }
            val result = actions.syncAll()
            _uiState.update {
                it.copy(
                    isBulkSyncing = false,
                    bulkSyncProgressMessage = null,
                    localSyncSucceeded = result.successCount == result.total,
                    localSyncMessage = if (result.total == 0) {
                        "Tidak ada transaksi yang menunggu dikirim."
                    } else {
                        "${result.successCount} dari ${result.total} transaksi terkirim."
                    },
                )
            }
            reloadFromStart(isRefresh = true)
        }
    }

    private suspend fun isOfflineNow(): Boolean = offlineStatusRepository?.isEffectivelyOffline() == true

    companion object {
        const val PAGE_SIZE = 20

        fun factory(
            repository: CashReconciliationRepository,
            transactionDao: TransactionDao? = null,
            offlineSyncActions: OfflineSyncActions? = null,
            offlineHistoryLoader: OfflineTransactionHistoryLoader? = null,
            offlineStatusRepository: OfflineStatusRepository? = null,
            ownerUserIdProvider: (() -> String?)? = null,
            todayProvider: () -> LocalDate = { LocalDate.now(ZoneId.of("Asia/Jakarta")) },
        ): ViewModelProvider.Factory = viewModelFactory {
            RiwayatPenjualanViewModel(
                repository = repository,
                transactionDao = transactionDao,
                offlineSyncActions = offlineSyncActions,
                offlineHistoryLoader = offlineHistoryLoader,
                offlineStatusRepository = offlineStatusRepository,
                ownerUserIdProvider = ownerUserIdProvider,
                todayProvider = todayProvider,
            )
        }
    }
}
