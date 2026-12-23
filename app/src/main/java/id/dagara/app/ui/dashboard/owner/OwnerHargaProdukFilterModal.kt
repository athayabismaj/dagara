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
import id.dagara.app.data.costing.ProductMargin
import id.dagara.app.data.model.ProductStock
import id.dagara.app.domain.pricing.PricingSettings
import id.dagara.app.ui.pricemanagement.ALL_PRICE_CATEGORIES
import java.math.BigDecimal
import java.util.Locale

private val PRICE_FILTER_TABLET_BREAKPOINT = 840.dp

internal enum class PriceConditionFilter(val label: String) {
    ALL("Semua"),
    NO_HPP("Tanpa HPP"),
    LOW_MARGIN("Margin < 10%")
}

internal enum class PricePromoFilter(val label: String) {
    ALL("Semua"),
    HAS_DISCOUNT("Ada diskon"),
    HAS_TIERS("Harga grosir")
}

internal enum class PriceSortOrder(val label: String) {
    NAME_ASC("Nama A\u2013Z"),
    RETAIL_DESC("Harga tertinggi"),
    RETAIL_ASC("Harga terendah"),
    MARGIN_ASC("Margin terendah"),
    MARGIN_DESC("Margin tertinggi")
}

@Immutable
internal data class PriceFilterDraftState(
    val category: String = ALL_PRICE_CATEGORIES,
    val conditionFilter: PriceConditionFilter = PriceConditionFilter.ALL,
    val promoFilter: PricePromoFilter = PricePromoFilter.ALL,
    val sortOrder: PriceSortOrder = PriceSortOrder.NAME_ASC
)

