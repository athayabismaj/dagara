package com.tbterminal.app.ui.dashboard.owner

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.tbterminal.app.data.model.AuditLogItem
import com.tbterminal.app.ui.audit.AdminOperationalAuditUiState
import com.tbterminal.app.ui.audit.operationalModule
import com.tbterminal.app.ui.audit.operationalTitle
import com.tbterminal.app.ui.components.RefreshableContent
import com.tbterminal.app.ui.components.TopFloatingCapsule
import com.tbterminal.app.ui.dashboard.LocalBackofficePageNavigation
import com.tbterminal.app.ui.dashboard.admin.AdminDestination
import com.tbterminal.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import com.tbterminal.app.ui.theme.Brand
import com.tbterminal.app.ui.theme.BrandTint
import com.tbterminal.app.ui.theme.ChipBg
import com.tbterminal.app.ui.theme.FieldErrorColor
import com.tbterminal.app.ui.theme.Ink
import com.tbterminal.app.ui.theme.Muted
import com.tbterminal.app.ui.theme.OnBrand
import com.tbterminal.app.ui.theme.OwnerBorder
import com.tbterminal.app.ui.theme.OwnerDivider
import com.tbterminal.app.ui.theme.OwnerQuickActionSurface
import com.tbterminal.app.ui.theme.OwnerTextMuted
import com.tbterminal.app.ui.theme.SurfaceWhite
import com.tbterminal.app.ui.theme.TbterminalappTheme

private val AUDIT_DETAIL_SHEET_BREAKPOINT = 840.dp
private val AuditErrorSoftBg = Color(0xFFFDF0F3)

@Immutable
internal data class OwnerAuditUiFilters(
    val moduleFilter: AuditModuleFilter = AuditModuleFilter.ALL,
    val sortOrder: AuditSortOrder = AuditSortOrder.NEWEST
)

