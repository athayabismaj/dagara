package com.tbterminal.app.ui.dashboard.owner

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.tbterminal.app.ui.auth.AlertType
import com.tbterminal.app.ui.auth.AppAlert
import com.tbterminal.app.ui.components.RefreshableContent
import com.tbterminal.app.ui.components.TopFloatingCapsule
import com.tbterminal.app.ui.dashboard.LocalBackofficePageNavigation
import com.tbterminal.app.ui.dashboard.admin.AdminDestination
import com.tbterminal.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import com.tbterminal.app.ui.theme.FieldErrorColor
import com.tbterminal.app.ui.theme.OwnerLine
import com.tbterminal.app.ui.theme.OwnerPageBg
import com.tbterminal.app.ui.theme.OwnerTabletLine
import com.tbterminal.app.ui.theme.OwnerTabletSheetBg
import com.tbterminal.app.ui.theme.OwnerTextMuted
import com.tbterminal.app.ui.theme.OwnerTextPrimary
import com.tbterminal.app.ui.theme.SurfaceWhite
import com.tbterminal.app.ui.theme.TbterminalappTheme
import com.tbterminal.app.ui.users.StaffMember
import com.tbterminal.app.ui.users.StaffRole
import com.tbterminal.app.ui.users.StaffStatus
import com.tbterminal.app.ui.users.UserManagementUiState
import com.tbterminal.app.ui.users.UserRoleFilter
import com.tbterminal.app.ui.users.UserSortOrder
import com.tbterminal.app.ui.users.UserStatusFilter

private val OWNER_USER_DATA_TABLET_BREAKPOINT = OWNER_SECONDARY_TABLET_BREAKPOINT

internal fun filterAndSortOwnerUsers(
    staffMembers: List<StaffMember>,
    searchQuery: String,
    statusFilter: UserStatusFilter,
    roleFilter: UserRoleFilter,
    sortOrder: UserSortOrder
): List<StaffMember> {
    val trimmedQuery = searchQuery.trim()

    val filtered = staffMembers
        .asSequence()
        .filter { staff ->
            when (statusFilter) {
                UserStatusFilter.All -> true
                UserStatusFilter.Active -> staff.status == StaffStatus.Active
                UserStatusFilter.Inactive -> staff.status == StaffStatus.Inactive
            }
        }
        .filter { staff ->
            when (roleFilter) {
                UserRoleFilter.All -> true
                UserRoleFilter.Kasir -> staff.role == StaffRole.Kasir
            }
        }
        .filter { staff ->
            if (trimmedQuery.isEmpty()) {
                true
            } else {
                listOf(staff.name, staff.username, staff.rawEmail.orEmpty())
                    .any { it.contains(trimmedQuery, ignoreCase = true) }
            }
        }
        .toList()

    return when (sortOrder) {
        UserSortOrder.NAME_ASC -> filtered.sortedBy { it.name.lowercase() }
        UserSortOrder.NAME_DESC -> filtered.sortedByDescending { it.name.lowercase() }
        UserSortOrder.RECENT_LOGIN -> filtered.sortedWith(
            compareByDescending<StaffMember> { it.lastLoginEpochMillis ?: Long.MIN_VALUE }
                .thenBy { it.name.lowercase() }
        )
    }
}

private fun StaffRole.displayLabel(): String {
    return when (this) {
        StaffRole.Owner -> "Owner"
        StaffRole.Kasir -> "Kasir"
        StaffRole.Other -> "Staf"
    }
}

