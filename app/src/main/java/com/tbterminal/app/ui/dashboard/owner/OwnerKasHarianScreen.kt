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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.tbterminal.app.data.model.CashSession
import com.tbterminal.app.ui.cashhistory.CashSessionHistoryUiState
import com.tbterminal.app.ui.components.RefreshableContent
import com.tbterminal.app.ui.components.TopFloatingCapsule
import com.tbterminal.app.ui.dashboard.LocalBackofficePageNavigation
import com.tbterminal.app.ui.dashboard.admin.AdminDestination
import com.tbterminal.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import com.tbterminal.app.ui.theme.Brand
import com.tbterminal.app.ui.theme.ChipBg
import com.tbterminal.app.ui.theme.FieldErrorColor
import com.tbterminal.app.ui.theme.Ink
import com.tbterminal.app.ui.theme.Muted
import com.tbterminal.app.ui.theme.OwnerAmberInk
import com.tbterminal.app.ui.theme.OwnerBorder
import com.tbterminal.app.ui.theme.OwnerQuickActionSurface
import com.tbterminal.app.ui.theme.OwnerTextMuted
import com.tbterminal.app.ui.theme.SurfaceWhite
import com.tbterminal.app.ui.theme.TbterminalappTheme
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val KasHarianWibZone = ZoneId.of("Asia/Jakarta")
private val SessionShortageDotColor = Color(0xFFE11D48)

@Immutable
internal data class OwnerCashSessionSummaryUiState(
    val totalCash: BigDecimal = BigDecimal.ZERO,
    val totalSessions: Long = 0L,
    val openCount: Int = 0,
    val totalExpenses: BigDecimal = BigDecimal.ZERO,
    val totalDifference: BigDecimal = BigDecimal.ZERO
)

@Immutable
internal data class OwnerCashSessionEmptySpec(
    val title: String,
    val description: String,
    val icon: ImageVector,
    val actionLabel: String
)

internal fun computeOwnerCashSessionSummary(
    displayedSessions: List<CashSession>,
    totalLoadedSourceCount: Int,
    totalSessionsFromServer: Long
): OwnerCashSessionSummaryUiState {
    val totalCash = displayedSessions.fold(BigDecimal.ZERO) { acc, item ->
        acc.add(item.closingCash ?: item.systemCash ?: item.openingCash)
    }
    val totalExpenses = displayedSessions.fold(BigDecimal.ZERO) { acc, item ->
        acc.add(item.totalExpenses.coerceAtLeast(BigDecimal.ZERO))
    }
    val totalDifference = displayedSessions.fold(BigDecimal.ZERO) { acc, item ->
        acc.add(item.difference ?: BigDecimal.ZERO)
    }
    val openCount = displayedSessions.count { it.status.equals("OPEN", ignoreCase = true) }

    val totalCount = when {
        displayedSessions.isEmpty() -> 0L
        displayedSessions.size < totalLoadedSourceCount -> displayedSessions.size.toLong()
        else -> maxOf(totalSessionsFromServer, displayedSessions.size.toLong())
    }

    return OwnerCashSessionSummaryUiState(
        totalCash = totalCash,
        totalSessions = totalCount,
        openCount = openCount,
        totalExpenses = totalExpenses,
        totalDifference = totalDifference
    )
}

internal fun ownerCashSessionPanelTitle(
    selectedPreset: String?,
    startDate: String?,
    endDate: String?,
    statusFilter: String,
    selectedCashier: String
): String {
    val normalizedPreset = normalizeExpensePreset(selectedPreset, startDate, endDate)
    val periodLabel = when (normalizedPreset) {
        "Semua" -> "Semua sesi"
        "Hari ini" -> "Hari ini"
        "Minggu ini" -> "Minggu ini"
        "Bulan ini" -> "Bulan ini"
        else -> {
            val startText = startDate?.let(::formatSessionShortDate)
            val endText = endDate?.let(::formatSessionShortDate)
            when {
                startText != null && endText != null && startText == endText -> startText
                startText != null && endText != null -> "$startText \u2013 $endText"
                else -> "Kustom"
            }
        }
    }
    val parts = buildList {
        add(periodLabel)
        val normalizedStatus = normalizeSessionStatusFilter(statusFilter)
        if (normalizedStatus != "Semua") {
            add(resolveSessionStatusText(normalizedStatus))
        }
        if (selectedCashier != ALL_SESSION_CASHIERS) {
            add(selectedCashier)
        }
    }
    return parts.joinToString(separator = " \u00B7 ")
}

