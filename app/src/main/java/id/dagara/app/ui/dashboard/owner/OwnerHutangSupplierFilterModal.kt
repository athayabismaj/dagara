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
import id.dagara.app.ui.payables.SupplierDebtDueFilter
import id.dagara.app.ui.payables.SupplierDebtSortOrder
import id.dagara.app.ui.payables.SupplierDebtStatusFilter
import id.dagara.app.ui.payables.SupplierDebtUiState

private val SUPPLIER_DEBT_FILTER_TABLET_BREAKPOINT = 840.dp

@Immutable
internal data class OwnerHutangSupplierFilterDraftState(
    val statusFilter: SupplierDebtStatusFilter = SupplierDebtStatusFilter.All,
    val dueFilter: SupplierDebtDueFilter = SupplierDebtDueFilter.All,
    val sortOrder: SupplierDebtSortOrder = SupplierDebtSortOrder.NearestDueDate
)

internal fun ownerSupplierDebtSortLabel(order: SupplierDebtSortOrder): String = when (order) {
    SupplierDebtSortOrder.NearestDueDate -> "Tempo terdekat"
    SupplierDebtSortOrder.HighestAmount -> "Nominal terbesar"
    SupplierDebtSortOrder.SupplierNameAsc -> "Nama A\u2013Z"
}

internal fun ownerSupplierDebtDueLabel(filter: SupplierDebtDueFilter): String = when (filter) {
    SupplierDebtDueFilter.All -> "Semua"
    SupplierDebtDueFilter.Overdue -> "Lewat tempo"
    SupplierDebtDueFilter.DueToday -> "Hari ini"
    SupplierDebtDueFilter.Upcoming -> "Akan datang"
}

internal fun ownerSupplierDebtStatusLabel(filter: SupplierDebtStatusFilter): String = when (filter) {
    SupplierDebtStatusFilter.All -> "Semua"
    SupplierDebtStatusFilter.Unpaid -> "Belum lunas"
    SupplierDebtStatusFilter.Partial -> "Sebagian"
    SupplierDebtStatusFilter.Paid -> "Lunas"
}