@Composable
internal fun OwnerUserRoute(
    uiState: UserManagementUiState,
    isSearchExpanded: Boolean,
    searchQuery: String,
    statusFilter: UserStatusFilter,
    roleFilter: UserRoleFilter,
    sortOrder: UserSortOrder,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchChanged: (String) -> Unit,
    onOpenFilter: () -> Unit,
    onAddUserClick: () -> Unit,
    onUserDetailClick: (String) -> Unit,
    onRefresh: () -> Unit,
    onBack: (() -> Unit)?,
    onDashboardClick: () -> Unit,
    onDismissActionMessage: () -> Unit
) {
    val destinationNavigator = LocalAdminDestinationNavigator.current
    val pageBack = LocalBackofficePageNavigation.current.onBack
    val navigateBack: () -> Unit = onBack ?: pageBack ?: {
        destinationNavigator?.invoke(AdminDestination.MoreHub) ?: onDashboardClick()
    }

    BackHandler(enabled = isSearchExpanded) {
        onCloseSearch()
    }
    BackHandler(enabled = !isSearchExpanded) {
        navigateBack()
    }

    fun handleNavSelect(destination: DashboardNavDestination) {
        when (destination) {
            DashboardNavDestination.BERANDA ->
                destinationNavigator?.invoke(AdminDestination.Dashboard) ?: onDashboardClick()
            DashboardNavDestination.TRANSAKSI ->
                destinationNavigator?.invoke(AdminDestination.TransactionsHub)
            DashboardNavDestination.KEUANGAN ->
                destinationNavigator?.invoke(AdminDestination.FinanceHub)
            DashboardNavDestination.STOK ->
                destinationNavigator?.invoke(AdminDestination.StockHub)
            DashboardNavDestination.MENU -> navigateBack()
        }
    }

    val isFiltered = statusFilter != UserStatusFilter.All || roleFilter != UserRoleFilter.All
    val displayedUsers = remember(
        uiState.staffMembers,
        searchQuery,
        statusFilter,
        roleFilter,
        sortOrder
    ) {
        filterAndSortOwnerUsers(
            staffMembers = uiState.staffMembers,
            searchQuery = searchQuery,
            statusFilter = statusFilter,
            roleFilter = roleFilter,
            sortOrder = sortOrder
        )
    }

    val isInitialLoading = uiState.isLoading && uiState.staffMembers.isEmpty()
    val isInitialError = uiState.errorMessage != null && uiState.staffMembers.isEmpty() && !uiState.isLoading
    val showEmptyState = !isInitialLoading && !isInitialError && displayedUsers.isEmpty()
    val summary = remember(uiState.staffMembers, uiState.totalStaff, isInitialError) {
        uiState.toUserEmptySummary(isUnavailable = isInitialError)
    }
    val emptySpec = userEmptyStateSpecFor(
        searchQuery = searchQuery,
        isFiltered = isFiltered
    )

    var pendingToastMessage by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        OwnerUserToastBridge.consumePendingSuccess()?.let {
            pendingToastMessage = it
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        RefreshableContent(
            isRefreshing = uiState.isLoading && uiState.staffMembers.isNotEmpty(),
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize()
        ) {
            if (isInitialLoading || isInitialError || showEmptyState) {
                OwnerUserEmptyScreen(
                    summary = summary,
                    isSearchExpanded = isSearchExpanded,
                    searchQuery = searchQuery,
                    isFiltered = isFiltered,
                    onBack = navigateBack,
                    onOpenSearch = onOpenSearch,
                    onCloseSearch = onCloseSearch,
                    onSearchChanged = onSearchChanged,
                    onOpenFilter = onOpenFilter,
                    onNavSelect = ::handleNavSelect,
                    onAddUserClick = onAddUserClick,
                    showPhoneAddAction = isInitialError,
                    centerPanelContent = !isInitialLoading,
                    panelContent = { isTablet ->
                        when {
                            isInitialLoading -> OwnerUserLoadingSkeleton(compact = !isTablet)
                            isInitialError -> UserEmptyCenteredError(
                                message = uiState.errorMessage.orEmpty(),
                                onRetry = onRefresh,
                                onAddUserClick = onAddUserClick,
                                showInlineAddButton = isTablet,
                            )
                            else -> EmptyState(
                                icon = emptySpec.icon,
                                iconContainerColor = emptySpec.iconContainerColor,
                                iconTint = emptySpec.iconTint,
                                title = emptySpec.title,
                                description = emptySpec.description,
                                showAddButton = searchQuery.isBlank(),
                                onAddCustomerClick = onAddUserClick,
                                buttonTestTag = "add-user",
                                buttonLabel = "Tambah pengguna",
                                modifier = if (isTablet) Modifier.widthIn(max = 360.dp) else Modifier
                            )
                        }
                    }
                )
            } else {
                OwnerUserDataScreen(
                    summary = summary,
                    staffMembers = displayedUsers,
                    sortLabel = sortOrder.label,
                    statusFilter = statusFilter,
                    isSearchExpanded = isSearchExpanded,
                    searchQuery = searchQuery,
                    isFiltered = isFiltered,
                    onBack = navigateBack,
                    onOpenSearch = onOpenSearch,
                    onCloseSearch = onCloseSearch,
                    onSearchChanged = onSearchChanged,
                    onOpenFilter = onOpenFilter,
                    onAddUserClick = onAddUserClick,
                    onStaffClick = { onUserDetailClick(it.id) },
                    onNavSelect = ::handleNavSelect
                )
            }
        }

        TopFloatingCapsule(
            message = uiState.actionSuccessMessage,
            error = uiState.actionErrorMessage,
            onDismiss = onDismissActionMessage,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .zIndex(99f)
        )

        AppAlert(
            type = AlertType.Success,
            title = pendingToastMessage.orEmpty(),
            message = "",
            visible = !pendingToastMessage.isNullOrBlank(),
            onDismiss = { pendingToastMessage = null },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .zIndex(99f)
        )
    }
}