private fun formatSessionShortDate(raw: String): String = runCatching {
    LocalDate.parse(raw.take(10)).format(
        DateTimeFormatter.ofPattern("d MMM yyyy", Locale.forLanguageTag("id-ID"))
    )
}.getOrDefault(raw)

internal fun ownerCashSessionEmptySpecFor(
    searchQuery: String,
    isFiltered: Boolean,
    isShowingAllPeriod: Boolean
): OwnerCashSessionEmptySpec {
    val trimmed = searchQuery.trim()
    return when {
        trimmed.isNotEmpty() -> OwnerCashSessionEmptySpec(
            title = "\"$trimmed\" tidak ditemukan",
            description = "Periksa ejaan nama kasir atau kode sesi, lalu coba lagi.",
            icon = OwnerIcons.SearchNotFound,
            actionLabel = ""
        )
        isFiltered -> OwnerCashSessionEmptySpec(
            title = "Sesi kas tidak ditemukan",
            description = "Tidak ada sesi kas yang cocok dengan filter periode, status, atau kasir saat ini.",
            icon = OwnerIcons.Search,
            actionLabel = "Reset filter"
        )
        !isShowingAllPeriod -> OwnerCashSessionEmptySpec(
            title = "Belum ada sesi kas hari ini",
            description = "Tidak ada shift kasir tercatat pada periode yang dipilih.",
            icon = OwnerIcons.Wallet,
            actionLabel = "Lihat semua"
        )
        else -> OwnerCashSessionEmptySpec(
            title = "Belum ada sesi kas",
            description = "Sesi shift kasir yang dibuka akan muncul di halaman ini.",
            icon = OwnerIcons.Wallet,
            actionLabel = ""
        )
    }
}

/**
 * Route Owner untuk halaman Kas Harian dengan tata letak seragam bersama Pengeluaran Kas,
 * Sesuaikan Stok, Kartu Stok, Harga Produk, dan Daftar Produk: hero hijau kas sistem + 3 metrik,
 * infinite scroll, modal filter periode/status/urutan/kasir, dan daftar tanpa kartu.
 */