@Composable
internal fun OwnerHutangSupplierFilterModal(
    state: SupplierDebtUiState,
    onDismiss: () -> Unit,
    onApplyFilter: (
        status: SupplierDebtStatusFilter,
        due: SupplierDebtDueFilter,
        sort: SupplierDebtSortOrder
    ) -> Unit
) {
    var draft by remember(state.statusFilter, state.dueFilter, state.sortOrder) {
        mutableStateOf(
            OwnerHutangSupplierFilterDraftState(
                statusFilter = state.statusFilter,
                dueFilter = state.dueFilter,
                sortOrder = state.sortOrder
            )
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isTablet = maxWidth >= SUPPLIER_DEBT_FILTER_TABLET_BREAKPOINT
        val availableHeight = maxHeight

        FilterSheetContainer(
            title = "Filter hutang supplier",
            isTablet = isTablet,
            availableHeight = availableHeight,
            onDismiss = onDismiss,
            sheetTestTag = "supplier-debt-filter-modal",
            closeTestTag = "supplier-debt-filter-close",
            maxPhoneHeightFraction = OWNER_FILTER_MAX_PHONE_HEIGHT_FRACTION,
            footer = {
                FilterFooter(
                    isTablet = isTablet,
                    onReset = {
                        draft = OwnerHutangSupplierFilterDraftState(
                            statusFilter = SupplierDebtStatusFilter.All,
                            dueFilter = SupplierDebtDueFilter.All,
                            sortOrder = SupplierDebtSortOrder.NearestDueDate
                        )
                    },
                    onApply = {
                        onApplyFilter(draft.statusFilter, draft.dueFilter, draft.sortOrder)
                    },
                    resetTestTag = "supplier-debt-filter-reset",
                    applyTestTag = "supplier-debt-filter-apply"
                )
            }
        ) {
            val sectionSpacing = if (isTablet) 24.dp else 28.dp

            FilterSection(
                label = "Status pelunasan",
                columns = 2,
                options = listOf(
                    SalesFilterChipOption(
                        id = SupplierDebtStatusFilter.All.name,
                        label = ownerSupplierDebtStatusLabel(SupplierDebtStatusFilter.All),
                        selected = draft.statusFilter == SupplierDebtStatusFilter.All,
                        testTag = "supplier-debt-filter-status-all",
                        onClick = { draft = draft.copy(statusFilter = SupplierDebtStatusFilter.All) }
                    ),
                    SalesFilterChipOption(
                        id = SupplierDebtStatusFilter.Unpaid.name,
                        label = ownerSupplierDebtStatusLabel(SupplierDebtStatusFilter.Unpaid),
                        selected = draft.statusFilter == SupplierDebtStatusFilter.Unpaid,
                        testTag = "supplier-debt-filter-status-unpaid",
                        onClick = { draft = draft.copy(statusFilter = SupplierDebtStatusFilter.Unpaid) }
                    ),
                    SalesFilterChipOption(
                        id = SupplierDebtStatusFilter.Partial.name,
                        label = ownerSupplierDebtStatusLabel(SupplierDebtStatusFilter.Partial),
                        selected = draft.statusFilter == SupplierDebtStatusFilter.Partial,
                        testTag = "supplier-debt-filter-status-partial",
                        onClick = { draft = draft.copy(statusFilter = SupplierDebtStatusFilter.Partial) }
                    ),
                    SalesFilterChipOption(
                        id = SupplierDebtStatusFilter.Paid.name,
                        label = ownerSupplierDebtStatusLabel(SupplierDebtStatusFilter.Paid),
                        selected = draft.statusFilter == SupplierDebtStatusFilter.Paid,
                        testTag = "supplier-debt-filter-status-paid",
                        onClick = { draft = draft.copy(statusFilter = SupplierDebtStatusFilter.Paid) }
                    )
                )
            )

            Spacer(modifier = Modifier.height(sectionSpacing))

            FilterSection(
                label = "Jatuh tempo",
                columns = 2,
                options = listOf(
                    SalesFilterChipOption(
                        id = SupplierDebtDueFilter.All.name,
                        label = ownerSupplierDebtDueLabel(SupplierDebtDueFilter.All),
                        selected = draft.dueFilter == SupplierDebtDueFilter.All,
                        testTag = "supplier-debt-filter-due-all",
                        onClick = { draft = draft.copy(dueFilter = SupplierDebtDueFilter.All) }
                    ),
                    SalesFilterChipOption(
                        id = SupplierDebtDueFilter.Overdue.name,
                        label = ownerSupplierDebtDueLabel(SupplierDebtDueFilter.Overdue),
                        selected = draft.dueFilter == SupplierDebtDueFilter.Overdue,
                        testTag = "supplier-debt-filter-due-overdue",
                        onClick = { draft = draft.copy(dueFilter = SupplierDebtDueFilter.Overdue) }
                    ),
                    SalesFilterChipOption(
                        id = SupplierDebtDueFilter.DueToday.name,
                        label = ownerSupplierDebtDueLabel(SupplierDebtDueFilter.DueToday),
                        selected = draft.dueFilter == SupplierDebtDueFilter.DueToday,
                        testTag = "supplier-debt-filter-due-today",
                        onClick = { draft = draft.copy(dueFilter = SupplierDebtDueFilter.DueToday) }
                    ),
                    SalesFilterChipOption(
                        id = SupplierDebtDueFilter.Upcoming.name,
                        label = ownerSupplierDebtDueLabel(SupplierDebtDueFilter.Upcoming),
                        selected = draft.dueFilter == SupplierDebtDueFilter.Upcoming,
                        testTag = "supplier-debt-filter-due-upcoming",
                        onClick = { draft = draft.copy(dueFilter = SupplierDebtDueFilter.Upcoming) }
                    )
                )
            )

            Spacer(modifier = Modifier.height(sectionSpacing))

            FilterSection(
                label = "Urutkan",
                columns = 2,
                options = listOf(
                    SalesFilterChipOption(
                        id = SupplierDebtSortOrder.NearestDueDate.name,
                        label = ownerSupplierDebtSortLabel(SupplierDebtSortOrder.NearestDueDate),
                        selected = draft.sortOrder == SupplierDebtSortOrder.NearestDueDate,
                        testTag = "supplier-debt-filter-sort-nearest",
                        onClick = { draft = draft.copy(sortOrder = SupplierDebtSortOrder.NearestDueDate) }
                    ),
                    SalesFilterChipOption(
                        id = SupplierDebtSortOrder.HighestAmount.name,
                        label = ownerSupplierDebtSortLabel(SupplierDebtSortOrder.HighestAmount),
                        selected = draft.sortOrder == SupplierDebtSortOrder.HighestAmount,
                        testTag = "supplier-debt-filter-sort-highest",
                        onClick = { draft = draft.copy(sortOrder = SupplierDebtSortOrder.HighestAmount) }
                    ),
                    SalesFilterChipOption(
                        id = SupplierDebtSortOrder.SupplierNameAsc.name,
                        label = ownerSupplierDebtSortLabel(SupplierDebtSortOrder.SupplierNameAsc),
                        selected = draft.sortOrder == SupplierDebtSortOrder.SupplierNameAsc,
                        span = 2,
                        testTag = "supplier-debt-filter-sort-name",
                        onClick = { draft = draft.copy(sortOrder = SupplierDebtSortOrder.SupplierNameAsc) }
                    )
                )
            )
        }
    }
}