@Composable
internal fun OwnerUserDataScreen(
    summary: UserEmptySummaryUiState,
    staffMembers: List<StaffMember>,
    sortLabel: String,
    statusFilter: UserStatusFilter = UserStatusFilter.All,
    isSearchExpanded: Boolean,
    searchQuery: String,
    isFiltered: Boolean,
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchChanged: (String) -> Unit,
    onOpenFilter: () -> Unit,
    onAddUserClick: () -> Unit,
    onStaffClick: (StaffMember) -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    modifier: Modifier = Modifier,
    autoFocusSearch: Boolean = true,
    listState: LazyListState = rememberLazyListState(),
    initialPhoneHeaderCollapsed: Boolean = false
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(SurfaceWhite)
    ) {
        val isTablet = maxWidth >= OWNER_USER_DATA_TABLET_BREAKPOINT
        if (isTablet) {
            TabletUserDataLayout(
                summary = summary,
                staffMembers = staffMembers,
                sortLabel = sortLabel,
                statusFilter = statusFilter,
                isSearchExpanded = isSearchExpanded,
                searchQuery = searchQuery,
                isFiltered = isFiltered,
                listState = listState,
                onBack = onBack,
                onOpenSearch = onOpenSearch,
                onCloseSearch = onCloseSearch,
                onSearchChanged = onSearchChanged,
                onOpenFilter = onOpenFilter,
                onAddUserClick = onAddUserClick,
                onStaffClick = onStaffClick,
                onNavSelect = onNavSelect,
                autoFocusSearch = autoFocusSearch
            )
        } else {
            PhoneUserDataLayout(
                summary = summary,
                staffMembers = staffMembers,
                sortLabel = sortLabel,
                statusFilter = statusFilter,
                isSearchExpanded = isSearchExpanded,
                searchQuery = searchQuery,
                isFiltered = isFiltered,
                listState = listState,
                onBack = onBack,
                onOpenSearch = onOpenSearch,
                onCloseSearch = onCloseSearch,
                onSearchChanged = onSearchChanged,
                onOpenFilter = onOpenFilter,
                onAddUserClick = onAddUserClick,
                onStaffClick = onStaffClick,
                autoFocusSearch = autoFocusSearch,
                initialHeaderCollapsed = initialPhoneHeaderCollapsed
            )
        }
    }
}

