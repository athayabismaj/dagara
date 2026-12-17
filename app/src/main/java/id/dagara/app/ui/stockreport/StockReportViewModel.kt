package id.dagara.app.ui.stockreport

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.repository.InventoryRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.common.viewModelFactory
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import id.dagara.app.ui.cashier.transactions.stockCardBalancesReconciled
import java.time.LocalDate

class StockReportViewModel(
    private val inventoryRepository: InventoryRepository,
    initialLowStockOnly: Boolean = false,
) : ViewModel() {
    private val _uiState = MutableStateFlow(StockReportUiState(lowStockOnly = initialLowStockOnly))
    val uiState: StateFlow<StockReportUiState> = _uiState.asStateFlow()
    private var searchJob: Job? = null
    private var stockCardJob: Job? = null

    init {
        loadOutlets()
        loadCategories()
        loadStocks()
    }

    private fun loadOutlets() {
        viewModelScope.launch {
            val result = runCatching { inventoryRepository.getOutlets() }.getOrNull()
            if (result is RepositoryResult.Success) {
                val active = result.data.filter { it.isActive }.ifEmpty { result.data }
                _uiState.update { state ->
                    val chosen = state.selectedOutletId?.takeIf { id -> active.any { it.id == id } }
                        ?: active.firstOrNull()?.id
                    state.copy(outlets = active, selectedOutletId = chosen)
                }
            }
        }
    }

    private fun loadCategories() {
        viewModelScope.launch {
            val result = runCatching { inventoryRepository.getCategories() }.getOrNull()
            if (result is RepositoryResult.Success) {
                _uiState.update { it.copy(categories = result.data) }
            }
        }
    }

    fun loadStocks(page: Int = _uiState.value.page) {
        viewModelScope.launch {
            val state = _uiState.value
            val safePage = page.coerceAtLeast(1)
            _uiState.update { it.copy(isLoading = true, page = safePage, errorMessage = null) }
            when (
                val result = inventoryRepository.getProductStocks(
                    page = safePage,
                    limit = state.pageSize,
                    search = state.searchQuery.trim().takeIf(String::isNotBlank),
                    outletId = state.selectedOutletId,
                    lowStock = if (state.lowStockOnly) true else null,
                )
            ) {
                is RepositoryResult.Success -> {
                    val pageData = result.data
                    _uiState.update {
                        it.copy(
                            stocks = pageData.data,
                            page = pageData.page,
                            totalPages = pageData.totalPages.coerceAtLeast(1),
                            totalProducts = pageData.total,
                            isLoading = false
                        )
                    }
                }
                is RepositoryResult.Error -> setError(result.message)
                is RepositoryResult.Exception -> setError("Laporan stok gagal dimuat karena koneksi bermasalah.")
            }
        }
    }

    fun refresh() = loadStocks(_uiState.value.page)

    fun onSearchChanged(query: String) {
        _uiState.update { it.copy(searchQuery = query, page = 1, errorMessage = null) }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(300)
            loadStocks(page = 1)
        }
    }

    fun onCategoryFilterChanged(categoryName: String?) {
        _uiState.update { it.copy(categoryFilter = categoryName) }
    }

    fun onOutletSelected(outletId: String) {
        if (_uiState.value.selectedOutletId == outletId) return
        val selectedProductId = _uiState.value.selectedProductId
        _uiState.update { it.copy(selectedOutletId = outletId, page = 1) }
        loadStocks(page = 1)
        if (selectedProductId != null) {
            loadStockCard(selectedProductId)
        }
    }

    fun onLowStockFilterChanged(lowStockOnly: Boolean) {
        if (_uiState.value.lowStockOnly == lowStockOnly) return
        _uiState.update { it.copy(lowStockOnly = lowStockOnly, page = 1) }
        loadStocks(page = 1)
    }

    fun selectProduct(productId: String) {
        _uiState.update {
            it.copy(
                selectedProductId = productId,
            )
        }
        loadStockCard(productId)
    }

    fun clearSelectedProduct() {
        stockCardJob?.cancel()
        _uiState.update {
            it.copy(
                selectedProductId = null,
                stockMovements = emptyList(),
                isCardLoading = false,
                cardErrorMessage = null,
                cardReconciled = null,
            )
        }
    }

    fun selectMovementPeriod(period: StockMovementPeriod) {
        require(period != StockMovementPeriod.DATE) { "Use selectMovementDate for a calendar date" }
        setGlobalMovementFilter(period, null)
    }

    fun selectMovementDate(date: String) {
        if (runCatching { LocalDate.parse(date) }.isFailure) return
        setGlobalMovementFilter(StockMovementPeriod.DATE, date)
    }

    private fun setGlobalMovementFilter(period: StockMovementPeriod, date: String?) {
        val currentProductId = _uiState.value.selectedProductId
        stockCardJob?.cancel()
        _uiState.update {
            it.copy(
                movementPeriod = period,
                customMovementDate = date,
                stockMovements = emptyList(),
                isCardLoading = false,
                cardErrorMessage = null,
                cardReconciled = null,
            )
        }
        if (currentProductId != null) {
            loadStockCard(currentProductId)
        }
    }

    private fun loadStockCard(productId: String) {
        stockCardJob?.cancel()
        val filter = _uiState.value
        val (startDate, endDate) = stockMovementDateRange(filter.movementPeriod, filter.customMovementDate)
        _uiState.update {
            it.copy(
                stockMovements = emptyList(),
                isCardLoading = true,
                cardErrorMessage = null,
                cardReconciled = null,
            )
        }
        stockCardJob = viewModelScope.launch {
            fun isCurrent(state: StockReportUiState) =
                state.selectedProductId == productId &&
                    state.movementPeriod == filter.movementPeriod &&
                    state.customMovementDate == filter.customMovementDate

            when (
                val result = inventoryRepository.getStockCard(
                    productId = productId,
                    limit = 100,
                    startDate = startDate,
                    endDate = endDate,
                    outletId = filter.selectedOutletId,
                )
            ) {
                is RepositoryResult.Success -> _uiState.update { state ->
                    if (!isCurrent(state)) state else state.copy(
                        stockMovements = result.data.data,
                        isCardLoading = false,
                        cardReconciled = result.data.reconciled && stockCardBalancesReconciled(
                            result.data.currentStock, result.data.ledgerBalance
                        ),
                        cardCurrentStock = result.data.currentStock,
                        cardLedgerBalance = result.data.ledgerBalance,
                        cardAvgCost = result.data.avgCost,
                    )
                }
                is RepositoryResult.Error -> _uiState.update { state ->
                    if (!isCurrent(state)) state else state.copy(
                        isCardLoading = false,
                        cardErrorMessage = result.message,
                    )
                }
                is RepositoryResult.Exception -> _uiState.update { state ->
                    if (!isCurrent(state)) state else state.copy(
                        isCardLoading = false,
                        cardErrorMessage = "Kartu stok gagal dimuat karena koneksi bermasalah.",
                    )
                }
            }
        }
    }

    fun previousPage() {
        val state = _uiState.value
        if (state.page > 1 && !state.isLoading) loadStocks(state.page - 1)
    }

    fun nextPage() {
        val state = _uiState.value
        if (state.page < state.totalPages && !state.isLoading) loadStocks(state.page + 1)
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    private fun setError(message: String) {
        _uiState.update { it.copy(isLoading = false, errorMessage = message) }
    }

    companion object {
        fun factory(
            inventoryRepository: InventoryRepository,
            initialLowStockOnly: Boolean = false,
        ): ViewModelProvider.Factory {
            return viewModelFactory { StockReportViewModel(inventoryRepository, initialLowStockOnly) }
        }
    }
}
