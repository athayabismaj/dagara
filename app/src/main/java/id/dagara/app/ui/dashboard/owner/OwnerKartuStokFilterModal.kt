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
import id.dagara.app.ui.components.HistoryDatePickerDialog
import id.dagara.app.ui.stockreport.StockMovementPeriod
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val STOCK_CARD_FILTER_TABLET_BREAKPOINT = 840.dp
private val StockCardWibZone = ZoneId.of("Asia/Jakarta")
internal const val ALL_STOCK_CARD_CATEGORIES = "Semua kategori"

internal enum class StockCardConditionFilter(val label: String) {
    ALL("Semua"),
    LOW_STOCK("Menipis"),
    OUT_OF_STOCK("Stok habis"),
    SAFE("Stok aman")
}

internal enum class StockCardSortOrder(val label: String) {
    NAME_ASC("Nama A\u2013Z"),
    STOCK_ASC("Stok terendah"),
    STOCK_DESC("Stok tertinggi"),
    VALUE_DESC("Nilai tertinggi")
}

@Immutable
internal data class StockCardFilterDraftState(
    val category: String = ALL_STOCK_CARD_CATEGORIES,
    val conditionFilter: StockCardConditionFilter = StockCardConditionFilter.ALL,
    val movementPeriod: StockMovementPeriod = StockMovementPeriod.ALL,
    val customMovementDate: String? = null,
    val sortOrder: StockCardSortOrder = StockCardSortOrder.NAME_ASC
)

internal fun formatStockCardMovementPeriodLabel(
    period: StockMovementPeriod,
    customDate: String?
): String = when (period) {
    StockMovementPeriod.ALL -> "Semua"
    StockMovementPeriod.DAY -> "Hari ini"
    StockMovementPeriod.WEEK -> "Minggu ini"
    StockMovementPeriod.MONTH -> "Bulan ini"
    StockMovementPeriod.DATE -> customDate?.let { raw ->
        runCatching {
            LocalDate.parse(raw).format(
                DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.forLanguageTag("id-ID"))
            )
        }.getOrDefault(raw)
    } ?: "Pilih tanggal"
}

internal fun filterAndSortOwnerStockCards(
    stocks: List<ProductStock>,
    searchQuery: String,
    category: String,
    conditionFilter: StockCardConditionFilter,
    sortOrder: StockCardSortOrder
): List<ProductStock> {
    val trimmedQuery = searchQuery.trim()
    val filtered = stocks
        .asSequence()
        .filter { stock ->
            category == ALL_STOCK_CARD_CATEGORIES ||
                stock.categoryName.equals(category, ignoreCase = true)
        }
        .filter { stock ->
            val isOutOfStock = stock.quantity.compareTo(BigDecimal.ZERO) <= 0
            val isLowStock = !isOutOfStock && stock.quantity <= stock.minStock
            when (conditionFilter) {
                StockCardConditionFilter.ALL -> true
                StockCardConditionFilter.LOW_STOCK -> stock.isActive && isLowStock
                StockCardConditionFilter.OUT_OF_STOCK -> stock.isActive && isOutOfStock
                StockCardConditionFilter.SAFE -> stock.isActive && !isOutOfStock && !isLowStock
            }
        }
        .filter { stock ->
            if (trimmedQuery.isEmpty()) {
                true
            } else {
                stock.productName.contains(trimmedQuery, ignoreCase = true) ||
                    stock.sku.contains(trimmedQuery, ignoreCase = true) ||
                    stock.categoryName.contains(trimmedQuery, ignoreCase = true)
            }
        }
        .toList()

    return when (sortOrder) {
        StockCardSortOrder.NAME_ASC -> filtered.sortedBy { it.productName.lowercase(Locale.ROOT) }
        StockCardSortOrder.STOCK_ASC -> filtered.sortedWith(
            compareBy<ProductStock> { it.quantity }
                .thenBy { it.productName.lowercase(Locale.ROOT) }
        )
        StockCardSortOrder.STOCK_DESC -> filtered.sortedWith(
            compareByDescending<ProductStock> { it.quantity }
                .thenBy { it.productName.lowercase(Locale.ROOT) }
        )
        StockCardSortOrder.VALUE_DESC -> filtered.sortedWith(
            compareByDescending<ProductStock> {
                it.quantity.coerceAtLeast(BigDecimal.ZERO).multiply(it.priceBuy)
            }.thenBy { it.productName.lowercase(Locale.ROOT) }
        )
    }
}

