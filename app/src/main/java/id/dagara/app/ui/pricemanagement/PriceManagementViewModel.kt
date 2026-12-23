package id.dagara.app.ui.pricemanagement

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.model.Product
import id.dagara.app.data.model.ProductCategory
import id.dagara.app.data.model.ProductStock
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.model.UpdateProductCommand
import id.dagara.app.data.repository.InventoryRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.math.BigDecimal

data class PriceManagementUiState(
    val products: List<ProductStock> = emptyList(),
    val categories: List<ProductCategory> = emptyList(),
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val error: String? = null,
    val actionMessage: String? = null,
    val searchQuery: String = "",
    val selectedCategory: String = ALL_PRICE_CATEGORIES,
    val currentPage: Int = 1,
    val totalPages: Int = 1,
    val hasMorePages: Boolean = false,
    val totalProducts: Long = 0,
    val pageSize: Int = 20,
    
    // Dialog State
    val selectedProductStock: ProductStock? = null,
    val selectedProductDetail: Product? = null,
    val isDetailLoading: Boolean = false,
    val lastUpdatedProduct: Product? = null,
) {
    val visibleProducts: List<ProductStock>
        get() = if (selectedCategory == ALL_PRICE_CATEGORIES) {
            products
        } else {
            products.filter { product -> product.categoryName == selectedCategory }
        }

    val availableCategories: List<String>
        get() = listOf(ALL_PRICE_CATEGORIES) + categories
            .map(ProductCategory::name)
            .filter(String::isNotBlank)
            .distinct()
            .sorted()
}

internal const val ALL_PRICE_CATEGORIES = "Semua kategori"

