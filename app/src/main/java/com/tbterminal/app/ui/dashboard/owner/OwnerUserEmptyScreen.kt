package com.tbterminal.app.ui.dashboard.owner

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tbterminal.app.ui.components.RefreshableContent
import com.tbterminal.app.ui.components.SkeletonBox
import com.tbterminal.app.ui.components.TopFloatingCapsule
import com.tbterminal.app.ui.dashboard.LocalBackofficePageNavigation
import com.tbterminal.app.ui.dashboard.admin.AdminDestination
import com.tbterminal.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import com.tbterminal.app.ui.theme.Brand
import com.tbterminal.app.ui.theme.Muted
import com.tbterminal.app.ui.theme.OnBrand
import com.tbterminal.app.ui.theme.OwnerDivider
import com.tbterminal.app.ui.theme.OwnerGreenInk
import com.tbterminal.app.ui.theme.OwnerQuickActionSurface
import com.tbterminal.app.ui.theme.OwnerTextMuted
import com.tbterminal.app.ui.theme.OwnerTextPrimary
import com.tbterminal.app.ui.theme.SurfaceWhite
import com.tbterminal.app.ui.theme.TbterminalappTheme
import com.tbterminal.app.ui.users.StaffStatus
import com.tbterminal.app.ui.users.UserManagementUiState

internal object OwnerUserToastBridge {
    private var pendingMessage: String? = null

    fun setPendingSuccess(message: String) {
        pendingMessage = message
    }

    fun consumePendingSuccess(): String? {
        val value = pendingMessage
        pendingMessage = null
        return value
    }
}

@Immutable
internal data class UserEmptySummaryUiState(
    val totalUsers: Long = 0L,
    val activeCount: Int = 0,
    val inactiveCount: Int = 0,
    val isUnavailable: Boolean = false,
)

@Immutable
internal data class UserEmptySpec(
    val icon: ImageVector,
    val iconContainerColor: Color,
    val iconTint: Color,
    val title: String,
    val description: String
)

internal fun UserManagementUiState.toUserEmptySummary(
    isUnavailable: Boolean = false,
): UserEmptySummaryUiState {
    val active = staffMembers.count { it.status == StaffStatus.Active }
    val inactive = staffMembers.count { it.status == StaffStatus.Inactive }
    return UserEmptySummaryUiState(
        totalUsers = totalStaff,
        activeCount = active,
        inactiveCount = inactive,
        isUnavailable = isUnavailable,
    )
}

internal fun userEmptyStateSpecFor(
    searchQuery: String,
    isFiltered: Boolean
): UserEmptySpec {
    val trimmedQuery = searchQuery.trim()
    return when {
        trimmedQuery.isNotEmpty() -> UserEmptySpec(
            icon = OwnerIcons.Search,
            iconContainerColor = OwnerQuickActionSurface,
            iconTint = OwnerTextMuted,
            title = "\"$trimmedQuery\" tidak ditemukan",
            description = "Periksa ejaan atau cari dengan username maupun email."
        )
        isFiltered -> UserEmptySpec(
            icon = OwnerIcons.Search,
            iconContainerColor = OwnerQuickActionSurface,
            iconTint = OwnerTextMuted,
            title = "Pengguna tidak ditemukan",
            description = "Ubah pilihan filter atau tambahkan pengguna baru."
        )
        else -> UserEmptySpec(
            icon = OwnerIcons.CustomersEmptyGroup,
            iconContainerColor = SurfaceWhite,
            iconTint = OwnerGreenInk,
            title = "Belum ada pengguna",
            description = "Tambahkan akun admin atau kasir untuk mengelola operasional dan hak akses."
        )
    }
}