@Composable
internal fun OwnerRiwayatAktivitasRoute(
    uiState: AdminOperationalAuditUiState,
    isSearchExpanded: Boolean,
    showFilterPopup: Boolean,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchChanged: (String) -> Unit,
    onOpenFilter: () -> Unit,
    onDismissFilter: () -> Unit,
    onApplyFilter: (action: String?, startDate: String?, endDate: String?, preset: String?) -> Unit,
    onApplyExtendedFilter: ((action: String?, entityType: String?, userId: String?, startDate: String?, endDate: String?, preset: String?) -> Unit)? = null,
    onRefresh: () -> Unit,
    onLoadNextPage: () -> Unit,
    onRetryLoadMore: (Int) -> Unit,
    onBack: (() -> Unit)?,
    onDashboardClick: () -> Unit,
    onSalesTransactionsClick: () -> Unit,
    onFinanceClick: () -> Unit,
    onStockClick: () -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    autoFocusSearch: Boolean = true
) {
    val destinationNavigator = LocalAdminDestinationNavigator.current
    val pageBack = LocalBackofficePageNavigation.current.onBack
    val navigateBack: () -> Unit = onBack ?: pageBack ?: {
        destinationNavigator?.invoke(AdminDestination.MoreHub) ?: onDashboardClick()
    }

    val handleNavSelect: (DashboardNavDestination) -> Unit = { destination ->
        when (destination) {
            DashboardNavDestination.BERANDA ->
                destinationNavigator?.invoke(AdminDestination.Dashboard) ?: onDashboardClick()
            DashboardNavDestination.TRANSAKSI ->
                destinationNavigator?.invoke(AdminDestination.TransactionsHub) ?: onSalesTransactionsClick()
            DashboardNavDestination.KEUANGAN ->
                destinationNavigator?.invoke(AdminDestination.FinanceHub) ?: onFinanceClick()
            DashboardNavDestination.STOK ->
                destinationNavigator?.invoke(AdminDestination.StockHub) ?: onStockClick()
            DashboardNavDestination.MENU -> navigateBack()
        }
    }

    var moduleFilterName by rememberSaveable { mutableStateOf(AuditModuleFilter.ALL.name) }
    var sortOrderName by rememberSaveable { mutableStateOf(AuditSortOrder.NEWEST.name) }
    var selectedLogId by rememberSaveable { mutableStateOf<String?>(null) }

    val moduleFilter = remember(moduleFilterName) {
        runCatching { AuditModuleFilter.valueOf(moduleFilterName) }.getOrDefault(AuditModuleFilter.ALL)
    }
    val sortOrder = remember(sortOrderName) {
        runCatching { AuditSortOrder.valueOf(sortOrderName) }.getOrDefault(AuditSortOrder.NEWEST)
    }
    val selectedLog = remember(uiState.logs, selectedLogId) {
        selectedLogId?.let { id -> uiState.logs.firstOrNull { it.id == id } }
    }

    BackHandler(enabled = selectedLog != null) {
        selectedLogId = null
    }
    BackHandler(enabled = selectedLog == null && isSearchExpanded) {
        onCloseSearch()
    }
    BackHandler(enabled = selectedLog == null && !isSearchExpanded) {
        navigateBack()
    }

    val normalizedPreset = remember(uiState.selectedPreset, uiState.startDate, uiState.endDate) {
        normalizeAuditPreset(uiState.selectedPreset, uiState.startDate, uiState.endDate)
    }
    val isNonDefaultPeriod = normalizedPreset != "Hari ini" && normalizedPreset != "Semua"
    val isFiltered = uiState.selectedAction != null ||
        moduleFilter != AuditModuleFilter.ALL ||
        sortOrder != AuditSortOrder.NEWEST ||
        isNonDefaultPeriod

    val displayedLogs = remember(uiState.logs, uiState.searchQuery, moduleFilter, sortOrder) {
        filterAndSortAuditLogs(
            logs = uiState.logs,
            searchQuery = uiState.searchQuery,
            moduleFilter = moduleFilter,
            sortOrder = sortOrder
        )
    }
    val summary = remember(displayedLogs, uiState.logs.size, uiState.totalLogs) {
        computeOwnerAuditSummary(
            displayedLogs = displayedLogs,
            totalLoadedSourceCount = uiState.logs.size,
            totalFromServer = uiState.totalLogs
        )
    }
    val periodPillLabel = remember(uiState.selectedPreset, uiState.startDate, uiState.endDate) {
        ownerAuditPeriodPillLabel(uiState.selectedPreset, uiState.startDate, uiState.endDate)
    }
    val panelTitle = remember(
        uiState.selectedPreset,
        uiState.startDate,
        uiState.endDate,
        uiState.selectedAction,
        moduleFilter
    ) {
        ownerAuditPanelTitle(
            selectedPreset = uiState.selectedPreset,
            startDate = uiState.startDate,
            endDate = uiState.endDate,
            actionFilter = uiState.selectedAction,
            moduleFilter = moduleFilter
        )
    }

    val hasMorePages = uiState.currentPage < uiState.totalPages
    val footerStatus = when {
        displayedLogs.isEmpty() -> PelangganFooterStatus.NONE
        uiState.isLoadingMore -> PelangganFooterStatus.LOADING
        uiState.loadMoreError != null -> PelangganFooterStatus.ERROR
        !hasMorePages -> PelangganFooterStatus.END_OF_LIST
        else -> PelangganFooterStatus.NONE
    }

    fun handleResetAllFilters() {
        moduleFilterName = AuditModuleFilter.ALL.name
        sortOrderName = AuditSortOrder.NEWEST.name
        onApplyFilter(null, null, null, "Semua")
    }

    val transientError = uiState.error?.takeIf { uiState.logs.isNotEmpty() }

    Box(modifier = modifier.fillMaxSize()) {
        RefreshableContent(
            isRefreshing = uiState.isLoading && uiState.logs.isNotEmpty(),
            onRefresh = onRefresh
        ) {
            OwnerRiwayatAktivitasScreen(
                summary = summary,
                periodPillLabel = periodPillLabel,
                logs = displayedLogs,
                panelTitle = panelTitle,
                sortLabel = "Urut: ${sortOrder.label}",
                footerStatus = footerStatus,
                hasMorePages = hasMorePages,
                isLoading = uiState.isLoading && uiState.logs.isEmpty(),
                errorMessage = uiState.error?.takeIf { uiState.logs.isEmpty() },
                isSearchExpanded = isSearchExpanded,
                searchQuery = uiState.searchQuery,
                isFiltered = isFiltered,
                isShowingAllPeriod = normalizedPreset == "Semua",
                onBack = navigateBack,
                onOpenSearch = onOpenSearch,
                onCloseSearch = onCloseSearch,
                onSearchChanged = onSearchChanged,
                onOpenFilter = onOpenFilter,
                onEmptyActionClick = {
                    when {
                        isFiltered -> handleResetAllFilters()
                        normalizedPreset != "Semua" -> onApplyFilter(null, null, null, "Semua")
                    }
                },
                onRetry = onRefresh,
                onLogClick = { selectedLogId = it.id },
                onLoadMore = onLoadNextPage,
                onRetryLoadMore = { onRetryLoadMore(uiState.currentPage + 1) },
                onNavSelect = handleNavSelect,
                listState = listState,
                autoFocusSearch = autoFocusSearch
            )
        }

        if (transientError != null) {
            TopFloatingCapsule(
                message = null,
                error = transientError,
                onDismiss = onDismissError,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 20.dp)
                    .zIndex(99f)
            )
        }
    }

    if (showFilterPopup) {
        OwnerRiwayatAktivitasFilterModal(
            state = uiState,
            selectedModule = moduleFilter,
            selectedSort = sortOrder,
            onDismiss = onDismissFilter,
            onApplyFilter = { action, preset, startDate, endDate, module, sort ->
                moduleFilterName = module.name
                sortOrderName = sort.name
                onApplyFilter(action, startDate, endDate, preset)
                onDismissFilter()
            },
            onApplyExtendedFilter = { action, entityType, userId, preset, startDate, endDate, module, sort ->
                moduleFilterName = module.name
                sortOrderName = sort.name
                if (onApplyExtendedFilter != null) {
                    onApplyExtendedFilter(action, entityType, userId, startDate, endDate, preset)
                } else {
                    onApplyFilter(action, startDate, endDate, preset)
                }
                onDismissFilter()
            },
        )
    }

    if (selectedLog != null) {
        OwnerRiwayatAktivitasDetailModal(
            log = selectedLog,
            onDismiss = { selectedLogId = null }
        )
    }
}

