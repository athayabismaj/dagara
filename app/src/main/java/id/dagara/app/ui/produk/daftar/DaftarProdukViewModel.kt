package id.dagara.app.ui.produk.daftar

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import id.dagara.app.data.model.CatalogPriceCondition
import id.dagara.app.data.model.CatalogPromoFilter
import id.dagara.app.data.model.CatalogSort
import id.dagara.app.data.model.CatalogStatusFilter
import id.dagara.app.data.model.CatalogStockFilter
import id.dagara.app.data.model.ProductCatalogPage
import id.dagara.app.data.model.ProductCatalogQuery
import id.dagara.app.data.remote.ServerUnavailabilityClassifier
import id.dagara.app.data.repository.ProductCatalogRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.produk.shared.formatDataAsOf
import id.dagara.app.ui.transaksi.components.FilterPreviewState
import java.time.LocalDateTime
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal class DaftarProdukViewModel(
    private val repository: ProductCatalogRepository,
    private val savedState: SavedStateHandle = SavedStateHandle(),
    initialFilter: ProdukFilter = ProdukFilter(),
    tab: DaftarProdukTab = DaftarProdukTab.SEMUA,
    private val nowProvider: () -> LocalDateTime = LocalDateTime::now,
) : ViewModel() {

    private val labelLoader = LabelProductLoader(repository)
    private val _state = MutableStateFlow(
        DaftarProdukUiState(
            tab = tab,
            filter = savedState.readFilter() ?: initialFilter,
            appliedSearch = savedState.get<String>(KEY_SEARCH).orEmpty(),
        ),
    )
    val state: StateFlow<DaftarProdukUiState> = _state.asStateFlow()

    private var loadJob: Job? = null
    private var searchJob: Job? = null
    private var previewJob: Job? = null
    private var labelJob: Job? = null
    private var started = false

    /** Jumlah baris server yang sudah diminta (kelipatan [PAGE_SIZE]). */
    private var requestedRows = 0
    private var knownTotal = 0L
    private var loadedAt: LocalDateTime? = null

    /** Layar tampil lagi: pertama kali memuat, berikutnya menyegarkan tanpa mengubah posisi gulir. */
    fun onScreenResumed() {
        if (!started) loadFresh() else reloadInPlace(showIndicator = false)
    }

    fun onSyncSucceeded() {
        if (started) reloadInPlace(showIndicator = false)
    }

    fun refresh() = reloadInPlace(showIndicator = true)

    fun retry() = loadFresh()

    /** Dipanggil tiap huruf; permintaan dikirim setelah jeda. */
    fun onSearchChanged(text: String) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            applySearch(text)
        }
    }

    /** Enter dari papan ketik atau alat pemindai: langsung, dan tidak mengulang pencarian yang sama. */
    fun submitSearch(text: String) {
        searchJob?.cancel()
        applySearch(text)
    }

    private fun applySearch(text: String) {
        val search = text.trim()
        if (search == _state.value.appliedSearch) return
        savedState[KEY_SEARCH] = search
        _state.update { it.copy(appliedSearch = search) }
        loadFresh()
    }

    fun applyFilter(filter: ProdukFilter) {
        cancelPreview()
        if (filter == _state.value.filter) return
        savedState.writeFilter(filter)
        _state.update { it.copy(filter = filter) }
        loadFresh()
    }

    fun showRestock() = applyFilter(_state.value.filter.toRestock())

    fun showPriceCondition(condition: CatalogPriceCondition) =
        applyFilter(_state.value.filter.copy(priceCondition = condition))

    /** Tombol "Hapus filter" di keadaan kosong; kata cari tetap berlaku. */
    fun clearFilter() = applyFilter(ProdukFilter())

    fun previewFilter(draft: ProdukFilter) {
        val immediate = _state.value.preview == FilterPreviewState.Idle
        previewJob?.cancel()
        _state.update { it.copy(preview = FilterPreviewState.Loading) }
        previewJob = viewModelScope.launch {
            if (!immediate) delay(SEARCH_DEBOUNCE_MS)
            val result = repository.getPage(
                query = draft.toQuery(_state.value.appliedSearch),
                page = 1,
                limit = 1,
                includeFacets = true,
            )
            _state.update {
                when (result) {
                    is RepositoryResult.Success -> it.copy(
                        preview = FilterPreviewState.Count(result.data.total),
                        facets = result.data.facets ?: it.facets,
                    )
                    else -> it.copy(preview = FilterPreviewState.Unavailable)
                }
            }
        }
    }

    fun cancelPreview() {
        previewJob?.cancel()
        _state.update { it.copy(preview = FilterPreviewState.Idle) }
    }

    fun loadNextPage() {
        val current = _state.value
        if (current.isLoading || current.isRefreshing || current.isLoadingMore || !current.hasMore) return
        if (loadJob?.isActive == true) return
        loadJob = viewModelScope.launch {
            _state.update { it.copy(isLoadingMore = true, loadMoreError = null) }
            val nextPage = requestedRows / PAGE_SIZE + 1
            if (current.isOffline) {
                appendCached(current.appliedSearch, nextPage)
                return@launch
            }
            when (val result = repository.getPage(current.query, nextPage, PAGE_SIZE)) {
                is RepositoryResult.Success -> {
                    val rows = requestedRows + PAGE_SIZE
                    if (result.data.total != knownTotal) {
                        // Isi server bergeser: susun ulang semua baris yang sudah tampil supaya tidak ganda/terlewat.
                        showWindow(fetchWindow(current.query, rows), current.query)
                    } else {
                        requestedRows = rows
                        _state.update {
                            it.copy(
                                items = (it.items + result.data.items).distinctBy { item -> item.id },
                                hasMore = rows < knownTotal,
                                isLoadingMore = false,
                            )
                        }
                    }
                }
                else -> _state.update { it.copy(isLoadingMore = false, loadMoreError = result.userMessage()) }
            }
        }
    }

    private suspend fun appendCached(search: String, page: Int) {
        val cached = repository.cachedPage(search, page, PAGE_SIZE)
        if (cached == null) {
            _state.update { it.copy(isLoadingMore = false, hasMore = false) }
            return
        }
        requestedRows += PAGE_SIZE
        _state.update {
            it.copy(
                items = (it.items + cached.data.items).distinctBy { item -> item.id },
                hasMore = requestedRows < cached.data.total,
                isLoadingMore = false,
            )
        }
    }

    private fun loadFresh() {
        started = true
        loadJob?.cancel()
        requestedRows = 0
        loadJob = viewModelScope.launch {
            _state.update {
                it.copy(
                    items = emptyList(),
                    summary = null,
                    hasMore = false,
                    isLoading = true,
                    isRefreshing = false,
                    isLoadingMore = false,
                    loadMoreError = null,
                    error = null,
                    note = null,
                    isOffline = false,
                    contentToken = it.contentToken + 1,
                )
            }
            val query = _state.value.query
            showWindow(fetchWindow(query, PAGE_SIZE), query)
        }
    }

    /** Mengambil ulang semua baris yang sudah tampil; isi lama tetap terlihat sampai yang baru datang. */
    private fun reloadInPlace(showIndicator: Boolean) {
        val current = _state.value
        if (current.items.isEmpty()) {
            // Belum ada yang perlu dipertahankan; pemuatan yang sedang berjalan dibiarkan selesai.
            if (loadJob?.isActive != true) loadFresh()
            return
        }
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _state.update { it.copy(isRefreshing = showIndicator, isLoadingMore = false, loadMoreError = null) }
            showWindow(fetchWindow(current.query, maxOf(requestedRows, PAGE_SIZE)), current.query)
        }
    }

    /**
     * Baris 1..[rows] dalam sesedikit mungkin permintaan. Bila total berubah di tengah, diulang supaya
     * halaman-halamannya berasal dari keadaan yang sama.
     */
    private suspend fun fetchWindow(query: ProductCatalogQuery, rows: Int): RepositoryResult<CatalogWindow> {
        val limit = rows.coerceAtMost(MAX_PAGE_SIZE)
        val pages = (rows + limit - 1) / limit
        var latest: CatalogWindow? = null
        repeat(MAX_WINDOW_ATTEMPTS) {
            val collected = mutableListOf<ProductCatalogPage>()
            var consistent = true
            for (page in 1..pages) {
                val data = when (val result = repository.getPage(query, page, limit, includeSummary = page == 1)) {
                    is RepositoryResult.Success -> result.data
                    is RepositoryResult.Error -> return result
                    is RepositoryResult.Exception -> return result
                }
                consistent = consistent && collected.all { it.total == data.total }
                collected += data
                if (page.toLong() * limit >= data.total) break
            }
            val window = CatalogWindow(collected, requestedRows = collected.size * limit)
            if (consistent) return RepositoryResult.Success(window)
            latest = window
        }
        return RepositoryResult.Success(requireNotNull(latest))
    }

    private suspend fun showWindow(result: RepositoryResult<CatalogWindow>, query: ProductCatalogQuery) {
        when {
            result is RepositoryResult.Success -> {
                val window = result.data
                requestedRows = window.requestedRows
                knownTotal = window.total
                loadedAt = nowProvider()
                _state.update {
                    it.copy(
                        items = window.items,
                        summary = window.summary,
                        hasMore = window.requestedRows < window.total,
                        isOffline = false,
                        note = null,
                        error = null,
                    ).idle()
                }
            }
            ServerUnavailabilityClassifier.isServerUnavailable(result) -> showOffline(query)
            else -> _state.update { it.copy(error = result.userMessage()).idle() }
        }
    }

    private suspend fun showOffline(query: ProductCatalogQuery) {
        val current = _state.value
        if (current.items.isNotEmpty()) {
            // Isi yang sudah tampil lebih lengkap daripada data tersimpan; cukup diberi keterangan waktunya.
            _state.update {
                it.copy(note = if (it.isOffline) it.note else offlineNote(loadedAt?.toString())).idle()
            }
            return
        }
        val cached = repository.cachedPage(query.search, 1, PAGE_SIZE)
        if (cached == null) {
            _state.update {
                it.copy(
                    isOffline = true,
                    error = "Tidak tersambung ke internet, dan produk belum pernah dimuat di perangkat ini.",
                ).idle()
            }
            return
        }
        requestedRows = PAGE_SIZE
        knownTotal = cached.data.total
        _state.update {
            it.copy(
                items = cached.data.items.distinctBy { item -> item.id },
                summary = null,
                hasMore = PAGE_SIZE < cached.data.total,
                isOffline = true,
                note = buildString {
                    append(offlineNote(cached.savedAt))
                    append(
                        if (it.filter.isDefault) " Filter dan urutan butuh internet; pencarian tetap bisa dipakai."
                        else " Filter tidak diterapkan karena butuh internet; pencarian tetap bisa dipakai.",
                    )
                    if (it.tab == DaftarProdukTab.HARGA) append(" Harga beli dan margin butuh internet.")
                    append(" Produk nonaktif bisa belum lengkap.")
                },
                error = null,
            ).idle()
        }
    }

    private fun offlineNote(savedAt: String?): String =
        "Tidak tersambung. ${formatDataAsOf(savedAt, nowProvider().toLocalDate())}."

    fun openLabelMassal() {
        labelJob?.cancel()
        labelJob = viewModelScope.launch {
            _state.update { it.copy(labelMassal = LabelMassalState.Loading(loaded = 0, total = null)) }
            val result = labelLoader.loadAll { loaded, total ->
                _state.update { it.copy(labelMassal = LabelMassalState.Loading(loaded, total)) }
            }
            _state.update {
                it.copy(
                    labelMassal = when (result) {
                        is LabelProductResult.Success -> LabelMassalState.Ready(result.products)
                        is LabelProductResult.Failure -> LabelMassalState.Failed(result.message)
                    },
                )
            }
        }
    }

    fun closeLabelMassal() {
        labelJob?.cancel()
        _state.update { it.copy(labelMassal = LabelMassalState.Closed) }
    }

    fun dismissError() = _state.update { it.copy(error = null) }

    private fun DaftarProdukUiState.idle() = copy(isLoading = false, isRefreshing = false, isLoadingMore = false)

    private val DaftarProdukUiState.query: ProductCatalogQuery get() = filter.toQuery(appliedSearch)

    private data class CatalogWindow(val pages: List<ProductCatalogPage>, val requestedRows: Int) {
        val items = pages.flatMap { it.items }.distinctBy { it.id }
        val total = pages.last().total
        val summary = pages.first().summary
    }

    companion object {
        const val PAGE_SIZE = 20
        const val MAX_PAGE_SIZE = 200
        private const val MAX_WINDOW_ATTEMPTS = 3
        private const val SEARCH_DEBOUNCE_MS = 300L
        private const val KEY_SEARCH = "cari"
        private const val KEY_FILTER = "filter"

        private fun SavedStateHandle.writeFilter(filter: ProdukFilter) {
            this[KEY_FILTER] = arrayListOf(
                filter.status.name,
                filter.stock.name,
                filter.sort.name,
                filter.categoryId.orEmpty(),
                filter.categoryName.orEmpty(),
                filter.priceCondition.name,
                filter.promo.name,
            )
        }

        private fun SavedStateHandle.readFilter(): ProdukFilter? {
            val saved = get<ArrayList<String>>(KEY_FILTER)?.takeIf { it.size == 7 } ?: return null
            return runCatching {
                ProdukFilter(
                    status = CatalogStatusFilter.valueOf(saved[0]),
                    stock = CatalogStockFilter.valueOf(saved[1]),
                    sort = CatalogSort.valueOf(saved[2]),
                    categoryId = saved[3].ifEmpty { null },
                    categoryName = saved[4].ifEmpty { null },
                    priceCondition = CatalogPriceCondition.valueOf(saved[5]),
                    promo = CatalogPromoFilter.valueOf(saved[6]),
                )
            }.getOrNull()
        }

        fun factory(
            repository: ProductCatalogRepository,
            tab: DaftarProdukTab,
            initialFilter: ProdukFilter = ProdukFilter(),
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { DaftarProdukViewModel(repository, createSavedStateHandle(), initialFilter, tab) }
        }
    }
}

private fun RepositoryResult<*>.userMessage(): String = when {
    this is RepositoryResult.Error -> message
    ServerUnavailabilityClassifier.isServerUnavailable(this) -> "Tidak tersambung ke internet. Coba lagi."
    else -> "Produk gagal dimuat. Coba lagi."
}
