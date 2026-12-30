package id.dagara.app.ui.kasir.notifikasi

import id.dagara.app.data.remote.UserFacingErrorMapper
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import id.dagara.app.data.model.CatalogSort
import id.dagara.app.data.model.CatalogStatusFilter
import id.dagara.app.data.model.CatalogStockFilter
import id.dagara.app.data.model.CatalogStockStatus
import id.dagara.app.data.model.ProductCatalogItem
import id.dagara.app.data.model.ProductCatalogQuery
import id.dagara.app.data.remote.ServerUnavailabilityClassifier
import id.dagara.app.data.repository.ProductCatalogRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.produk.shared.formatDataAsOf
import id.dagara.app.ui.transaksi.formatQtyClean
import java.time.LocalDate
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
internal data class StokMenipis(val id: String, val name: String, val photoUrl: String?, val stockText: String, val isOut: Boolean)

@Immutable
internal data class KasirNotifikasiUiState(
    val items: List<StokMenipis> = emptyList(),
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val hasMore: Boolean = false,
    /** Terisi saat memakai data di HP karena tidak tersambung. */
    val dataAsOf: String? = null,
    val error: String? = null,
)

/** Barang yang stoknya di bawah minimum toko: dari server saat tersambung, dari HP dengan aturan yang sama saat tidak. */
internal class KasirNotifikasiViewModel(
    private val repository: ProductCatalogRepository,
    private val todayProvider: () -> LocalDate = LocalDate::now,
) : ViewModel() {
    private val _state = MutableStateFlow(KasirNotifikasiUiState())
    val state: StateFlow<KasirNotifikasiUiState> = _state.asStateFlow()

    private var page = 0
    private var loadJob: Job? = null

    fun refresh() {
        loadJob?.cancel()
        _state.update { it.copy(isLoading = it.items.isEmpty(), isLoadingMore = false, error = null) }
        loadJob = viewModelScope.launch { load(1) }
    }

    fun loadMore() {
        if (!_state.value.hasMore || loadJob?.isActive == true) return
        _state.update { it.copy(isLoadingMore = true, error = null) }
        loadJob = viewModelScope.launch { load(page + 1) }
    }

    private suspend fun load(nextPage: Int) {
        when (val result = repository.getPage(RESTOCK_QUERY, nextPage, PAGE_SIZE)) {
            is RepositoryResult.Success -> {
                page = nextPage
                _state.update { old ->
                    val earlier = if (nextPage == 1) emptyList() else old.items
                    KasirNotifikasiUiState(
                        items = (earlier + result.data.items.mapNotNull(ProductCatalogItem::toStokMenipis)).distinctBy { it.id },
                        isLoading = false,
                        hasMore = nextPage < result.data.totalPages,
                    )
                }
            }
            else -> if (ServerUnavailabilityClassifier.isServerUnavailable(result) && nextPage == 1) {
                showCached()
            } else {
                _state.update { it.copy(isLoading = false, isLoadingMore = false, error = (result as? RepositoryResult.Error)?.message ?: LOAD_FAILED) }
            }
        }
    }

    private suspend fun showCached() {
        val cached = repository.cachedRestock()
        _state.value = if (cached == null) {
            KasirNotifikasiUiState(isLoading = false, error = UserFacingErrorMapper.unreachableMessage())
        } else {
            KasirNotifikasiUiState(
                items = cached.data.mapNotNull(ProductCatalogItem::toStokMenipis),
                isLoading = false,
                dataAsOf = "Tidak tersambung. ${formatDataAsOf(cached.savedAt, todayProvider())}.",
            )
        }
    }

    companion object {
        private const val PAGE_SIZE = 50
        private const val LOAD_FAILED = "Notifikasi gagal dimuat. Coba lagi."
        private val RESTOCK_QUERY = ProductCatalogQuery(
            status = CatalogStatusFilter.ACTIVE,
            stock = CatalogStockFilter.RESTOCK,
            sort = CatalogSort.STOCK_RATIO_ASC,
        )

        fun factory(repository: ProductCatalogRepository): ViewModelProvider.Factory =
            viewModelFactory { initializer { KasirNotifikasiViewModel(repository) } }
    }
}

/** `null` bila stoknya tidak diketahui atau sudah aman, jadi tidak pernah ditulis habis karena data kosong. */
internal fun ProductCatalogItem.toStokMenipis(): StokMenipis? {
    val stock = stock?.takeIf { it.status != CatalogStockStatus.SAFE } ?: return null
    val isOut = stock.status == CatalogStockStatus.OUT
    return StokMenipis(
        id = id,
        name = product.productName,
        photoUrl = product.photoUrl,
        stockText = if (isOut) "Stok habis" else "Stok tinggal ${formatQtyClean(stock.quantity)} ${product.unitName}".trim(),
        isOut = isOut,
    )
}