@Composable
internal fun OwnerRiwayatAktivitasScreen(
    summary: OwnerAuditSummaryUiState,
    periodPillLabel: String,
    logs: List<AuditLogItem>,
    panelTitle: String,
    sortLabel: String,
    footerStatus: PelangganFooterStatus,
    hasMorePages: Boolean,
    isLoading: Boolean,
    errorMessage: String?,
    isSearchExpanded: Boolean,
    searchQuery: String,
    isFiltered: Boolean,
    isShowingAllPeriod: Boolean,
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchChanged: (String) -> Unit,
    onOpenFilter: () -> Unit,
    onEmptyActionClick: () -> Unit,
    onRetry: () -> Unit,
    onLogClick: (AuditLogItem) -> Unit,
    onLoadMore: () -> Unit,
    onRetryLoadMore: () -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    autoFocusSearch: Boolean = true,
    initialPhoneHeaderCollapsed: Boolean = false
) {
    val isInitialError = errorMessage != null && logs.isEmpty() && !isLoading
    val isEmptyState = !isLoading && !isInitialError && logs.isEmpty()

    if (isLoading || isInitialError || isEmptyState) {
        val emptySpec = remember(searchQuery, isFiltered, isShowingAllPeriod) {
            ownerAuditEmptySpecFor(
                searchQuery = searchQuery,
                isFiltered = isFiltered,
                isShowingAllPeriod = isShowingAllPeriod
            )
        }

        OwnerSecondaryEmptyScaffold(
            title = "Riwayat aktivitas",
            topBar = {
                OwnerSecondaryTopBar(
                    title = "Riwayat aktivitas",
                    isSearchExpanded = isSearchExpanded,
                    searchQuery = searchQuery,
                    isFiltered = isFiltered,
                    showCollapsedAddCta = false,
                    onBack = onBack,
                    onOpenSearch = onOpenSearch,
                    onCloseSearch = onCloseSearch,
                    onSearchChanged = onSearchChanged,
                    autoFocusSearch = autoFocusSearch,
                    backTestTag = "audit-back-btn",
                    searchTestTag = "audit-toggle-search",
                    filterTestTag = "audit-open-filters",
                    searchBackTestTag = "audit-search-back",
                    searchInputTestTag = "audit-search-input",
                    searchClearTestTag = "audit-search-clear",
                    searchPlaceholder = "Cari aktivitas, pengguna, atau modul...",
                    searchContentDescription = "Cari riwayat aktivitas",
                    filterContentDescription = "Filter riwayat aktivitas",
                    onOpenFilter = onOpenFilter
                )
            },
            summaryContent = { isTablet ->
                AuditSummaryHero(
                    summary = summary,
                    periodPillLabel = periodPillLabel,
                    isTablet = isTablet
                )
            },
            statsContent = { isTablet ->
                AuditBreakdownCard(summary = summary, isTablet = isTablet)
            },
            onNavSelect = onNavSelect,
            centerPanelContent = !isLoading,
            activeNavDestination = DashboardNavDestination.MENU,
            initialPhoneHeaderCollapsed = initialPhoneHeaderCollapsed,
            modifier = modifier.testTag("owner-audit-screen"),
            panelContent = { isTablet ->
                when {
                    isLoading -> {
                        OwnerHistoryLoadingSkeleton(
                            compact = !isTablet,
                            modifier = Modifier.testTag("audit-initial-skeleton")
                        )
                    }
                    isInitialError -> {
                        CatalogErrorPanel(
                            message = errorMessage.orEmpty(),
                            retryTestTag = "audit-retry-btn",
                            onRetry = onRetry
                        )
                    }
                    else -> {
                        AuditEmptyStatePanel(
                            icon = emptySpec.icon,
                            title = emptySpec.title,
                            description = emptySpec.description,
                            actionLabel = emptySpec.actionLabel,
                            onActionClick = onEmptyActionClick,
                            modifier = if (isTablet) Modifier.widthIn(max = 360.dp) else Modifier
                        )
                    }
                }
            }
        )
    } else {
        OwnerHistoryDataLayout(
            items = logs,
            itemKey = { it.id },
            title = "Riwayat aktivitas",
            panelTitle = panelTitle,
            sortLabel = sortLabel,
            sortLabelTestTag = "audit-sort-label",
            searchPlaceholder = "Cari aktivitas, pengguna, atau modul...",
            backTestTag = "audit-back-btn",
            searchTestTag = "audit-toggle-search",
            filterTestTag = "audit-open-filters",
            searchBackTestTag = "audit-search-back",
            searchInputTestTag = "audit-search-input",
            searchClearTestTag = "audit-search-clear",
            searchContentDescription = "Cari riwayat aktivitas",
            filterContentDescription = "Filter riwayat aktivitas",
            listTestTag = "owner-audit-lazy-list",
            headerCapKey = "audit-header-cap",
            topControlsKey = "audit-top-controls",
            footerKey = "audit-footer",
            loadingText = "Memuat aktivitas lainnya\u2026",
            endText = "Semua aktivitas sudah ditampilkan",
            footerTestTag = "audit-list-footer",
            retryTestTag = "audit-footer-retry",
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
            heroSummary = { isTablet ->
                AuditSummaryHero(
                    summary = summary,
                    periodPillLabel = periodPillLabel,
                    isTablet = isTablet
                )
            },
            statsContent = { isTablet ->
                AuditBreakdownCard(summary = summary, isTablet = isTablet)
            },
            itemContent = { log ->
                AuditActivityRow(
                    log = log,
                    onClick = { onLogClick(log) }
                )
            },
            modifier = modifier.testTag("owner-audit-screen"),
            autoFocusSearch = autoFocusSearch,
            listState = listState,
            activeNavDestination = DashboardNavDestination.MENU,
            isFiltered = isFiltered,
            initialPhoneHeaderCollapsed = initialPhoneHeaderCollapsed
        )
    }
}

