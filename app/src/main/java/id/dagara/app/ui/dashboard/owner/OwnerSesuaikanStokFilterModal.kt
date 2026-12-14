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
import id.dagara.app.data.model.StockAdjustment
import java.math.BigDecimal
import java.util.Locale

private val SESUAIKAN_STOK_FILTER_TABLET_BREAKPOINT = 840.dp
internal const val ALL_STOCK_OPNAME_CATEGORIES = "Semua kategori"

internal enum class StockOpnameStatusFilter(val label: String) {
    ALL("Semua"),
    UNCOUNTED("Belum dihitung"),
    MATCHED("Sesuai"),
    DISCREPANCY("Ada selisih")
}

internal enum class StockOpnameSortOrder(val label: String) {
    NAME_ASC("Nama A\u2013Z"),
    DISCREPANCY_DESC("Selisih terbesar"),
    STOCK_ASC("Stok terendah"),
    UNCOUNTED_FIRST("Prioritas hitung")
}

@Immutable
internal data class OwnerSesuaikanStokFilterDraftState(
    val category: String = ALL_STOCK_OPNAME_CATEGORIES,
    val statusFilter: StockOpnameStatusFilter = StockOpnameStatusFilter.ALL,
    val sortOrder: StockOpnameSortOrder = StockOpnameSortOrder.NAME_ASC
)

internal fun filterAndSortOwnerStockOpname(
    products: List<ProductStock>,
    latestAdjustmentsByProductId: Map<String, StockAdjustment>,
    searchQuery: String,
    category: String,
    statusFilter: StockOpnameStatusFilter,
    sortOrder: StockOpnameSortOrder
): List<ProductStock> {
    val trimmedQuery = searchQuery.trim()
    val filtered = products
        .asSequence()
        .filter { it.isActive }
        .filter { product ->
            category == ALL_STOCK_OPNAME_CATEGORIES ||
                product.categoryName.equals(category, ignoreCase = true)
        }
        .filter { product ->
            val latest = latestAdjustmentsByProductId[product.productId]
            when (statusFilter) {
                StockOpnameStatusFilter.ALL -> true
                StockOpnameStatusFilter.UNCOUNTED -> latest == null
                StockOpnameStatusFilter.MATCHED ->
                    latest != null && latest.difference.compareTo(BigDecimal.ZERO) == 0
                StockOpnameStatusFilter.DISCREPANCY ->
                    latest != null && latest.difference.compareTo(BigDecimal.ZERO) != 0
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
        StockOpnameSortOrder.NAME_ASC -> filtered.sortedBy { it.productName.lowercase(Locale.ROOT) }
        StockOpnameSortOrder.DISCREPANCY_DESC -> filtered.sortedWith(
            compareByDescending<ProductStock> { product ->
                latestAdjustmentsByProductId[product.productId]?.difference?.abs() ?: BigDecimal("-1")
            }.thenBy { it.productName.lowercase(Locale.ROOT) }
        )
        StockOpnameSortOrder.STOCK_ASC -> filtered.sortedWith(
            compareBy<ProductStock> { it.quantity }
                .thenBy { it.productName.lowercase(Locale.ROOT) }
        )
        StockOpnameSortOrder.UNCOUNTED_FIRST -> filtered.sortedWith(
            compareBy<ProductStock> { product ->
                if (latestAdjustmentsByProductId[product.productId] == null) 0 else 1
            }.thenBy { it.productName.lowercase(Locale.ROOT) }
        )
    }
}

@Composable
internal fun OwnerSesuaikanStokFilterModal(
    availableCategories: List<String>,
    selectedCategory: String,
    selectedStatus: StockOpnameStatusFilter,
    selectedSort: StockOpnameSortOrder,
    onDismiss: () -> Unit,
    onApplyFilter: (
        category: String,
        status: StockOpnameStatusFilter,
        sortOrder: StockOpnameSortOrder
    ) -> Unit
) {
    var draft by remember(selectedCategory, selectedStatus, selectedSort) {
        mutableStateOf(
            OwnerSesuaikanStokFilterDraftState(
                category = selectedCategory,
                statusFilter = selectedStatus,
                sortOrder = selectedSort
            )
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isTablet = maxWidth >= SESUAIKAN_STOK_FILTER_TABLET_BREAKPOINT
        val availableHeight = maxHeight

        FilterSheetContainer(
            title = "Filter sesuaikan stok",
            isTablet = isTablet,
            availableHeight = availableHeight,
            onDismiss = onDismiss,
            sheetTestTag = "stock-adjustment-filter-modal",
            closeTestTag = "stock-adjustment-filter-close",
            maxPhoneHeightFraction = OWNER_FILTER_MAX_PHONE_HEIGHT_FRACTION,
            footer = {
                FilterFooter(
                    isTablet = isTablet,
                    onReset = { draft = OwnerSesuaikanStokFilterDraftState() },
                    onApply = {
                        onApplyFilter(
                            draft.category,
                            draft.statusFilter,
                            draft.sortOrder
                        )
                    },
                    resetTestTag = "stock-adjustment-filter-reset",
                    applyTestTag = "stock-adjustment-filter-apply"
                )
            }
        ) {
            val sectionSpacing = if (isTablet) 24.dp else 28.dp

            FilterSection(
                label = "Status opname",
                columns = 2,
                options = StockOpnameStatusFilter.entries.map { status ->
                    SalesFilterChipOption(
                        id = status.name,
                        label = status.label,
                        selected = draft.statusFilter == status,
                        testTag = "stock-adjustment-filter-status-${status.name.lowercase(Locale.ROOT)}",
                        onClick = { draft = draft.copy(statusFilter = status) }
                    )
                }
            )

            Spacer(modifier = Modifier.height(sectionSpacing))

            FilterSection(
                label = "Urutkan",
                columns = 2,
                options = StockOpnameSortOrder.entries.map { order ->
                    SalesFilterChipOption(
                        id = order.name,
                        label = order.label,
                        selected = draft.sortOrder == order,
                        testTag = "stock-adjustment-filter-sort-${order.name.lowercase(Locale.ROOT)}",
                        onClick = { draft = draft.copy(sortOrder = order) }
                    )
                }
            )

            if (availableCategories.size > 1) {
                Spacer(modifier = Modifier.height(sectionSpacing))

                FilterSection(
                    label = "Kategori",
                    columns = 2,
                    options = availableCategories.map { category ->
                        SalesFilterChipOption(
                            id = category,
                            label = category,
                            selected = draft.category == category,
                            testTag = if (category == ALL_STOCK_OPNAME_CATEGORIES) {
                                "stock-adjustment-filter-category-all"
                            } else {
                                "stock-adjustment-filter-category-$category"
                            },
                            onClick = { draft = draft.copy(category = category) }
                        )
                    }
                )
            }
        }
    }
}
