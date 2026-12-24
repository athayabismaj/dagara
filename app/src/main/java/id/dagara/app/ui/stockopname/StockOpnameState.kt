package id.dagara.app.ui.stockopname

import id.dagara.app.data.model.OutletSummary
import id.dagara.app.data.model.ProductCategory
import id.dagara.app.data.model.ProductStock
import id.dagara.app.data.model.StockAdjustment
import java.math.BigDecimal
import java.time.LocalDate

data class StockOpnameUiState(
    val products: List<ProductStock> = emptyList(),
    val categories: List<ProductCategory> = emptyList(),
    val outlets: List<OutletSummary> = emptyList(),
    val selectedOutletId: String? = null,
    val latestAdjustmentsByProductId: Map<String, StockAdjustment> = emptyMap(),
    val selectedProduct: ProductStock? = null,
    val searchQuery: String = "",
    val categoryFilter: String? = null,
    val actualQtyInput: String = "",
    val unitCostInput: String = "",
    val notesInput: String = "",
    val openingDateInput: String = LocalDate.now().toString(),
    val adjustmentType: StockAdjustmentType = StockAdjustmentType.OPNAME,
    val currentPage: Int = 1,
    val page: Int = 1,
    val totalPages: Int = 1,
    val totalProducts: Long = 0L,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val loadMoreError: String? = null,
    val isSubmitting: Boolean = false,
    val versionConflictMessage: String? = null,
    val errorMessage: String? = null,
    val message: String? = null
) {
    val actualQty: BigDecimal?
        get() = actualQtyInput.toBigDecimalOrNull()

    val difference: BigDecimal?
        get() = selectedProduct?.let { product -> actualQty?.subtract(product.quantity) }

    /** Nama outlet asal stok [product]; `null` bila hanya ada satu outlet. */
    fun outletNameOf(product: ProductStock): String? =
        outlets.takeIf { it.size > 1 }?.firstOrNull { it.id == (product.outletId ?: selectedOutletId) }?.name

    val requiresUnitCostForOpening: Boolean
        get() = adjustmentType == StockAdjustmentType.OPENING_BALANCE

    val allowsOptionalUnitCost: Boolean
        get() = (adjustmentType == StockAdjustmentType.OPNAME || adjustmentType == StockAdjustmentType.CORRECTION) &&
            (difference?.compareTo(BigDecimal.ZERO) ?: 0) > 0

    val categoryOptions: List<String>
        get() = (categories.map(ProductCategory::name) + products.map(ProductStock::categoryName))
            .map(String::trim)
            .filter(String::isNotBlank)
            .distinct()
            .sorted()

    val tableProducts: List<ProductStock>
        get() = products.filter { product ->
            categoryFilter == null || product.categoryName == categoryFilter
        }

    val tablePage: Int
        get() = currentPage.coerceIn(1, totalTablePages)

    val tablePageProducts: List<ProductStock>
        get() = tableProducts
            .drop((tablePage - 1) * STOCK_OPNAME_TABLE_PAGE_SIZE)
            .take(STOCK_OPNAME_TABLE_PAGE_SIZE)

    val totalTableProducts: Int
        get() = tableProducts.size

    val totalTablePages: Int
        get() = ((totalTableProducts + STOCK_OPNAME_TABLE_PAGE_SIZE - 1) / STOCK_OPNAME_TABLE_PAGE_SIZE)
            .coerceAtLeast(1)

    val tableStartIndex: Int
        get() = if (totalTableProducts == 0) 0 else ((tablePage - 1) * STOCK_OPNAME_TABLE_PAGE_SIZE) + 1

    val tableEndIndex: Int
        get() = minOf(tablePage * STOCK_OPNAME_TABLE_PAGE_SIZE, totalTableProducts)
}

enum class StockAdjustmentType(
    val apiValue: String,
    val label: String,
    val description: String
) {
    OPNAME("OPNAME", "Opname", "Hasil hitung fisik rutin"),
    CORRECTION("CORRECTION", "Koreksi", "Perbaikan data administrasi"),
    DAMAGE("DAMAGE", "Rusak/Retur", "Barang rusak atau retur supplier"),
    OPENING_BALANCE("OPENING_BALANCE", "Saldo Awal", "Stok awal sebelum operasional")
}

internal const val STOCK_OPNAME_PAGE_SIZE = 50
internal const val STOCK_OPNAME_TABLE_PAGE_SIZE = 10
internal const val STOCK_OPNAME_ADJUSTMENT_LOOKUP_LIMIT = 100

internal fun String.quantityInput(): String {
    return filter { char -> char.isDigit() || char == '.' || char == ',' }
        .replace(',', '.')
}
