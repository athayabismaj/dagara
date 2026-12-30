package id.dagara.app.ui.transaksi.riwayat

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.model.HistoryDailyTotal
import id.dagara.app.data.model.HistoryListSummary
import id.dagara.app.data.model.PurchaseSummary
import id.dagara.app.data.model.Supplier
import id.dagara.app.data.repository.PurchasingRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.getAllSuppliers
import id.dagara.app.data.sync.OfflineStatusRepository
import id.dagara.app.ui.common.viewModelFactory
import id.dagara.app.ui.keuangan.shared.KeuanganPeriodPreset
import id.dagara.app.ui.keuangan.shared.resolvePeriodRange
import id.dagara.app.ui.transaksi.PurchaseHistoryFilterDraft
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
internal data class RiwayatPembelianUiState(
    val items: List<PurchaseSummary> = emptyList(),
    val suppliers: List<Supplier> = emptyList(),
    val summary: HistoryListSummary? = null,
    val dailyTotals: Map<String, HistoryDailyTotal> = emptyMap(),
    val totalCount: Long? = null,
    val page: Int = 1,
    val totalPages: Int = 1,
    val hasMore: Boolean = false,
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val isRefreshing: Boolean = false,
    val isOffline: Boolean = false,
    val error: String? = null,
    val loadMoreError: String? = null,
    val query: String = "",
    val period: KeuanganPeriodPreset = KeuanganPeriodPreset.BULAN_INI,
    val customStart: LocalDate = LocalDate.now(ZoneId.of("Asia/Jakarta")).withDayOfMonth(1),
    val customEnd: LocalDate = LocalDate.now(ZoneId.of("Asia/Jakarta")),
    val today: LocalDate = LocalDate.now(ZoneId.of("Asia/Jakarta")),
    val filter: PurchaseHistoryFilterDraft = PurchaseHistoryFilterDraft(),
    val previewState: FilterPreviewState = FilterPreviewState.Idle,
)

