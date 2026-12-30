package id.dagara.app.ui.produk

import id.dagara.app.data.remote.UserFacingErrorMapper
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.model.CatalogStatusFilter
import id.dagara.app.data.model.ProductCatalogQuery
import id.dagara.app.data.remote.ServerUnavailabilityClassifier
import id.dagara.app.data.repository.ProductCatalogRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.common.viewModelFactory
import id.dagara.app.ui.produk.shared.formatDataAsOf
import java.time.LocalDate
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
internal data class ProdukSummaryState(
    /** Null = belum diketahui. Tidak pernah diganti 0. */
    val activeCount: Long? = null,
    val totalCount: Long? = null,
    val restockCount: Long? = null,
    /** Terisi hanya saat angka berasal dari data tersimpan. */
    val dataAsOf: String? = null,
    val neverLoaded: Boolean = false,
    val loading: Boolean = true,
    val error: String? = null,
) {
    /** Kerangka hanya saat angka belum ada; muat ulang di belakang tetap menampilkan angka lama. */
    val showSkeleton: Boolean get() = loading && activeCount == null
}

internal class ProdukViewModel(
    private val repository: ProductCatalogRepository,
    private val todayProvider: () -> LocalDate = LocalDate::now,
) : ViewModel() {
    private val _state = MutableStateFlow(ProdukSummaryState())
    val state: StateFlow<ProdukSummaryState> = _state.asStateFlow()
    private var job: Job? = null

    /** Angka lama tetap tampil selama memuat. */
    fun refresh() {
        job?.cancel()
        job = viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            val result = repository.getPage(
                query = ProductCatalogQuery(status = CatalogStatusFilter.ALL),
                page = 1,
                limit = 1,
                includeSummary = true,
            )
            val summary = (result as? RepositoryResult.Success)?.data?.summary
            when {
                summary != null -> _state.value = ProdukSummaryState(
                    activeCount = summary.activeCount,
                    totalCount = summary.totalCount,
                    restockCount = summary.restockCount,
                    loading = false,
                )
                ServerUnavailabilityClassifier.isServerUnavailable(result) -> showCached()
                else -> _state.update {
                    it.copy(
                        loading = false,
                        error = (result as? RepositoryResult.Error)?.message ?: "Ringkasan produk gagal dimuat.",
                    )
                }
            }
        }
    }

    private suspend fun showCached() {
        val cached = repository.cachedCounts()
        _state.value = if (cached == null) {
            _state.value.copy(
                neverLoaded = _state.value.activeCount == null,
                loading = false,
                error = UserFacingErrorMapper.unreachableMessage(),
            )
        } else {
            ProdukSummaryState(
                activeCount = cached.data.activeCount,
                restockCount = cached.data.restockCount,
                dataAsOf = "Tidak tersambung. ${formatDataAsOf(cached.savedAt, todayProvider())}.",
                loading = false,
            )
        }
    }

    fun dismissError() = _state.update { it.copy(error = null) }

    companion object {
        fun factory(repository: ProductCatalogRepository): ViewModelProvider.Factory =
            viewModelFactory { ProdukViewModel(repository) }
    }
}
