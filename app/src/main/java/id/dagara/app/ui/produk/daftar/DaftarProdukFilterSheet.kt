package id.dagara.app.ui.produk.daftar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import id.dagara.app.data.model.CatalogPriceCondition
import id.dagara.app.data.model.CatalogPromoFilter
import id.dagara.app.data.model.CatalogStatusFilter
import id.dagara.app.data.model.CatalogStockFilter
import id.dagara.app.data.model.ProductCatalogFacets
import id.dagara.app.ui.keuangan.shared.FilterDivider
import id.dagara.app.ui.keuangan.shared.FilterSectionHeader
import id.dagara.app.ui.produk.shared.FilterCategorySection
import id.dagara.app.ui.produk.shared.FilterChipFlow
import id.dagara.app.ui.produk.shared.FilterCountChip
import id.dagara.app.ui.produk.shared.ProdukFilterSheet
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.transaksi.components.FilterPreviewState

@Composable
internal fun DaftarProdukFilterSheet(
    tab: DaftarProdukTab,
    isTablet: Boolean,
    initial: ProdukFilter,
    preview: FilterPreviewState,
    facets: ProductCatalogFacets?,
    colors: DagaraColorTokens,
    onDraftChanged: (ProdukFilter) -> Unit,
    onDismiss: () -> Unit,
    onApply: (ProdukFilter) -> Unit,
) {
    var draft by remember { mutableStateOf(initial) }
    LaunchedEffect(draft) { onDraftChanged(draft) }

    ProdukFilterSheet(
        title = if (tab == DaftarProdukTab.HARGA) "Filter harga" else "Filter produk",
        tagPrefix = "daftar-produk",
        isTablet = isTablet,
        isDirty = !draft.isDefault,
        preview = preview,
        colors = colors,
        onReset = { draft = ProdukFilter() },
        onDismiss = onDismiss,
        onApply = { onApply(draft) },
    ) {
        when (tab) {
            DaftarProdukTab.SEMUA -> StockFilterSections(draft, facets, colors) { draft = it }
            DaftarProdukTab.HARGA -> PriceFilterSections(draft, facets, colors) { draft = it }
        }
        FilterDivider(colors)
        FilterCategorySection(facets?.categories, draft.categoryId, draft.categoryName, "daftar-produk", colors) { id, name ->
            draft = draft.copy(categoryId = id, categoryName = name)
        }
        FilterDivider(colors)
        FilterSectionHeader(title = "Urutkan", colors = colors)
        FilterChipFlow {
            tab.sorts.forEach { option ->
                Chip(option.label, null, draft.sort == option, colors, "urut-${option.apiValue}") {
                    draft = draft.copy(sort = option)
                }
            }
        }
    }
}

@Composable
private fun StockFilterSections(
    draft: ProdukFilter,
    facets: ProductCatalogFacets?,
    colors: DagaraColorTokens,
    onChange: (ProdukFilter) -> Unit,
) {
    FilterSectionHeader(title = "Status produk", colors = colors, topPadding = 6.dp)
    FilterChipFlow {
        CatalogStatusFilter.entries.forEach { option ->
            val count = facets?.let {
                when (option) {
                    CatalogStatusFilter.ALL -> it.statusAll
                    CatalogStatusFilter.ACTIVE -> it.statusActive
                    CatalogStatusFilter.INACTIVE -> it.statusInactive
                }
            }
            Chip(option.label, count, draft.status == option, colors, "status-${option.apiValue}") {
                onChange(draft.copy(status = option))
            }
        }
    }
    FilterDivider(colors)
    FilterSectionHeader(title = "Kondisi stok", colors = colors)
    FilterChipFlow {
        CatalogStockFilter.entries.forEach { option ->
            val count = facets?.let {
                when (option) {
                    CatalogStockFilter.ALL -> it.stockAll
                    CatalogStockFilter.RESTOCK -> it.stockRestock
                    CatalogStockFilter.SAFE -> it.stockSafe
                }
            }
            Chip(option.label, count, draft.stock == option, colors, "stok-${option.name.lowercase()}") {
                onChange(draft.copy(stock = option))
            }
        }
    }
}

@Composable
private fun PriceFilterSections(
    draft: ProdukFilter,
    facets: ProductCatalogFacets?,
    colors: DagaraColorTokens,
    onChange: (ProdukFilter) -> Unit,
) {
    FilterSectionHeader(title = "Kondisi harga", colors = colors, topPadding = 6.dp)
    FilterChipFlow {
        CatalogPriceCondition.entries.forEach { option ->
            val tag = "harga-${option.name.lowercase()}"
            Chip(option.label, facets?.priceConditions?.get(option), draft.priceCondition == option, colors, tag) {
                onChange(draft.copy(priceCondition = option))
            }
        }
    }
    FilterDivider(colors)
    FilterSectionHeader(title = "Diskon dan grosir", colors = colors)
    FilterChipFlow {
        CatalogPromoFilter.entries.forEach { option ->
            val tag = "promo-${option.name.lowercase()}"
            Chip(option.label, facets?.promos?.get(option), draft.promo == option, colors, tag) {
                onChange(draft.copy(promo = option))
            }
        }
    }
}

@Composable
private fun Chip(
    label: String,
    count: Long?,
    selected: Boolean,
    colors: DagaraColorTokens,
    tag: String,
    onClick: () -> Unit,
) = FilterCountChip(label, count, selected, colors, "daftar-produk-filter-$tag", onClick)