internal fun filterAndSortOwnerPriceProducts(
    products: List<ProductStock>,
    searchQuery: String,
    category: String,
    conditionFilter: PriceConditionFilter,
    promoFilter: PricePromoFilter,
    sortOrder: PriceSortOrder,
    tax: PricingSettings = PricingSettings(),
): List<ProductStock> {
    val trimmedQuery = searchQuery.trim()
    val margins = products.associateBy(ProductStock::productId) { ProductMargin.ofRetail(it, tax) }
    fun marginOf(product: ProductStock) = margins.getValue(product.productId)
    val filtered = products
        .asSequence()
        .filter { product ->
            category == ALL_PRICE_CATEGORIES ||
                product.categoryName.equals(category, ignoreCase = true)
        }
        .filter { product ->
            when (conditionFilter) {
                PriceConditionFilter.ALL -> true
                PriceConditionFilter.NO_HPP -> product.priceBuy.compareTo(BigDecimal.ZERO) <= 0
                PriceConditionFilter.LOW_MARGIN -> marginOf(product).isLow
            }
        }
        .filter { product ->
            when (promoFilter) {
                PricePromoFilter.ALL -> true
                PricePromoFilter.HAS_DISCOUNT -> product.discount.compareTo(BigDecimal.ZERO) > 0
                PricePromoFilter.HAS_TIERS -> product.priceTiers.isNotEmpty()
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
        PriceSortOrder.NAME_ASC -> filtered.sortedBy { it.productName.lowercase(Locale.ROOT) }
        PriceSortOrder.RETAIL_DESC -> filtered.sortedWith(
            compareByDescending<ProductStock> { it.priceRetail }
                .thenBy { it.productName.lowercase(Locale.ROOT) }
        )
        PriceSortOrder.RETAIL_ASC -> filtered.sortedWith(
            compareBy<ProductStock> { it.priceRetail }
                .thenBy { it.productName.lowercase(Locale.ROOT) }
        )
        PriceSortOrder.MARGIN_ASC -> filtered.sortedWith(
            compareBy<ProductStock> { !marginOf(it).hasCost }
                .thenBy(nullsFirst()) { marginOf(it).percent }
                .thenBy { it.productName.lowercase(Locale.ROOT) }
        )
        PriceSortOrder.MARGIN_DESC -> filtered.sortedWith(
            compareBy<ProductStock> { !marginOf(it).hasCost }
                .thenByDescending(nullsFirst()) { marginOf(it).percent }
                .thenBy { it.productName.lowercase(Locale.ROOT) }
        )
    }
}

@Composable
internal fun OwnerHargaProdukFilterModal(
    availableCategories: List<String>,
    selectedCategory: String,
    selectedCondition: PriceConditionFilter,
    selectedPromo: PricePromoFilter,
    selectedSort: PriceSortOrder,
    onDismiss: () -> Unit,
    onApplyFilter: (String, PriceConditionFilter, PricePromoFilter, PriceSortOrder) -> Unit
) {
    var draft by remember(selectedCategory, selectedCondition, selectedPromo, selectedSort) {
        mutableStateOf(
            PriceFilterDraftState(
                category = selectedCategory,
                conditionFilter = selectedCondition,
                promoFilter = selectedPromo,
                sortOrder = selectedSort
            )
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isTablet = maxWidth >= PRICE_FILTER_TABLET_BREAKPOINT
        val availableHeight = maxHeight

        FilterSheetContainer(
            title = "Filter harga",
            isTablet = isTablet,
            availableHeight = availableHeight,
            onDismiss = onDismiss,
            sheetTestTag = "price-filter-modal",
            closeTestTag = "price-filter-close",
            maxPhoneHeightFraction = OWNER_FILTER_MAX_PHONE_HEIGHT_FRACTION,
            footer = {
                FilterFooter(
                    isTablet = isTablet,
                    onReset = { draft = PriceFilterDraftState() },
                    onApply = {
                        onApplyFilter(
                            draft.category,
                            draft.conditionFilter,
                            draft.promoFilter,
                            draft.sortOrder
                        )
                    },
                    resetTestTag = "price-filter-reset",
                    applyTestTag = "price-filter-apply"
                )
            }
        ) {
            val sectionSpacing = if (isTablet) 24.dp else 28.dp

            FilterSection(
                label = "Kondisi harga",
                columns = 3,
                options = PriceConditionFilter.entries.map { condition ->
                    SalesFilterChipOption(
                        id = condition.name,
                        label = condition.label,
                        selected = draft.conditionFilter == condition,
                        testTag = "price-filter-condition-${condition.name.lowercase(Locale.ROOT)}",
                        onClick = { draft = draft.copy(conditionFilter = condition) }
                    )
                }
            )

            Spacer(modifier = Modifier.height(sectionSpacing))

            FilterSection(
                label = "Promo & grosir",
                columns = 3,
                options = PricePromoFilter.entries.map { promo ->
                    SalesFilterChipOption(
                        id = promo.name,
                        label = promo.label,
                        selected = draft.promoFilter == promo,
                        testTag = "price-filter-promo-${promo.name.lowercase(Locale.ROOT)}",
                        onClick = { draft = draft.copy(promoFilter = promo) }
                    )
                }
            )

            Spacer(modifier = Modifier.height(sectionSpacing))

            val categoryOptions = remember(availableCategories) {
                availableCategories.ifEmpty { listOf(ALL_PRICE_CATEGORIES) }
            }
            FilterSection(
                label = "Kategori produk",
                columns = 2,
                options = categoryOptions.map { cat ->
                    val label = if (cat == ALL_PRICE_CATEGORIES) "Semua kategori" else cat
                    SalesFilterChipOption(
                        id = cat,
                        label = label,
                        selected = draft.category == cat,
                        testTag = "price-category-option-$cat",
                        onClick = { draft = draft.copy(category = cat) }
                    )
                }
            )

            Spacer(modifier = Modifier.height(sectionSpacing))

            FilterSection(
                label = "Urutkan",
                columns = 2,
                options = PriceSortOrder.entries.mapIndexed { index, order ->
                    SalesFilterChipOption(
                        id = order.name,
                        label = order.label,
                        selected = draft.sortOrder == order,
                        span = if (index == PriceSortOrder.entries.lastIndex &&
                            PriceSortOrder.entries.size % 2 == 1
                        ) 2 else 1,
                        testTag = "price-filter-sort-${order.name.lowercase(Locale.ROOT)}",
                        onClick = { draft = draft.copy(sortOrder = order) }
                    )
                }
            )
        }
    }
}
