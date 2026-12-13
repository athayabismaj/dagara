package com.tbterminal.app.ui.dashboard.owner

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.tbterminal.app.data.model.Receivable
import com.tbterminal.app.ui.components.RefreshableContent
import com.tbterminal.app.ui.components.TopFloatingCapsule
import com.tbterminal.app.ui.dashboard.LocalBackofficePageNavigation
import com.tbterminal.app.ui.dashboard.admin.AdminDestination
import com.tbterminal.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import com.tbterminal.app.ui.dashboard.cashier.LocalCashierScreenChrome
import com.tbterminal.app.ui.receivables.ReceivableDueFilter
import com.tbterminal.app.ui.receivables.ReceivableSortOrder
import com.tbterminal.app.ui.receivables.ReceivableStatusFilter
import com.tbterminal.app.ui.receivables.ReceivableUiState
import com.tbterminal.app.ui.theme.Brand
import com.tbterminal.app.ui.theme.FieldErrorColor
import com.tbterminal.app.ui.theme.Ink
import com.tbterminal.app.ui.theme.Muted
import com.tbterminal.app.ui.theme.OnBrand
import com.tbterminal.app.ui.theme.OwnerAmberInk
import com.tbterminal.app.ui.theme.OwnerBorder
import com.tbterminal.app.ui.theme.OwnerGreenInk
import com.tbterminal.app.ui.theme.OwnerQuickActionSurface
import com.tbterminal.app.ui.theme.OwnerTextMuted
import com.tbterminal.app.ui.theme.OwnerTextPrimary
import com.tbterminal.app.ui.theme.SurfaceWhite
import com.tbterminal.app.ui.theme.TbterminalappTheme
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

private val ReceivableWibZone = ZoneId.of("Asia/Jakarta")
private val ReceivableOverdueDotColor = Color(0xFFE11D48)

@Immutable
internal data class OwnerReceivablesSummaryUiState(
    val totalRemaining: BigDecimal = BigDecimal.ZERO,
    val customerCount: Long = 0L,
    val activeInvoiceCount: Long = 0L,
    val overdueCount: Long = 0L
)

@Immutable
internal data class OwnerCustomerReceivableGroup(
    val customerId: String,
    val customerName: String,
    val receivables: List<Receivable>,
    val totalRemaining: BigDecimal,
    val activeInvoiceCount: Int,
    val totalInvoiceCount: Int,
    val overdueCount: Int,
    val dueTodayCount: Int,
    val nearestDueDate: String?,
    val customerCode: String? = null,
)

@Immutable
internal data class OwnerReceivableEmptySpec(
    val title: String,
    val description: String,
    val icon: ImageVector,
    val actionLabel: String
)

internal fun buildOwnerCustomerReceivableGroups(
    receivables: List<Receivable>,
    sortOrder: ReceivableSortOrder,
    today: LocalDate = LocalDate.now(ReceivableWibZone)
): List<OwnerCustomerReceivableGroup> {
    if (receivables.isEmpty()) return emptyList()

    val groups = receivables
        .groupBy { it.customerId.ifBlank { it.customerName } }
        .map { (_, items) ->
            val first = items.first()
            val activeItems = items.filter { it.remainingAmount > BigDecimal.ZERO }
            val totalRemaining = items.fold(BigDecimal.ZERO) { acc, r ->
                acc.add(r.remainingAmount.coerceAtLeast(BigDecimal.ZERO))
            }
            var overdueCount = 0
            var dueTodayCount = 0
            activeItems.forEach { item ->
                val due = runCatching { LocalDate.parse(item.dueDate.take(10)) }.getOrNull()
                if (due != null) {
                    when {
                        due.isBefore(today) -> overdueCount++
                        due.isEqual(today) -> dueTodayCount++
                    }
                }
            }
            val dueSource = activeItems.ifEmpty { items }
            val nearestDueDate = dueSource
                .mapNotNull { item -> item.dueDate.take(10).takeIf { it.isNotBlank() } }
                .minOrNull()

            OwnerCustomerReceivableGroup(
                customerId = first.customerId,
                customerName = first.customerName.trim().ifEmpty { "Pelanggan" },
                receivables = items,
                totalRemaining = totalRemaining,
                activeInvoiceCount = activeItems.size,
                totalInvoiceCount = items.size,
                overdueCount = overdueCount,
                dueTodayCount = dueTodayCount,
                nearestDueDate = nearestDueDate,
                customerCode = items.firstNotNullOfOrNull { it.customerCode?.takeIf(String::isNotBlank) },
            )
        }

    return when (sortOrder) {
        ReceivableSortOrder.NearestDueDate -> groups.sortedWith(
            compareBy<OwnerCustomerReceivableGroup> { it.totalRemaining.compareTo(BigDecimal.ZERO) <= 0 }
                .thenBy { it.nearestDueDate ?: "9999-12-31" }
                .thenByDescending { it.totalRemaining }
                .thenBy { it.customerName.lowercase(Locale.ROOT) }
        )
        ReceivableSortOrder.HighestAmount -> groups.sortedWith(
            compareByDescending<OwnerCustomerReceivableGroup> { it.totalRemaining }
                .thenBy { it.nearestDueDate ?: "9999-12-31" }
                .thenBy { it.customerName.lowercase(Locale.ROOT) }
        )
        ReceivableSortOrder.CustomerNameAsc -> groups.sortedWith(
            compareBy<OwnerCustomerReceivableGroup> { it.customerName.lowercase(Locale.ROOT) }
        )
    }
}

