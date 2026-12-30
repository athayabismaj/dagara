package id.dagara.app.ui.produk.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.model.CatalogPriceHistoryPage
import id.dagara.app.data.remote.ServerUnavailabilityClassifier
import id.dagara.app.data.repository.ProductCatalogRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.common.viewModelFactory
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Riwayat harga satu produk (khusus pemilik); tidak meminta apa pun ke server sebelum lembarnya dibuka. */
internal class RiwayatHargaViewModel(
    private val productId: String,
    private val repository: ProductCatalogRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(RiwayatHargaUiState())
    val state: StateFlow<RiwayatHargaUiState> = _state.asStateFlow()
    private var job: Job? = null

    fun open() {
        if (_state.value.isOpen) return
        _state.value = RiwayatHargaUiState(isOpen = true)
        loadFirst()
    }

    fun close() {
        job?.cancel()
        _state.value = RiwayatHargaUiState()
    }

    fun selectFilter(filter: RiwayatHargaFilter) {
        if (filter == _state.value.filter) return
        _state.update { it.copy(filter = filter) }
        loadFirst()
    }

    fun retry() = loadFirst()

    private fun loadFirst() {
        job?.cancel()
        _state.update {
            it.copy(items = emptyList(), page = 0, hasMore = false, isLoading = true, isLoadingMore = false, error = null, loadMoreError = null)
        }
        job = viewModelScope.launch {
            when (val result = request(page = 1)) {
                is RepositoryResult.Success -> showPage(result.data)
                else -> _state.update { it.copy(isLoading = false, error = messageOf(result)) }
            }
        }
    }

    fun loadNextPage() {
        val current = _state.value
        if (!current.hasMore || current.isLoading || current.isLoadingMore) return
        _state.update { it.copy(isLoadingMore = true, loadMoreError = null) }
        job = viewModelScope.launch {
            when (val result = request(page = current.page + 1)) {
                is RepositoryResult.Success -> showPage(result.data)
                else -> _state.update { it.copy(isLoadingMore = false, loadMoreError = messageOf(result)) }
            }
        }
    }

    private suspend fun request(page: Int) =
        repository.getPriceHistory(productId, _state.value.filter.fields, page, PAGE_SIZE)

    /** Riwayat hanya bertambah di depan, jadi pergeseran halaman hanya menghasilkan ganda, bukan baris terlewat. */
    private fun showPage(page: CatalogPriceHistoryPage) = _state.update {
        it.copy(
            items = (it.items + page.items).distinctBy { change -> change.field to change.id },
            page = page.page,
            hasMore = page.page < page.totalPages,
            isLoading = false,
            isLoadingMore = false,
        )
    }

    private fun messageOf(result: RepositoryResult<*>): String = when {
        ServerUnavailabilityClassifier.isServerUnavailable(result) ->
            "Riwayat harga butuh internet. Periksa internet, lalu coba lagi."
        result is RepositoryResult.Error -> result.message
        else -> "Riwayat harga gagal dimuat. Coba lagi."
    }

    companion object {
        const val PAGE_SIZE = 20

        fun factory(productId: String, repository: ProductCatalogRepository): ViewModelProvider.Factory =
            viewModelFactory { RiwayatHargaViewModel(productId, repository) }
    }
}