@Composable
internal fun OwnerUserEmptyScreen(
    summary: UserEmptySummaryUiState,
    isSearchExpanded: Boolean,
    searchQuery: String,
    isFiltered: Boolean,
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchChanged: (String) -> Unit,
    onOpenFilter: () -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    panelContent: @Composable (isTablet: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    onAddUserClick: () -> Unit = {},
    showPhoneAddAction: Boolean = false,
    autoFocusSearch: Boolean = true,
    centerPanelContent: Boolean = true,
    initialPhoneHeaderCollapsed: Boolean = false
) {
    OwnerSecondaryEmptyScaffold(
        title = "Pengguna & akses",
        topBar = {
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
        summaryContent = { isTablet ->
            UserSummaryStats(summary = summary, isTablet = isTablet)
        },
        statsContent = { isTablet ->
            UserBreakdownCard(summary = summary, isTablet = isTablet)
        },
        onNavSelect = onNavSelect,
        centerPanelContent = centerPanelContent,
        initialPhoneHeaderCollapsed = initialPhoneHeaderCollapsed,
        phoneFloatingActions = if (showPhoneAddAction) {
            listOf(
                OwnerSpeedDialAction(
                    label = "Tambah",
                    icon = OwnerIcons.Plus,
                    onClick = onAddUserClick,
                    testTag = "user-floating-cta",
                    contentDescription = "Tambah pengguna",
                    isPrimary = true,
                )
            )
        } else {
            emptyList()
        },
        showPhoneFloatingActions = showPhoneAddAction && !isSearchExpanded,
        panelContent = panelContent,
        modifier = modifier
    )
}

@Composable
internal fun UserTopBar(
    isSearchExpanded: Boolean,
    searchQuery: String,
    isFiltered: Boolean,
    showCollapsedAddCta: Boolean,
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchChanged: (String) -> Unit,
    onOpenFilter: () -> Unit,
    onAddUserClick: () -> Unit,
    autoFocusSearch: Boolean,
    modifier: Modifier = Modifier
) {
    OwnerSecondaryTopBar(
        title = "Pengguna & akses",
        isSearchExpanded = isSearchExpanded,
        searchQuery = searchQuery,
        isFiltered = isFiltered,
        showCollapsedAddCta = showCollapsedAddCta,
        onBack = onBack,
        onOpenSearch = onOpenSearch,
        onCloseSearch = onCloseSearch,
        onSearchChanged = onSearchChanged,
        onOpenFilter = onOpenFilter,
        onAddClick = onAddUserClick,
        autoFocusSearch = autoFocusSearch,
        backTestTag = "user-back-btn",
        searchTestTag = "user-toggle-search",
        filterTestTag = "user-open-filter",
        searchBackTestTag = "user-search-back",
        searchInputTestTag = "user-search-input",
        searchClearTestTag = "user-search-clear",
        searchPlaceholder = "Cari nama, username, atau email...",
        searchContentDescription = "Cari pengguna",
        filterContentDescription = "Filter pengguna",
        collapsedAddTestTag = "user-collapsed-cta",
        collapsedAddContentDescription = "Tambah pengguna",
        modifier = modifier
    )
}

@Composable
internal fun UserSummaryStats(
    summary: UserEmptySummaryUiState,
    modifier: Modifier = Modifier,
    isTablet: Boolean = false
) {
    OwnerSecondaryHeroSummary(
        label = "Total pengguna",
        totalCount = summary.totalUsers,
        unitLabel = "orang",
        totalCountTestTag = "user-total-count",
        activePillLabel = if (!summary.isUnavailable && summary.totalUsers > 0L) "${summary.activeCount} aktif" else null,
        activePillTestTag = "user-active-pill",
        isTablet = isTablet,
        countOverride = if (summary.isUnavailable) "\u2013" else null,
        modifier = modifier
    )
}

@Composable
internal fun UserBreakdownCard(
    summary: UserEmptySummaryUiState,
    modifier: Modifier = Modifier,
    isTablet: Boolean = false
) {
    val statsItems = remember(summary.activeCount, summary.inactiveCount, summary.isUnavailable) {
        listOf(
            GreenHeaderStatSpec(
                label = "Aktif",
                value = if (summary.isUnavailable) "\u2013" else summary.activeCount.toString(),
                testTag = "user-stat-active"
            ),
            GreenHeaderStatSpec(
                label = "Nonaktif",
                value = if (summary.isUnavailable) "\u2013" else summary.inactiveCount.toString(),
                testTag = "user-stat-inactive"
            )
        )
    }

    GreenHeaderStatsCard(
        items = statsItems,
        modifier = modifier,
        verticalPadding = if (isTablet) 14.dp else 16.dp,
        columnHorizontalPadding = 16.dp
    )
}

@Composable
internal fun OwnerUserLoadingSkeleton(compact: Boolean) {
    val count = if (compact) 4 else 5
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("user-loading-skeleton")
    ) {
        SkeletonBox(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(16.dp)
        )
        Spacer(modifier = Modifier.height(24.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SkeletonBox(modifier = Modifier.width(120.dp).height(18.dp), shape = RoundedCornerShape(6.dp))
            SkeletonBox(modifier = Modifier.width(96.dp).height(14.dp), shape = RoundedCornerShape(6.dp))
        }
        Spacer(modifier = Modifier.height(12.dp))
        repeat(count) { index ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SkeletonBox(modifier = Modifier.size(40.dp), shape = CircleShape)
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SkeletonBox(modifier = Modifier.width(140.dp).height(16.dp), shape = RoundedCornerShape(6.dp))
                    SkeletonBox(modifier = Modifier.width(180.dp).height(12.dp), shape = RoundedCornerShape(6.dp))
                }
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SkeletonBox(modifier = Modifier.width(56.dp).height(16.dp), shape = RoundedCornerShape(6.dp))
                    SkeletonBox(modifier = Modifier.width(72.dp).height(12.dp), shape = RoundedCornerShape(6.dp))
                }
            }
            if (index < count - 1) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 52.dp)
                        .height(1.dp)
                        .background(OwnerDivider)
                )
            }
        }
    }
}

