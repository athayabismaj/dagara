package id.dagara.app.ui.dashboard.owner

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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import id.dagara.app.data.model.SupplierPayable
import id.dagara.app.ui.components.RefreshableContent
import id.dagara.app.ui.components.TopFloatingCapsule
import id.dagara.app.ui.dashboard.LocalBackofficePageNavigation
import id.dagara.app.ui.dashboard.admin.AdminDestination
import id.dagara.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import id.dagara.app.ui.payables.SupplierDebtDueFilter
import id.dagara.app.ui.payables.SupplierDebtSortOrder
import id.dagara.app.ui.payables.SupplierDebtStatusFilter
import id.dagara.app.ui.payables.SupplierDebtUiState
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.ChipBg
import id.dagara.app.ui.theme.FieldErrorColor
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OwnerAmberInk
import id.dagara.app.ui.theme.OwnerBorder
import id.dagara.app.ui.theme.OwnerQuickActionSurface
import id.dagara.app.ui.theme.OwnerTextMuted
import id.dagara.app.ui.theme.SurfaceWhite
import id.dagara.app.ui.theme.TbterminalappTheme
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

private val SupplierDebtWibZone = ZoneId.of("Asia/Jakarta")
private val SupplierDebtOverdueDotColor = Color(0xFFE11D48)

@Immutable
internal data class OwnerSupplierDebtSummaryUiState(
    val totalRemaining: BigDecimal = BigDecimal.ZERO,
    val supplierCount: Long = 0L,
    val activeInvoiceCount: Long = 0L,
    val overdueCount: Long = 0L
)

@Immutable
internal data class OwnerSupplierPayableGroup(
    val supplierId: String,
    val supplierName: String,
    val payables: List<SupplierPayable>,
    val totalRemaining: BigDecimal,
    val activeInvoiceCount: Int,
    val totalInvoiceCount: Int,
    val overdueCount: Int,
    val dueTodayCount: Int,
    val nearestDueDate: String?
)

@Immutable
internal data class OwnerSupplierDebtEmptySpec(
    val title: String,
    val description: String,
    val icon: ImageVector,
    val actionLabel: String
)

