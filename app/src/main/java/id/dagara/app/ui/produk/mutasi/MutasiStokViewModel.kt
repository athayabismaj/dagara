package id.dagara.app.ui.produk.mutasi

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import id.dagara.app.data.model.StockMutationPage
import id.dagara.app.data.model.StockMutationQuery
import id.dagara.app.data.remote.ServerUnavailabilityClassifier
import id.dagara.app.data.repository.ProductCatalogRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.StockCatalogRepository
import id.dagara.app.ui.keuangan.shared.KeuanganPeriodPreset
import id.dagara.app.ui.produk.shared.PagedWindow
import id.dagara.app.ui.produk.shared.fetchPagedWindow
import id.dagara.app.ui.produk.shared.formatDataAsOf
import id.dagara.app.ui.produk.stok.isOutletGone
import id.dagara.app.ui.produk.stok.stockMessage
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Produk dan outlet yang dibuka, beserta cara membaca tanggalnya. */
internal data class MutasiStokTarget(
    val productId: String,
    val outletId: String?,
    val zone: ZoneId,
    val canSeeValue: Boolean,
)

/** Riwayat mutasi satu produk di satu outlet, dimuat bertahap tanpa batas jumlah. */
internal class MutasiStokViewModel(
    private val target: MutasiStokTarget,
    private val stockRepository: StockCatalogRepository,
    private val catalogRepository: ProductCatalogRepository,
    private val savedState: SavedStateHandle = SavedStateHandle(),
    private val nowMillis: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    private val _state = MutableStateFlow(initialState())
    val state: StateFlow<MutasiStokUiState> = _state.asStateFlow()

    private var loadJob: Job? = null
    private var started = false
    private var requestedRows = 0
    private var knownTotal = 0L
    private var loadedAt: LocalDateTime? = null

    private fun initialState(): MutasiStokUiState {
        val today = now().toLocalDate()
        return MutasiStokUiState(
            period = savedState.readPeriod() ?: MutasiPeriod.thisMonth(today),
            today = today,
            zone = target.zone,
            canSeeValue = target.canSeeValue,
            outletId = if (savedState.contains(KEY_OUTLET)) savedState[KEY_OUTLET] else target.outletId,
        )
    }

    private fun now(): LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(nowMillis()), target.zone)

    /** Pertama kali memuat; berikutnya menyegarkan tanpa mengubah posisi gulir, mis. setelah stok disesuaikan. */
    fun onScreenResumed() {
        if (!started) loadFresh() else reloadInPlace(showIndicator = false)
    }

    fun onSyncSucceeded() {
        if (started) reloadInPlace(showIndicator = false)
    }

    fun refresh() = reloadInPlace(showIndicator = true)

    fun retry() = loadFresh()

    fun selectPeriod(preset: KeuanganPeriodPreset, start: LocalDate, end: LocalDate) {
        val period = MutasiPeriod(preset, start, end)
        if (period == _state.value.period) return
        savedState[KEY_PERIOD] = arrayListOf(preset.name, start.toString(), end.toString())
        _state.update { it.copy(period = period) }
        loadFresh(keepHead = true)
    }

    fun showAllPeriods() = with(_state.value.period) { selectPeriod(KeuanganPeriodPreset.SEMUA, customStart, customEnd) }

    fun selectOutlet(outletId: String?) {
        if (outletId == _state.value.outletId) return
        savedState[KEY_OUTLET] = outletId
        _state.update { it.copy(outletId = outletId) }
        loadFresh()
    }

    fun loadNextPage() {
        val current = _state.value
        if (current.isLoading || current.isRefreshing || current.isLoadingMore || !current.hasMore) return
        if (loadJob?.isActive == true) return
        loadJob = viewModelScope.launch {
            _state.update { it.copy(isLoadingMore = true, loadMoreError = null) }
            val result = stockRepository.getMutations(query(), requestedRows / PAGE_SIZE + 1, PAGE_SIZE)
            when {
                result !is RepositoryResult.Success ->
                    _state.update { it.copy(isLoadingMore = false, loadMoreError = result.stockMessage()) }
                // Ada mutasi baru di urutan teratas: semua baris bergeser, jadi susun ulang yang sudah tampil.
                result.data.total != knownTotal -> showWindow(fetchWindow(requestedRows + PAGE_SIZE))
                else -> {
                    requestedRows += PAGE_SIZE
                    _state.update {
                        it.copy(
                            mutations = (it.mutations + result.data.mutations).distinctBy { mutation -> mutation.id },
                            hasMore = requestedRows < knownTotal,
                            isLoadingMore = false,
                        )
                    }
                }
            }
        }
    }

    /** [keepHead]: hanya periodenya berganti, jadi kepala produk dan posisi stok tetap tampil. */
    private fun loadFresh(keepHead: Boolean = false) {
        started = true
        requestedRows = 0
        load(PAGE_SIZE) {
            it.copy(
                product = if (keepHead) it.product else null,
                stock = if (keepHead) it.stock else null,
                card = if (keepHead) it.card else null,
                mutations = emptyList(),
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
    }

    private fun reloadInPlace(showIndicator: Boolean) {
        if (_state.value.card == null || _state.value.isLoading) {
            if (loadJob?.isActive != true) loadFresh()
            return
        }
        load(maxOf(requestedRows, PAGE_SIZE)) {
            it.copy(isRefreshing = showIndicator, isLoadingMore = false, loadMoreError = null)
        }
    }

    private fun load(rows: Int, prepare: (MutasiStokUiState) -> MutasiStokUiState) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _state.update { prepare(it).copy(today = now().toLocalDate()) }
            coroutineScope {
                val detail = async { catalogRepository.getDetail(target.productId, _state.value.outletId) }
                val window = fetchWindow(rows)
                (detail.await() as? RepositoryResult.Success)?.let { found ->
                    _state.update { it.copy(product = found.data.product, stock = found.data.stock) }
                }
                showWindow(window)
            }
        }
    }

    private fun query(): StockMutationQuery {
        val current = _state.value
        val (start, end) = current.period.range(current.today)
        return StockMutationQuery(target.productId, current.outletId, start, end)
    }

    private suspend fun fetchWindow(rows: Int): RepositoryResult<PagedWindow<StockMutationPage>> {
        val query = query()
        return fetchPagedWindow(rows, MAX_PAGE_SIZE, StockMutationPage::total) { page, limit ->
            stockRepository.getMutations(query, page, limit)
        }
    }

    private fun showWindow(result: RepositoryResult<PagedWindow<StockMutationPage>>) {
        when {
            result is RepositoryResult.Success -> {
                val window = result.data
                val latest = window.pages.last()
                requestedRows = window.requestedRows
                knownTotal = latest.total
                loadedAt = now()
                _state.update {
                    it.copy(
                        card = latest.copy(mutations = emptyList()),
                        mutations = window.pages.flatMap(StockMutationPage::mutations).distinctBy { mutation -> mutation.id },
                        summary = latest.summary,
                        hasMore = window.requestedRows < latest.total,
                        error = null,
                        note = null,
                    ).idle()
                }
            }
            ServerUnavailabilityClassifier.isServerUnavailable(result) &&
                _state.value.card != null && !_state.value.isLoading -> {
                val note = "Tidak tersambung. ${formatDataAsOf(loadedAt?.toString(), now().toLocalDate())}. Stok bisa sudah berubah."
                _state.update { it.copy(note = note).idle() }
            }
            result.isOutletGone() && _state.value.outletId != null -> selectOutlet(null)
            else -> _state.update { it.copy(error = result.stockMessage()).idle() }
        }
    }

    fun dismissError() = _state.update { it.copy(error = null) }

    private fun MutasiStokUiState.idle() = copy(isLoading = false, isRefreshing = false, isLoadingMore = false)

    companion object {
        const val PAGE_SIZE = 50
        const val MAX_PAGE_SIZE = 200
        private const val KEY_PERIOD = "periode"
        private const val KEY_OUTLET = "outlet"

        private fun SavedStateHandle.readPeriod(): MutasiPeriod? {
            val saved = get<ArrayList<String>>(KEY_PERIOD)?.takeIf { it.size == 3 } ?: return null
            return runCatching {
                MutasiPeriod(KeuanganPeriodPreset.valueOf(saved[0]), LocalDate.parse(saved[1]), LocalDate.parse(saved[2]))
            }.getOrNull()
        }

        fun factory(
            target: MutasiStokTarget,
            stockRepository: StockCatalogRepository,
            catalogRepository: ProductCatalogRepository,
            nowMillis: () -> Long,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                MutasiStokViewModel(target, stockRepository, catalogRepository, createSavedStateHandle(), nowMillis)
            }
        }
    }
}