@Composable
internal fun AuditSummaryHero(
    summary: OwnerAuditSummaryUiState,
    periodPillLabel: String,
    modifier: Modifier = Modifier,
    isTablet: Boolean = false
) {
    OwnerSecondaryHeroSummary(
        label = "Aktivitas tercatat",
        totalCount = summary.totalActivities,
        unitLabel = "aktivitas",
        totalCountTestTag = "audit-summary-total",
        activePillLabel = periodPillLabel,
        activePillTestTag = "audit-period-pill",
        isTablet = isTablet,
        modifier = modifier
    )
}

@Composable
internal fun AuditBreakdownCard(
    summary: OwnerAuditSummaryUiState,
    modifier: Modifier = Modifier,
    isTablet: Boolean = false
) {
    val statsItems = remember(summary.insertCount, summary.updateCount, summary.deleteCount) {
        listOf(
            GreenHeaderStatSpec(
                label = "Tambah",
                value = summary.insertCount.toString(),
                testTag = "audit-stat-insert"
            ),
            GreenHeaderStatSpec(
                label = "Ubah",
                value = summary.updateCount.toString(),
                testTag = "audit-stat-update"
            ),
            GreenHeaderStatSpec(
                label = "Nonaktif",
                value = summary.deleteCount.toString(),
                testTag = "audit-stat-delete"
            )
        )
    }

    GreenHeaderStatsCard(
        items = statsItems,
        modifier = modifier,
        verticalPadding = if (isTablet) 14.dp else 16.dp,
        columnHorizontalPadding = 12.dp
    )
}