@Composable
internal fun OwnerKartuStokFilterModal(
    availableCategories: List<String>,
    selectedCategory: String,
    selectedCondition: StockCardConditionFilter,
    selectedPeriod: StockMovementPeriod,
    customMovementDate: String?,
    selectedSort: StockCardSortOrder,
    onDismiss: () -> Unit,
    onApplyFilter: (
        category: String,
        condition: StockCardConditionFilter,
        period: StockMovementPeriod,
        customDate: String?,
        sortOrder: StockCardSortOrder
    ) -> Unit
) {
    val today = remember { LocalDate.now(StockCardWibZone).toString() }
    var draft by remember(
        selectedCategory,
        selectedCondition,
        selectedPeriod,
        customMovementDate,
        selectedSort
    ) {
        mutableStateOf(
            StockCardFilterDraftState(
                category = selectedCategory,
                conditionFilter = selectedCondition,
                movementPeriod = selectedPeriod,
                customMovementDate = customMovementDate,
                sortOrder = selectedSort
            )
        )
    }
    var showDatePicker by remember { mutableStateOf(false) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isTablet = maxWidth >= STOCK_CARD_FILTER_TABLET_BREAKPOINT
        val availableHeight = maxHeight

        FilterSheetContainer(
            title = "Filter kartu stok",
            isTablet = isTablet,
            availableHeight = availableHeight,
            onDismiss = onDismiss,
            sheetTestTag = "stock-card-filter-modal",
            closeTestTag = "stock-card-filter-close",
            maxPhoneHeightFraction = OWNER_FILTER_MAX_PHONE_HEIGHT_FRACTION,
            footer = {
                FilterFooter(
                    isTablet = isTablet,
                    onReset = { draft = StockCardFilterDraftState() },
                    onApply = {
                        onApplyFilter(
                            draft.category,
                            draft.conditionFilter,
                            draft.movementPeriod,
                            draft.customMovementDate,
                            draft.sortOrder
                        )
                    },
                    resetTestTag = "stock-card-filter-reset",
                    applyTestTag = "stock-card-filter-apply"
                )
            }
        ) {
            val sectionSpacing = if (isTablet) 24.dp else 28.dp

            FilterSection(
                label = "Kondisi stok",
                columns = 2,
                options = StockCardConditionFilter.entries.map { condition ->
                    SalesFilterChipOption(
                        id = condition.name,
                        label = condition.label,
                        selected = draft.conditionFilter == condition,
                        testTag = "stock-card-filter-condition-${condition.name.lowercase(Locale.ROOT)}",
                        onClick = { draft = draft.copy(conditionFilter = condition) }
                    )
                }
            )

            Spacer(modifier = Modifier.height(sectionSpacing))

            val customDateLabel = remember(draft.movementPeriod, draft.customMovementDate) {
                if (draft.movementPeriod == StockMovementPeriod.DATE && draft.customMovementDate != null) {
                    formatStockCardMovementPeriodLabel(StockMovementPeriod.DATE, draft.customMovementDate)
                } else {
                    "Pilih tanggal"
                }
            }
            FilterSection(
                label = "Periode mutasi",
                columns = 2,
                options = listOf(
                    SalesFilterChipOption(
                        id = StockMovementPeriod.ALL.name,
                        label = "Semua",
                        selected = draft.movementPeriod == StockMovementPeriod.ALL,
                        testTag = "stock-card-filter-period-all",
                        onClick = {
                            draft = draft.copy(
                                movementPeriod = StockMovementPeriod.ALL,
                                customMovementDate = null
                            )
                        }
                    ),
                    SalesFilterChipOption(
                        id = StockMovementPeriod.DAY.name,
                        label = "Hari ini",
                        selected = draft.movementPeriod == StockMovementPeriod.DAY,
                        testTag = "stock-card-filter-period-day",
                        onClick = {
                            draft = draft.copy(
                                movementPeriod = StockMovementPeriod.DAY,
                                customMovementDate = null
                            )
                        }
                    ),
                    SalesFilterChipOption(
                        id = StockMovementPeriod.WEEK.name,
                        label = "Minggu ini",
                        selected = draft.movementPeriod == StockMovementPeriod.WEEK,
                        testTag = "stock-card-filter-period-week",
                        onClick = {
                            draft = draft.copy(
                                movementPeriod = StockMovementPeriod.WEEK,
                                customMovementDate = null
                            )
                        }
                    ),
                    SalesFilterChipOption(
                        id = StockMovementPeriod.MONTH.name,
                        label = "Bulan ini",
                        selected = draft.movementPeriod == StockMovementPeriod.MONTH,
                        testTag = "stock-card-filter-period-month",
                        onClick = {
                            draft = draft.copy(
                                movementPeriod = StockMovementPeriod.MONTH,
                                customMovementDate = null
                            )
                        }
                    ),
                    SalesFilterChipOption(
                        id = StockMovementPeriod.DATE.name,
                        label = customDateLabel,
                        selected = draft.movementPeriod == StockMovementPeriod.DATE,
                        span = 2,
                        icon = OwnerIcons.CalendarRange,
                        testTag = "stock-card-filter-period-date",
                        onClick = { showDatePicker = true }
                    )
                )
            )

            Spacer(modifier = Modifier.height(sectionSpacing))

            val categoryOptions = remember(availableCategories) {
                availableCategories.ifEmpty { listOf(ALL_STOCK_CARD_CATEGORIES) }
            }
            FilterSection(
                label = "Kategori produk",
                columns = 2,
                options = categoryOptions.map { cat ->
                    val label = if (cat == ALL_STOCK_CARD_CATEGORIES) "Semua kategori" else cat
                    SalesFilterChipOption(
                        id = cat,
                        label = label,
                        selected = draft.category == cat,
                        testTag = "stock-card-category-option-$cat",
                        onClick = { draft = draft.copy(category = cat) }
                    )
                }
            )

            Spacer(modifier = Modifier.height(sectionSpacing))

            FilterSection(
                label = "Urutkan",
                columns = 2,
                options = StockCardSortOrder.entries.map { order ->
                    SalesFilterChipOption(
                        id = order.name,
                        label = order.label,
                        selected = draft.sortOrder == order,
                        testTag = "stock-card-filter-sort-${order.name.lowercase(Locale.ROOT)}",
                        onClick = { draft = draft.copy(sortOrder = order) }
                    )
                }
            )
        }
    }

    if (showDatePicker) {
        HistoryDatePickerDialog(
            currentDate = draft.customMovementDate ?: today,
            initialMode = "Hari",
            onDismiss = { showDatePicker = false },
            onConfirm = { dateStr ->
                draft = draft.copy(
                    movementPeriod = StockMovementPeriod.DATE,
                    customMovementDate = dateStr
                )
                showDatePicker = false
            }
        )
    }
}