@Composable
private fun UserListSectionTitleRow(
    sortLabel: String,
    statusFilter: UserStatusFilter,
    isTablet: Boolean,
    modifier: Modifier = Modifier
) {
    val sectionTitle = when (statusFilter) {
        UserStatusFilter.All -> "Semua pengguna"
        UserStatusFilter.Active -> "Pengguna aktif"
        UserStatusFilter.Inactive -> "Pengguna nonaktif"
    }
    OwnerSecondarySectionHeaderRow(
        sectionTitle = sectionTitle,
        sortLabel = sortLabel,
        sortTestTag = "user-sort-label",
        isTablet = isTablet,
        modifier = modifier
    )
}

@Composable
private fun UserListHeaderSection(
    sortLabel: String,
    statusFilter: UserStatusFilter,
    isTablet: Boolean,
    onAddUserClick: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        OwnerSecondaryPrimaryAddButton(
            label = "Tambah pengguna",
            testTag = "add-user",
            onClick = onAddUserClick
        )
        Spacer(modifier = Modifier.height(24.dp))

        UserListSectionTitleRow(
            sortLabel = sortLabel,
            statusFilter = statusFilter,
            isTablet = isTablet
        )
    }
}

@Composable
private fun PhoneUserDataLayout(
    summary: UserEmptySummaryUiState,
    staffMembers: List<StaffMember>,
    sortLabel: String,
    statusFilter: UserStatusFilter,
    isSearchExpanded: Boolean,
    searchQuery: String,
    isFiltered: Boolean,
    listState: LazyListState,
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchChanged: (String) -> Unit,
    onOpenFilter: () -> Unit,
    onAddUserClick: () -> Unit,
    onStaffClick: (StaffMember) -> Unit,
    autoFocusSearch: Boolean,
    initialHeaderCollapsed: Boolean = false
) {
    GreenCollapsingLazyHeader(
        expandedTitle = "Pengguna & akses",
        collapsedTitle = "Pengguna & akses",
        avatar = {},
        customTopBar = {
            UserTopBar(
                isSearchExpanded = isSearchExpanded,
                searchQuery = searchQuery,
                isFiltered = isFiltered,
                showCollapsedAddCta = false,
                onBack = onBack,
                onOpenSearch = onOpenSearch,
                onCloseSearch = onCloseSearch,
                onSearchChanged = onSearchChanged,
                onOpenFilter = onOpenFilter,
                onAddUserClick = onAddUserClick,
                autoFocusSearch = autoFocusSearch
            )
        },
        heroTopPadding = 12.dp,
        heroBottomPadding = 28.dp,
        sheetBackgroundColor = OwnerPageBg,
        listState = listState,
        listTestTag = "owner-user-lazy-list",
        initialCollapsed = initialHeaderCollapsed,
        summaryContent = {
            UserSummaryStats(summary = summary, isTablet = false)
        },
        statsContent = {
            UserBreakdownCard(summary = summary, isTablet = false)
        },
        floatingAction = {
            OwnerSecondaryFloatingAddPill(
                visible = !isSearchExpanded,
                label = "Tambah",
                contentDescription = "Tambah pengguna",
                testTag = "user-floating-cta",
                onClick = onAddUserClick
            )
        }
    ) {
        item(key = "user-section-header") {
            UserListSectionTitleRow(
                sortLabel = sortLabel,
                statusFilter = statusFilter,
                isTablet = false,
                modifier = Modifier.padding(horizontal = 21.dp)
            )
        }

        itemsIndexed(
            items = staffMembers,
            key = { _, staff -> staff.id }
        ) { index, staff ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 21.dp)
            ) {
                UserRow(
                    staff = staff,
                    onClick = { onStaffClick(staff) },
                    dotBorderColor = OwnerPageBg
                )
                if (index < staffMembers.lastIndex) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 52.dp)
                            .height(1.dp)
                            .background(OwnerLine)
                    )
                }
            }
        }

        item(key = "user-footer") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 21.dp, top = 8.dp, end = 21.dp)
            ) {
                ListFooterState(
                    status = PelangganFooterStatus.END_OF_LIST,
                    onRetry = {},
                    loadingText = "Memuat pengguna lainnya\u2026",
                    endText = "Semua pengguna sudah ditampilkan",
                    footerTestTag = "user-list-footer",
                    retryTestTag = "user-footer-retry"
                )
            }
        }
    }
}

