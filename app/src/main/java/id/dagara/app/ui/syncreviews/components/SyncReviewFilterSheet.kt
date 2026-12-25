package id.dagara.app.ui.syncreviews.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import id.dagara.app.ui.keuangan.shared.AdaptiveSheetContainer
import id.dagara.app.ui.keuangan.shared.DateInputBox
import id.dagara.app.ui.keuangan.shared.DatePickModal
import id.dagara.app.ui.keuangan.shared.FilterChipPill
import id.dagara.app.ui.keuangan.shared.FilterDivider
import id.dagara.app.ui.keuangan.shared.FilterSectionHeader
import id.dagara.app.ui.keuangan.shared.PrimarySheetButton
import id.dagara.app.ui.keuangan.shared.TagihanFilterSheetHeader
import id.dagara.app.ui.keuangan.shared.parseLocalDate
import id.dagara.app.ui.syncreviews.OwnerSyncReviewCashierOption
import id.dagara.app.ui.syncreviews.OwnerSyncReviewFilter
import id.dagara.app.ui.syncreviews.SyncReviewKind
import id.dagara.app.ui.theme.DagaraColorTokens
import java.time.LocalDate

private enum class DateTarget { START, END }

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SyncReviewFilterSheet(
    initial: OwnerSyncReviewFilter,
    cashiers: List<OwnerSyncReviewCashierOption>,
    today: LocalDate,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    onDismiss: () -> Unit,
    onApply: (OwnerSyncReviewFilter) -> Unit,
) {
    var filter by remember(initial) { mutableStateOf(initial) }
    var dateTarget by remember { mutableStateOf<DateTarget?>(null) }
    val start = parseLocalDate(filter.startDate)
    val end = parseLocalDate(filter.endDate)
    fun setRange(from: LocalDate?, to: LocalDate?) {
        filter = filter.copy(startDate = from?.toString().orEmpty(), endDate = to?.toString().orEmpty())
    }

    AdaptiveSheetContainer(isTablet, fillHeight = false, colors, onDismiss, testTag = "sync-review-filter-sheet") {
        TagihanFilterSheetHeader(
            title = "Filter",
            isDirty = filter.isActive,
            colors = colors,
            onDismiss = onDismiss,
            onReset = { filter = OwnerSyncReviewFilter() },
        )
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 16.dp),
        ) {
            FilterSectionHeader("Jenis data", colors, topPadding = 0.dp)
            ChipRow(
                options = listOf("" to "Semua jenis") + SyncReviewKind.entries.filter { it.code.isNotEmpty() }.map { it.code to it.label },
                selected = filter.kind,
                tag = "kind",
                colors = colors,
                onSelect = { filter = filter.copy(kind = it) },
            )
            if (cashiers.isNotEmpty()) {
                FilterDivider(colors)
                FilterSectionHeader("Kasir", colors)
                ChipRow(
                    options = listOf("" to "Semua kasir") + cashiers.map { it.id to it.name },
                    selected = filter.cashierId,
                    tag = "cashier",
                    colors = colors,
                    onSelect = { filter = filter.copy(cashierId = it) },
                )
            }
            FilterDivider(colors)
            FilterSectionHeader("Tanggal diterima server", colors)
            ChipRow(
                options = listOf("all" to "Semua tanggal", "range" to "Pilih tanggal"),
                selected = if (start == null || end == null) "all" else "range",
                tag = "date",
                colors = colors,
                onSelect = { if (it == "all") setRange(null, null) else setRange(start ?: today, end ?: today) },
            )
            if (start != null && end != null) {
                Row(modifier = Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    DateInputBox("Dari", start, colors, { dateTarget = DateTarget.START }, Modifier.weight(1f))
                    DateInputBox("Sampai", end, colors, { dateTarget = DateTarget.END }, Modifier.weight(1f))
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = colors.garis)
        Box(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = if (isTablet) 20.dp else 28.dp)) {
            PrimarySheetButton("Tampilkan", true, colors, { onApply(filter) }, "filter-apply-btn")
        }
    }
    dateTarget?.let { target ->
        val from = start ?: today
        val to = end ?: today
        DatePickModal(
            initialDate = if (target == DateTarget.START) from else to,
            maxDate = today,
            onDismiss = { dateTarget = null },
            onConfirm = { picked ->
                dateTarget = null
                if (target == DateTarget.START) setRange(picked, maxOf(picked, to)) else setRange(minOf(picked, from), picked)
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipRow(
    options: List<Pair<String, String>>,
    selected: String,
    tag: String,
    colors: DagaraColorTokens,
    onSelect: (String) -> Unit,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (id, label) ->
            FilterChipPill(
                label = label,
                count = null,
                selected = id == selected,
                leadingDotColor = null,
                showCheckIcon = false,
                colors = colors,
                onClick = { onSelect(id) },
                testTag = "filter-$tag-${id.ifEmpty { "all" }}",
            )
        }
    }
}
