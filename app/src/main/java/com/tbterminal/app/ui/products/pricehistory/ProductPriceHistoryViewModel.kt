package com.tbterminal.app.ui.products.pricehistory

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.tbterminal.app.data.model.PriceHistoryEntry
import com.tbterminal.app.data.model.Product
import com.tbterminal.app.data.repository.InventoryRepository
import com.tbterminal.app.data.repository.RepositoryResult
import com.tbterminal.app.ui.common.viewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class PriceHistoryFieldFilter(val apiField: String?, val label: String) {
    ALL(null, "Semua"),
    RETAIL("RETAIL", "Harga retail"),
    CONTRACTOR("CONTRACTOR", "Harga kontraktor"),
    TIER("TIER", "Harga grosir"),
}

data class ProductPriceHistoryUiState(
    val productId: String = "",
    val product: Product? = null,
    val selectedFilter: PriceHistoryFieldFilter = PriceHistoryFieldFilter.ALL,
    val entries: List<PriceHistoryEntry> = emptyList(),
    val page: Int = 1,
    val totalPages: Int = 1,
    val total: Long = 0,
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val errorMessage: String? = null,
)

class ProductPriceHistoryViewModel(
    private val inventoryRepository: InventoryRepository,
    private val productId: String,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        ProductPriceHistoryUiState(productId = productId)
    )
    val uiState: StateFlow<ProductPriceHistoryUiState> = _uiState.asStateFlow()

    init {
        loadProductHeader()
        loadHistory(page = 1, append = false)
    }

    fun selectFilter(filter: PriceHistoryFieldFilter) {
        if (_uiState.value.selectedFilter == filter) return
        _uiState.update { it.copy(selectedFilter = filter) }
        loadHistory(page = 1, append = false)
    }

    fun refresh() {
        if (_uiState.value.product == null) {
            loadProductHeader()
        }
        loadHistory(page = 1, append = false)
    }

    fun loadNextPage() {
        val state = _uiState.value
        if (state.isLoading || state.isLoadingMore || state.page >= state.totalPages) return
        loadHistory(page = state.page + 1, append = true)
    }

    private fun loadProductHeader() {
        viewModelScope.launch {
            when (val res = inventoryRepository.getProduct(productId)) {
                is RepositoryResult.Success -> _uiState.update { it.copy(product = res.data) }
                else -> Unit
            }
        }
    }

    private fun loadHistory(page: Int, append: Boolean) {
        viewModelScope.launch {
            _uiState.update { state ->
                state.copy(
                    isLoading = !append,
                    isLoadingMore = append,
                    errorMessage = if (!append) null else state.errorMessage,
                )
            }
            val filterField = _uiState.value.selectedFilter.apiField
            when (
                val result = inventoryRepository.getProductPriceHistory(
                    productId = productId,
                    field = filterField,
                    page = page,
                    limit = PAGE_SIZE,
                )
            ) {
                is RepositoryResult.Success -> {
                    val data = result.data
                    _uiState.update { state ->
                        val merged = if (append) {
                            (state.entries + data.data).distinctBy { it.id }
                        } else {
                            data.data
                        }
                        state.copy(
                            entries = merged,
                            page = data.page,
                            totalPages = data.totalPages.coerceAtLeast(1),
                            total = data.total,
                            isLoading = false,
                            isLoadingMore = false,
                            errorMessage = null,
                        )
                    }
                }
                is RepositoryResult.Error -> {
                    _uiState.update { state ->
                        state.copy(
                            isLoading = false,
                            isLoadingMore = false,
                            errorMessage = result.message,
                        )
                    }
                }
                is RepositoryResult.Exception -> {
                    _uiState.update { state ->
                        state.copy(
                            isLoading = false,
                            isLoadingMore = false,
                            errorMessage = "Riwayat harga gagal dimuat karena koneksi bermasalah.",
                        )
                    }
                }
            }
        }
    }

    companion object {
        private const val PAGE_SIZE = 20

        fun factory(
            inventoryRepository: InventoryRepository,
            productId: String,
        ): ViewModelProvider.Factory = viewModelFactory {
            ProductPriceHistoryViewModel(
                inventoryRepository = inventoryRepository,
                productId = productId,
            )
        }
    }
}
