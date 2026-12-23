package id.dagara.app.ui.produk.daftar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import id.dagara.app.data.model.CatalogCategoryFacet
import id.dagara.app.data.model.CatalogPriceCondition
import id.dagara.app.data.model.CatalogPromoFilter
import id.dagara.app.data.model.CatalogStatusFilter
import id.dagara.app.data.model.CatalogStockFilter
import id.dagara.app.data.model.ProductCatalogFacets
import id.dagara.app.ui.keuangan.shared.AdaptiveSheetContainer
import id.dagara.app.ui.keuangan.shared.FilterChipPill
import id.dagara.app.ui.keuangan.shared.FilterDivider
import id.dagara.app.ui.keuangan.shared.FilterSectionHeader
import id.dagara.app.ui.keuangan.shared.PrimarySheetButton
import id.dagara.app.ui.keuangan.shared.TagihanFilterSheetHeader
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.transaksi.components.FilterPreviewState
import id.dagara.app.ui.transaksi.components.resolveFilterApplyButton

/** Kategori yang tampil di filter; kategori terpilih tetap ada walau sudah tidak punya produk yang cocok. */
internal fun filterCategories(facets: ProductCatalogFacets?, draft: ProdukFilter): List<CatalogCategoryFacet> {
    val available = facets?.categories.orEmpty()
    val selectedId = draft.categoryId ?: return available
    if (available.any { it.id == selectedId }) return available
    return available + CatalogCategoryFacet(selectedId, draft.categoryName ?: "Kategori terpilih", count = 0)
}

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
    val (buttonLabel, buttonEnabled) = resolveFilterApplyButton(preview, "produk")

    AdaptiveSheetContainer(
        isTablet = isTablet,
        fillHeight = false,
        colors = colors,
        onDismiss = onDismiss,
        testTag = "daftar-produk-lembar-filter",
    ) {
        TagihanFilterSheetHeader(
            title = if (tab == DaftarProdukTab.HARGA) "Filter harga" else "Filter produk",
            isDirty = !draft.isDefault,
            colors = colors,
            onDismiss = onDismiss,
            onReset = { draft = ProdukFilter() },
        )
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 4.dp),
        ) {
            when (tab) {
                DaftarProdukTab.SEMUA -> StockFilterSections(draft, facets, colors) { draft = it }
                DaftarProdukTab.HARGA -> PriceFilterSections(draft, facets, colors) { draft = it }
            }
            FilterDivider(colors)
            FilterSectionHeader(title = "Kategori", colors = colors)
            ChipFlow {
                Chip("Semua kategori", facets?.categoryAll, draft.categoryId == null, colors, "kategori-semua") {
                    draft = draft.copy(categoryId = null, categoryName = null)
                }
                filterCategories(facets, draft).forEach { category ->
                    Chip(category.name, category.count, draft.categoryId == category.id, colors, "kategori-${category.id}") {
                        draft = draft.copy(categoryId = category.id, categoryName = category.name)
                    }
                }
            }
            FilterDivider(colors)
            FilterSectionHeader(title = "Urutkan", colors = colors)
            ChipFlow {
                tab.sorts.forEach { option ->
                    Chip(option.label, null, draft.sort == option, colors, "urut-${option.apiValue}") {
                        draft = draft.copy(sort = option)
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
        HorizontalDivider(thickness = 1.dp, color = colors.garis)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = if (isTablet) 20.dp else 28.dp),
        ) {
            PrimarySheetButton(
                label = buttonLabel,
                enabled = buttonEnabled,
                colors = colors,
                onClick = { onApply(draft) },
                testTag = "daftar-produk-terapkan-filter",
            )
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
    ChipFlow {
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
    ChipFlow {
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
    ChipFlow {
        CatalogPriceCondition.entries.forEach { option ->
            val tag = "harga-${option.name.lowercase()}"
            Chip(option.label, facets?.priceConditions?.get(option), draft.priceCondition == option, colors, tag) {
                onChange(draft.copy(priceCondition = option))
            }
        }
    }
    FilterDivider(colors)
    FilterSectionHeader(title = "Diskon dan grosir", colors = colors)
    ChipFlow {
        CatalogPromoFilter.entries.forEach { option ->
            val tag = "promo-${option.name.lowercase()}"
            Chip(option.label, facets?.promos?.get(option), draft.promo == option, colors, tag) {
                onChange(draft.copy(promo = option))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipFlow(content: @Composable () -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) { content() }
}

@Composable
private fun Chip(
    label: String,
    count: Long?,
    selected: Boolean,
    colors: DagaraColorTokens,
    tag: String,
    onClick: () -> Unit,
) {
    FilterChipPill(
        label = label,
        count = count?.coerceAtMost(Int.MAX_VALUE.toLong())?.toInt(),
        selected = selected,
        leadingDotColor = null,
        showCheckIcon = false,
        colors = colors,
        onClick = onClick,
        testTag = "daftar-produk-filter-$tag",
    )
}