internal fun computeOwnerReceivablesSummary(
    displayedReceivables: List<Receivable>,
    today: LocalDate = LocalDate.now(ReceivableWibZone)
): OwnerReceivablesSummaryUiState {
    val totalRemaining = displayedReceivables.fold(BigDecimal.ZERO) { acc, item ->
        acc.add(item.remainingAmount.coerceAtLeast(BigDecimal.ZERO))
    }
    val activeItems = displayedReceivables.filter { it.remainingAmount > BigDecimal.ZERO }
    val activeCustomers = activeItems
        .map { it.customerId.ifBlank { it.customerName } }
        .distinct()
        .size
    val fallbackCustomers = displayedReceivables
        .map { it.customerId.ifBlank { it.customerName } }
        .distinct()
        .size
    val customerCount = (if (activeCustomers > 0) activeCustomers else fallbackCustomers).toLong()
    val overdueCount = activeItems.count { item ->
        val due = runCatching { LocalDate.parse(item.dueDate.take(10)) }.getOrNull()
        due != null && due.isBefore(today)
    }.toLong()

    return OwnerReceivablesSummaryUiState(
        totalRemaining = totalRemaining,
        customerCount = customerCount,
        activeInvoiceCount = activeItems.size.toLong(),
        overdueCount = overdueCount
    )
}

internal fun ownerReceivablesPanelTitle(
    statusFilter: ReceivableStatusFilter,
    dueFilter: ReceivableDueFilter
): String {
    val parts = buildList {
        if (statusFilter != ReceivableStatusFilter.All) {
            add(ownerReceivableStatusLabel(statusFilter))
        }
        if (dueFilter != ReceivableDueFilter.All) {
            add(ownerReceivableDueLabel(dueFilter))
        }
    }
    return if (parts.isEmpty()) "Semua piutang" else parts.joinToString(" \u00B7 ")
}

internal fun formatReceivableShortDate(
    raw: String?,
    today: LocalDate = LocalDate.now(ReceivableWibZone)
): String {
    val trimmed = raw?.trim().orEmpty()
    if (trimmed.isEmpty()) return "-"
    val date = runCatching { LocalDate.parse(trimmed.take(10)) }.getOrNull() ?: return trimmed.take(10)
    return when {
        date.isEqual(today) -> "hari ini"
        date.year == today.year -> "${date.dayOfMonth} ${indonesianShortMonth(date.monthValue)}"
        else -> formatIndonesianDateShort(date)
    }
}

internal fun ownerReceivableEmptySpecFor(
    searchQuery: String,
    isFiltered: Boolean
): OwnerReceivableEmptySpec {
    val trimmed = searchQuery.trim()
    return when {
        trimmed.isNotEmpty() -> OwnerReceivableEmptySpec(
            title = "\"$trimmed\" tidak ditemukan",
            description = "Periksa ejaan nama pelanggan atau nomor nota, lalu coba lagi.",
            icon = OwnerIcons.SearchNotFound,
            actionLabel = ""
        )
        isFiltered -> OwnerReceivableEmptySpec(
            title = "Piutang tidak ditemukan",
            description = "Tidak ada piutang yang cocok dengan filter status atau jatuh tempo saat ini.",
            icon = OwnerIcons.Search,
            actionLabel = "Reset filter"
        )
        else -> OwnerReceivableEmptySpec(
            title = "Belum ada piutang pelanggan",
            description = "Penjualan kredit atau catatan saldo awal piutang akan muncul di sini.",
            icon = OwnerIcons.Customers,
            actionLabel = "Catat saldo awal"
        )
    }
}

/**
 * Route Owner untuk halaman Piutang Pelanggan yang selaras dengan Kas Harian:
 * hero hijau total piutang + 3 metrik, aksi ringkas tanpa kartu, daftar per pelanggan 2 baris,
 * infinite scroll, dan modal filter status/jatuh tempo/urutan.
 */