@Composable
private fun TabletUserDataLayout(
    summary: UserEmptySummaryUiState,
    staffMembers: List<StaffMember>,
    sortLabel: String,
    statusFilter: UserStatusFilter,
    isSearchExpanded: Boolean,
    searchQuery: String,
    isFiltered: Boolean,
    listState: LazyListState,
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchChanged: (String) -> Unit,
    onOpenFilter: () -> Unit,
    onAddUserClick: () -> Unit,
    onStaffClick: (StaffMember) -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    autoFocusSearch: Boolean
) {
    GreenTabletSplitScaffold(
        navRail = {
            OwnerTabletNavRail(
                activeDestination = DashboardNavDestination.MENU,
                onNavSelect = onNavSelect
            )
        },
        title = "Pengguna & akses",
        avatar = {},
        customTopBar = {
            UserTopBar(
                isSearchExpanded = isSearchExpanded,
                searchQuery = searchQuery,
                isFiltered = isFiltered,
                showCollapsedAddCta = false,
                onBack = onBack,
                onOpenSearch = onOpenSearch,
                onCloseSearch = onCloseSearch,
                onSearchChanged = onSearchChanged,
                onOpenFilter = onOpenFilter,
                onAddUserClick = onAddUserClick,
                autoFocusSearch = autoFocusSearch
            )
        },
        summaryAtBottom = true,
        summaryContent = {
            UserSummaryStats(summary = summary, isTablet = true)
        },
        statsContent = {
            UserBreakdownCard(summary = summary, isTablet = true)
        },
        sheetBackgroundColor = OwnerTabletSheetBg,
        sheetTopPadding = 36.dp,
        customSheetContent = { contentPadding ->
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("owner-user-lazy-list"),
                contentPadding = contentPadding
            ) {
                item(key = "user-top-controls") {
                    UserListHeaderSection(
                        sortLabel = sortLabel,
                        statusFilter = statusFilter,
                        isTablet = true,
                        onAddUserClick = onAddUserClick
                    )
                }

                itemsIndexed(
                    items = staffMembers,
                    key = { _, staff -> staff.id }
                ) { index, staff ->
                    Column(modifier = Modifier.fillMaxWidth()) {
                        UserRow(
                            staff = staff,
                            onClick = { onStaffClick(staff) },
                            dotBorderColor = OwnerTabletSheetBg
                        )
                        if (index < staffMembers.lastIndex) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 52.dp)
                                    .height(1.dp)
                                    .background(OwnerTabletLine)
                            )
                        }
                    }
                }

                item(key = "user-footer") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                    ) {
                        ListFooterState(
                            status = PelangganFooterStatus.END_OF_LIST,
                            onRetry = {},
                            loadingText = "Memuat pengguna lainnya\u2026",
                            endText = "Semua pengguna sudah ditampilkan",
                            footerTestTag = "user-list-footer",
                            retryTestTag = "user-footer-retry"
                        )
                    }
                }
            }
        }
    )
}

@Composable
private fun UserRow(
    staff: StaffMember,
    onClick: () -> Unit,
    dotBorderColor: Color = SurfaceWhite
) {
    val isActive = staff.status == StaffStatus.Active
    val subtitle = buildString {
        append("@${staff.username}")
        staff.rawEmail?.takeIf(String::isNotBlank)?.let { email ->
            append(" \u00B7 ")
            append(email)
        }
    }
    val roleLabel = staff.role.displayLabel()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(vertical = 16.dp)
            .testTag("user-row-${staff.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        StatusAvatar(
            name = staff.name,
            isActive = isActive,
            dotBorderColor = dotBorderColor
        )

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = staff.name,
                style = ownerTextStyle(
                    fontSize = 16.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (isActive) OwnerTextPrimary else OwnerTextMuted
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.cssLineBoxHeight(20.dp)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = ownerTextStyle(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Normal,
                    color = OwnerTextMuted
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.cssLineBoxHeight(18.dp)
            )
        }

        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = roleLabel,
                style = ownerTextStyle(
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isActive) OwnerTextPrimary else OwnerTextMuted
                ),
                maxLines = 1,
                modifier = Modifier.cssLineBoxHeight(20.dp)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = if (isActive) staff.lastLogin else "Nonaktif",
                style = ownerTextStyle(
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Normal,
                    color = if (isActive) OwnerTextMuted else FieldErrorColor
                ),
                maxLines = 1,
                modifier = Modifier.cssLineBoxHeight(16.dp)
            )
        }

        Box(
            modifier = Modifier.size(24.dp),
            contentAlignment = Alignment.Center
        ) {
            OwnerVectorIcon(
                imageVector = OwnerIcons.ChevronRight,
                tint = Color(0xFF3A3D3B),
                size = 20.dp
            )
        }
    }
}

