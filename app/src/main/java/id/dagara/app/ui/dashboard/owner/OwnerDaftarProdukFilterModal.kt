package id.dagara.app.ui.dashboard.owner

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import id.dagara.app.data.model.ProductStock
import id.dagara.app.ui.products.ALL_PRODUCT_CATEGORIES
import java.util.Locale

private val PRODUCT_FILTER_TABLET_BREAKPOINT = 840.dp

internal enum class ProductStatusFilter(val label: String) {
    ALL("Semua"),
    ACTIVE("Aktif"),
    INACTIVE("Nonaktif")
}

internal enum class ProductStockFilter(val label: String) {
    ALL("Semua"),
    LOW_STOCK("Perlu restok"),
    SAFE("Stok aman")
}

internal enum class ProductSortOrder(val label: String) {
    NAME_ASC("Nama A\u2013Z"),
    NAME_DESC("Nama Z\u2013A"),
    PRICE_DESC("Harga tertinggi"),
    PRICE_ASC("Harga terendah"),
    STOCK_ASC("Stok terendah")
}

@Immutable
internal data class ProductFilterDraftState(
    val category: String = ALL_PRODUCT_CATEGORIES,
    val statusFilter: ProductStatusFilter = ProductStatusFilter.ALL,
    val stockFilter: ProductStockFilter = ProductStockFilter.ALL,
    val sortOrder: ProductSortOrder = ProductSortOrder.NAME_ASC
)

internal fun filterAndSortOwnerProducts(
    products: List<ProductStock>,
    searchQuery: String,
    category: String,
    statusFilter: ProductStatusFilter,
    stockFilter: ProductStockFilter,
    sortOrder: ProductSortOrder
): List<ProductStock> {
    val trimmedQuery = searchQuery.trim()
    val filtered = products
        .asSequence()
        .filter { product ->
            category == ALL_PRODUCT_CATEGORIES ||
                product.categoryName.equals(category, ignoreCase = true)
        }
        .filter { product ->
            when (statusFilter) {
                ProductStatusFilter.ALL -> true
                ProductStatusFilter.ACTIVE -> product.isActive
                ProductStatusFilter.INACTIVE -> !product.isActive
            }
        }
        .filter { product ->
            when (stockFilter) {
                ProductStockFilter.ALL -> true
                ProductStockFilter.LOW_STOCK -> product.quantity <= product.minStock
                ProductStockFilter.SAFE -> product.quantity > product.minStock
            }
        }
        .filter { product ->
            if (trimmedQuery.isEmpty()) {
                true
            } else {
                product.productName.contains(trimmedQuery, ignoreCase = true) ||
                    product.sku.contains(trimmedQuery, ignoreCase = true) ||
                    product.categoryName.contains(trimmedQuery, ignoreCase = true)
            }
        }
        .toList()

    return when (sortOrder) {
        ProductSortOrder.NAME_ASC -> filtered.sortedBy { it.productName.lowercase(Locale.ROOT) }
        ProductSortOrder.NAME_DESC -> filtered.sortedByDescending { it.productName.lowercase(Locale.ROOT) }
        ProductSortOrder.PRICE_DESC -> filtered.sortedWith(
            compareByDescending<ProductStock> { it.priceRetail }
                .thenBy { it.productName.lowercase(Locale.ROOT) }
        )
        ProductSortOrder.PRICE_ASC -> filtered.sortedWith(
            compareBy<ProductStock> { it.priceRetail }
                .thenBy { it.productName.lowercase(Locale.ROOT) }
        )
        ProductSortOrder.STOCK_ASC -> filtered.sortedWith(
            compareBy<ProductStock> { it.quantity }
                .thenBy { it.productName.lowercase(Locale.ROOT) }
        )
    }
}

