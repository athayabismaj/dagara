package id.dagara.app.ui.produk.stok

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import id.dagara.app.data.model.CatalogStatusFilter
import id.dagara.app.data.model.StockCondition
import id.dagara.app.data.model.StockListPage
import id.dagara.app.data.model.StockListQuery
import id.dagara.app.data.model.StockOpnameFilter
import id.dagara.app.data.model.StockSort
import id.dagara.app.data.remote.ServerUnavailabilityClassifier
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.StockCatalogRepository
import id.dagara.app.ui.produk.shared.PagedWindow
import id.dagara.app.ui.produk.shared.fetchPagedWindow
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

/** Satu tab halaman Stok. Stok butuh internet; saat terputus isi terakhir tetap tampil dengan keterangan waktunya. */
internal class StokViewModel(
    private val repository: StockCatalogRepository,
    tab: StokTab,
    canSeeValue: Boolean,
    private val savedState: SavedStateHandle = SavedStateHandle(),
    initialFilter: StokFilter = StokFilter(),
    private val nowProvider: () -> LocalDateTime = LocalDateTime::now,
) : ViewModel() {

    private val _state = MutableStateFlow(
        StokUiState(
            tab = tab,
            canSeeValue = canSeeValue,
            outletId = savedState[KEY_OUTLET],
            filter = (savedState.readFilter() ?: initialFilter).allowedFor(canSeeValue),
            appliedSearch = savedState.get<String>(KEY_SEARCH).orEmpty(),
        ),
    )
    val state: StateFlow<StokUiState> = _state.asStateFlow()

    private var loadJob: Job? = null
    private var searchJob: Job? = null
    private var codeJob: Job? = null
    private var previewJob: Job? = null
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
        codeJob?.cancel()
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

    /** Tab Opname: kode yang sama persis membuka form barangnya. Selain itu menjadi pencarian biasa. */
    fun submitCode(text: String) {
        searchJob?.cancel()
        cancelCode()
        val code = text.trim()
        if (code.isEmpty()) return applySearch(text)
        codeJob = viewModelScope.launch {
            val query = StockListQuery(outletId = _state.value.outletId, search = code)
            val result = repository.getPage(query, page = 1, limit = CODE_LIMIT)
            val item = (result as? RepositoryResult.Success)?.data?.items?.singleOrNull { it.sku.equals(code, ignoreCase = true) }
            if (item == null) applySearch(text) else _state.update { it.copy(scanned = item) }
        }
    }

    /** Layar ditinggalkan: jawaban yang terlambat tidak boleh membuka form. */
    fun cancelCode() {
        codeJob?.cancel()
        _state.update { it.copy(scanned = null) }
    }

    private fun applySearch(text: String) {
        val search = text.trim()
        if (search == _state.value.appliedSearch) return
        savedState[KEY_SEARCH] = search
        _state.update { it.copy(appliedSearch = search) }
        if (started) loadFresh()
    }

    /** Berlaku untuk kedua tab; tab yang belum pernah dibuka hanya mengingat pilihannya. */
    fun selectOutlet(outletId: String?) {
        if (outletId == _state.value.outletId) return
        savedState[KEY_OUTLET] = outletId
        _state.update { it.copy(outletId = outletId, facets = null) }
        if (started) loadFresh()
    }

    fun applyFilter(filter: StokFilter) {
        cancelPreview()
        if (filter == _state.value.filter) return
        savedState.writeFilter(filter)
        _state.update { it.copy(filter = filter) }
        loadFresh()
    }

    /** Pintasan di bawah ringkasan: Perlu restok atau Ada selisih. */
    fun showShortcut() = with(_state.value) {
        applyFilter(
            when (tab) {
                StokTab.KARTU -> filter.toRestock()
                StokTab.OPNAME -> filter.copy(opname = StockOpnameFilter.DIFFERENCE)
            },
        )
    }

    /** Tombol "Hapus filter" di keadaan kosong; kata cari tetap berlaku. */
    fun clearFilter() = applyFilter(StokFilter())

    fun previewFilter(draft: StokFilter) {
        val immediate = _state.value.preview == FilterPreviewState.Idle
        previewJob?.cancel()
        _state.update { it.copy(preview = FilterPreviewState.Loading) }
        previewJob = viewModelScope.launch {
            if (!immediate) delay(SEARCH_DEBOUNCE_MS)
            val current = _state.value
            val query = draft.toQuery(current.appliedSearch, current.outletId)
            val result = repository.getPage(query, page = 1, limit = 1, includeFacets = true)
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
            when (val result = repository.getPage(current.query, requestedRows / PAGE_SIZE + 1, PAGE_SIZE, includeSummary = true)) {
                is RepositoryResult.Success -> {
                    val rows = requestedRows + PAGE_SIZE
                    if (result.data.total != knownTotal) {
                        // Isi server bergeser: susun ulang semua baris yang sudah tampil supaya tidak ganda/terlewat.
                        showWindow(fetchWindow(current.query, rows))
                    } else {
                        requestedRows = rows
                        _state.update {
                            it.copy(
                                items = (it.items + result.data.items).distinctBy { item -> item.productId },
                                summary = result.data.summary ?: it.summary,
                                hasMore = rows < knownTotal,
                                isLoadingMore = false,
                            )
                        }
                    }
                }
                else -> _state.update { it.copy(isLoadingMore = false, loadMoreError = result.stockMessage()) }
            }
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
                    contentToken = it.contentToken + 1,
                )
            }
            showWindow(fetchWindow(_state.value.query, PAGE_SIZE))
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
            showWindow(fetchWindow(current.query, maxOf(requestedRows, PAGE_SIZE)))
        }
    }

    /** `opname` tiap baris hanya dikirim bila ringkasan diminta, jadi selalu diminta. */
    private suspend fun fetchWindow(query: StockListQuery, rows: Int): RepositoryResult<PagedWindow<StockListPage>> =
        fetchPagedWindow(rows, MAX_PAGE_SIZE, StockListPage::total) { page, limit ->
            repository.getPage(query, page, limit, includeSummary = true)
        }

    private fun showWindow(result: RepositoryResult<PagedWindow<StockListPage>>) {
        when {
            result is RepositoryResult.Success -> {
                val window = result.data
                val latest = window.pages.last()
                val items = window.pages.flatMap { it.items }.distinctBy { it.productId }
                requestedRows = window.requestedRows
                knownTotal = latest.total
                loadedAt = nowProvider()
                _state.update {
                    it.copy(
                        items = items,
                        shownOutletId = items.firstOrNull()?.outletId ?: it.shownOutletId,
                        summary = latest.summary,
                        hasMore = window.requestedRows < latest.total,
                        note = null,
                        error = null,
                    ).idle()
                }
            }
            ServerUnavailabilityClassifier.isServerUnavailable(result) && _state.value.items.isNotEmpty() -> {
                val now = nowProvider()
                val note = "Tidak tersambung. ${formatDataAsOf(loadedAt?.toString(), now.toLocalDate())}. Stok bisa sudah berubah."
                _state.update { it.copy(note = note).idle() }
            }
            result.isOutletGone() && _state.value.outletId != null -> selectOutlet(null)
            else -> _state.update { it.copy(error = result.stockMessage()).idle() }
        }
    }

    fun dismissError() = _state.update { it.copy(error = null) }

    private fun StokUiState.idle() = copy(isLoading = false, isRefreshing = false, isLoadingMore = false)

    private val StokUiState.query: StockListQuery get() = filter.toQuery(appliedSearch, outletId)

    companion object {
        const val PAGE_SIZE = 20
        const val MAX_PAGE_SIZE = 200
        private const val CODE_LIMIT = 50
        private const val SEARCH_DEBOUNCE_MS = 300L
        private const val KEY_SEARCH = "cari"
        private const val KEY_FILTER = "filter"
        private const val KEY_OUTLET = "outlet"

        private fun StokFilter.allowedFor(canSeeValue: Boolean): StokFilter =
            if (canSeeValue || !sort.ownerOnly) this else copy(sort = StockSort.NAME_ASC)

        private fun SavedStateHandle.writeFilter(filter: StokFilter) {
            this[KEY_FILTER] = arrayListOf(
                filter.status.name,
                filter.condition.name,
                filter.opname.name,
                filter.sort.name,
                filter.categoryId.orEmpty(),
                filter.categoryName.orEmpty(),
            )
        }

        private fun SavedStateHandle.readFilter(): StokFilter? {
            val saved = get<ArrayList<String>>(KEY_FILTER)?.takeIf { it.size == 6 } ?: return null
            return runCatching {
                StokFilter(
                    status = CatalogStatusFilter.valueOf(saved[0]),
                    condition = StockCondition.valueOf(saved[1]),
                    opname = StockOpnameFilter.valueOf(saved[2]),
                    sort = StockSort.valueOf(saved[3]),
                    categoryId = saved[4].ifEmpty { null },
                    categoryName = saved[5].ifEmpty { null },
                )
            }.getOrNull()
        }

        fun factory(
            repository: StockCatalogRepository,
            tab: StokTab,
            canSeeValue: Boolean,
            initialFilter: StokFilter = StokFilter(),
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { StokViewModel(repository, tab, canSeeValue, createSavedStateHandle(), initialFilter) }
        }
    }
}

/** Outlet pilihan sudah dinonaktifkan atau dihapus; kembali ke outlet bawaan. */
internal fun RepositoryResult<*>.isOutletGone(): Boolean = this is RepositoryResult.Error && code == "OUTLET_NOT_FOUND"

/** Pesan gagal memuat stok atau mutasi; pesan server dipakai apa adanya. */
internal fun RepositoryResult<*>.stockMessage(): String = when {
    ServerUnavailabilityClassifier.isServerUnavailable(this) ->
        "Stok butuh internet supaya angkanya pasti. Periksa internet, lalu coba lagi."
    this is RepositoryResult.Error -> message
    else -> "Stok gagal dimuat. Coba lagi."
}