@Composable
internal fun OwnerKasHarianRoute(
    uiState: CashSessionHistoryUiState,
    isSearchExpanded: Boolean,
    showFilterPopup: Boolean,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchChanged: (String) -> Unit,
    onOpenFilter: () -> Unit,
    onDismissFilter: () -> Unit,
    onApplyFilter: (status: String, startDate: String?, endDate: String?, preset: String?) -> Unit,
    onRefresh: () -> Unit,
    onLoadNextPage: () -> Unit,
    onRetryLoadMore: (Int) -> Unit,
    onShowDetail: (String) -> Unit,
    onBack: (() -> Unit)?,
    onDashboardClick: () -> Unit,
    onFinanceClick: () -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    autoFocusSearch: Boolean = true
) {
    val destinationNavigator = LocalAdminDestinationNavigator.current
    val pageBack = LocalBackofficePageNavigation.current.onBack
    val navigateBack: () -> Unit = pageBack ?: onBack ?: {
        destinationNavigator?.invoke(AdminDestination.FinanceHub) ?: onFinanceClick()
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

    var selectedCashier by rememberSaveable { mutableStateOf(ALL_SESSION_CASHIERS) }
    var sortOrderName by rememberSaveable { mutableStateOf(CashSessionSortOrder.NEWEST.name) }
    val sortOrder = remember(sortOrderName) {
        runCatching { CashSessionSortOrder.valueOf(sortOrderName) }
            .getOrDefault(CashSessionSortOrder.NEWEST)
    }

    BackHandler(enabled = isSearchExpanded) { onCloseSearch() }
    BackHandler(enabled = !isSearchExpanded) { navigateBack() }

    val availableCashiers = remember(uiState.sessions) {
        val names = uiState.sessions
            .map(::resolveSessionCashierLabel)
            .distinct()
            .sorted()
        listOf(ALL_SESSION_CASHIERS) + names
    }
    val effectiveCashier = if (selectedCashier in availableCashiers) selectedCashier else ALL_SESSION_CASHIERS

    val todayStr = remember { LocalDate.now(KasHarianWibZone).toString() }
    val normalizedPreset = remember(uiState.selectedPreset, uiState.startDate, uiState.endDate) {
        normalizeExpensePreset(uiState.selectedPreset, uiState.startDate, uiState.endDate)
    }
    val normalizedStatus = remember(uiState.statusFilter) {
        normalizeSessionStatusFilter(uiState.statusFilter)
    }
    val isNonDefaultDate = normalizedPreset != "Hari ini" ||
        (uiState.startDate != null && uiState.startDate != todayStr) ||
        (uiState.endDate != null && uiState.endDate != todayStr)
    val isFiltered = isNonDefaultDate ||
        normalizedStatus != "Semua" ||
        effectiveCashier != ALL_SESSION_CASHIERS ||
        sortOrder != CashSessionSortOrder.NEWEST

    val displayedSessions = remember(
        uiState.sessions,
        uiState.searchQuery,
        normalizedStatus,
        effectiveCashier,
        sortOrder
    ) {
        filterAndSortOwnerCashSessions(
            sessions = uiState.sessions,
            searchQuery = uiState.searchQuery,
            statusFilter = normalizedStatus,
            cashierFilter = effectiveCashier,
            sortOrder = sortOrder
        )
    }

    val summary = remember(
        displayedSessions,
        uiState.sessions.size,
        uiState.totalSessions
    ) {
        computeOwnerCashSessionSummary(
            displayedSessions = displayedSessions,
            totalLoadedSourceCount = uiState.sessions.size,
            totalSessionsFromServer = uiState.totalSessions
        )
    }

    val panelTitle = remember(
        uiState.selectedPreset,
        uiState.startDate,
        uiState.endDate,
        normalizedStatus,
        effectiveCashier
    ) {
        ownerCashSessionPanelTitle(
            selectedPreset = uiState.selectedPreset,
            startDate = uiState.startDate,
            endDate = uiState.endDate,
            statusFilter = normalizedStatus,
            selectedCashier = effectiveCashier
        )
    }

    val hasMorePages = uiState.page < uiState.totalPages
    val footerStatus = when {
        displayedSessions.isEmpty() -> PelangganFooterStatus.NONE
        uiState.isLoadingMore -> PelangganFooterStatus.LOADING
        uiState.loadMoreError != null -> PelangganFooterStatus.ERROR
        !hasMorePages -> PelangganFooterStatus.END_OF_LIST
        else -> PelangganFooterStatus.NONE
    }

    val handleResetAllFilters: () -> Unit = {
        selectedCashier = ALL_SESSION_CASHIERS
        sortOrderName = CashSessionSortOrder.NEWEST.name
        onApplyFilter("Semua", todayStr, todayStr, "Hari ini")
    }

    val transientError = when {
        uiState.errorMessage != null && uiState.sessions.isNotEmpty() -> uiState.errorMessage
        else -> null
    }

    Box(modifier = modifier.fillMaxSize()) {
        RefreshableContent(
            isRefreshing = uiState.isLoading && uiState.sessions.isNotEmpty(),
            onRefresh = onRefresh
        ) {
            when {
                uiState.isLoading && uiState.sessions.isEmpty() -> {
                    OwnerKasHarianEmptyScreen(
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
                                modifier = Modifier.testTag("cash-session-loading-skeleton")
                            )
                        }
                    )
                }

                uiState.errorMessage != null && uiState.sessions.isEmpty() -> {
                    OwnerKasHarianEmptyScreen(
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
                                retryTestTag = "cash-session-retry",
                                onRetry = onRefresh
                            )
                        }
                    )
                }

                displayedSessions.isEmpty() -> {
                    val emptySpec = remember(uiState.searchQuery, isFiltered, normalizedPreset) {
                        ownerCashSessionEmptySpecFor(
                            searchQuery = uiState.searchQuery,
                            isFiltered = isFiltered,
                            isShowingAllPeriod = normalizedPreset == "Semua"
                        )
                    }
                    OwnerKasHarianEmptyScreen(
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
                                    when {
                                        isFiltered -> handleResetAllFilters()
                                        normalizedPreset != "Semua" -> onApplyFilter("Semua", null, null, "Semua")
                                    }
                                },
                                buttonTestTag = "cash-session-empty-action",
                                buttonLabel = emptySpec.actionLabel,
                                modifier = if (isTablet) Modifier.widthIn(max = 360.dp) else Modifier
                            )
                        }
                    )
                }

                else -> {
                    OwnerKasHarianDataScreen(
                        summary = summary,
                        sessions = displayedSessions,
                        panelTitle = panelTitle,
                        sortLabel = "Urut: ${sortOrder.label}",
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
                        onSessionClick = { onShowDetail(it.id) },
                        onLoadMore = onLoadNextPage,
                        onRetryLoadMore = { onRetryLoadMore(uiState.page + 1) },
                        onNavSelect = handleNavSelect,
                        autoFocusSearch = autoFocusSearch,
                        listState = listState
                    )
                }
            }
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
        OwnerKasHarianFilterModal(
            state = uiState,
            availableCashiers = availableCashiers,
            selectedCashier = effectiveCashier,
            selectedSort = sortOrder,
            onDismiss = onDismissFilter,
            onApplyFilter = { status, preset, start, end, cashier, sort ->
                selectedCashier = cashier
                sortOrderName = sort.name
                onApplyFilter(status, start, end, preset)
                onDismissFilter()
            }
        )
    }
}