@Composable
internal fun OwnerPiutangPelangganRoute(
    uiState: ReceivableUiState,
    canAdjust: Boolean,
    isSearchExpanded: Boolean,
    showFilterPopup: Boolean,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchChanged: (String) -> Unit,
    onOpenFilter: () -> Unit,
    onDismissFilter: () -> Unit,
    onApplyFilter: (ReceivableStatusFilter, ReceivableDueFilter, ReceivableSortOrder) -> Unit,
    onRefresh: () -> Unit,
    onLoadNextPage: () -> Unit,
    onRetryLoadMore: (Int) -> Unit,
    onAddOpeningBalance: () -> Unit,
    onAddAdjustment: () -> Unit,
    onQuickBillClick: () -> Unit,
    onCustomerDetailClick: (String) -> Unit,
    onBack: (() -> Unit)?,
    onDashboardClick: () -> Unit,
    onDismissMessage: () -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    autoFocusSearch: Boolean = true,
    canAddOpeningBalance: Boolean = true,
    topContent: (@Composable () -> Unit)? = null,
) {
    val cashierChrome = LocalCashierScreenChrome.current
    val destinationNavigator = LocalAdminDestinationNavigator.current
    val pageBack = LocalBackofficePageNavigation.current.onBack
    val navigateBack: () -> Unit = pageBack ?: cashierChrome?.onBack ?: onBack ?: {
        destinationNavigator?.invoke(AdminDestination.FinanceHub) ?: onDashboardClick()
    }
    val handleNavSelect: (DashboardNavDestination) -> Unit = { destination ->
        when (destination) {
            DashboardNavDestination.BERANDA ->
                destinationNavigator?.invoke(AdminDestination.Dashboard) ?: onDashboardClick()
            DashboardNavDestination.TRANSAKSI ->
                destinationNavigator?.invoke(AdminDestination.TransactionsHub)
            DashboardNavDestination.KEUANGAN ->
                navigateBack()
            DashboardNavDestination.STOK ->
                destinationNavigator?.invoke(AdminDestination.StockHub)
            DashboardNavDestination.MENU ->
                destinationNavigator?.invoke(AdminDestination.MoreHub)
        }
    }

    BackHandler(enabled = isSearchExpanded) { onCloseSearch() }
    BackHandler(enabled = !isSearchExpanded) { navigateBack() }

    val today = remember { LocalDate.now(ReceivableWibZone) }
    val filteredReceivables = remember(
        uiState.receivables,
        uiState.searchQuery,
        uiState.statusFilter,
        uiState.dueFilter,
        uiState.sortOrder
    ) {
        val statusApi = uiState.statusFilter.apiValue
        if (statusApi == null) {
            uiState.filteredReceivables
        } else {
            uiState.filteredReceivables.filter { it.status.equals(statusApi, ignoreCase = true) }
        }
    }
    val customerGroups = remember(filteredReceivables, uiState.sortOrder, today) {
        buildOwnerCustomerReceivableGroups(
            receivables = filteredReceivables,
            sortOrder = uiState.sortOrder,
            today = today
        )
    }
    val summary = remember(filteredReceivables, today) {
        computeOwnerReceivablesSummary(
            displayedReceivables = filteredReceivables,
            today = today
        )
    }
    val isFiltered = uiState.statusFilter != ReceivableStatusFilter.All ||
        uiState.dueFilter != ReceivableDueFilter.All ||
        uiState.sortOrder != ReceivableSortOrder.NearestDueDate

    val panelTitle = remember(uiState.statusFilter, uiState.dueFilter) {
        ownerReceivablesPanelTitle(uiState.statusFilter, uiState.dueFilter)
    }
    val sortLabel = remember(uiState.sortOrder) {
        "Urut: ${ownerReceivableSortLabel(uiState.sortOrder)}"
    }

    val hasMorePages = uiState.page < uiState.totalPages
    val footerStatus = when {
        customerGroups.isEmpty() -> PelangganFooterStatus.NONE
        uiState.isLoadingMore -> PelangganFooterStatus.LOADING
        uiState.loadMoreError != null -> PelangganFooterStatus.ERROR
        !hasMorePages -> PelangganFooterStatus.END_OF_LIST
        else -> PelangganFooterStatus.NONE
    }

    val feedbackMessage = uiState.message
    val transientError = when {
        uiState.errorMessage != null && uiState.receivables.isNotEmpty() -> uiState.errorMessage
        else -> null
    }

    val isCashierTopLevel = cashierChrome != null
    val showBackButton = !isCashierTopLevel
    val cashierEmptyFabActions = if (cashierChrome != null) {
        buildPiutangPhoneFloatingActions(
            canAdjust = canAdjust,
            canAddOpeningBalance = canAddOpeningBalance,
            onAddOpeningBalance = onAddOpeningBalance,
            onAddAdjustment = onAddAdjustment,
            onQuickBillClick = onQuickBillClick,
            onCustomersClick = cashierChrome.onCustomersClick,
            onReceivablePaymentsClick = cashierChrome.onReceivablePaymentsClick
        )
    } else {
        emptyList()
    }

    Box(modifier = modifier.fillMaxSize()) {
        RefreshableContent(
            isRefreshing = uiState.isLoading && uiState.receivables.isNotEmpty(),
            onRefresh = onRefresh
        ) {
            when {
                uiState.isLoading && uiState.receivables.isEmpty() -> {
                    OwnerPiutangPelangganEmptyScreen(
                        summary = summary,
                        isSearchExpanded = isSearchExpanded,
                        searchQuery = uiState.searchQuery,
                        isFiltered = isFiltered,
                        onBack = navigateBack,
                        onOpenSearch = onOpenSearch,
                        onCloseSearch = onCloseSearch,
                        onSearchChanged = onSearchChanged,
                        onOpenFilter = onOpenFilter,
                        onNavSelect = handleNavSelect,
                        centerPanelContent = false,
                        autoFocusSearch = autoFocusSearch,
                        topContent = topContent,
                        showBackButton = showBackButton,
                        phoneFloatingActions = cashierEmptyFabActions,
                        panelContent = { isTablet ->
                            OwnerHistoryLoadingSkeleton(
                                compact = !isTablet,
                                modifier = Modifier.testTag("receivable-skeleton")
                            )
                        }
                    )
                }

                uiState.errorMessage != null && uiState.receivables.isEmpty() -> {
                    OwnerPiutangPelangganEmptyScreen(
                        summary = summary,
                        isSearchExpanded = isSearchExpanded,
                        searchQuery = uiState.searchQuery,
                        isFiltered = isFiltered,
                        onBack = navigateBack,
                        onOpenSearch = onOpenSearch,
                        onCloseSearch = onCloseSearch,
                        onSearchChanged = onSearchChanged,
                        onOpenFilter = onOpenFilter,
                        onNavSelect = handleNavSelect,
                        centerPanelContent = true,
                        autoFocusSearch = autoFocusSearch,
                        topContent = topContent,
                        showBackButton = showBackButton,
                        phoneFloatingActions = cashierEmptyFabActions,
                        panelContent = {
                            CatalogErrorPanel(
                                message = uiState.errorMessage,
                                retryTestTag = "receivable-retry",
                                onRetry = onRefresh
                            )
                        }
                    )
                }

                customerGroups.isEmpty() -> {
                    val emptySpec = remember(uiState.searchQuery, isFiltered) {
                        ownerReceivableEmptySpecFor(
                            searchQuery = uiState.searchQuery,
                            isFiltered = isFiltered
                        )
                    }
                    OwnerPiutangPelangganEmptyScreen(
                        summary = summary,
                        isSearchExpanded = isSearchExpanded,
                        searchQuery = uiState.searchQuery,
                        isFiltered = isFiltered,
                        onBack = navigateBack,
                        onOpenSearch = onOpenSearch,
                        onCloseSearch = onCloseSearch,
                        onSearchChanged = onSearchChanged,
                        onOpenFilter = onOpenFilter,
                        onNavSelect = handleNavSelect,
                        centerPanelContent = true,
                        autoFocusSearch = autoFocusSearch,
                        topContent = topContent,
                        showBackButton = showBackButton,
                        phoneFloatingActions = cashierEmptyFabActions,
                        panelContent = { isTablet ->
                            EmptyState(
                                icon = emptySpec.icon,
                                iconContainerColor = OwnerQuickActionSurface,
                                iconTint = OwnerTextMuted,
                                title = emptySpec.title,
                                description = emptySpec.description,
                                showAddButton = emptySpec.actionLabel.isNotEmpty() && (isFiltered || canAddOpeningBalance),
                                onAddCustomerClick = {
                                    if (isFiltered) {
                                        onApplyFilter(
                                            ReceivableStatusFilter.All,
                                            ReceivableDueFilter.All,
                                            ReceivableSortOrder.NearestDueDate
                                        )
                                    } else {
                                        onAddOpeningBalance()
                                    }
                                },
                                buttonTestTag = "receivable-empty-action",
                                buttonLabel = emptySpec.actionLabel,
                                modifier = if (isTablet) Modifier.widthIn(max = 360.dp) else Modifier
                            )
                        }
                    )
                }

                else -> {
                    OwnerPiutangPelangganDataScreen(
                        summary = summary,
                        customerGroups = customerGroups,
                        canAdjust = canAdjust,
                        panelTitle = panelTitle,
                        sortLabel = sortLabel,
                        footerStatus = footerStatus,
                        hasMorePages = hasMorePages,
                        isSearchExpanded = isSearchExpanded,
                        searchQuery = uiState.searchQuery,
                        isFiltered = isFiltered,
                        onBack = navigateBack,
                        onOpenSearch = onOpenSearch,
                        onCloseSearch = onCloseSearch,
                        onSearchChanged = onSearchChanged,
                        onOpenFilter = onOpenFilter,
                        onAddOpeningBalance = onAddOpeningBalance,
                        onAddAdjustment = onAddAdjustment,
                        onQuickBillClick = onQuickBillClick,
                        onCustomerClick = { onCustomerDetailClick(it.customerId) },
                        onLoadMore = onLoadNextPage,
                        onRetryLoadMore = { onRetryLoadMore(uiState.page + 1) },
                        onNavSelect = handleNavSelect,
                        today = today,
                        autoFocusSearch = autoFocusSearch,
                        listState = listState,
                        topNoticeContent = topContent,
                        showBackButton = showBackButton,
                        canAddOpeningBalance = canAddOpeningBalance,
                        onCustomersClick = cashierChrome?.onCustomersClick,
                        onReceivablePaymentsClick = cashierChrome?.onReceivablePaymentsClick,
                    )
                }
            }
        }

        if (feedbackMessage != null || transientError != null) {
            TopFloatingCapsule(
                message = feedbackMessage,
                error = transientError,
                onDismiss = onDismissMessage,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 20.dp)
                    .zIndex(99f)
            )
        }
    }

    if (showFilterPopup) {
        OwnerPiutangPelangganFilterModal(
            state = uiState,
            onDismiss = onDismissFilter,
            onApplyFilter = { status, due, sort ->
                onApplyFilter(status, due, sort)
                onDismissFilter()
            }
        )
    }
}