@Composable
internal fun AuditActivityRow(
    log: AuditLogItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val rowStyle = remember(log.id, log.action, log.schemaName, log.tableName, log.oldData, log.newData) {
        resolveOwnerAuditRowStyle(log)
    }
    val title = remember(log.id, log.activityLabel, log.schemaName, log.tableName, log.action) {
        log.operationalTitle()
    }
    val moduleLabel = remember(log.id, log.schemaName, log.tableName) {
        log.operationalModule()
    }
    val actorLabel = remember(log.actorName, log.actorRole) {
        resolveAuditActorLabel(log)
    }
    val dateLabel = remember(log.createdAt) {
        formatHistoryShortDateTime(log.createdAt)
    }

    val subtitleAnnotated = remember(actorLabel, rowStyle.actionLabel, rowStyle.textColor) {
        buildAnnotatedString {
            append(actorLabel)
            append(" \u00B7 ")
            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = rowStyle.textColor)) {
                append(rowStyle.actionLabel)
            }
        }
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
                contentDescription = "$title, $actorLabel, ${rowStyle.actionLabel}, $moduleLabel, $dateLabel"
            }
            .testTag("audit-row-${log.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OwnerHistoryStatusAvatar(
            icon = rowStyle.icon,
            iconTint = rowStyle.iconTint,
            iconSize = 20.dp,
            dotColor = rowStyle.dotColor,
            statusDescription = rowStyle.actionLabel
        )

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = ownerTextStyle(
                    fontSize = 16.sp,
                    lineHeight = 21.sp,
                    fontWeight = FontWeight.Medium,
                    color = Ink
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitleAnnotated,
                style = ownerTextStyle(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Normal,
                    color = Muted,
                    tabularNumbers = true
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = moduleLabel,
                style = ownerTextStyle(
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Ink
                ),
                maxLines = 1,
                modifier = Modifier.cssLineBoxHeight(20.dp)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = dateLabel,
                style = ownerTextStyle(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Normal,
                    color = Muted,
                    tabularNumbers = true
                ),
                maxLines = 1,
                modifier = Modifier.cssLineBoxHeight(18.dp)
            )
        }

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

