package id.dagara.app.ui.stockreport

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.model.ProductStock
import id.dagara.app.data.model.StockMovement
import id.dagara.app.data.repository.InventoryRepository
import id.dagara.app.data.repository.ProductCatalogRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.cashier.transactions.stockCardBalancesReconciled
import id.dagara.app.ui.common.viewModelFactory
import java.math.BigDecimal
import java.time.LocalDate
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class ProductStockCardUiState(
    /** `null` selama data produk belum ada. */
    val product: ProductStock? = null,
    val productError: String? = null,
    val period: StockMovementPeriod = StockMovementPeriod.ALL,
    val customDate: String? = null,
    val movements: List<StockMovement> = emptyList(),
    val isLoading: Boolean = true,
    val error: String? = null,
    val reconciled: Boolean? = null,
    val currentStock: BigDecimal? = null,
    val ledgerBalance: BigDecimal? = null,
    val avgCost: BigDecimal? = null,
)

/** Mutasi stok satu produk, dibuka dari Detail produk. Outlet mengikuti stok yang tampil di Detail. */
internal class ProductStockCardViewModel(
    private val productId: String,
    private val catalogRepository: ProductCatalogRepository,
    private val inventoryRepository: InventoryRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(ProductStockCardUiState())
    val state: StateFlow<ProductStockCardUiState> = _state.asStateFlow()
    private var outletId: String? = null
    private var job: Job? = null

    init {
        load()
    }

    fun load() {
        job?.cancel()
        job = viewModelScope.launch {
            if (_state.value.product == null && !loadProduct()) return@launch
            loadMovements()
        }
    }

    fun selectPeriod(period: StockMovementPeriod) {
        require(period != StockMovementPeriod.DATE) { "Gunakan selectDate untuk tanggal tertentu" }
        _state.update { it.copy(period = period, customDate = null) }
        load()
    }

    fun selectDate(date: String) {
        if (runCatching { LocalDate.parse(date) }.isFailure) return
        _state.update { it.copy(period = StockMovementPeriod.DATE, customDate = date) }
        load()
    }

    private suspend fun loadProduct(): Boolean {
        _state.update { it.copy(productError = null) }
        return when (val result = catalogRepository.getDetail(productId)) {
            is RepositoryResult.Success -> {
                val detail = result.data
                outletId = detail.stock?.outletId
                _state.update {
                    it.copy(product = detail.product.copy(quantity = detail.stock?.quantity ?: detail.product.quantity))
                }
                true
            }
            is RepositoryResult.Error -> {
                _state.update { it.copy(productError = result.message) }
                false
            }
            is RepositoryResult.Exception -> {
                _state.update { it.copy(productError = "Mutasi stok butuh internet. Periksa koneksi, lalu coba lagi.") }
                false
            }
        }
    }

    private suspend fun loadMovements() {
        val filter = _state.value
        val (startDate, endDate) = stockMovementDateRange(filter.period, filter.customDate)
        _state.update { it.copy(movements = emptyList(), isLoading = true, error = null, reconciled = null) }
        val result = inventoryRepository.getStockCard(
            productId = productId,
            limit = 100,
            startDate = startDate,
            endDate = endDate,
            outletId = outletId,
        )
        _state.update {
            when (result) {
                is RepositoryResult.Success -> it.copy(
                    movements = result.data.data,
                    isLoading = false,
                    reconciled = result.data.reconciled &&
                        stockCardBalancesReconciled(result.data.currentStock, result.data.ledgerBalance),
                    currentStock = result.data.currentStock,
                    ledgerBalance = result.data.ledgerBalance,
                    avgCost = result.data.avgCost,
                )
                is RepositoryResult.Error -> it.copy(isLoading = false, error = result.message)
                is RepositoryResult.Exception ->
                    it.copy(isLoading = false, error = "Kartu stok gagal dimuat karena koneksi bermasalah.")
            }
        }
    }

    companion object {
        fun factory(
            productId: String,
            catalogRepository: ProductCatalogRepository,
            inventoryRepository: InventoryRepository,
        ): ViewModelProvider.Factory = viewModelFactory {
            ProductStockCardViewModel(productId, catalogRepository, inventoryRepository)
        }
    }
}