@Composable
internal fun OwnerPiutangPelangganEmptyScreen(
    summary: OwnerReceivablesSummaryUiState,
    isSearchExpanded: Boolean,
    searchQuery: String,
    isFiltered: Boolean,
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchChanged: (String) -> Unit,
    onOpenFilter: () -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    centerPanelContent: Boolean,
    panelContent: @Composable (isTablet: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    autoFocusSearch: Boolean = true,
    initialPhoneHeaderCollapsed: Boolean = false,
    topContent: (@Composable () -> Unit)? = null,
    showBackButton: Boolean = true,
    phoneFloatingActions: List<OwnerSpeedDialAction> = emptyList(),
) {
    OwnerCatalogEmptyScreen(
        title = "Piutang pelanggan",
        headerBar = {
            OwnerPiutangPelangganTopBar(
                isSearchExpanded = isSearchExpanded,
                searchQuery = searchQuery,
                isFiltered = isFiltered,
                showBackButton = showBackButton,
                onBack = onBack,
                onOpenSearch = onOpenSearch,
                onCloseSearch = onCloseSearch,
                onSearchChanged = onSearchChanged,
                onOpenFilter = onOpenFilter,
                autoFocusSearch = autoFocusSearch
            )
        },
        summaryStats = { isTablet -> PiutangPelangganHeroKpi(summary = summary, isTablet = isTablet) },
        statsContent = { isTablet -> PiutangPelangganBreakdownCard(summary = summary, isTablet = isTablet) },
        onNavSelect = onNavSelect,
        centerPanelContent = if (topContent != null) false else centerPanelContent,
        panelContent = { isTablet ->
            if (topContent != null) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    topContent()
                    Spacer(modifier = Modifier.height(12.dp))
                    if (centerPanelContent) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            panelContent(isTablet)
                        }
                    } else {
                        panelContent(isTablet)
                    }
                }
            } else {
                panelContent(isTablet)
            }
        },
        modifier = modifier.testTag("owner-piutang-pelanggan-screen"),
        activeNavDestination = DashboardNavDestination.KEUANGAN,
        initialPhoneHeaderCollapsed = initialPhoneHeaderCollapsed,
        phoneFloatingActions = phoneFloatingActions,
        showPhoneFloatingActions = !isSearchExpanded && phoneFloatingActions.isNotEmpty(),
        phoneFloatingSpeedDialTestTag = "receivable-speed-dial-fab",
        phoneFloatingSpeedDialContentDescription = "Menu aksi piutang",
    )
}

