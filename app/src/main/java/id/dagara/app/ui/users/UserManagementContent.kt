package id.dagara.app.ui.users

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import id.dagara.app.ui.dashboard.owner.FilterFooter
import id.dagara.app.ui.dashboard.owner.FilterSection
import id.dagara.app.ui.dashboard.owner.FilterSheetContainer
import id.dagara.app.ui.dashboard.owner.OWNER_FILTER_MAX_PHONE_HEIGHT_FRACTION
import id.dagara.app.ui.dashboard.owner.OWNER_FILTER_TABLET_BREAKPOINT
import id.dagara.app.ui.dashboard.owner.SalesFilterChipOption

enum class UserStatusFilter(val label: String, val chipLabel: String) {
    All("Semua status", "Semua"),
    Active("Aktif", "Aktif"),
    Inactive("Nonaktif", "Nonaktif"),
}

enum class UserRoleFilter(val label: String) {
    All("Semua"),
    Kasir("Kasir"),
}

@Composable
internal fun UserFilterSheet(
    roleFilter: UserRoleFilter,
    statusFilter: UserStatusFilter,
    onApplyFilter: (UserRoleFilter, UserStatusFilter) -> Unit,
    onDismiss: () -> Unit,
    sortOrder: UserSortOrder? = null,
    onSortApply: ((UserSortOrder) -> Unit)? = null,
) {
    var tempRoleFilter by remember(roleFilter) { mutableStateOf(roleFilter) }
    var tempStatusFilter by remember(statusFilter) { mutableStateOf(statusFilter) }
    var tempSortOrder by remember(sortOrder) { mutableStateOf(sortOrder ?: UserSortOrder.NAME_ASC) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isTablet = maxWidth >= OWNER_FILTER_TABLET_BREAKPOINT
        val availableHeight = maxHeight

        FilterSheetContainer(
            title = "Filter pengguna",
            isTablet = isTablet,
            availableHeight = availableHeight,
            onDismiss = onDismiss,
            sheetTestTag = "user-filter-sheet",
            closeTestTag = "user-filter-close",
            maxPhoneHeightFraction = OWNER_FILTER_MAX_PHONE_HEIGHT_FRACTION,
            footer = {
                FilterFooter(
                    isTablet = isTablet,
                    onReset = {
                        tempRoleFilter = UserRoleFilter.All
                        tempStatusFilter = UserStatusFilter.All
                        tempSortOrder = UserSortOrder.NAME_ASC
                        onApplyFilter(UserRoleFilter.All, UserStatusFilter.All)
                        onSortApply?.invoke(UserSortOrder.NAME_ASC)
                        onDismiss()
                    },
                    onApply = {
                        onApplyFilter(tempRoleFilter, tempStatusFilter)
                        onSortApply?.invoke(tempSortOrder)
                        onDismiss()
                    },
                    resetTestTag = "user-filter-reset",
                    applyTestTag = "user-filter-done"
                )
            }
        ) {
            val sectionSpacing = if (isTablet) 24.dp else 28.dp

            FilterSection(
                label = "Peran pengguna",
                columns = 2,
                modifier = Modifier.testTag("user-filter"),
                options = UserRoleFilter.entries.map { filter ->
                    SalesFilterChipOption(
                        id = filter.name,
                        label = filter.label,
                        selected = filter == tempRoleFilter,
                        testTag = "user-role-filter-${filter.name}",
                        onClick = { tempRoleFilter = filter }
                    )
                }
            )

            Spacer(modifier = Modifier.height(sectionSpacing))

            FilterSection(
                label = "Status akun",
                columns = 3,
                options = UserStatusFilter.entries.map { statusOption ->
                    SalesFilterChipOption(
                        id = statusOption.name,
                        label = statusOption.chipLabel,
                        selected = tempStatusFilter == statusOption,
                        testTag = "user-status-option-${statusOption.name}",
                        onClick = { tempStatusFilter = statusOption }
                    )
                }
            )

            if (sortOrder != null && onSortApply != null) {
                Spacer(modifier = Modifier.height(sectionSpacing))

                FilterSection(
                    label = "Urutkan",
                    columns = 3,
                    options = UserSortOrder.entries.map { order ->
                        SalesFilterChipOption(
                            id = order.name,
                            label = order.label,
                            selected = tempSortOrder == order,
                            testTag = "user-sort-option-${order.name}",
                            onClick = { tempSortOrder = order }
                        )
                    }
                )
            }
        }
    }
}