@Composable
internal fun OwnerRiwayatAktivitasDetailModal(
    log: AuditLogItem,
    onDismiss: () -> Unit
) {
    val rowStyle = remember(log.id, log.action, log.schemaName, log.tableName, log.oldData, log.newData) {
        resolveOwnerAuditRowStyle(log)
    }
    val title = remember(log.id, log.activityLabel) { log.operationalTitle() }
    val moduleLabel = remember(log.id, log.schemaName, log.tableName) { log.operationalModule() }
    val actorLabel = remember(log.actorName, log.actorRole) { resolveAuditActorDetailLabel(log) }
    val fullDateLabel = remember(log.createdAt) { formatAuditFullDateTime(log.createdAt) }
    val actionFullLabel = remember(log.action) { resolveAuditActionFullLabel(log.action) }
    val changes = remember(log.id, log.action, log.oldData, log.newData) {
        parseAuditDataChanges(log.action, log.oldData, log.newData)
    }
    val subtitleNote = remember(log.activityLabel, title) {
        log.activityLabel.trim().takeIf { it.isNotEmpty() && !it.equals(title, ignoreCase = true) }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isTablet = maxWidth >= AUDIT_DETAIL_SHEET_BREAKPOINT
        val availableHeight = maxHeight

        FilterSheetContainer(
            title = "Detail aktivitas",
            isTablet = isTablet,
            availableHeight = availableHeight,
            onDismiss = onDismiss,
            sheetTestTag = "audit-detail-sheet",
            closeTestTag = "audit-detail-close",
            maxPhoneHeightFraction = 0.88f,
            footer = {
                AuditDetailFooter(isTablet = isTablet, onDismiss = onDismiss)
            }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(SurfaceWhite)
                    .border(1.dp, OwnerBorder, RoundedCornerShape(16.dp))
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = moduleLabel,
                        style = ownerTextStyle(
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.Medium,
                            color = Muted
                        )
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(rowStyle.dotColor)
                        )
                        Text(
                            text = rowStyle.actionLabel,
                            style = ownerTextStyle(
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = rowStyle.textColor
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = title,
                    style = ownerTextStyle(
                        fontSize = 18.sp,
                        lineHeight = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = Ink
                    )
                )

                if (subtitleNote != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = subtitleNote,
                        style = ownerTextStyle(
                            fontSize = 13.5.sp,
                            lineHeight = 19.sp,
                            fontWeight = FontWeight.Normal,
                            color = Muted
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            AuditDetailKeyValueRow("Waktu", fullDateLabel)
            AuditDetailDivider()
            AuditDetailKeyValueRow("Dilakukan oleh", actorLabel, FontWeight.Medium)
            AuditDetailDivider()
            AuditDetailKeyValueRow("Modul", moduleLabel)
            AuditDetailDivider()
            AuditDetailKeyValueRow("Jenis aksi", actionFullLabel)
            if (!log.recordId.isNullOrBlank()) {
                AuditDetailDivider()
                AuditDetailKeyValueRow("ID catatan", log.recordId.trim(), FontWeight.Medium)
            }

            if (changes.isNotEmpty()) {
                Spacer(modifier = Modifier.height(18.dp))

                Text(
                    text = "Perubahan data",
                    style = ownerTextStyle(
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Ink
                    ),
                    modifier = Modifier.semantics { heading() }
                )

                Spacer(modifier = Modifier.height(10.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(ChipBg)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    changes.forEachIndexed { index, change ->
                        if (index > 0) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(OwnerDivider)
                            )
                        }
                        AuditFieldChangeRow(change = change)
                    }
                }
            }
        }
    }
}

@Composable
private fun AuditFieldChangeRow(change: AuditFieldChange) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = change.label,
            style = ownerTextStyle(
                fontSize = 12.5.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = Ink
            )
        )
        when {
            change.oldValue != null && change.newValue != null -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(AuditErrorSoftBg)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = change.oldValue,
                            style = ownerTextStyle(
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                fontWeight = FontWeight.Normal,
                                color = FieldErrorColor,
                                tabularNumbers = true
                            ).copy(textDecoration = TextDecoration.LineThrough)
                        )
                    }
                    Text(
                        text = "\u2192",
                        style = ownerTextStyle(
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.Medium,
                            color = Muted
                        )
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(BrandTint)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = change.newValue,
                            style = ownerTextStyle(
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Brand,
                                tabularNumbers = true
                            )
                        )
                    }
                }
            }
            change.newValue != null -> {
                Text(
                    text = change.newValue,
                    style = ownerTextStyle(
                        fontSize = 13.5.sp,
                        lineHeight = 19.sp,
                        fontWeight = FontWeight.Medium,
                        color = Brand,
                        tabularNumbers = true
                    )
                )
            }
            change.oldValue != null -> {
                Text(
                    text = change.oldValue,
                    style = ownerTextStyle(
                        fontSize = 13.5.sp,
                        lineHeight = 19.sp,
                        fontWeight = FontWeight.Medium,
                        color = FieldErrorColor,
                        tabularNumbers = true
                    )
                )
            }
        }
    }
}

@Composable
private fun AuditDetailKeyValueRow(
    label: String,
    value: String,
    valueFontWeight: FontWeight = FontWeight.Normal
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = ownerTextStyle(
                fontSize = 13.5.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.Normal,
                color = Muted
            ),
            modifier = Modifier.padding(end = 16.dp)
        )
        Text(
            text = value,
            style = ownerTextStyle(
                fontSize = 13.5.sp,
                lineHeight = 19.sp,
                fontWeight = valueFontWeight,
                color = Ink,
                tabularNumbers = true
            ),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AuditDetailDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(OwnerDivider)
    )
}

@Composable
private fun AuditEmptyStatePanel(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    description: String,
    actionLabel: String,
    onActionClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(80.dp)
                .clip(CircleShape)
                .background(OwnerQuickActionSurface),
            contentAlignment = Alignment.Center
        ) {
            OwnerVectorIcon(
                imageVector = icon,
                tint = OwnerTextMuted,
                size = 36.dp
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = title,
            style = ownerTextStyle(
                fontSize = 18.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.SemiBold,
                color = Ink
            ),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.semantics { heading() }
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = description,
            style = ownerTextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Normal,
                color = Muted
            ),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )

        if (actionLabel.isNotEmpty()) {
            Spacer(modifier = Modifier.height(24.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Brand)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = onActionClick
                    )
                    .testTag("audit-empty-action"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = actionLabel,
                    style = ownerTextStyle(
                        fontSize = 16.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = OnBrand
                    ),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun AuditDetailFooter(
    isTablet: Boolean,
    onDismiss: () -> Unit
) {
    val startEndPadding = if (isTablet) 24.dp else 20.dp
    val buttonShape = RoundedCornerShape(16.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(SurfaceWhite)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(OwnerDivider)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (isTablet) Modifier else Modifier.navigationBarsPadding())
                .padding(start = startEndPadding, top = 12.dp, end = startEndPadding, bottom = 24.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(buttonShape)
                    .background(Brand)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = onDismiss
                    )
                    .testTag("audit-detail-done"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Tutup",
                    style = ownerTextStyle(
                        fontSize = 16.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = OnBrand
                    ),
                    maxLines = 1
                )
            }
        }
    }
}

