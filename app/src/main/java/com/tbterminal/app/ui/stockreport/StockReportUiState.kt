package com.tbterminal.app.ui.stockreport

import com.tbterminal.app.data.model.OutletSummary
import com.tbterminal.app.data.model.ProductCategory
import com.tbterminal.app.data.model.ProductStock
import com.tbterminal.app.data.model.StockMovement
import java.math.BigDecimal

data class StockReportUiState(
    val stocks: List<ProductStock> = emptyList(),
    val searchQuery: String = "",
    val categoryFilter: String? = null,
    val outlets: List<OutletSummary> = emptyList(),
    val selectedOutletId: String? = null,
    val lowStockOnly: Boolean = false,
    val page: Int = 1,
    val totalPages: Int = 1,
    val totalProducts: Long = 0,
    val pageSize: Int = 20,
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val selectedProductId: String? = null,
    val movementPeriod: StockMovementPeriod = StockMovementPeriod.DAY,
    val customMovementDate: String? = null,
    val stockMovements: List<StockMovement> = emptyList(),
    val isCardLoading: Boolean = false,
    val cardErrorMessage: String? = null,
    val cardReconciled: Boolean? = null,
    val cardCurrentStock: BigDecimal? = null,
    val cardLedgerBalance: BigDecimal? = null,
    val cardAvgCost: BigDecimal? = null,
    val categories: List<ProductCategory> = emptyList()
) {
    val categoryOptions: List<String>
        get() = (categories.map(ProductCategory::name) + stocks.map(ProductStock::categoryName))
            .map(String::trim)
            .filter(String::isNotBlank)
            .distinct()
            .sorted()

    val visibleStocks: List<ProductStock>
        get() = stocks.filter { stock ->
            categoryFilter == null || stock.categoryName == categoryFilter
        }

    val pageStockValue: BigDecimal
        get() = visibleStocks.fold(BigDecimal.ZERO) { total, stock ->
            total.add(stock.quantity.coerceAtLeast(BigDecimal.ZERO).multiply(stock.effectiveAvgCost ?: BigDecimal.ZERO))
        }

    val hasAnyHpp: Boolean
        get() = visibleStocks.any { it.effectiveAvgCost != null }

    val pageLowStockCount: Int
        get() = visibleStocks.count { it.quantity > BigDecimal.ZERO && it.quantity <= it.minStock }

    val pageOutOfStockCount: Int
        get() = visibleStocks.count { it.quantity <= BigDecimal.ZERO }
}
