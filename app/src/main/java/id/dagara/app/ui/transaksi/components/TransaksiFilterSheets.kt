package id.dagara.app.ui.transaksi.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import id.dagara.app.data.model.Supplier
import id.dagara.app.ui.keuangan.shared.AdaptiveSheetContainer
import id.dagara.app.ui.keuangan.shared.FilterChipPill
import id.dagara.app.ui.keuangan.shared.FilterDivider
import id.dagara.app.ui.keuangan.shared.FilterSectionHeader
import id.dagara.app.ui.keuangan.shared.PersonRadioRow
import id.dagara.app.ui.keuangan.shared.PrimarySheetButton
import id.dagara.app.ui.keuangan.shared.TagihanFilterSheetHeader
import id.dagara.app.ui.keuangan.shared.nameInitials
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.transaksi.PurchaseHistoryFilterDraft
import id.dagara.app.ui.transaksi.PurchaseHistorySort
import id.dagara.app.ui.transaksi.PurchaseStatusFilter
import id.dagara.app.ui.transaksi.SalesHistoryFilterDraft
import id.dagara.app.ui.transaksi.SalesHistorySort
import id.dagara.app.ui.transaksi.SalesPaymentMethodFilter
import id.dagara.app.ui.transaksi.SalesReviewFlagFilter
import id.dagara.app.ui.transaksi.SalesStatusFilter
import id.dagara.app.ui.transaksi.THIS_SHIFT
import id.dagara.app.ui.transaksi.formatCountId

@Immutable
internal sealed interface FilterPreviewState {
    data object Idle : FilterPreviewState
    data object Loading : FilterPreviewState
    data class Count(val total: Long) : FilterPreviewState
    data object Unavailable : FilterPreviewState
}

internal fun resolveFilterApplyButton(
    preview: FilterPreviewState,
    unitLabel: String,
): Pair<String, Boolean> = when (preview) {
    is FilterPreviewState.Count -> {
        if (preview.total == 0L) {
            "Tidak ada yang cocok" to false
        } else {
            "Tampilkan ${formatCountId(preview.total)} $unitLabel" to true
        }
    }
    FilterPreviewState.Idle,
    FilterPreviewState.Loading,
    FilterPreviewState.Unavailable,
    -> "Terapkan filter" to true
}