internal fun buildOwnerSupplierPayableGroups(
    payables: List<SupplierPayable>,
    sortOrder: SupplierDebtSortOrder,
    today: LocalDate = LocalDate.now(SupplierDebtWibZone)
): List<OwnerSupplierPayableGroup> {
    if (payables.isEmpty()) return emptyList()

    val groups = payables
        .groupBy { it.supplierId.ifBlank { it.supplierName } }
        .map { (_, items) ->
            val first = items.first()
            val activeItems = items.filter { it.remainingAmount > BigDecimal.ZERO }
            val totalRemaining = items.fold(BigDecimal.ZERO) { acc, item ->
                acc.add(item.remainingAmount.coerceAtLeast(BigDecimal.ZERO))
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

            OwnerSupplierPayableGroup(
                supplierId = first.supplierId,
                supplierName = first.supplierName.trim().ifEmpty { "Supplier" },
                payables = items,
                totalRemaining = totalRemaining,
                activeInvoiceCount = activeItems.size,
                totalInvoiceCount = items.size,
                overdueCount = overdueCount,
                dueTodayCount = dueTodayCount,
                nearestDueDate = nearestDueDate
            )
        }

    return when (sortOrder) {
        SupplierDebtSortOrder.NearestDueDate -> groups.sortedWith(
            compareBy<OwnerSupplierPayableGroup> { it.totalRemaining.compareTo(BigDecimal.ZERO) <= 0 }
                .thenBy { it.nearestDueDate ?: "9999-12-31" }
                .thenByDescending { it.totalRemaining }
                .thenBy { it.supplierName.lowercase(Locale.ROOT) }
        )
        SupplierDebtSortOrder.HighestAmount -> groups.sortedWith(
            compareByDescending<OwnerSupplierPayableGroup> { it.totalRemaining }
                .thenBy { it.nearestDueDate ?: "9999-12-31" }
                .thenBy { it.supplierName.lowercase(Locale.ROOT) }
        )
        SupplierDebtSortOrder.SupplierNameAsc -> groups.sortedWith(
            compareBy<OwnerSupplierPayableGroup> { it.supplierName.lowercase(Locale.ROOT) }
        )
    }
}

internal fun computeOwnerSupplierDebtSummary(
    displayedPayables: List<SupplierPayable>,
    today: LocalDate = LocalDate.now(SupplierDebtWibZone)
): OwnerSupplierDebtSummaryUiState {
    val totalRemaining = displayedPayables.fold(BigDecimal.ZERO) { acc, item ->
        acc.add(item.remainingAmount.coerceAtLeast(BigDecimal.ZERO))
    }
    val activeItems = displayedPayables.filter { it.remainingAmount > BigDecimal.ZERO }
    val activeSuppliers = activeItems
        .map { it.supplierId.ifBlank { it.supplierName } }
        .distinct()
        .size
    val fallbackSuppliers = displayedPayables
        .map { it.supplierId.ifBlank { it.supplierName } }
        .distinct()
        .size
    val supplierCount = (if (activeSuppliers > 0) activeSuppliers else fallbackSuppliers).toLong()
    val overdueCount = activeItems.count { item ->
        val due = runCatching { LocalDate.parse(item.dueDate.take(10)) }.getOrNull()
        due != null && due.isBefore(today)
    }.toLong()

    return OwnerSupplierDebtSummaryUiState(
        totalRemaining = totalRemaining,
        supplierCount = supplierCount,
        activeInvoiceCount = activeItems.size.toLong(),
        overdueCount = overdueCount
    )
}

internal fun ownerSupplierDebtPanelTitle(
    statusFilter: SupplierDebtStatusFilter,
    dueFilter: SupplierDebtDueFilter
): String {
    val parts = buildList {
        if (statusFilter != SupplierDebtStatusFilter.All) {
            add(ownerSupplierDebtStatusLabel(statusFilter))
        }
        if (dueFilter != SupplierDebtDueFilter.All) {
            add(ownerSupplierDebtDueLabel(dueFilter))
        }
    }
    return if (parts.isEmpty()) "Semua hutang" else parts.joinToString(" \u00B7 ")
}

internal fun ownerSupplierDebtEmptySpecFor(
    searchQuery: String,
    isFiltered: Boolean
): OwnerSupplierDebtEmptySpec {
    val trimmed = searchQuery.trim()
    return when {
        trimmed.isNotEmpty() -> OwnerSupplierDebtEmptySpec(
            title = "\"$trimmed\" tidak ditemukan",
            description = "Periksa ejaan nama supplier atau nomor pembelian, lalu coba lagi.",
            icon = OwnerIcons.SearchNotFound,
            actionLabel = ""
        )
        isFiltered -> OwnerSupplierDebtEmptySpec(
            title = "Hutang tidak ditemukan",
            description = "Tidak ada hutang supplier yang cocok dengan filter status atau jatuh tempo saat ini.",
            icon = OwnerIcons.Search,
            actionLabel = "Reset filter"
        )
        else -> OwnerSupplierDebtEmptySpec(
            title = "Belum ada hutang supplier",
            description = "Pembelian kredit atau catatan saldo awal hutang supplier akan muncul di sini.",
            icon = OwnerIcons.SupplierTruck,
            actionLabel = "Catat saldo awal"
        )
    }
}

/**
 * Route Owner untuk halaman Hutang Supplier yang selaras dengan Piutang Pelanggan:
 * hero hijau total hutang + 3 metrik, aksi cepat Saldo awal & Penyesuaian, daftar per supplier 2 baris,
 * infinite scroll, dan modal filter status/jatuh tempo/urutan.
 */
@Composable
internal fun OwnerHutangSupplierRoute(
    uiState: SupplierDebtUiState,
    canAdjust: Boolean,
    isSearchExpanded: Boolean,
    showFilterPopup: Boolean,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchChanged: (String) -> Unit,
    onOpenFilter: () -> Unit,
    onDismissFilter: () -> Unit,
    onApplyFilter: (SupplierDebtStatusFilter, SupplierDebtDueFilter, SupplierDebtSortOrder) -> Unit,
    onRefresh: () -> Unit,
    onLoadNextPage: () -> Unit,
    onRetryLoadMore: (Int) -> Unit,
    onAddOpeningBalance: () -> Unit,
    onAddAdjustment: () -> Unit,
    onSupplierDetailClick: (String) -> Unit,
    onBack: (() -> Unit)?,
    onDashboardClick: () -> Unit,
    onDismissMessage: () -> Unit,
    modifier: Modifier = Modifier,
    today: LocalDate = LocalDate.now(SupplierDebtWibZone),
    listState: LazyListState = rememberLazyListState(),
    autoFocusSearch: Boolean = true
) {
    val destinationNavigator = LocalAdminDestinationNavigator.current
    val pageBack = LocalBackofficePageNavigation.current.onBack
    val navigateBack: () -> Unit = pageBack ?: onBack ?: {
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

    val filteredPayables = remember(
        uiState.payables,
        uiState.searchQuery,
        uiState.statusFilter,
        uiState.dueFilter,
        uiState.sortOrder
    ) {
        val statusApi = uiState.statusFilter.apiValue
        if (statusApi == null) {
            uiState.filteredPayables
        } else {
            uiState.filteredPayables.filter { it.status.equals(statusApi, ignoreCase = true) }
        }
    }
    val supplierGroups = remember(filteredPayables, uiState.sortOrder, today) {
        buildOwnerSupplierPayableGroups(
            payables = filteredPayables,
            sortOrder = uiState.sortOrder,
            today = today
        )
    }
    val summary = remember(filteredPayables, today) {
        computeOwnerSupplierDebtSummary(
            displayedPayables = filteredPayables,
            today = today
        )
    }
    val isFiltered = uiState.statusFilter != SupplierDebtStatusFilter.All ||
        uiState.dueFilter != SupplierDebtDueFilter.All ||
        uiState.sortOrder != SupplierDebtSortOrder.NearestDueDate

    val panelTitle = remember(uiState.statusFilter, uiState.dueFilter) {
        ownerSupplierDebtPanelTitle(uiState.statusFilter, uiState.dueFilter)
    }
    val sortLabel = remember(uiState.sortOrder) {
        "Urut: ${ownerSupplierDebtSortLabel(uiState.sortOrder)}"
    }

    val hasMorePages = uiState.page < uiState.totalPages
    val footerStatus = when {
        supplierGroups.isEmpty() -> PelangganFooterStatus.NONE
        uiState.isLoadingMore -> PelangganFooterStatus.LOADING
        uiState.loadMoreError != null -> PelangganFooterStatus.ERROR
        !hasMorePages -> PelangganFooterStatus.END_OF_LIST
        else -> PelangganFooterStatus.NONE
    }

    val feedbackMessage = uiState.message
    val transientError = when {
        uiState.errorMessage != null && uiState.payables.isNotEmpty() -> uiState.errorMessage
        else -> null
    }

    Box(modifier = modifier.fillMaxSize()) {
        RefreshableContent(
            isRefreshing = uiState.isLoading && uiState.payables.isNotEmpty(),
            onRefresh = onRefresh
        ) {
            when {
                uiState.isLoading && uiState.payables.isEmpty() -> {
                    OwnerHutangSupplierEmptyScreen(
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
                        panelContent = { isTablet ->
                            OwnerHistoryLoadingSkeleton(
                                compact = !isTablet,
                                modifier = Modifier.testTag("supplier-debt-skeleton")
                            )
                        }
                    )
                }

                uiState.errorMessage != null && uiState.payables.isEmpty() -> {
                    OwnerHutangSupplierEmptyScreen(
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
                        panelContent = {
                            CatalogErrorPanel(
                                message = uiState.errorMessage,
                                retryTestTag = "supplier-debt-error-retry",
                                onRetry = onRefresh
                            )
                        }
                    )
                }

                supplierGroups.isEmpty() -> {
                    val emptySpec = remember(uiState.searchQuery, isFiltered) {
                        ownerSupplierDebtEmptySpecFor(uiState.searchQuery, isFiltered)
                    }
                    OwnerHutangSupplierEmptyScreen(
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
                        panelContent = { isTablet ->
                            EmptyState(
                                icon = emptySpec.icon,
                                iconContainerColor = OwnerQuickActionSurface,
                                iconTint = OwnerTextMuted,
                                title = emptySpec.title,
                                description = emptySpec.description,
                                showAddButton = emptySpec.actionLabel.isNotEmpty(),
                                onAddCustomerClick = {
                                    when (emptySpec.actionLabel) {
                                        "Reset filter" -> onApplyFilter(
                                            SupplierDebtStatusFilter.All,
                                            SupplierDebtDueFilter.All,
                                            SupplierDebtSortOrder.NearestDueDate
                                        )
                                        else -> onAddOpeningBalance()
                                    }
                                },
                                buttonTestTag = "supplier-debt-empty-action",
                                buttonLabel = emptySpec.actionLabel,
                                modifier = if (isTablet) Modifier.widthIn(max = 360.dp) else Modifier
                            )
                        }
                    )
                }

                else -> {
                    OwnerHutangSupplierDataScreen(
                        summary = summary,
                        supplierGroups = supplierGroups,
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
                        onSupplierClick = { group -> onSupplierDetailClick(group.supplierId) },
                        onLoadMore = onLoadNextPage,
                        onRetryLoadMore = { onRetryLoadMore((uiState.page + 1).coerceAtLeast(2)) },
                        onNavSelect = handleNavSelect,
                        today = today,
                        autoFocusSearch = autoFocusSearch,
                        listState = listState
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
                    .testTag("supplier-debt-toast")
            )
        }
    }

    if (showFilterPopup) {
        OwnerHutangSupplierFilterModal(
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
internal fun OwnerHutangSupplierEmptyScreen(
    summary: OwnerSupplierDebtSummaryUiState,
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
    autoFocusSearch: Boolean = true
) {
    OwnerCatalogEmptyScreen(
        headerBar = {
            if (isSearchExpanded) {
                SearchTopBar(
                    query = searchQuery,
                    onQueryChanged = onSearchChanged,
                    onCloseSearch = onCloseSearch,
                    autoFocus = autoFocusSearch,
                    placeholder = "Cari supplier atau no. pembelian...",
                    backTestTag = "supplier-debt-search-back",
                    inputTestTag = "supplier-debt-search-input",
                    clearTestTag = "supplier-debt-search-clear"
                )
            } else {
                SecondaryHeader(
                    title = "Hutang supplier",
                    onBack = onBack,
                    onSearchClick = onOpenSearch,
                    onFilterClick = onOpenFilter,
                    isFiltered = isFiltered,
                    backTestTag = "supplier-debt-back-btn",
                    searchTestTag = "supplier-debt-toggle-search",
                    filterTestTag = "supplier-debt-open-filters",
                    searchContentDescription = "Cari hutang supplier",
                    filterContentDescription = "Filter hutang supplier",
                    showFilterAction = true
                )
            }
        },
        summaryStats = { isTablet -> HutangSupplierSummaryHero(summary = summary, isTablet = isTablet) },
        onNavSelect = onNavSelect,
        centerPanelContent = centerPanelContent,
        panelContent = panelContent,
        modifier = modifier.testTag("owner-hutang-supplier-screen"),
        activeNavDestination = DashboardNavDestination.KEUANGAN
    )
}

@Composable
internal fun OwnerHutangSupplierDataScreen(
    summary: OwnerSupplierDebtSummaryUiState,
    supplierGroups: List<OwnerSupplierPayableGroup>,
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
    onSupplierClick: (OwnerSupplierPayableGroup) -> Unit,
    onLoadMore: () -> Unit,
    onRetryLoadMore: () -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    modifier: Modifier = Modifier,
    today: LocalDate = LocalDate.now(SupplierDebtWibZone),
    autoFocusSearch: Boolean = true,
    listState: LazyListState = rememberLazyListState()
) {
    OwnerHistoryDataLayout(
        items = supplierGroups,
        itemKey = { it.supplierId.ifBlank { it.supplierName } },
        title = "Hutang supplier",
        panelTitle = panelTitle,
        sortLabel = sortLabel,
        sortLabelTestTag = "supplier-debt-sort-label",
        searchPlaceholder = "Cari supplier atau no. pembelian...",
        backTestTag = "supplier-debt-back-btn",
        searchTestTag = "supplier-debt-toggle-search",
        filterTestTag = "supplier-debt-open-filters",
        searchBackTestTag = "supplier-debt-search-back",
        searchInputTestTag = "supplier-debt-search-input",
        searchClearTestTag = "supplier-debt-search-clear",
        searchContentDescription = "Cari hutang supplier",
        filterContentDescription = "Filter hutang supplier",
        listTestTag = "owner-hutang-supplier-lazy-list",
        headerCapKey = "supplier-debt-header-cap",
        topControlsKey = "supplier-debt-top-controls",
        footerKey = "supplier-debt-footer",
        loadingText = "Memuat hutang supplier lainnya\u2026",
        endText = "Semua hutang supplier sudah ditampilkan",
        footerTestTag = "supplier-debt-list-footer",
        retryTestTag = "supplier-debt-footer-retry",
        footerStatus = footerStatus,
        hasMorePages = hasMorePages,
        isSearchExpanded = isSearchExpanded,
        searchQuery = searchQuery,
        onBack = onBack,
        onOpenSearch = onOpenSearch,
        onCloseSearch = onCloseSearch,
        onSearchChanged = onSearchChanged,
        onOpenFilter = onOpenFilter,
        onLoadMore = onLoadMore,
        onRetryLoadMore = onRetryLoadMore,
        onNavSelect = onNavSelect,
        heroSummary = { isTablet -> HutangSupplierSummaryHero(summary = summary, isTablet = isTablet) },
        topActionContent = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OwnerFinanceActionPill(
                    label = "Saldo awal",
                    icon = OwnerIcons.Plus,
                    onClick = onAddOpeningBalance,
                    testTag = "supplier-debt-btn-opening-balance",
                    modifier = Modifier.weight(1f)
                )
                if (canAdjust) {
                    OwnerFinanceActionPill(
                        label = "Penyesuaian",
                        icon = OwnerIcons.SlidersAdjust,
                        onClick = onAddAdjustment,
                        testTag = "supplier-debt-btn-adjustment",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        },
        itemContent = { group ->
            OwnerHutangSupplierRow(
                group = group,
                today = today,
                onClick = { onSupplierClick(group) }
            )
        },
        modifier = modifier.testTag("owner-hutang-supplier-screen"),
        autoFocusSearch = autoFocusSearch,
        listState = listState,
        activeNavDestination = DashboardNavDestination.KEUANGAN,
        isFiltered = isFiltered,
        phoneFloatingActions = buildList {
            if (canAdjust) {
                add(
                    OwnerSpeedDialAction(
                        label = "Penyesuaian",
                        icon = OwnerIcons.SlidersAdjust,
                        onClick = onAddAdjustment,
                        testTag = "supplier-debt-speed-dial-adjustment"
                    )
                )
            }
            add(
                OwnerSpeedDialAction(
                    label = "Saldo awal",
                    icon = OwnerIcons.Plus,
                    onClick = onAddOpeningBalance,
                    testTag = "supplier-debt-speed-dial-opening-balance",
                    isPrimary = true
                )
            )
        },
        phoneFloatingSpeedDialTestTag = "supplier-debt-speed-dial-fab",
        phoneFloatingSpeedDialContentDescription = "Menu aksi hutang supplier"
    )
}

@Composable
internal fun HutangSupplierSummaryHero(
    summary: OwnerSupplierDebtSummaryUiState,
    modifier: Modifier = Modifier,
    isTablet: Boolean = false
) {
    val suppliersText = remember(summary.supplierCount) {
        formatHistoryCountLabel(summary.supplierCount, "supplier")
    }
    val invoicesText = remember(summary.activeInvoiceCount) {
        formatHistoryCountLabel(summary.activeInvoiceCount, "nota")
    }
    val overdueText = remember(summary.overdueCount) {
        formatHistoryCountLabel(summary.overdueCount, "nota")
    }

    OwnerHistoryHeroSummary(
        totalLabel = "Total hutang",
        totalAmount = summary.totalRemaining,
        totalTestTag = "supplier-debt-summary-metric",
        metrics = listOf(
            OwnerHistoryHeroMetric("Supplier", suppliersText, "supplier-debt-summary-suppliers"),
            OwnerHistoryHeroMetric("Nota aktif", invoicesText, "supplier-debt-summary-invoices"),
            OwnerHistoryHeroMetric("Lewat tempo", overdueText, "supplier-debt-summary-overdue")
        ),
        modifier = modifier,
        isTablet = isTablet
    )
}

@Composable
internal fun OwnerHutangSupplierRow(
    group: OwnerSupplierPayableGroup,
    today: LocalDate,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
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
    val subtitleText = remember(invoiceCountLabel, dueLabel) {
        "$invoiceCountLabel \u00B7 $dueLabel"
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
        group.overdueCount > 0 -> SupplierDebtOverdueDotColor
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
                onClickLabel = "Lihat detail hutang supplier",
                onClick = onClick
            )
            .padding(vertical = 16.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = "${group.supplierName}, $subtitleText, $amountText, $statusLabel"
            }
            .testTag("supplier-debt-row-${group.supplierId}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .testTag("supplier-debt-avatar-${group.supplierId}")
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
                    imageVector = OwnerIcons.SupplierTruck,
                    tint = iconTint,
                    size = 22.dp
                )
            }

            OwnerHistoryStatusDot(
                color = dotColor,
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
                    text = group.supplierName,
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
                        .testTag("supplier-debt-amount-${group.supplierId}")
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
                        .testTag("supplier-debt-subtitle-${group.supplierId}")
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
                        .testTag("supplier-debt-status-${group.supplierId}")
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

internal fun sampleReferenceOwnerSupplierPayables(
    today: LocalDate = LocalDate.of(2026, 12, 2)
): List<SupplierPayable> = listOf(
    SupplierPayable(
        id = "sp-1",
        supplierId = "sup-1",
        supplierName = "PT Semen Nusantara",
        purchaseId = "PO-20261115-001",
        amount = BigDecimal("4500000"),
        paidAmount = BigDecimal("1500000"),
        remainingAmount = BigDecimal("3000000"),
        dueDate = today.minusDays(4).toString(),
        status = "sebagian",
        createdAt = "2026-11-15T09:00:00Z"
    ),
    SupplierPayable(
        id = "sp-2",
        supplierId = "sup-1",
        supplierName = "PT Semen Nusantara",
        purchaseId = "PO-20261124-004",
        amount = BigDecimal("1800000"),
        paidAmount = BigDecimal.ZERO,
        remainingAmount = BigDecimal("1800000"),
        dueDate = today.plusDays(6).toString(),
        status = "belum_lunas",
        createdAt = "2026-11-24T11:30:00Z"
    ),
    SupplierPayable(
        id = "sp-3",
        supplierId = "sup-2",
        supplierName = "CV Baja Makmur",
        purchaseId = "PO-20261128-002",
        amount = BigDecimal("2250000"),
        paidAmount = BigDecimal.ZERO,
        remainingAmount = BigDecimal("2250000"),
        dueDate = today.toString(),
        status = "belum_lunas",
        createdAt = "2026-11-28T14:20:00Z"
    ),
    SupplierPayable(
        id = "sp-4",
        supplierId = "sup-3",
        supplierName = "UD Pipa Sejahtera",
        purchaseId = "PO-20261129-007",
        amount = BigDecimal("1150000"),
        paidAmount = BigDecimal.ZERO,
        remainingAmount = BigDecimal("1150000"),
        dueDate = today.plusDays(12).toString(),
        status = "belum_lunas",
        createdAt = "2026-11-29T10:15:00Z"
    ),
    SupplierPayable(
        id = "sp-5",
        supplierId = "sup-4",
        supplierName = "PT Cat Warna Indah",
        purchaseId = "PO-20261110-003",
        amount = BigDecimal("1600000"),
        paidAmount = BigDecimal("1600000"),
        remainingAmount = BigDecimal.ZERO,
        dueDate = today.minusDays(10).toString(),
        status = "lunas",
        createdAt = "2026-11-10T08:45:00Z"
    )
)

@Preview(
    name = "Owner Hutang Supplier - Ponsel",
    widthDp = 390,
    heightDp = 844,
    showBackground = true
)
@Composable
internal fun OwnerHutangSupplierPhonePreview() {
    TbterminalappTheme {
        val today = LocalDate.of(2026, 12, 2)
        val sample = sampleReferenceOwnerSupplierPayables(today)
        OwnerHutangSupplierRoute(
            uiState = SupplierDebtUiState(
                payables = sample,
                total = sample.size.toLong(),
                page = 1,
                totalPages = 1,
                isLoading = false
            ),
            canAdjust = true,
            isSearchExpanded = false,
            showFilterPopup = false,
            onOpenSearch = {},
            onCloseSearch = {},
            onSearchChanged = {},
            onOpenFilter = {},
            onDismissFilter = {},
            onApplyFilter = { _, _, _ -> },
            onRefresh = {},
            onLoadNextPage = {},
            onRetryLoadMore = {},
            onAddOpeningBalance = {},
            onAddAdjustment = {},
            onSupplierDetailClick = {},
            onBack = {},
            onDashboardClick = {},
            onDismissMessage = {},
            today = today,
            autoFocusSearch = false
        )
    }
}

@Preview(
    name = "Owner Hutang Supplier - Tablet",
    widthDp = 1024,
    heightDp = 768,
    showBackground = true
)
@Composable
internal fun OwnerHutangSupplierTabletPreview() {
    TbterminalappTheme {
        val today = LocalDate.of(2026, 12, 2)
        val sample = sampleReferenceOwnerSupplierPayables(today)
        OwnerHutangSupplierRoute(
            uiState = SupplierDebtUiState(
                payables = sample,
                total = sample.size.toLong(),
                page = 1,
                totalPages = 1,
                isLoading = false
            ),
            canAdjust = true,
            isSearchExpanded = false,
            showFilterPopup = false,
            onOpenSearch = {},
            onCloseSearch = {},
            onSearchChanged = {},
            onOpenFilter = {},
            onDismissFilter = {},
            onApplyFilter = { _, _, _ -> },
            onRefresh = {},
            onLoadNextPage = {},
            onRetryLoadMore = {},
            onAddOpeningBalance = {},
            onAddAdjustment = {},
            onSupplierDetailClick = {},
            onBack = {},
            onDashboardClick = {},
            onDismissMessage = {},
            today = today,
            autoFocusSearch = false
        )
    }
}