internal fun sampleReferenceUsers(): List<StaffMember> = listOf(
    StaffMember(
        id = "u1",
        name = "Andi Pratama",
        email = "andi@tbterminal.id",
        rawEmail = "andi@tbterminal.id",
        username = "andi.kasir",
        roleId = "r-kasir",
        role = StaffRole.Kasir,
        status = StaffStatus.Active,
        lastLogin = "15 menit lalu",
        lastLoginEpochMillis = 1_760_000_000_000L,
        initials = "AP"
    ),
    StaffMember(
        id = "u2",
        name = "Rudi Kasir",
        email = "Email belum diisi",
        rawEmail = null,
        username = "rudi.kasir",
        roleId = "r-kasir",
        role = StaffRole.Kasir,
        status = StaffStatus.Active,
        lastLogin = "Baru saja",
        lastLoginEpochMillis = 1_760_001_000_000L,
        initials = "BK"
    ),
    StaffMember(
        id = "u3",
        name = "Sari Wijaya",
        email = "sari@tbterminal.id",
        rawEmail = "sari@tbterminal.id",
        username = "sari.kasir",
        roleId = "r-kasir",
        role = StaffRole.Kasir,
        status = StaffStatus.Inactive,
        lastLogin = "3 hari lalu",
        lastLoginEpochMillis = 1_759_700_000_000L,
        initials = "SW"
    )
)

@Preview(
    name = "OwnerUserDataPhone",
    showBackground = true,
    widthDp = 390,
    heightDp = 844
)
@Composable
internal fun OwnerUserDataPhonePreview() {
    val sample = sampleReferenceUsers()
    TbterminalappTheme {
        OwnerUserDataScreen(
            summary = UserEmptySummaryUiState(totalUsers = 3L, activeCount = 2, inactiveCount = 1),
            staffMembers = sample,
            sortLabel = UserSortOrder.NAME_ASC.label,
            isSearchExpanded = false,
            searchQuery = "",
            isFiltered = false,
            onBack = {},
            onOpenSearch = {},
            onCloseSearch = {},
            onSearchChanged = {},
            onOpenFilter = {},
            onAddUserClick = {},
            onStaffClick = {},
            onNavSelect = {},
            autoFocusSearch = false
        )
    }
}

@Preview(
    name = "OwnerUserDataTablet",
    showBackground = true,
    widthDp = 1024,
    heightDp = 768
)
@Composable
internal fun OwnerUserDataTabletPreview() {
    val sample = sampleReferenceUsers()
    TbterminalappTheme {
        OwnerUserDataScreen(
            summary = UserEmptySummaryUiState(totalUsers = 3L, activeCount = 2, inactiveCount = 1),
            staffMembers = sample,
            sortLabel = UserSortOrder.NAME_ASC.label,
            isSearchExpanded = false,
            searchQuery = "",
            isFiltered = false,
            onBack = {},
            onOpenSearch = {},
            onCloseSearch = {},
            onSearchChanged = {},
            onOpenFilter = {},
            onAddUserClick = {},
            onStaffClick = {},
            onNavSelect = {},
            autoFocusSearch = false
        )
    }
}