class PriceManagementViewModel(
    private val inventoryRepository: InventoryRepository,
    /** Terisi bila hanya mengedit satu produk (dari Detail produk); daftar harga tidak dimuat. */
    private val editProductId: String? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(PriceManagementUiState())
    val uiState: StateFlow<PriceManagementUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null

    init {
        if (editProductId == null) {
            loadCategories()
            loadProducts()
        } else {
            openProduct(editProductId)
        }
    }

    /** Membuka formulir harga langsung dari id produk. */
    fun openProduct(productId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            val result = inventoryRepository.getProductDetail(productId)
            val stock = (result as? RepositoryResult.Success)?.data?.stock
            if (stock != null) {
                _uiState.update { it.copy(isLoading = false) }
                openPriceDialog(stock)
            } else {
                val message = (result as? RepositoryResult.Error)?.message
                    ?: "Data harga gagal dimuat. Periksa koneksi, lalu coba lagi."
                _uiState.update { it.copy(isLoading = false, error = message) }
            }
        }
    }

    private fun loadCategories() {
        viewModelScope.launch {
            when (val result = inventoryRepository.getCategories()) {
                is RepositoryResult.Success -> {
                    _uiState.update { it.copy(categories = result.data) }
                }
                is RepositoryResult.Error,
                is RepositoryResult.Exception -> Unit
            }
        }
    }

    fun loadProducts(page: Int = 1) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            
            val result = inventoryRepository.getProductStocks(
                page = page,
                limit = 20,
                search = _uiState.value.searchQuery.takeIf { it.isNotBlank() }
            )
            
            when (result) {
                is RepositoryResult.Success -> {
                    _uiState.update {
                        it.copy(
                            products = result.data.data,
                            currentPage = result.data.page,
                            totalPages = result.data.totalPages,
                            hasMorePages = result.data.page < result.data.totalPages,
                            totalProducts = result.data.total,
                            isLoading = false
                        )
                    }
                }
                is RepositoryResult.Error -> {
                    _uiState.update { it.copy(isLoading = false, error = result.message) }
                }
                is RepositoryResult.Exception -> {
                    _uiState.update { it.copy(isLoading = false, error = "Koneksi ke server gagal.") }
                }
            }
        }
    }

    fun onSearchQueryChanged(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(500) // Debounce
            loadProducts(page = 1)
        }
    }

    fun onCategorySelected(category: String) {
        _uiState.update { it.copy(selectedCategory = category) }
    }

    fun nextPage() {
        if (_uiState.value.hasMorePages) {
            loadProducts(_uiState.value.currentPage + 1)
        }
    }

    fun previousPage() {
        if (_uiState.value.currentPage > 1) {
            loadProducts(_uiState.value.currentPage - 1)
        }
    }
    
    fun clearActionMessage() {
        _uiState.update { it.copy(actionMessage = null) }
    }

    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }

    fun openPriceDialog(productStock: ProductStock) {
        _uiState.update { 
            it.copy(
                selectedProductStock = productStock,
                selectedProductDetail = null,
                isDetailLoading = true,
                error = null
            ) 
        }
        
        viewModelScope.launch {
            when (val result = inventoryRepository.getProduct(productStock.productId)) {
                is RepositoryResult.Success -> {
                    _uiState.update {
                        it.copy(
                            selectedProductDetail = result.data,
                            isDetailLoading = false
                        )
                    }
                }
                else -> {
                    _uiState.update {
                        it.copy(
                            isDetailLoading = false,
                            selectedProductStock = null,
                            error = if (editProductId != null) "Data harga gagal dimuat. Coba lagi." else it.error,
                            actionMessage = "Gagal memuat detail produk."
                        )
                    }
                }
            }
        }
    }

    fun closePriceDialog() {
        _uiState.update { 
            it.copy(
                selectedProductStock = null, 
                selectedProductDetail = null,
                isDetailLoading = false,
                error = null
            ) 
        }
    }

    fun updatePrice(
        priceBuy: BigDecimal,
        priceRetail: BigDecimal,
        priceContractor: BigDecimal,
        discount: BigDecimal,
        priceTiers: List<id.dagara.app.data.model.ProductPriceTier> = emptyList()
    ) {
        val detail = _uiState.value.selectedProductDetail ?: return
        
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, error = null) }
            
            val command = UpdateProductCommand(
                sku = detail.sku,
                categoryId = detail.categoryId,
                baseUnitId = detail.baseUnitId,
                name = detail.name,
                priceBuy = priceBuy,
                priceRetail = priceRetail,
                priceContractor = priceContractor,
                discount = discount,
                catalogDiscountType = detail.catalogDiscountType,
                catalogDiscountValue = detail.catalogDiscountValue,
                minStock = detail.minStock,
                secondaryUnitId = detail.secondaryUnitId,
                secondaryUnitFactor = detail.secondaryUnitFactor,
                priceTiers = priceTiers
            )
            
            when (val result = inventoryRepository.updateProduct(detail.id, command)) {
                is RepositoryResult.Success -> {
                    val updated = result.data
                    _uiState.update { state ->
                        val updatedList = state.products.map { item ->
                            if (item.productId == updated.id) {
                                item.copy(
                                    priceBuy = updated.priceBuy,
                                    priceRetail = updated.priceRetail,
                                    priceContractor = updated.priceContractor,
                                    discount = updated.discount,
                                    priceTiers = updated.priceTiers
                                )
                            } else {
                                item
                            }
                        }
                        state.copy(
                            products = updatedList,
                            isSaving = false,
                            selectedProductStock = null,
                            selectedProductDetail = null,
                            error = null,
                            lastUpdatedProduct = updated,
                            actionMessage = "Harga untuk ${detail.name} berhasil diperbarui!"
                        )
                    }
                    if (editProductId == null) loadProducts(_uiState.value.currentPage)
                }
                is RepositoryResult.Error -> {
                    _uiState.update { 
                        it.copy(
                            isSaving = false,
                            error = result.message
                        ) 
                    }
                }
                is RepositoryResult.Exception -> {
                    _uiState.update { 
                        it.copy(
                            isSaving = false,
                            error = "Koneksi bermasalah saat menyimpan harga."
                        ) 
                    }
                }
            }
        }
    }

    companion object {
        fun factory(
            inventoryRepository: InventoryRepository,
            editProductId: String? = null,
        ): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return PriceManagementViewModel(inventoryRepository, editProductId) as T
                }
            }
        }
    }
}