@Composable
internal fun OwnerDaftarProdukFilterModal(
    availableCategories: List<String>,
    selectedCategory: String,
    selectedStatus: ProductStatusFilter,
    selectedStock: ProductStockFilter,
    selectedSort: ProductSortOrder,
    onDismiss: () -> Unit,
    onApplyFilter: (String, ProductStatusFilter, ProductStockFilter, ProductSortOrder) -> Unit
) {
    var draft by remember(selectedCategory, selectedStatus, selectedStock, selectedSort) {
        mutableStateOf(
            ProductFilterDraftState(
                category = selectedCategory,
                statusFilter = selectedStatus,
                stockFilter = selectedStock,
                sortOrder = selectedSort
            )
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isTablet = maxWidth >= PRODUCT_FILTER_TABLET_BREAKPOINT
        val availableHeight = maxHeight

        FilterSheetContainer(
            title = "Filter produk",
            isTablet = isTablet,
            availableHeight = availableHeight,
            onDismiss = onDismiss,
            sheetTestTag = "product-filter-modal",
            closeTestTag = "product-filter-close",
            maxPhoneHeightFraction = OWNER_FILTER_MAX_PHONE_HEIGHT_FRACTION,
            footer = {
                FilterFooter(
                    isTablet = isTablet,
                    onReset = { draft = ProductFilterDraftState() },
                    onApply = {
                        onApplyFilter(
                            draft.category,
                            draft.statusFilter,
                            draft.stockFilter,
                            draft.sortOrder
                        )
                    },
                    resetTestTag = "product-filter-reset",
                    applyTestTag = "product-filter-apply"
                )
            }
        ) {
            val sectionSpacing = if (isTablet) 24.dp else 28.dp

            FilterSection(
                label = "Status produk",
                columns = 3,
                options = ProductStatusFilter.entries.map { status ->
                    SalesFilterChipOption(
                        id = status.name,
                        label = status.label,
                        selected = draft.statusFilter == status,
                        testTag = "product-filter-status-${status.name.lowercase(Locale.ROOT)}",
                        onClick = { draft = draft.copy(statusFilter = status) }
                    )
                }
            )

            Spacer(modifier = Modifier.height(sectionSpacing))

            FilterSection(
                label = "Kondisi stok",
                columns = 3,
                options = ProductStockFilter.entries.map { stock ->
                    SalesFilterChipOption(
                        id = stock.name,
                        label = stock.label,
                        selected = draft.stockFilter == stock,
                        testTag = "product-filter-stock-${stock.name.lowercase(Locale.ROOT)}",
                        onClick = { draft = draft.copy(stockFilter = stock) }
                    )
                }
            )

            Spacer(modifier = Modifier.height(sectionSpacing))

            val categoryOptions = remember(availableCategories) {
                availableCategories.ifEmpty { listOf(ALL_PRODUCT_CATEGORIES) }
            }
            FilterSection(
                label = "Kategori produk",
                columns = 2,
                options = categoryOptions.map { cat ->
                    val label = if (cat == ALL_PRODUCT_CATEGORIES) "Semua kategori" else cat
                    SalesFilterChipOption(
                        id = cat,
                        label = label,
                        selected = draft.category == cat,
                        testTag = "product-category-option-$cat",
                        onClick = { draft = draft.copy(category = cat) }
                    )
                }
            )

            Spacer(modifier = Modifier.height(sectionSpacing))

            FilterSection(
                label = "Urutkan",
                columns = 2,
                options = ProductSortOrder.entries.mapIndexed { index, order ->
                    SalesFilterChipOption(
                        id = order.name,
                        label = order.label,
                        selected = draft.sortOrder == order,
                        span = if (index == ProductSortOrder.entries.lastIndex &&
                            ProductSortOrder.entries.size % 2 == 1
                        ) 2 else 1,
                        testTag = "product-filter-sort-${order.name.lowercase(Locale.ROOT)}",
                        onClick = { draft = draft.copy(sortOrder = order) }
                    )
                }
            )
        }
    }
}