@Composable
internal fun OwnerKasHarianEmptyScreen(
    summary: OwnerCashSessionSummaryUiState,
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
                    placeholder = "Cari nama kasir...",
                    backTestTag = "cash-session-search-back",
                    inputTestTag = "cash-session-search-input",
                    clearTestTag = "cash-session-search-clear"
                )
            } else {
                SecondaryHeader(
                    title = "Kas harian",
                    onBack = onBack,
                    onSearchClick = onOpenSearch,
                    onFilterClick = onOpenFilter,
                    isFiltered = isFiltered,
                    backTestTag = "cash-session-back-btn",
                    searchTestTag = "cash-session-toggle-search",
                    filterTestTag = "cash-session-open-filters",
                    searchContentDescription = "Cari sesi kas",
                    filterContentDescription = "Filter sesi kas",
                    showFilterAction = true
                )
            }
        },
        summaryStats = { isTablet -> KasHarianSummaryHero(summary = summary, isTablet = isTablet) },
        onNavSelect = onNavSelect,
        centerPanelContent = centerPanelContent,
        panelContent = panelContent,
        modifier = modifier.testTag("owner-kas-harian-screen"),
        activeNavDestination = DashboardNavDestination.KEUANGAN
    )
}

@Composable
internal fun OwnerKasHarianDataScreen(
    summary: OwnerCashSessionSummaryUiState,
    sessions: List<CashSession>,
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
    onSessionClick: (CashSession) -> Unit,
    onLoadMore: () -> Unit,
    onRetryLoadMore: () -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    modifier: Modifier = Modifier,
    autoFocusSearch: Boolean = true,
    listState: LazyListState = rememberLazyListState()
) {
    val currentYear = remember { LocalDate.now(KasHarianWibZone).year }

    OwnerHistoryDataLayout(
        items = sessions,
        itemKey = { it.id },
        title = "Kas harian",
        panelTitle = panelTitle,
        sortLabel = sortLabel,
        sortLabelTestTag = "cash-session-sort-label",
        searchPlaceholder = "Cari nama kasir...",
        backTestTag = "cash-session-back-btn",
        searchTestTag = "cash-session-toggle-search",
        filterTestTag = "cash-session-open-filters",
        searchBackTestTag = "cash-session-search-back",
        searchInputTestTag = "cash-session-search-input",
        searchClearTestTag = "cash-session-search-clear",
        searchContentDescription = "Cari sesi kas",
        filterContentDescription = "Filter sesi kas",
        listTestTag = "owner-kas-harian-lazy-list",
        headerCapKey = "cash-session-header-cap",
        topControlsKey = "cash-session-top-controls",
        footerKey = "cash-session-footer",
        loadingText = "Memuat sesi kas lainnya\u2026",
        endText = "Semua sesi kas sudah ditampilkan",
        footerTestTag = "cash-session-list-footer",
        retryTestTag = "cash-session-footer-retry",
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
        heroSummary = { isTablet -> KasHarianSummaryHero(summary = summary, isTablet = isTablet) },
        itemContent = { session ->
            OwnerKasHarianSessionRow(
                session = session,
                currentYear = currentYear,
                onClick = { onSessionClick(session) }
            )
        },
        modifier = modifier.testTag("owner-kas-harian-screen"),
        autoFocusSearch = autoFocusSearch,
        listState = listState,
        activeNavDestination = DashboardNavDestination.KEUANGAN,
        isFiltered = isFiltered
    )
}