@Composable
internal fun OwnerPiutangPelangganDataScreen(
    summary: OwnerReceivablesSummaryUiState,
    customerGroups: List<OwnerCustomerReceivableGroup>,
    canAdjust: Boolean,
    panelTitle: String,
    sortLabel: String,
    footerStatus: PelangganFooterStatus,
    hasMorePages: Boolean,
    isSearchExpanded: Boolean,
    searchQuery: String,
    isFiltered: Boolean,
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchChanged: (String) -> Unit,
    onOpenFilter: () -> Unit,
    onAddOpeningBalance: () -> Unit,
    onAddAdjustment: () -> Unit,
    onQuickBillClick: () -> Unit,
    onCustomerClick: (OwnerCustomerReceivableGroup) -> Unit,
    onLoadMore: () -> Unit,
    onRetryLoadMore: () -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    modifier: Modifier = Modifier,
    today: LocalDate = LocalDate.now(ReceivableWibZone),
    autoFocusSearch: Boolean = true,
    listState: LazyListState = rememberLazyListState(),
    initialPhoneHeaderCollapsed: Boolean = false,
    topNoticeContent: (@Composable () -> Unit)? = null,
    showBackButton: Boolean = true,
    canAddOpeningBalance: Boolean = true,
    onCustomersClick: (() -> Unit)? = null,
    onReceivablePaymentsClick: (() -> Unit)? = null,
) {
    val actionRow: @Composable () -> Unit = {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (canAddOpeningBalance) {
                OwnerFinanceActionPill(
                    label = "Saldo awal",
                    icon = OwnerIcons.Plus,
                    onClick = onAddOpeningBalance,
                    testTag = "receivable-btn-opening-balance",
                    modifier = Modifier.weight(1f)
                )
            }
            if (canAdjust) {
                OwnerFinanceActionPill(
                    label = "Penyesuaian",
                    icon = OwnerIcons.SlidersAdjust,
                    onClick = onAddAdjustment,
                    testTag = "receivable-btn-adjustment",
                    modifier = Modifier.weight(1f)
                )
            }
            OwnerFinanceActionPill(
                label = "Tagih cepat",
                icon = OwnerIcons.Receipt,
                onClick = onQuickBillClick,
                testTag = "receivable-btn-quick-bill",
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
    }

    OwnerSecondaryLazyListScaffold(
        title = "Piutang pelanggan",
        items = customerGroups,
        itemKey = { it.customerId.ifBlank { it.customerName } },
        footerStatus = footerStatus,
        hasMorePages = hasMorePages,
        listTestTag = "owner-piutang-lazy-list",
        topBar = { _ ->
            OwnerPiutangPelangganTopBar(
                isSearchExpanded = isSearchExpanded,
                searchQuery = searchQuery,
                isFiltered = isFiltered,
                showBackButton = showBackButton,
                onBack = onBack,
                onOpenSearch = onOpenSearch,
                onCloseSearch = onCloseSearch,
                onSearchChanged = onSearchChanged,
                onOpenFilter = onOpenFilter,
                autoFocusSearch = autoFocusSearch
            )
        },
        summaryContent = { isTablet -> PiutangPelangganHeroKpi(summary = summary, isTablet = isTablet) },
        statsContent = { isTablet -> PiutangPelangganBreakdownCard(summary = summary, isTablet = isTablet) },
        tabletTopSheetHeader = actionRow,
        topNoticeContent = topNoticeContent,
        sectionHeaderContent = { isTablet ->
            OwnerSecondarySectionHeaderRow(
                sectionTitle = panelTitle,
                sortLabel = sortLabel,
                sortTestTag = "receivable-sort-label",
                isTablet = isTablet
            )
        },
        itemContent = { group, dotBorderColor ->
            OwnerPiutangPelangganCustomerRow(
                group = group,
                today = today,
                onClick = { onCustomerClick(group) },
                dotBorderColor = dotBorderColor
            )
        },
        footerContent = {
            ListFooterState(
                status = footerStatus,
                onRetry = onRetryLoadMore,
                loadingText = "Memuat piutang lainnya\u2026",
                endText = "Semua piutang sudah ditampilkan",
                footerTestTag = "receivable-list-footer",
                retryTestTag = "receivable-footer-retry"
            )
        },
        onLoadMore = onLoadMore,
        onNavSelect = onNavSelect,
        activeNavDestination = DashboardNavDestination.KEUANGAN,
        listState = listState,
        initialPhoneHeaderCollapsed = initialPhoneHeaderCollapsed,
        dividerStartPadding = 60.dp,
        phoneFloatingActions = buildPiutangPhoneFloatingActions(
            canAdjust = canAdjust,
            canAddOpeningBalance = canAddOpeningBalance,
            onAddOpeningBalance = onAddOpeningBalance,
            onAddAdjustment = onAddAdjustment,
            onQuickBillClick = onQuickBillClick,
            onCustomersClick = onCustomersClick,
            onReceivablePaymentsClick = onReceivablePaymentsClick
        ),
        showPhoneFloatingActions = !isSearchExpanded,
        phoneFloatingSpeedDialTestTag = "receivable-speed-dial-fab",
        phoneFloatingSpeedDialContentDescription = "Menu aksi piutang",
        modifier = modifier.testTag("owner-piutang-pelanggan-screen")
    )
}

private fun buildPiutangPhoneFloatingActions(
    canAdjust: Boolean,
    canAddOpeningBalance: Boolean = true,
    onAddOpeningBalance: () -> Unit,
    onAddAdjustment: () -> Unit,
    onQuickBillClick: () -> Unit,
    onCustomersClick: (() -> Unit)? = null,
    onReceivablePaymentsClick: (() -> Unit)? = null,
): List<OwnerSpeedDialAction> = buildList {
    if (onCustomersClick != null) {
        add(
            OwnerSpeedDialAction(
                label = "Pelanggan",
                icon = OwnerIcons.Customers,
                onClick = onCustomersClick,
                testTag = "receivable-speed-dial-customers"
            )
        )
    }
    if (onReceivablePaymentsClick != null) {
        add(
            OwnerSpeedDialAction(
                label = "Riwayat pembayaran",
                icon = OwnerIcons.CreditCard,
                onClick = onReceivablePaymentsClick,
                testTag = "receivable-speed-dial-payments"
            )
        )
    }
    if (canAddOpeningBalance) {
        add(
            OwnerSpeedDialAction(
                label = "Saldo awal",
                icon = OwnerIcons.Plus,
                onClick = onAddOpeningBalance,
                testTag = "receivable-speed-dial-opening-balance"
            )
        )
    }
    if (canAdjust) {
        add(
            OwnerSpeedDialAction(
                label = "Penyesuaian",
                icon = OwnerIcons.SlidersAdjust,
                onClick = onAddAdjustment,
                testTag = "receivable-speed-dial-adjustment"
            )
        )
    }
    add(
        OwnerSpeedDialAction(
            label = "Tagih cepat",
            icon = OwnerIcons.Receipt,
            onClick = onQuickBillClick,
            testTag = "receivable-speed-dial-quick-bill",
            isPrimary = true
        )
    )
}

@Composable
private fun OwnerPiutangPelangganTopBar(
    isSearchExpanded: Boolean,
    searchQuery: String,
    isFiltered: Boolean,
    showBackButton: Boolean,
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchChanged: (String) -> Unit,
    onOpenFilter: () -> Unit,
    autoFocusSearch: Boolean
) {
    OwnerSecondaryTopBar(
        title = "Piutang pelanggan",
        isSearchExpanded = isSearchExpanded,
        searchQuery = searchQuery,
        isFiltered = isFiltered,
        showCollapsedAddCta = false,
        showBackButton = showBackButton,
        onBack = onBack,
        onOpenSearch = onOpenSearch,
        onCloseSearch = onCloseSearch,
        onSearchChanged = onSearchChanged,
        autoFocusSearch = autoFocusSearch,
        backTestTag = "receivable-back-btn",
        searchTestTag = "receivable-toggle-search",
        filterTestTag = "receivable-open-filters",
        searchBackTestTag = "receivable-search-back",
        searchInputTestTag = "receivable-search-input",
        searchClearTestTag = "receivable-search-clear",
        searchPlaceholder = "Cari nama pelanggan atau nota...",
        searchContentDescription = "Cari piutang pelanggan",
        filterContentDescription = "Filter piutang pelanggan",
        onOpenFilter = onOpenFilter
    )
}

@Composable
internal fun OwnerFinanceActionPill(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
    minHeight: Dp = 40.dp
) {
    Row(
        modifier = modifier
            .heightIn(min = minHeight)
            .clip(RoundedCornerShape(12.dp))
            .background(SurfaceWhite)
            .border(1.dp, OwnerBorder, RoundedCornerShape(12.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 8.dp, vertical = 8.dp)
            .testTag(testTag),
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OwnerVectorIcon(
            imageVector = icon,
            tint = OwnerTextPrimary,
            size = 15.dp
        )
        Text(
            text = label,
            style = ownerTextStyle(
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = OwnerTextPrimary
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.cssLineBoxHeight(16.dp)
        )
    }
}

@Composable
private fun PiutangPelangganHeroKpi(
    summary: OwnerReceivablesSummaryUiState,
    isTablet: Boolean = false
) {
    OwnerSecondaryAmountHeroSummary(
        label = "Total piutang",
        amount = summary.totalRemaining,
        amountTestTag = "receivable-summary-metric",
        isTablet = isTablet
    )
}

@Composable
private fun PiutangPelangganBreakdownCard(
    summary: OwnerReceivablesSummaryUiState,
    isTablet: Boolean = false
) {
    val customersText = remember(summary.customerCount) {
        formatHistoryCountLabel(summary.customerCount, "pelanggan")
    }
    val invoicesText = remember(summary.activeInvoiceCount) {
        formatHistoryCountLabel(summary.activeInvoiceCount, "nota")
    }
    val overdueText = remember(summary.overdueCount) {
        formatHistoryCountLabel(summary.overdueCount, "nota")
    }
    val statsItems = remember(customersText, invoicesText, overdueText) {
        listOf(
            GreenHeaderStatSpec(
                label = "Pelanggan",
                value = customersText,
                valueTestTag = "receivable-summary-customers"
            ),
            GreenHeaderStatSpec(
                label = "Nota aktif",
                value = invoicesText,
                valueTestTag = "receivable-summary-invoices"
            ),
            GreenHeaderStatSpec(
                label = "Lewat tempo",
                value = overdueText,
                valueTestTag = "receivable-summary-overdue"
            )
        )
    }

    GreenHeaderStatsCard(
        items = statsItems,
        verticalPadding = if (isTablet) 14.dp else 16.dp,
        columnHorizontalPadding = 12.dp
    )
}

@Composable
internal fun PiutangPelangganSummaryHero(
    summary: OwnerReceivablesSummaryUiState,
    modifier: Modifier = Modifier,
    isTablet: Boolean = false
) {
    Column(modifier = modifier.fillMaxWidth()) {
        PiutangPelangganHeroKpi(summary = summary, isTablet = isTablet)
        Spacer(modifier = Modifier.height(20.dp))
        PiutangPelangganBreakdownCard(summary = summary, isTablet = isTablet)
    }
}

@Composable
internal fun OwnerPiutangPelangganCustomerRow(
    group: OwnerCustomerReceivableGroup,
    today: LocalDate,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    dotBorderColor: Color = SurfaceWhite
) {
    val amountText = remember(group.totalRemaining) { formatRupiahWhole(group.totalRemaining) }
    val invoiceCountLabel = remember(group.activeInvoiceCount, group.totalInvoiceCount) {
        val count = if (group.activeInvoiceCount > 0) group.activeInvoiceCount else group.totalInvoiceCount
        "$count nota"
    }
    val dueLabel = remember(group.nearestDueDate, today, group.activeInvoiceCount) {
        if (group.activeInvoiceCount == 0) {
            "Semua lunas"
        } else {
            "Tempo ${formatReceivableShortDate(group.nearestDueDate, today)}"
        }
    }
    val subtitleText = remember(group.customerCode, invoiceCountLabel, dueLabel) {
        val codePrefix = group.customerCode?.takeIf(String::isNotBlank)?.let { "$it \u00B7 " }.orEmpty()
        "$codePrefix$invoiceCountLabel \u00B7 $dueLabel"
    }
    val statusLabel = when {
        group.overdueCount > 0 -> "Lewat tempo"
        group.dueTodayCount > 0 -> "Tempo hari ini"
        group.activeInvoiceCount > 0 -> "Belum lunas"
        else -> "Sudah lunas"
    }
    val statusColor = when {
        group.overdueCount > 0 -> FieldErrorColor
        group.dueTodayCount > 0 -> OwnerAmberInk
        group.activeInvoiceCount > 0 -> OwnerAmberInk
        else -> Brand
    }
    val dotColor = when {
        group.overdueCount > 0 -> ReceivableOverdueDotColor
        group.dueTodayCount > 0 -> OwnerHistoryAmberDotColor
        group.activeInvoiceCount > 0 -> OwnerHistoryAmberDotColor
        else -> OwnerHistoryLunasDotColor
    }
    val iconTint = when {
        group.overdueCount > 0 -> FieldErrorColor
        group.dueTodayCount > 0 -> OwnerAmberInk
        else -> Brand
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(vertical = 16.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = "${group.customerName}, $subtitleText, $amountText, $statusLabel"
            }
            .testTag("receivable-customer-row-${group.customerId}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .testTag("receivable-customer-avatar-${group.customerId}")
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(SurfaceWhite)
                    .border(1.dp, OwnerBorder, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                OwnerVectorIcon(
                    imageVector = OwnerIcons.UserSingle,
                    tint = iconTint,
                    size = 22.dp
                )
            }

            OwnerHistoryStatusDot(
                color = dotColor,
                borderColor = dotBorderColor,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 2.dp, y = 2.dp)
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = group.customerName,
                    style = ownerTextStyle(
                        fontSize = 16.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Medium,
                        color = Ink
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Text(
                    text = amountText,
                    style = ownerTextStyle(
                        fontSize = 16.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Ink,
                        tabularNumbers = true
                    ),
                    maxLines = 1,
                    modifier = Modifier
                        .cssLineBoxHeight(20.dp)
                        .testTag("receivable-customer-amount-${group.customerId}")
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = subtitleText,
                    style = ownerTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Normal,
                        color = Muted,
                        tabularNumbers = true
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .cssLineBoxHeight(18.dp)
                        .testTag("receivable-customer-subtitle-${group.customerId}")
                )

                Text(
                    text = statusLabel,
                    style = ownerTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = statusColor,
                        tabularNumbers = true
                    ),
                    maxLines = 1,
                    modifier = Modifier
                        .cssLineBoxHeight(18.dp)
                        .testTag("receivable-customer-status-${group.customerId}")
                )
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        Box(
            modifier = Modifier.size(20.dp),
            contentAlignment = Alignment.Center
        ) {
            OwnerVectorIcon(
                imageVector = OwnerIcons.ChevronRight,
                tint = Muted,
                size = 20.dp
            )
        }
    }
}

internal fun sampleReferenceOwnerReceivables(
    today: LocalDate = LocalDate.now(ReceivableWibZone)
): List<Receivable> = listOf(
    Receivable(
        id = "rcv-1",
        customerId = "cust-1",
        customerName = "TB Sumber Rejeki",
        transactionId = "TRX-20261120-001",
        source = "SALE",
        amount = BigDecimal("2500000"),
        paidAmount = BigDecimal("750000"),
        remainingAmount = BigDecimal("1750000"),
        debtDate = today.minusDays(14).toString(),
        dueDate = today.minusDays(4).toString(),
        status = "PARTIAL",
        legacyInvoiceNumber = null,
        notes = null,
        createdBy = "owner-1",
        isActive = true,
        createdAt = "2026-11-18T10:00:00Z"
    ),
    Receivable(
        id = "rcv-2",
        customerId = "cust-1",
        customerName = "TB Sumber Rejeki",
        transactionId = "TRX-20261125-004",
        source = "SALE",
        amount = BigDecimal("1200000"),
        paidAmount = BigDecimal.ZERO,
        remainingAmount = BigDecimal("1200000"),
        debtDate = today.minusDays(7).toString(),
        dueDate = today.plusDays(3).toString(),
        status = "UNPAID",
        legacyInvoiceNumber = null,
        notes = null,
        createdBy = "owner-1",
        isActive = true,
        createdAt = "2026-11-25T14:00:00Z"
    ),
    Receivable(
        id = "rcv-3",
        customerId = "cust-2",
        customerName = "CV Karya Mandiri",
        transactionId = "TRX-20261128-009",
        source = "SALE",
        amount = BigDecimal("1850000"),
        paidAmount = BigDecimal.ZERO,
        remainingAmount = BigDecimal("1850000"),
        debtDate = today.minusDays(5).toString(),
        dueDate = today.toString(),
        status = "UNPAID",
        legacyInvoiceNumber = null,
        notes = null,
        createdBy = "owner-1",
        isActive = true,
        createdAt = "2026-11-28T09:15:00Z"
    ),
    Receivable(
        id = "rcv-4",
        customerId = "cust-3",
        customerName = "Pak Hendra",
        transactionId = "TRX-20261201-012",
        source = "SALE",
        amount = BigDecimal("950000"),
        paidAmount = BigDecimal.ZERO,
        remainingAmount = BigDecimal("950000"),
        debtDate = today.minusDays(1).toString(),
        dueDate = today.plusDays(10).toString(),
        status = "UNPAID",
        legacyInvoiceNumber = null,
        notes = null,
        createdBy = "owner-1",
        isActive = true,
        createdAt = "2026-12-01T11:30:00Z"
    ),
    Receivable(
        id = "rcv-5",
        customerId = "cust-4",
        customerName = "Mandor Slamet",
        transactionId = "TRX-20261110-003",
        source = "SALE",
        amount = BigDecimal("1100000"),
        paidAmount = BigDecimal("1100000"),
        remainingAmount = BigDecimal.ZERO,
        debtDate = today.minusDays(22).toString(),
        dueDate = today.minusDays(8).toString(),
        status = "PAID",
        legacyInvoiceNumber = null,
        notes = null,
        createdBy = "owner-1",
        isActive = true,
        createdAt = "2026-11-10T08:00:00Z"
    )
)

@Preview(
    name = "Owner Piutang Pelanggan - Ponsel",
    widthDp = 390,
    heightDp = 844,
    showBackground = true
)
@Composable
internal fun OwnerPiutangPelangganPhonePreview() {
    TbterminalappTheme {
        val today = LocalDate.of(2026, 12, 2)
        val sample = sampleReferenceOwnerReceivables(today)
        val groups = buildOwnerCustomerReceivableGroups(sample, ReceivableSortOrder.NearestDueDate, today)
        val summary = computeOwnerReceivablesSummary(sample, today)
        OwnerPiutangPelangganDataScreen(
            summary = summary,
            customerGroups = groups,
            canAdjust = true,
            panelTitle = "Semua piutang",
            sortLabel = "Urut: Tempo terdekat",
            footerStatus = PelangganFooterStatus.END_OF_LIST,
            hasMorePages = false,
            isSearchExpanded = false,
            searchQuery = "",
            isFiltered = false,
            onBack = {},
            onOpenSearch = {},
            onCloseSearch = {},
            onSearchChanged = {},
            onOpenFilter = {},
            onAddOpeningBalance = {},
            onAddAdjustment = {},
            onQuickBillClick = {},
            onCustomerClick = {},
            onLoadMore = {},
            onRetryLoadMore = {},
            onNavSelect = {},
            today = today
        )
    }
}

@Preview(
    name = "Owner Piutang Pelanggan - Tablet",
    widthDp = 1024,
    heightDp = 768,
    showBackground = true
)
@Composable
internal fun OwnerPiutangPelangganTabletPreview() {
    TbterminalappTheme {
        val today = LocalDate.of(2026, 12, 2)
        val sample = sampleReferenceOwnerReceivables(today)
        val groups = buildOwnerCustomerReceivableGroups(sample, ReceivableSortOrder.NearestDueDate, today)
        val summary = computeOwnerReceivablesSummary(sample, today)
        OwnerPiutangPelangganDataScreen(
            summary = summary,
            customerGroups = groups,
            canAdjust = true,
            panelTitle = "Semua piutang",
            sortLabel = "Urut: Tempo terdekat",
            footerStatus = PelangganFooterStatus.END_OF_LIST,
            hasMorePages = false,
            isSearchExpanded = false,
            searchQuery = "",
            isFiltered = false,
            onBack = {},
            onOpenSearch = {},
            onCloseSearch = {},
            onSearchChanged = {},
            onOpenFilter = {},
            onAddOpeningBalance = {},
            onAddAdjustment = {},
            onQuickBillClick = {},
            onCustomerClick = {},
            onLoadMore = {},
            onRetryLoadMore = {},
            onNavSelect = {},
            today = today
        )
    }
}