internal fun sampleReferenceAuditLogs(): List<AuditLogItem> = listOf(
    AuditLogItem(
        id = "aud-1",
        actorUserId = "owner-1",
        actorName = "Pemilik Toko",
        actorRole = "OWNER",
        action = "INSERT",
        schemaName = "inventory",
        tableName = "products",
        recordId = "PRD-0042",
        ipAddress = null,
        oldData = null,
        newData = "{\"name\":\"Semen Tiga Roda 50kg\",\"price_retail\":68000,\"stock\":120}",
        activityLabel = "Menambahkan produk Semen Tiga Roda 50kg",
        createdAt = "2026-12-04T09:15:00+07:00"
    ),
    AuditLogItem(
        id = "aud-2",
        actorUserId = "owner-1",
        actorName = "Pemilik Toko",
        actorRole = "OWNER",
        action = "UPDATE",
        schemaName = "inventory",
        tableName = "products_price",
        recordId = "PRD-0018",
        ipAddress = null,
        oldData = "{\"price_retail\":145000,\"price_contractor\":138000}",
        newData = "{\"price_retail\":152000,\"price_contractor\":144000}",
        activityLabel = "Perubahan harga jual Cat Tembok Dulux 5kg",
        createdAt = "2026-12-04T10:30:00+07:00"
    ),
    AuditLogItem(
        id = "aud-3",
        actorUserId = "kasir-1",
        actorName = "Dian",
        actorRole = "KASIR",
        action = "UPDATE",
        schemaName = "inventory",
        tableName = "stock_opname",
        recordId = "OPN-20261204-02",
        ipAddress = null,
        oldData = "{\"qty_before\":48}",
        newData = "{\"qty_after\":46,\"reason\":\"Kemasan sobek di gudang\"}",
        activityLabel = "Stok opname Besi Beton 10mm",
        createdAt = "2026-12-04T11:45:00+07:00"
    ),
    AuditLogItem(
        id = "aud-4",
        actorUserId = "owner-1",
        actorName = "Pemilik Toko",
        actorRole = "OWNER",
        action = "INSERT",
        schemaName = "purchasing",
        tableName = "purchases",
        recordId = "PB-20261204-001",
        ipAddress = null,
        oldData = null,
        newData = "{\"total\":4250000,\"status\":\"Lunas\"}",
        activityLabel = "Barang masuk dari Supplier Jaya Makmur",
        createdAt = "2026-12-04T13:10:00+07:00"
    ),
    AuditLogItem(
        id = "aud-5",
        actorUserId = "owner-1",
        actorName = "Pemilik Toko",
        actorRole = "OWNER",
        action = "DELETE",
        schemaName = "inventory",
        tableName = "products",
        recordId = "PRD-0009",
        ipAddress = null,
        oldData = "{\"name\":\"Paku Beton 3cm (Lama)\",\"is_active\":true}",
        newData = "{\"is_active\":false}",
        activityLabel = "Menonaktifkan produk lama",
        createdAt = "2026-12-04T14:05:00+07:00"
    )
)

@Preview(
    name = "Owner Riwayat Aktivitas - Data Ponsel (390x844)",
    widthDp = 390,
    heightDp = 844,
    showBackground = true
)
@Composable
internal fun OwnerRiwayatAktivitasDataPhonePreview() {
    val sample = sampleReferenceAuditLogs()
    val summary = computeOwnerAuditSummary(
        displayedLogs = sample,
        totalLoadedSourceCount = sample.size,
        totalFromServer = sample.size.toLong()
    )
    TbterminalappTheme {
        OwnerRiwayatAktivitasScreen(
            summary = summary,
            periodPillLabel = "Hari ini",
            logs = sample,
            panelTitle = "Hari ini",
            sortLabel = "Urut: Terbaru",
            footerStatus = PelangganFooterStatus.END_OF_LIST,
            hasMorePages = false,
            isLoading = false,
            errorMessage = null,
            isSearchExpanded = false,
            searchQuery = "",
            isFiltered = false,
            isShowingAllPeriod = false,
            onBack = {},
            onOpenSearch = {},
            onCloseSearch = {},
            onSearchChanged = {},
            onOpenFilter = {},
            onEmptyActionClick = {},
            onRetry = {},
            onLogClick = {},
            onLoadMore = {},
            onRetryLoadMore = {},
            onNavSelect = {},
            autoFocusSearch = false
        )
    }
}