@Composable
internal fun KasHarianSummaryHero(
    summary: OwnerCashSessionSummaryUiState,
    modifier: Modifier = Modifier,
    isTablet: Boolean = false
) {
    val totalSessionsText = remember(summary.totalSessions) {
        formatHistoryCountLabel(summary.totalSessions, "sesi")
    }
    val openSessionsText = remember(summary.openCount) {
        formatHistoryCountLabel(summary.openCount.toLong(), "sesi")
    }
    val diffText = remember(summary.totalDifference) {
        formatSignedCashDifference(summary.totalDifference, compact = true)
    }

    OwnerHistoryHeroSummary(
        totalLabel = "Total uang kas",
        totalAmount = summary.totalCash,
        totalTestTag = "cash-session-summary-total-amount",
        metrics = listOf(
            OwnerHistoryHeroMetric("Total sesi", totalSessionsText, "cash-session-summary-count"),
            OwnerHistoryHeroMetric("Masih buka", openSessionsText, "cash-session-summary-open"),
            OwnerHistoryHeroMetric("Selisih kas", diffText, "cash-session-summary-difference")
        ),
        modifier = modifier,
        isTablet = isTablet
    )
}

@Composable
internal fun OwnerKasHarianSessionRow(
    session: CashSession,
    currentYear: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isOpen = session.status.equals("OPEN", ignoreCase = true)
    val cashierName = remember(session.userName, session.userId) {
        resolveSessionCashierLabel(session)
    }
    val shiftWindow = remember(session.sessionNumber, session.terminalCode, session.openedAt, session.closedAt, currentYear, isOpen) {
        val raw = formatCashShiftWindow(session.openedAt, session.closedAt, currentYear)
        val timeText = if (isOpen && raw.startsWith("Mulai ")) raw.replaceFirst("Mulai ", "Dibuka ") else raw
        listOfNotNull(
            session.sessionNumber?.takeIf(String::isNotBlank),
            session.terminalCode?.takeIf(String::isNotBlank),
            timeText,
        ).joinToString(" \u00B7 ")
    }
    val displayCash = session.closingCash ?: session.systemCash ?: session.openingCash
    val displayCashText = remember(displayCash) { formatRupiahWhole(displayCash) }
    val diff = session.difference
    val statusResultLabel = remember(isOpen, diff) {
        when {
            isOpen -> "Masih buka"
            diff == null -> "Sudah tutup"
            diff.compareTo(BigDecimal.ZERO) == 0 -> "Kas cocok"
            diff.signum() < 0 -> "Kurang ${formatRupiahWhole(diff.abs())}"
            else -> "Lebih ${formatRupiahWhole(diff)}"
        }
    }
    val statusResultColor = when {
        isOpen -> OwnerAmberInk
        diff == null -> Brand
        diff.compareTo(BigDecimal.ZERO) == 0 -> Brand
        diff.signum() < 0 -> FieldErrorColor
        else -> OwnerAmberInk
    }
    val dotColor = when {
        isOpen -> OwnerHistoryAmberDotColor
        diff != null && diff.signum() < 0 -> SessionShortageDotColor
        diff != null && diff.signum() > 0 -> OwnerHistoryAmberDotColor
        else -> OwnerHistoryLunasDotColor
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
                contentDescription = "$cashierName, $shiftWindow, $displayCashText, $statusResultLabel"
            }
            .testTag("cash-session-row-${session.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .testTag("cash-session-avatar-${session.id}")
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
                    imageVector = OwnerIcons.Wallet,
                    tint = if (isOpen) OwnerAmberInk else Brand,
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
                    text = cashierName,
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
                    text = displayCashText,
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
                        .testTag("cash-session-system-${session.id}")
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = shiftWindow,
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
                        .testTag("cash-session-subtitle-${session.id}")
                )

                Text(
                    text = statusResultLabel,
                    style = ownerTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = statusResultColor,
                        tabularNumbers = true
                    ),
                    maxLines = 1,
                    modifier = Modifier
                        .cssLineBoxHeight(18.dp)
                        .testTag("cash-session-status-${session.id}")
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

internal fun sampleReferenceOwnerCashSessions(): List<CashSession> = listOf(
    CashSession(
        id = "ses-91a8b20c",
        userId = "u1",
        userName = "Kasir Shift Siang",
        openedAt = "2026-12-02T01:00:00Z",
        closedAt = null,
        openingCash = BigDecimal("500000"),
        closingCash = null,
        systemCash = BigDecimal("3150000"),
        difference = null,
        totalExpenses = BigDecimal("225000"),
        notes = null,
        status = "OPEN"
    ),
    CashSession(
        id = "ses-74c2d11e",
        userId = "u2",
        userName = "Siti Rahma",
        openedAt = "2026-12-01T01:00:00Z",
        closedAt = "2026-12-01T09:15:00Z",
        openingCash = BigDecimal("400000"),
        closingCash = BigDecimal("2425000"),
        systemCash = BigDecimal("2450000"),
        difference = BigDecimal("-25000"),
        totalExpenses = BigDecimal("120000"),
        notes = "Selisih uang kembalian",
        status = "CLOSED"
    ),
    CashSession(
        id = "ses-55e0a81d",
        userId = "u3",
        userName = "Andi Pratama",
        openedAt = "2026-11-30T01:00:00Z",
        closedAt = "2026-11-30T09:00:00Z",
        openingCash = BigDecimal("450000"),
        closingCash = BigDecimal("1890000"),
        systemCash = BigDecimal("1890000"),
        difference = BigDecimal.ZERO,
        totalExpenses = BigDecimal.ZERO,
        notes = null,
        status = "CLOSED"
    )
)

@Preview(
    name = "Owner Kas Harian - Ponsel",
    widthDp = 390,
    heightDp = 844,
    showBackground = true
)
@Composable
internal fun OwnerKasHarianPhonePreview() {
    TbterminalappTheme {
        val sample = sampleReferenceOwnerCashSessions()
        val summary = computeOwnerCashSessionSummary(
            displayedSessions = sample,
            totalLoadedSourceCount = sample.size,
            totalSessionsFromServer = 8L
        )
        OwnerKasHarianDataScreen(
            summary = summary,
            sessions = sample,
            panelTitle = "Hari ini",
            sortLabel = "Urut: Terbaru",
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
            onSessionClick = {},
            onLoadMore = {},
            onRetryLoadMore = {},
            onNavSelect = {}
        )
    }
}

@Preview(
    name = "Owner Kas Harian - Tablet",
    widthDp = 1024,
    heightDp = 768,
    showBackground = true
)
@Composable
internal fun OwnerKasHarianTabletPreview() {
    TbterminalappTheme {
        val sample = sampleReferenceOwnerCashSessions()
        val summary = computeOwnerCashSessionSummary(
            displayedSessions = sample,
            totalLoadedSourceCount = sample.size,
            totalSessionsFromServer = 8L
        )
        OwnerKasHarianDataScreen(
            summary = summary,
            sessions = sample,
            panelTitle = "Hari ini",
            sortLabel = "Urut: Terbaru",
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
            onSessionClick = {},
            onLoadMore = {},
            onRetryLoadMore = {},
            onNavSelect = {}
        )
    }
}
