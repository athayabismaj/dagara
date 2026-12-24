package id.dagara.app.ui.produk.shared

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import id.dagara.app.data.model.CatalogCategoryFacet
import id.dagara.app.ui.keuangan.shared.AdaptiveSheetContainer
import id.dagara.app.ui.keuangan.shared.FilterChipPill
import id.dagara.app.ui.keuangan.shared.FilterSectionHeader
import id.dagara.app.ui.keuangan.shared.PrimarySheetButton
import id.dagara.app.ui.keuangan.shared.TagihanFilterSheetHeader
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.transaksi.components.FilterPreviewState
import id.dagara.app.ui.transaksi.components.resolveFilterApplyButton

/** Kerangka lembar filter halaman Produk: Reset di kanan, isi bisa digulir, "Tampilkan N produk" di bawah. */
@Composable
internal fun ProdukFilterSheet(
    title: String,
    tagPrefix: String,
    isTablet: Boolean,
    isDirty: Boolean,
    preview: FilterPreviewState,
    colors: DagaraColorTokens,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
    onApply: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val (buttonLabel, buttonEnabled) = resolveFilterApplyButton(preview, "produk")
    AdaptiveSheetContainer(
        isTablet = isTablet,
        fillHeight = false,
        colors = colors,
        onDismiss = onDismiss,
        testTag = "$tagPrefix-lembar-filter",
    ) {
        TagihanFilterSheetHeader(title = title, isDirty = isDirty, colors = colors, onDismiss = onDismiss, onReset = onReset)
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 4.dp),
        ) {
            content()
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
                onClick = onApply,
                testTag = "$tagPrefix-terapkan-filter",
            )
        }
    }
}

/** Bagian Kategori; [selectedId] tetap tampil walau sudah tidak punya produk yang cocok. */
@Composable
internal fun FilterCategorySection(
    categories: List<CatalogCategoryFacet>?,
    selectedId: String?,
    selectedName: String?,
    tagPrefix: String,
    colors: DagaraColorTokens,
    onSelect: (id: String?, name: String?) -> Unit,
) {
    FilterSectionHeader(title = "Kategori", colors = colors)
    FilterChipFlow {
        val all = categories?.sumOf(CatalogCategoryFacet::count)
        FilterCountChip("Semua kategori", all, selectedId == null, colors, "$tagPrefix-filter-kategori-semua") {
            onSelect(null, null)
        }
        withSelectedCategory(categories, selectedId, selectedName).forEach { category ->
            val tag = "$tagPrefix-filter-kategori-${category.id}"
            FilterCountChip(category.name, category.count, selectedId == category.id, colors, tag) {
                onSelect(category.id, category.name)
            }
        }
    }
}

internal fun withSelectedCategory(
    categories: List<CatalogCategoryFacet>?,
    selectedId: String?,
    selectedName: String?,
): List<CatalogCategoryFacet> {
    val available = categories.orEmpty()
    if (selectedId == null || available.any { it.id == selectedId }) return available
    return available + CatalogCategoryFacet(selectedId, selectedName ?: "Kategori terpilih", count = 0)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FilterChipFlow(content: @Composable () -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) { content() }
}

@Composable
internal fun FilterCountChip(
    label: String,
    count: Long?,
    selected: Boolean,
    colors: DagaraColorTokens,
    testTag: String,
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
        testTag = testTag,
    )
}
