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
import id.dagara.app.ui.receivables.ReceivableDueFilter
import id.dagara.app.ui.receivables.ReceivableSortOrder
import id.dagara.app.ui.receivables.ReceivableStatusFilter
import id.dagara.app.ui.receivables.ReceivableUiState

private val RECEIVABLE_FILTER_TABLET_BREAKPOINT = 840.dp

@Immutable
internal data class OwnerPiutangFilterDraftState(
    val statusFilter: ReceivableStatusFilter = ReceivableStatusFilter.All,
    val dueFilter: ReceivableDueFilter = ReceivableDueFilter.All,
    val sortOrder: ReceivableSortOrder = ReceivableSortOrder.NearestDueDate
)

internal fun ownerReceivableSortLabel(order: ReceivableSortOrder): String = when (order) {
    ReceivableSortOrder.NearestDueDate -> "Tempo terdekat"
    ReceivableSortOrder.HighestAmount -> "Nominal terbesar"
    ReceivableSortOrder.CustomerNameAsc -> "Nama A\u2013Z"
}

internal fun ownerReceivableDueLabel(filter: ReceivableDueFilter): String = when (filter) {
    ReceivableDueFilter.All -> "Semua"
    ReceivableDueFilter.Overdue -> "Lewat tempo"
    ReceivableDueFilter.DueToday -> "Hari ini"
    ReceivableDueFilter.Upcoming -> "Akan datang"
}

internal fun ownerReceivableStatusLabel(filter: ReceivableStatusFilter): String = when (filter) {
    ReceivableStatusFilter.All -> "Semua"
    ReceivableStatusFilter.Unpaid -> "Belum lunas"
    ReceivableStatusFilter.Partial -> "Sebagian"
    ReceivableStatusFilter.Paid -> "Lunas"
}