@Composable
internal fun UserEmptyCenteredError(
    message: String,
    onRetry: () -> Unit,
    onAddUserClick: (() -> Unit)? = null,
    showInlineAddButton: Boolean = false,
) {
    val title = "Gagal memuat daftar pengguna"
    val detail = message.trim().takeIf {
        it.isNotEmpty() && !it.trimEnd('.').equals(title, ignoreCase = true)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp)
            .testTag("user-error-block"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = title,
            style = ownerTextStyle(
                fontSize = 16.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.SemiBold,
                color = OwnerTextPrimary
            ),
            textAlign = TextAlign.Center
        )
        if (detail != null) {
            Text(
                text = detail,
                style = ownerTextStyle(
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium,
                    color = Muted
                ),
                textAlign = TextAlign.Center
            )
        }
        Button(
            onClick = onRetry,
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Brand, contentColor = OnBrand),
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("user-retry-btn")
        ) {
            Text(
                text = "Muat ulang",
                style = ownerTextStyle(
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = OnBrand
                )
            )
        }
        if (showInlineAddButton && onAddUserClick != null) {
            OutlinedButton(
                onClick = onAddUserClick,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, OwnerDivider),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = OwnerGreenInk),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("add-user")
            ) {
                Text(
                    text = "Tambah pengguna",
                    style = ownerTextStyle(
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = OwnerGreenInk
                    )
                )
            }
        }
    }
}

@Preview(
    name = "OwnerUserEmptyPhone",
    showBackground = true,
    widthDp = 390,
    heightDp = 844
)
@Composable
internal fun OwnerUserEmptyPhonePreview() {
    val spec = userEmptyStateSpecFor(searchQuery = "", isFiltered = false)
    TbterminalappTheme {
        OwnerUserEmptyScreen(
            summary = UserEmptySummaryUiState(),
            isSearchExpanded = false,
            searchQuery = "",
            isFiltered = false,
            onBack = {},
            onOpenSearch = {},
            onCloseSearch = {},
            onSearchChanged = {},
            onOpenFilter = {},
            onNavSelect = {},
            autoFocusSearch = false,
            panelContent = { isTablet ->
                EmptyState(
                    icon = spec.icon,
                    iconContainerColor = spec.iconContainerColor,
                    iconTint = spec.iconTint,
                    title = spec.title,
                    description = spec.description,
                    showAddButton = true,
                    onAddCustomerClick = {},
                    buttonTestTag = "add-user",
                    buttonLabel = "Tambah pengguna",
                    modifier = if (isTablet) Modifier.widthIn(max = 360.dp) else Modifier
                )
            }
        )
    }
}

@Preview(
    name = "OwnerUserEmptyTablet",
    showBackground = true,
    widthDp = 1024,
    heightDp = 768
)
@Composable
internal fun OwnerUserEmptyTabletPreview() {
    val spec = userEmptyStateSpecFor(searchQuery = "", isFiltered = false)
    TbterminalappTheme {
        OwnerUserEmptyScreen(
            summary = UserEmptySummaryUiState(),
            isSearchExpanded = false,
            searchQuery = "",
            isFiltered = false,
            onBack = {},
            onOpenSearch = {},
            onCloseSearch = {},
            onSearchChanged = {},
            onOpenFilter = {},
            onNavSelect = {},
            autoFocusSearch = false,
            panelContent = { isTablet ->
                EmptyState(
                    icon = spec.icon,
                    iconContainerColor = spec.iconContainerColor,
                    iconTint = spec.iconTint,
                    title = spec.title,
                    description = spec.description,
                    showAddButton = true,
                    onAddCustomerClick = {},
                    buttonTestTag = "add-user",
                    buttonLabel = "Tambah pengguna",
                    modifier = if (isTablet) Modifier.widthIn(max = 360.dp) else Modifier
                )
            }
        )
    }
}

@Preview(
    name = "OwnerUserSearchEmpty",
    showBackground = true,
    widthDp = 390,
    heightDp = 844
)
@Composable
internal fun OwnerUserSearchEmptyPreview() {
    val spec = userEmptyStateSpecFor(searchQuery = "agus", isFiltered = false)
    TbterminalappTheme {
        OwnerUserEmptyScreen(
            summary = UserEmptySummaryUiState(totalUsers = 4, activeCount = 3, inactiveCount = 1),
            isSearchExpanded = true,
            searchQuery = "agus",
            isFiltered = false,
            onBack = {},
            onOpenSearch = {},
            onCloseSearch = {},
            onSearchChanged = {},
            onOpenFilter = {},
            onNavSelect = {},
            autoFocusSearch = false,
            panelContent = { isTablet ->
                EmptyState(
                    icon = spec.icon,
                    iconContainerColor = spec.iconContainerColor,
                    iconTint = spec.iconTint,
                    title = spec.title,
                    description = spec.description,
                    showAddButton = true,
                    onAddCustomerClick = {},
                    buttonTestTag = "add-user",
                    buttonLabel = "Tambah pengguna",
                    modifier = if (isTablet) Modifier.widthIn(max = 360.dp) else Modifier
                )
            }
        )
    }
}