/**
 * Lembar Filter penjualan tanpa grup Periode dan chip tanpa jumlah (koreksi c).
 * Tombol CTA menggunakan pratinjau `limit=1` dari [onDraftChanged].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SalesHistoryFilterSheet(
    isTablet: Boolean,
    initialDraft: SalesHistoryFilterDraft,
    canViewReviewFlags: Boolean,
    previewState: FilterPreviewState,
    colors: DagaraColorTokens,
    onDraftChanged: (SalesHistoryFilterDraft) -> Unit,
    onDismiss: () -> Unit,
    onApply: (SalesHistoryFilterDraft) -> Unit,
    showShiftFilter: Boolean = false,
) {
    var draft by remember(initialDraft) { mutableStateOf(initialDraft) }

    LaunchedEffect(draft) {
        onDraftChanged(draft)
    }

    val (buttonLabel, buttonEnabled) = resolveFilterApplyButton(previewState, "transaksi")

    AdaptiveSheetContainer(
        isTablet = isTablet,
        fillHeight = false,
        colors = colors,
        onDismiss = onDismiss,
        testTag = "sales-filter-sheet",
    ) {
        TagihanFilterSheetHeader(
            title = "Filter penjualan",
            isDirty = draft.isDirty,
            colors = colors,
            onDismiss = onDismiss,
            onReset = { draft = SalesHistoryFilterDraft() },
        )
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 4.dp),
        ) {
            if (showShiftFilter) {
                FilterSectionHeader(title = "Shift", colors = colors, topPadding = 6.dp)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(false to "Semua shift saya", true to THIS_SHIFT).forEach { (isThisShift, label) ->
                        FilterChipPill(
                            label = label,
                            count = null,
                            selected = draft.isThisShiftOnly == isThisShift,
                            leadingDotColor = null,
                            showCheckIcon = false,
                            colors = colors,
                            onClick = { draft = draft.copy(isThisShiftOnly = isThisShift) },
                            testTag = if (isThisShift) "sales-filter-shift-ini" else "sales-filter-shift-semua",
                        )
                    }
                }
                FilterDivider(colors)
            }
            FilterSectionHeader(title = "Status", colors = colors, topPadding = if (showShiftFilter) 14.dp else 6.dp)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SalesStatusFilter.entries.forEach { option ->
                    FilterChipPill(
                        label = option.label,
                        count = null,
                        selected = draft.status == option,
                        leadingDotColor = when (option) {
                            SalesStatusFilter.DP,
                            SalesStatusFilter.BELUM_LUNAS,
                            -> colors.teksPeringatan
                            SalesStatusFilter.DIREFUND -> colors.merah
                            else -> null
                        },
                        showCheckIcon = false,
                        colors = colors,
                        onClick = { draft = draft.copy(status = option) },
                        testTag = "sales-filter-status-${option.name.lowercase()}",
                    )
                }
            }

            FilterDivider(colors)
            FilterSectionHeader(title = "Metode pembayaran", colors = colors)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SalesPaymentMethodFilter.entries.forEach { option ->
                    FilterChipPill(
                        label = option.label,
                        count = null,
                        selected = draft.paymentMethod == option,
                        leadingDotColor = null,
                        showCheckIcon = false,
                        colors = colors,
                        onClick = { draft = draft.copy(paymentMethod = option) },
                        testTag = "sales-filter-method-${option.name.lowercase()}",
                    )
                }
            }

            if (canViewReviewFlags) {
                FilterDivider(colors)
                FilterSectionHeader(title = "Perlu ditinjau", colors = colors)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SalesReviewFlagFilter.entries.forEach { option ->
                        FilterChipPill(
                            label = option.label,
                            count = null,
                            selected = draft.reviewFlag == option,
                            leadingDotColor = null,
                            showCheckIcon = false,
                            colors = colors,
                            onClick = { draft = draft.copy(reviewFlag = option) },
                            testTag = "sales-filter-flag-${option.name.lowercase()}",
                        )
                    }
                }
            }

            FilterDivider(colors)
            FilterSectionHeader(title = "Urutkan", colors = colors)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 16.dp),
            ) {
                SalesHistorySort.entries.forEach { option ->
                    FilterChipPill(
                        label = option.label,
                        count = null,
                        selected = draft.sort == option,
                        leadingDotColor = null,
                        showCheckIcon = false,
                        colors = colors,
                        onClick = { draft = draft.copy(sort = option) },
                        testTag = "sales-filter-sort-${option.name.lowercase()}",
                    )
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = colors.garis)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = 24.dp,
                    end = 24.dp,
                    top = 12.dp,
                    bottom = if (isTablet) 20.dp else 28.dp,
                ),
        ) {
            PrimarySheetButton(
                label = buttonLabel,
                enabled = buttonEnabled,
                colors = colors,
                onClick = { onApply(draft) },
                testTag = "sales-filter-apply-btn",
            )
        }
    }
}

/**
 * Lembar Filter pembelian tanpa grup Periode dan chip/baris tanpa jumlah (koreksi c).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PurchaseHistoryFilterSheet(
    isTablet: Boolean,
    initialDraft: PurchaseHistoryFilterDraft,
    suppliers: List<Supplier>,
    previewState: FilterPreviewState,
    colors: DagaraColorTokens,
    onDraftChanged: (PurchaseHistoryFilterDraft) -> Unit,
    onDismiss: () -> Unit,
    onApply: (PurchaseHistoryFilterDraft) -> Unit,
) {
    var draft by remember(initialDraft) { mutableStateOf(initialDraft) }

    LaunchedEffect(draft) {
        onDraftChanged(draft)
    }

    val (buttonLabel, buttonEnabled) = resolveFilterApplyButton(previewState, "nota")

    AdaptiveSheetContainer(
        isTablet = isTablet,
        fillHeight = false,
        colors = colors,
        onDismiss = onDismiss,
        testTag = "purchase-filter-sheet",
    ) {
        TagihanFilterSheetHeader(
            title = "Filter pembelian",
            isDirty = draft.isDirty,
            colors = colors,
            onDismiss = onDismiss,
            onReset = { draft = PurchaseHistoryFilterDraft() },
        )
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 4.dp),
        ) {
            FilterSectionHeader(title = "Status", colors = colors, topPadding = 6.dp)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PurchaseStatusFilter.entries.forEach { option ->
                    FilterChipPill(
                        label = option.label,
                        count = null,
                        selected = draft.status == option,
                        leadingDotColor = when (option) {
                            PurchaseStatusFilter.SEBAGIAN,
                            PurchaseStatusFilter.BELUM_LUNAS,
                            -> colors.teksPeringatan
                            else -> null
                        },
                        showCheckIcon = false,
                        colors = colors,
                        onClick = { draft = draft.copy(status = option) },
                        testTag = "purchase-filter-status-${option.name.lowercase()}",
                    )
                }
            }

            FilterDivider(colors)
            FilterSectionHeader(title = "Supplier", colors = colors)
            Surface(
                color = colors.permukaan,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, colors.garis),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    PersonRadioRow(
                        title = "Semua supplier",
                        subtitle = if (suppliers.isNotEmpty()) "${suppliers.size} terdaftar" else null,
                        initials = null,
                        isInactive = false,
                        count = null,
                        selected = draft.supplierId == null,
                        colors = colors,
                        onClick = { draft = draft.copy(supplierId = null, supplierName = null) },
                        testTag = "purchase-filter-supplier-all",
                    )
                    suppliers.forEach { supplier ->
                        HorizontalDivider(thickness = 1.dp, color = colors.garis)
                        PersonRadioRow(
                            title = supplier.name,
                            subtitle = null,
                            initials = nameInitials(supplier.name),
                            isInactive = !supplier.isActive,
                            count = null,
                            selected = draft.supplierId == supplier.id,
                            colors = colors,
                            onClick = {
                                draft = draft.copy(supplierId = supplier.id, supplierName = supplier.name)
                            },
                            testTag = "purchase-filter-supplier-${supplier.id}",
                        )
                    }
                }
            }

            FilterDivider(colors)
            FilterSectionHeader(title = "Urutkan", colors = colors)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 16.dp),
            ) {
                PurchaseHistorySort.entries.forEach { option ->
                    FilterChipPill(
                        label = option.label,
                        count = null,
                        selected = draft.sort == option,
                        leadingDotColor = null,
                        showCheckIcon = false,
                        colors = colors,
                        onClick = { draft = draft.copy(sort = option) },
                        testTag = "purchase-filter-sort-${option.name.lowercase()}",
                    )
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = colors.garis)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = 24.dp,
                    end = 24.dp,
                    top = 12.dp,
                    bottom = if (isTablet) 20.dp else 28.dp,
                ),
        ) {
            PrimarySheetButton(
                label = buttonLabel,
                enabled = buttonEnabled,
                colors = colors,
                onClick = { onApply(draft) },
                testTag = "purchase-filter-apply-btn",
            )
        }
    }
}