@Composable
internal fun OwnerPiutangPelangganFilterModal(
    state: ReceivableUiState,
    onDismiss: () -> Unit,
    onApplyFilter: (
        status: ReceivableStatusFilter,
        due: ReceivableDueFilter,
        sort: ReceivableSortOrder
    ) -> Unit
) {
    var draft by remember(state.statusFilter, state.dueFilter, state.sortOrder) {
        mutableStateOf(
            OwnerPiutangFilterDraftState(
                statusFilter = state.statusFilter,
                dueFilter = state.dueFilter,
                sortOrder = state.sortOrder
            )
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isTablet = maxWidth >= RECEIVABLE_FILTER_TABLET_BREAKPOINT
        val availableHeight = maxHeight

        FilterSheetContainer(
            title = "Filter piutang",
            isTablet = isTablet,
            availableHeight = availableHeight,
            onDismiss = onDismiss,
            sheetTestTag = "receivable-filter-modal",
            closeTestTag = "receivable-filter-close",
            maxPhoneHeightFraction = OWNER_FILTER_MAX_PHONE_HEIGHT_FRACTION,
            footer = {
                FilterFooter(
                    isTablet = isTablet,
                    onReset = {
                        draft = OwnerPiutangFilterDraftState(
                            statusFilter = ReceivableStatusFilter.All,
                            dueFilter = ReceivableDueFilter.All,
                            sortOrder = ReceivableSortOrder.NearestDueDate
                        )
                    },
                    onApply = {
                        onApplyFilter(draft.statusFilter, draft.dueFilter, draft.sortOrder)
                    },
                    resetTestTag = "receivable-filter-reset",
                    applyTestTag = "receivable-filter-apply"
                )
            }
        ) {
            val sectionSpacing = if (isTablet) 24.dp else 28.dp

            FilterSection(
                label = "Status pelunasan",
                columns = 2,
                options = listOf(
                    SalesFilterChipOption(
                        id = ReceivableStatusFilter.All.name,
                        label = ownerReceivableStatusLabel(ReceivableStatusFilter.All),
                        selected = draft.statusFilter == ReceivableStatusFilter.All,
                        testTag = "receivable-filter-status-all",
                        onClick = { draft = draft.copy(statusFilter = ReceivableStatusFilter.All) }
                    ),
                    SalesFilterChipOption(
                        id = ReceivableStatusFilter.Unpaid.name,
                        label = ownerReceivableStatusLabel(ReceivableStatusFilter.Unpaid),
                        selected = draft.statusFilter == ReceivableStatusFilter.Unpaid,
                        testTag = "receivable-filter-status-unpaid",
                        onClick = { draft = draft.copy(statusFilter = ReceivableStatusFilter.Unpaid) }
                    ),
                    SalesFilterChipOption(
                        id = ReceivableStatusFilter.Partial.name,
                        label = ownerReceivableStatusLabel(ReceivableStatusFilter.Partial),
                        selected = draft.statusFilter == ReceivableStatusFilter.Partial,
                        testTag = "receivable-filter-status-partial",
                        onClick = { draft = draft.copy(statusFilter = ReceivableStatusFilter.Partial) }
                    ),
                    SalesFilterChipOption(
                        id = ReceivableStatusFilter.Paid.name,
                        label = ownerReceivableStatusLabel(ReceivableStatusFilter.Paid),
                        selected = draft.statusFilter == ReceivableStatusFilter.Paid,
                        testTag = "receivable-filter-status-paid",
                        onClick = { draft = draft.copy(statusFilter = ReceivableStatusFilter.Paid) }
                    )
                )
            )

            Spacer(modifier = Modifier.height(sectionSpacing))

            FilterSection(
                label = "Jatuh tempo",
                columns = 2,
                options = listOf(
                    SalesFilterChipOption(
                        id = ReceivableDueFilter.All.name,
                        label = ownerReceivableDueLabel(ReceivableDueFilter.All),
                        selected = draft.dueFilter == ReceivableDueFilter.All,
                        testTag = "receivable-filter-due-all",
                        onClick = { draft = draft.copy(dueFilter = ReceivableDueFilter.All) }
                    ),
                    SalesFilterChipOption(
                        id = ReceivableDueFilter.Overdue.name,
                        label = ownerReceivableDueLabel(ReceivableDueFilter.Overdue),
                        selected = draft.dueFilter == ReceivableDueFilter.Overdue,
                        testTag = "receivable-filter-due-overdue",
                        onClick = { draft = draft.copy(dueFilter = ReceivableDueFilter.Overdue) }
                    ),
                    SalesFilterChipOption(
                        id = ReceivableDueFilter.DueToday.name,
                        label = ownerReceivableDueLabel(ReceivableDueFilter.DueToday),
                        selected = draft.dueFilter == ReceivableDueFilter.DueToday,
                        testTag = "receivable-filter-due-today",
                        onClick = { draft = draft.copy(dueFilter = ReceivableDueFilter.DueToday) }
                    ),
                    SalesFilterChipOption(
                        id = ReceivableDueFilter.Upcoming.name,
                        label = ownerReceivableDueLabel(ReceivableDueFilter.Upcoming),
                        selected = draft.dueFilter == ReceivableDueFilter.Upcoming,
                        testTag = "receivable-filter-due-upcoming",
                        onClick = { draft = draft.copy(dueFilter = ReceivableDueFilter.Upcoming) }
                    )
                )
            )

            Spacer(modifier = Modifier.height(sectionSpacing))

            FilterSection(
                label = "Urutkan",
                columns = 2,
                options = listOf(
                    SalesFilterChipOption(
                        id = ReceivableSortOrder.NearestDueDate.name,
                        label = ownerReceivableSortLabel(ReceivableSortOrder.NearestDueDate),
                        selected = draft.sortOrder == ReceivableSortOrder.NearestDueDate,
                        testTag = "receivable-filter-sort-nearest",
                        onClick = { draft = draft.copy(sortOrder = ReceivableSortOrder.NearestDueDate) }
                    ),
                    SalesFilterChipOption(
                        id = ReceivableSortOrder.HighestAmount.name,
                        label = ownerReceivableSortLabel(ReceivableSortOrder.HighestAmount),
                        selected = draft.sortOrder == ReceivableSortOrder.HighestAmount,
                        testTag = "receivable-filter-sort-highest",
                        onClick = { draft = draft.copy(sortOrder = ReceivableSortOrder.HighestAmount) }
                    ),
                    SalesFilterChipOption(
                        id = ReceivableSortOrder.CustomerNameAsc.name,
                        label = ownerReceivableSortLabel(ReceivableSortOrder.CustomerNameAsc),
                        selected = draft.sortOrder == ReceivableSortOrder.CustomerNameAsc,
                        span = 2,
                        testTag = "receivable-filter-sort-name",
                        onClick = { draft = draft.copy(sortOrder = ReceivableSortOrder.CustomerNameAsc) }
                    )
                )
            )
        }
    }
}