@Preview(
    name = "Owner Riwayat Aktivitas - Data Tablet (1024x768)",
    widthDp = 1024,
    heightDp = 768,
    showBackground = true
)
@Composable
internal fun OwnerRiwayatAktivitasDataTabletPreview() {
    val sample = sampleReferenceAuditLogs()
    val summary = computeOwnerAuditSummary(
        displayedLogs = sample,
        totalLoadedSourceCount = sample.size,
        totalFromServer = sample.size.toLong()
    )
    TbterminalappTheme {
        OwnerRiwayatAktivitasScreen(
            summary = summary,
            periodPillLabel = "Hari ini",
            logs = sample,
            panelTitle = "Hari ini",
            sortLabel = "Urut: Terbaru",
            footerStatus = PelangganFooterStatus.END_OF_LIST,
            hasMorePages = false,
            isLoading = false,
            errorMessage = null,
            isSearchExpanded = false,
            searchQuery = "",
            isFiltered = false,
            isShowingAllPeriod = false,
            onBack = {},
            onOpenSearch = {},
            onCloseSearch = {},
            onSearchChanged = {},
            onOpenFilter = {},
            onEmptyActionClick = {},
            onRetry = {},
            onLogClick = {},
            onLoadMore = {},
            onRetryLoadMore = {},
            onNavSelect = {},
            autoFocusSearch = false
        )
    }
}

@Preview(
    name = "Owner Riwayat Aktivitas - Kosong Ponsel (390x844)",
    widthDp = 390,
    heightDp = 844,
    showBackground = true
)
@Composable
internal fun OwnerRiwayatAktivitasEmptyPhonePreview() {
    TbterminalappTheme {
        OwnerRiwayatAktivitasScreen(
            summary = OwnerAuditSummaryUiState(),
            periodPillLabel = "Hari ini",
            logs = emptyList(),
            panelTitle = "Hari ini",
            sortLabel = "Urut: Terbaru",
            footerStatus = PelangganFooterStatus.NONE,
            hasMorePages = false,
            isLoading = false,
            errorMessage = null,
            isSearchExpanded = false,
            searchQuery = "",
            isFiltered = false,
            isShowingAllPeriod = false,
            onBack = {},
            onOpenSearch = {},
            onCloseSearch = {},
            onSearchChanged = {},
            onOpenFilter = {},
            onEmptyActionClick = {},
            onRetry = {},
            onLogClick = {},
            onLoadMore = {},
            onRetryLoadMore = {},
            onNavSelect = {},
            autoFocusSearch = false
        )
    }
}

@Preview(
    name = "Owner Riwayat Aktivitas - Kosong Tablet (1024x768)",
    widthDp = 1024,
    heightDp = 768,
    showBackground = true
)
@Composable
internal fun OwnerRiwayatAktivitasEmptyTabletPreview() {
    TbterminalappTheme {
        OwnerRiwayatAktivitasScreen(
            summary = OwnerAuditSummaryUiState(),
            periodPillLabel = "Hari ini",
            logs = emptyList(),
            panelTitle = "Hari ini",
            sortLabel = "Urut: Terbaru",
            footerStatus = PelangganFooterStatus.NONE,
            hasMorePages = false,
            isLoading = false,
            errorMessage = null,
            isSearchExpanded = false,
            searchQuery = "",
            isFiltered = false,
            isShowingAllPeriod = false,
            onBack = {},
            onOpenSearch = {},
            onCloseSearch = {},
            onSearchChanged = {},
            onOpenFilter = {},
            onEmptyActionClick = {},
            onRetry = {},
            onLogClick = {},
            onLoadMore = {},
            onRetryLoadMore = {},
            onNavSelect = {},
            autoFocusSearch = false
        )
    }
}

@Preview(
    name = "Detail Aktivitas - Ponsel (390x844)",
    widthDp = 390,
    heightDp = 844,
    showBackground = true
)
@Composable
internal fun OwnerRiwayatAktivitasDetailPhonePreview() {
    TbterminalappTheme {
        OwnerRiwayatAktivitasDetailModal(
            log = sampleReferenceAuditLogs()[1],
            onDismiss = {}
        )
    }
}
