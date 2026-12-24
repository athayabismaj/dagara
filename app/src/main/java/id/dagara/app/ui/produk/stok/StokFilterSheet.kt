package id.dagara.app.ui.produk.stok

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import id.dagara.app.data.model.CatalogStatusFilter
import id.dagara.app.data.model.StockCondition
import id.dagara.app.data.model.StockOpnameFilter
import id.dagara.app.ui.keuangan.shared.FilterDivider
import id.dagara.app.ui.keuangan.shared.FilterSectionHeader
import id.dagara.app.ui.produk.daftar.label
import id.dagara.app.ui.produk.shared.FilterCategorySection
import id.dagara.app.ui.produk.shared.FilterChipFlow
import id.dagara.app.ui.produk.shared.FilterCountChip
import id.dagara.app.ui.produk.shared.ProdukFilterSheet
import id.dagara.app.ui.theme.DagaraColorTokens

/** Filter satu tab halaman Stok; jumlah di tiap pilihan dihitung server. */
@Composable
internal fun StokFilterSheet(
    state: StokUiState,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    onDraftChanged: (StokFilter) -> Unit,
    onDismiss: () -> Unit,
    onApply: (StokFilter) -> Unit,
) {
    var draft by remember { mutableStateOf(state.filter) }
    val facets = state.facets
    LaunchedEffect(draft) { onDraftChanged(draft) }

    ProdukFilterSheet(
        title = if (state.tab == StokTab.OPNAME) "Filter opname" else "Filter kartu stok",
        tagPrefix = "stok",
        isTablet = isTablet,
        isDirty = !draft.isDefault,
        preview = state.preview,
        colors = colors,
        onReset = { draft = StokFilter() },
        onDismiss = onDismiss,
        onApply = { onApply(draft) },
    ) {
        when (state.tab) {
            StokTab.KARTU -> {
                FilterSectionHeader(title = "Kondisi stok", colors = colors, topPadding = 6.dp)
                FilterChipFlow {
                    StockCondition.entries.forEach { option ->
                        val tag = "stok-filter-kondisi-${option.name.lowercase()}"
                        FilterCountChip(option.label, facets?.conditions?.get(option), draft.condition == option, colors, tag) {
                            draft = draft.copy(condition = option)
                        }
                    }
                }
            }
            StokTab.OPNAME -> {
                FilterSectionHeader(title = "Hasil opname bulan ini", colors = colors, topPadding = 6.dp)
                FilterChipFlow {
                    StockOpnameFilter.entries.forEach { option ->
                        val tag = "stok-filter-opname-${option.name.lowercase()}"
                        FilterCountChip(option.label, facets?.opname?.get(option), draft.opname == option, colors, tag) {
                            draft = draft.copy(opname = option)
                        }
                    }
                }
            }
        }
        FilterDivider(colors)
        FilterSectionHeader(title = "Status produk", colors = colors)
        FilterChipFlow {
            CatalogStatusFilter.entries.forEach { option ->
                val tag = "stok-filter-status-${option.name.lowercase()}"
                FilterCountChip(option.label, facets?.status?.get(option), draft.status == option, colors, tag) {
                    draft = draft.copy(status = option)
                }
            }
        }
        FilterDivider(colors)
        FilterCategorySection(facets?.categories, draft.categoryId, draft.categoryName, "stok", colors) { id, name ->
            draft = draft.copy(categoryId = id, categoryName = name)
        }
        FilterDivider(colors)
        FilterSectionHeader(title = "Urutkan", colors = colors)
        FilterChipFlow {
            state.tab.sorts(state.canSeeValue).forEach { option ->
                FilterCountChip(option.label, null, draft.sort == option, colors, "stok-filter-urut-${option.apiValue}") {
                    draft = draft.copy(sort = option)
                }
            }
        }
    }
}