internal class RiwayatPembelianViewModel(
    private val purchasingRepository: PurchasingRepository,
    private val offlineStatusRepository: OfflineStatusRepository? = null,
    private val todayProvider: () -> LocalDate = { LocalDate.now(ZoneId.of("Asia/Jakarta")) },
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        RiwayatPembelianUiState(
            today = todayProvider(),
            customStart = todayProvider().withDayOfMonth(1),
            customEnd = todayProvider(),
            isOffline = offlineStatusRepository?.isKnownOfflineOrUnreachable() == true,
        )
    )
    val uiState: StateFlow<RiwayatPembelianUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null
    private var previewJob: Job? = null
    private var activeLoadJob: Job? = null
    private var initialTotal: Long? = null
    private var loadGeneration = 0L

    init {
        loadSuppliers()
        reloadFromStart(isRefresh = false)
    }

    private fun loadSuppliers() {
        viewModelScope.launch {
            when (val res = purchasingRepository.getAllSuppliers()) {
                is RepositoryResult.Success -> _uiState.update { it.copy(suppliers = res.data.rows) }
                else -> Unit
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

    fun applyFilter(filter: PurchaseHistoryFilterDraft) {
        previewJob?.cancel()
        _uiState.update { it.copy(filter = filter, previewState = FilterPreviewState.Idle) }
        reloadFromStart(isRefresh = false)
    }

    fun removeFilterChip(key: String) {
        _uiState.update { it.copy(filter = it.filter.removeChip(key)) }
        reloadFromStart(isRefresh = false)
    }

    fun resetFilters() {
        _uiState.update { it.copy(filter = PurchaseHistoryFilterDraft(), query = "") }
        reloadFromStart(isRefresh = false)
    }

    fun previewFilterCount(draft: PurchaseHistoryFilterDraft) {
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
            val result = purchasingRepository.getPurchases(
                page = 1,
                limit = 1,
                supplierId = draft.supplierId,
                startDate = startDate?.toString(),
                endDate = endDate?.toString(),
                search = s.query.trim().takeIf(String::isNotBlank),
                status = draft.status.apiValue,
                sort = draft.sort.apiValue,
                includeSummary = false,
                includeVoided = true,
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

    /** Kembali dari detail nota: muat ulang halaman yang sudah terbuka supaya posisi gulir tidak hilang. */
    fun refreshOnResume() {
        val state = _uiState.value
        if (state.isLoading || state.isRefreshing || state.isLoadingMore) return
        val generation = ++loadGeneration
        activeLoadJob?.cancel()
        activeLoadJob = viewModelScope.launch {
            if (!isOfflineNow()) silentReloadThroughPage(state.page, generation, reportFailure = false)
        }
    }

    fun dismissError() = _uiState.update { it.copy(error = null, loadMoreError = null) }

    fun loadNextPage() {
        val state = _uiState.value
        if (state.isLoading || state.isLoadingMore || state.isRefreshing || !state.hasMore) return
        val nextPage = state.page + 1
        val gen = loadGeneration
        activeLoadJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true, loadMoreError = null) }
            val (startDate, endDate) = resolvePeriodRange(state.period, state.customStart, state.customEnd, state.today)
            val result = purchasingRepository.getPurchases(
                page = nextPage,
                limit = PAGE_SIZE,
                supplierId = state.filter.supplierId,
                startDate = startDate?.toString(),
                endDate = endDate?.toString(),
                search = state.query.trim().takeIf(String::isNotBlank),
                status = state.filter.status.apiValue,
                sort = state.filter.sort.apiValue,
                includeSummary = true,
                includeVoided = true,
            )
            if (gen != loadGeneration) return@launch
            when (result) {
                is RepositoryResult.Success -> {
                    val pageData = result.data
                    val expectedTotal = initialTotal
                    // Koreksi a: jika meta.total berubah di halaman berikutnya, muat ulang diam-diam dari halaman 1.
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
                    it.copy(isLoadingMore = false, loadMoreError = "Gagal memuat nota berikutnya.")
                }
            }
        }
    }

    private suspend fun silentReloadThroughPage(targetPage: Int, generation: Long, reportFailure: Boolean = true) {
        val state = _uiState.value
        val (startDate, endDate) = resolvePeriodRange(state.period, state.customStart, state.customEnd, state.today)
        val collected = mutableListOf<PurchaseSummary>()
        val dailyMap = mutableMapOf<String, HistoryDailyTotal>()
        var latestSummary: HistoryListSummary? = null
        var latestTotal = 0L
        var latestTotalPages = 1
        var loadedPage = 1

        for (p in 1..targetPage) {
            val res = purchasingRepository.getPurchases(
                page = p,
                limit = PAGE_SIZE,
                supplierId = state.filter.supplierId,
                startDate = startDate?.toString(),
                endDate = endDate?.toString(),
                search = state.query.trim().takeIf(String::isNotBlank),
                status = state.filter.status.apiValue,
                sort = state.filter.sort.apiValue,
                includeSummary = true,
                includeVoided = true,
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
                    if (reportFailure) {
                        _uiState.update { it.copy(isLoadingMore = false, loadMoreError = "Gagal menyegarkan daftar.") }
                    }
                    return
                }
            }
        }
        initialTotal = latestTotal
        _uiState.update {
            it.copy(
                items = collected.distinctBy { p -> p.id },
                summary = latestSummary,
                dailyTotals = dailyMap,
                totalCount = latestTotal,
                page = loadedPage,
                totalPages = latestTotalPages,
                hasMore = loadedPage < latestTotalPages,
                isLoadingMore = false,
                error = null,
                loadMoreError = null,
            )
        }
    }

    private fun reloadFromStart(isRefresh: Boolean) {
        activeLoadJob?.cancel()
        val gen = ++loadGeneration
        val today = todayProvider()
        activeLoadJob = viewModelScope.launch {
            val offline = isOfflineNow()
            _uiState.update {
                it.copy(
                    today = today,
                    isLoading = !isRefresh,
                    isRefreshing = isRefresh,
                    isLoadingMore = false,
                    isOffline = offline,
                    error = null,
                    loadMoreError = null,
                )
            }
            val s = _uiState.value
            val (startDate, endDate) = resolvePeriodRange(s.period, s.customStart, s.customEnd, today)
            val result = purchasingRepository.getPurchases(
                page = 1,
                limit = PAGE_SIZE,
                supplierId = s.filter.supplierId,
                startDate = startDate?.toString(),
                endDate = endDate?.toString(),
                search = s.query.trim().takeIf(String::isNotBlank),
                status = s.filter.status.apiValue,
                sort = s.filter.sort.apiValue,
                includeSummary = true,
                includeVoided = true,
            )
            if (gen != loadGeneration) return@launch
            when (result) {
                is RepositoryResult.Success -> {
                    val pageData = result.data
                    initialTotal = pageData.total
                    _uiState.update {
                        it.copy(
                            items = pageData.data.distinctBy { p -> p.id },
                            summary = if (offline) null else pageData.summary,
                            dailyTotals = if (offline) emptyMap() else pageData.dailyTotals.orEmpty().associateBy { dt -> dt.date },
                            totalCount = pageData.total,
                            page = pageData.page,
                            totalPages = pageData.totalPages,
                            hasMore = pageData.page < pageData.totalPages,
                            isLoading = false,
                            isRefreshing = false,
                            isOffline = offline,
                            error = null,
                        )
                    }
                }
                is RepositoryResult.Error -> _uiState.update {
                    it.copy(isLoading = false, isRefreshing = false, error = result.message)
                }
                is RepositoryResult.Exception -> _uiState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        isOffline = true,
                        error = "Riwayat pembelian belum bisa dimuat. Periksa internet, lalu coba lagi.",
                    )
                }
            }
        }
    }

    private suspend fun isOfflineNow(): Boolean = offlineStatusRepository?.isEffectivelyOffline() == true

    companion object {
        const val PAGE_SIZE = 20

        fun factory(
            purchasingRepository: PurchasingRepository,
            offlineStatusRepository: OfflineStatusRepository? = null,
            todayProvider: () -> LocalDate = { LocalDate.now(ZoneId.of("Asia/Jakarta")) },
        ): ViewModelProvider.Factory = viewModelFactory {
            RiwayatPembelianViewModel(
                purchasingRepository = purchasingRepository,
                offlineStatusRepository = offlineStatusRepository,
                todayProvider = todayProvider,
            )
        }
    }
}
