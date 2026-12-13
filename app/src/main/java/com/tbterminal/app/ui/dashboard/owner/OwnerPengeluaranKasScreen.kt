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
import com.tbterminal.app.data.model.CashExpense
import com.tbterminal.app.ui.cashexpenses.CashExpenseHistoryUiState
import com.tbterminal.app.ui.components.RefreshableContent
import com.tbterminal.app.ui.components.TopFloatingCapsule
import com.tbterminal.app.ui.dashboard.LocalBackofficePageNavigation
import com.tbterminal.app.ui.dashboard.admin.AdminDestination
import com.tbterminal.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import com.tbterminal.app.ui.theme.Brand
import com.tbterminal.app.ui.theme.ChipBg
import com.tbterminal.app.ui.theme.Ink
import com.tbterminal.app.ui.theme.Muted
import com.tbterminal.app.ui.theme.OwnerBorder
import com.tbterminal.app.ui.theme.OwnerQuickActionSurface
import com.tbterminal.app.ui.theme.OwnerTextMuted
import com.tbterminal.app.ui.theme.TbterminalappTheme
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val ExpenseWibZone = ZoneId.of("Asia/Jakarta")

@Immutable
internal data class OwnerCashExpenseSummaryUiState(
    val totalAmount: BigDecimal = BigDecimal.ZERO,
    val totalNotes: Long = 0L,
    val averageAmount: BigDecimal = BigDecimal.ZERO,
    val sessionCount: Int = 0
)

@Immutable
internal data class OwnerCashExpenseEmptySpec(
    val title: String,
    val description: String,
    val icon: ImageVector,
    val actionLabel: String
)

internal fun computeOwnerCashExpenseSummary(
    displayedExpenses: List<CashExpense>,
    totalLoadedSourceCount: Int,
    totalExpensesFromServer: Long
): OwnerCashExpenseSummaryUiState {
    val totalAmount = displayedExpenses.fold(BigDecimal.ZERO) { acc, item ->
        acc.add(item.amount.coerceAtLeast(BigDecimal.ZERO))
    }
    val averageAmount = if (displayedExpenses.isEmpty()) {
        BigDecimal.ZERO
    } else {
        totalAmount.divide(BigDecimal.valueOf(displayedExpenses.size.toLong()), 0, RoundingMode.HALF_UP)
    }
    val sessionCount = displayedExpenses
        .map { it.sessionId.trim() }
        .filter { it.isNotEmpty() }
        .distinct()
        .size

    val totalCount = when {
        displayedExpenses.isEmpty() -> 0L
        displayedExpenses.size < totalLoadedSourceCount -> displayedExpenses.size.toLong()
        else -> maxOf(totalExpensesFromServer, displayedExpenses.size.toLong())
    }

    return OwnerCashExpenseSummaryUiState(
        totalAmount = totalAmount,
        totalNotes = totalCount,
        averageAmount = averageAmount,
        sessionCount = sessionCount
    )
}

internal fun ownerCashExpensePanelTitle(
    selectedPreset: String?,
    startDate: String?,
    endDate: String?,
    selectedCashier: String
): String {
    val normalized = normalizeExpensePreset(selectedPreset, startDate, endDate)
    val periodLabel = when (normalized) {
        "Semua" -> "Semua pengeluaran"
        "Hari ini" -> "Hari ini"
        "Minggu ini" -> "Minggu ini"
        "Bulan ini" -> "Bulan ini"
        else -> {
            val startText = startDate?.let(::formatExpenseShortDate)
            val endText = endDate?.let(::formatExpenseShortDate)
            when {
                startText != null && endText != null && startText == endText -> startText
                startText != null && endText != null -> "$startText \u2013 $endText"
                else -> "Kustom"
            }
        }
    }
    return if (selectedCashier != ALL_EXPENSE_CASHIERS) {
        "$periodLabel \u00B7 $selectedCashier"
    } else {
        periodLabel
    }
}

private fun formatExpenseShortDate(raw: String): String = runCatching {
    LocalDate.parse(raw.take(10)).format(
        DateTimeFormatter.ofPattern("d MMM yyyy", Locale.forLanguageTag("id-ID"))
    )
}.getOrDefault(raw)

internal fun formatCashExpenseDateTime(
    raw: String,
    currentYear: Int = LocalDate.now(ExpenseWibZone).year
): String = formatHistoryShortDateTime(raw = raw, currentYear = currentYear)

internal fun ownerCashExpenseEmptySpecFor(
    searchQuery: String,
    isFiltered: Boolean,
    isShowingAllPeriod: Boolean
): OwnerCashExpenseEmptySpec {
    val trimmed = searchQuery.trim()
    return when {
        trimmed.isNotEmpty() -> OwnerCashExpenseEmptySpec(
            title = "\"$trimmed\" tidak ditemukan",
            description = "Periksa ejaan deskripsi, nama kasir, atau ID sesi, lalu coba lagi.",
            icon = OwnerIcons.SearchNotFound,
            actionLabel = ""
        )
        isFiltered -> OwnerCashExpenseEmptySpec(
            title = "Pengeluaran tidak ditemukan",
            description = "Tidak ada pengeluaran kas yang cocok dengan filter periode atau kasir saat ini.",
            icon = OwnerIcons.Search,
            actionLabel = "Reset filter"
        )
        !isShowingAllPeriod -> OwnerCashExpenseEmptySpec(
            title = "Belum ada pengeluaran hari ini",
            description = "Tidak ada pengeluaran kas tercatat pada periode yang dipilih.",
            icon = OwnerIcons.Banknote,
            actionLabel = "Lihat semua"
        )
        else -> OwnerCashExpenseEmptySpec(
            title = "Belum ada pengeluaran kas",
            description = "Pengeluaran kas operasional dari shift kasir akan muncul di sini.",
            icon = OwnerIcons.Banknote,
            actionLabel = ""
        )
    }
}

/**
 * Route Owner untuk halaman Pengeluaran Kas dengan desain seragam bersama Daftar Produk,
 * Harga Produk, Kartu Stok, dan Riwayat Owner: hero hijau nominal + 3 metrik, infinite scroll,
 * modal filter periode/kasir/urutan, dan baris daftar tanpa kartu.
 */
@Composable
internal fun OwnerPengeluaranKasRoute(
    uiState: CashExpenseHistoryUiState,
    isSearchExpanded: Boolean,
    showFilterPopup: Boolean,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchChanged: (String) -> Unit,
    onOpenFilter: () -> Unit,
    onDismissFilter: () -> Unit,
    onApplyDateFilter: (preset: String, startDate: String?, endDate: String?) -> Unit,
    onRefresh: () -> Unit,
    onLoadNextPage: () -> Unit,
    onRetryLoadMore: (Int) -> Unit,
    onShowSessionDetail: (String) -> Unit,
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

    var selectedCashier by rememberSaveable { mutableStateOf(ALL_EXPENSE_CASHIERS) }
    var sortOrderName by rememberSaveable { mutableStateOf(CashExpenseSortOrder.NEWEST.name) }
    val sortOrder = remember(sortOrderName) {
        runCatching { CashExpenseSortOrder.valueOf(sortOrderName) }
            .getOrDefault(CashExpenseSortOrder.NEWEST)
    }

    BackHandler(enabled = isSearchExpanded) { onCloseSearch() }
    BackHandler(enabled = !isSearchExpanded) { navigateBack() }

    val availableCashiers = remember(uiState.expenses) {
        val names = uiState.expenses
            .map(::resolveExpenseCashierLabel)
            .distinct()
            .sorted()
        listOf(ALL_EXPENSE_CASHIERS) + names
    }
    val effectiveCashier = if (selectedCashier in availableCashiers) selectedCashier else ALL_EXPENSE_CASHIERS

    val todayStr = remember { LocalDate.now(ExpenseWibZone).toString() }
    val normalizedPreset = remember(uiState.selectedPreset, uiState.startDate, uiState.endDate) {
        normalizeExpensePreset(uiState.selectedPreset, uiState.startDate, uiState.endDate)
    }
    val isNonDefaultDate = normalizedPreset != "Hari ini" ||
        (uiState.startDate != null && uiState.startDate != todayStr) ||
        (uiState.endDate != null && uiState.endDate != todayStr)
    val isFiltered = isNonDefaultDate ||
        effectiveCashier != ALL_EXPENSE_CASHIERS ||
        sortOrder != CashExpenseSortOrder.NEWEST

    val displayedExpenses = remember(
        uiState.expenses,
        uiState.searchQuery,
        effectiveCashier,
        sortOrder
    ) {
        filterAndSortOwnerCashExpenses(
            expenses = uiState.expenses,
            searchQuery = uiState.searchQuery,
            cashierFilter = effectiveCashier,
            sortOrder = sortOrder
        )
    }

    val summary = remember(
        displayedExpenses,
        uiState.expenses.size,
        uiState.totalExpenses
    ) {
        computeOwnerCashExpenseSummary(
            displayedExpenses = displayedExpenses,
            totalLoadedSourceCount = uiState.expenses.size,
            totalExpensesFromServer = uiState.totalExpenses
        )
    }

    val panelTitle = remember(
        uiState.selectedPreset,
        uiState.startDate,
        uiState.endDate,
        effectiveCashier
    ) {
        ownerCashExpensePanelTitle(
            selectedPreset = uiState.selectedPreset,
            startDate = uiState.startDate,
            endDate = uiState.endDate,
            selectedCashier = effectiveCashier
        )
    }

    val hasMorePages = uiState.page < uiState.totalPages
    val footerStatus = when {
        uiState.isLoadingMore -> PelangganFooterStatus.LOADING
        uiState.loadMoreError != null && displayedExpenses.isNotEmpty() -> PelangganFooterStatus.ERROR
        !hasMorePages && displayedExpenses.isNotEmpty() -> PelangganFooterStatus.END_OF_LIST
        else -> PelangganFooterStatus.NONE
    }

    val emptySpec = remember(uiState.searchQuery, isFiltered, normalizedPreset) {
        ownerCashExpenseEmptySpecFor(
            searchQuery = uiState.searchQuery,
            isFiltered = isFiltered,
            isShowingAllPeriod = normalizedPreset == "Semua"
        )
    }

    val isInitialLoading = uiState.isLoading && displayedExpenses.isEmpty()
    val blockingError = if (!isInitialLoading && displayedExpenses.isEmpty()) uiState.errorMessage else null
    val transientError = if (blockingError == null && uiState.loadMoreError == null) uiState.errorMessage else null

    Box(modifier = modifier.fillMaxSize()) {
        RefreshableContent(
            isRefreshing = uiState.isLoading && displayedExpenses.isNotEmpty(),
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize()
        ) {
            when {
                isInitialLoading -> {
                    OwnerPengeluaranKasEmptyScreen(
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
                                modifier = Modifier.testTag("expense-skeleton")
                            )
                        }
                    )
                }

                blockingError != null -> {
                    OwnerPengeluaranKasEmptyScreen(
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
                                message = blockingError,
                                retryTestTag = "expense-error-retry",
                                onRetry = onRefresh
                            )
                        }
                    )
                }

                displayedExpenses.isEmpty() -> {
                    OwnerPengeluaranKasEmptyScreen(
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
                                    selectedCashier = ALL_EXPENSE_CASHIERS
                                    sortOrderName = CashExpenseSortOrder.NEWEST.name
                                    if (emptySpec.actionLabel == "Lihat semua") {
                                        onApplyDateFilter("Semua", null, null)
                                    } else {
                                        onApplyDateFilter("Hari ini", todayStr, todayStr)
                                    }
                                },
                                buttonTestTag = "expense-empty-action",
                                buttonLabel = emptySpec.actionLabel,
                                modifier = if (isTablet) Modifier.widthIn(max = 360.dp) else Modifier
                            )
                        }
                    )
                }

                else -> {
                    OwnerPengeluaranKasDataScreen(
                        summary = summary,
                        expenses = displayedExpenses,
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
                        onExpenseClick = { expense -> onShowSessionDetail(expense.sessionId) },
                        onLoadMore = onLoadNextPage,
                        onRetryLoadMore = { onRetryLoadMore((uiState.page + 1).coerceAtLeast(2)) },
                        onNavSelect = handleNavSelect,
                        listState = listState,
                        autoFocusSearch = autoFocusSearch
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
        OwnerPengeluaranKasFilterModal(
            state = uiState,
            availableCashiers = availableCashiers,
            selectedCashier = effectiveCashier,
            selectedSort = sortOrder,
            onDismiss = onDismissFilter,
            onApplyFilter = { preset, start, end, cashier, sort ->
                selectedCashier = cashier
                sortOrderName = sort.name
                onApplyDateFilter(preset, start, end)
                onDismissFilter()
            }
        )
    }
}

@Composable
internal fun OwnerPengeluaranKasEmptyScreen(
    summary: OwnerCashExpenseSummaryUiState,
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
                    placeholder = "Cari kasir, deskripsi, atau sesi...",
                    backTestTag = "expense-search-back",
                    inputTestTag = "expense-search-input",
                    clearTestTag = "expense-search-clear"
                )
            } else {
                SecondaryHeader(
                    title = "Pengeluaran kas",
                    onBack = onBack,
                    onSearchClick = onOpenSearch,
                    onFilterClick = onOpenFilter,
                    isFiltered = isFiltered,
                    backTestTag = "expense-back-btn",
                    searchTestTag = "expense-toggle-search",
                    filterTestTag = "expense-open-filters",
                    searchContentDescription = "Cari pengeluaran kas",
                    filterContentDescription = "Filter pengeluaran kas",
                    showFilterAction = true
                )
            }
        },
        summaryStats = { isTablet -> PengeluaranKasSummaryHero(summary = summary, isTablet = isTablet) },
        onNavSelect = onNavSelect,
        centerPanelContent = centerPanelContent,
        panelContent = panelContent,
        modifier = modifier.testTag("owner-cash-expenses-screen"),
        activeNavDestination = DashboardNavDestination.KEUANGAN
    )
}

@Composable
internal fun OwnerPengeluaranKasDataScreen(
    summary: OwnerCashExpenseSummaryUiState,
    expenses: List<CashExpense>,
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
    onExpenseClick: (CashExpense) -> Unit,
    onLoadMore: () -> Unit,
    onRetryLoadMore: () -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    modifier: Modifier = Modifier,
    autoFocusSearch: Boolean = true,
    listState: LazyListState = rememberLazyListState()
) {
    OwnerHistoryDataLayout(
        items = expenses,
        itemKey = { it.id },
        title = "Pengeluaran kas",
        panelTitle = panelTitle,
        sortLabel = sortLabel,
        sortLabelTestTag = "expense-sort-label",
        searchPlaceholder = "Cari kasir, deskripsi, atau sesi...",
        backTestTag = "expense-back-btn",
        searchTestTag = "expense-toggle-search",
        filterTestTag = "expense-open-filters",
        searchBackTestTag = "expense-search-back",
        searchInputTestTag = "expense-search-input",
        searchClearTestTag = "expense-search-clear",
        searchContentDescription = "Cari pengeluaran kas",
        filterContentDescription = "Filter pengeluaran kas",
        listTestTag = "owner-cash-expenses-lazy-list",
        headerCapKey = "expense-header-cap",
        topControlsKey = "expense-top-controls",
        footerKey = "expense-footer",
        loadingText = "Memuat pengeluaran lainnya\u2026",
        endText = "Semua pengeluaran sudah ditampilkan",
        footerTestTag = "expense-list-footer",
        retryTestTag = "expense-footer-retry",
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
        heroSummary = { isTablet -> PengeluaranKasSummaryHero(summary = summary, isTablet = isTablet) },
        itemContent = { expense ->
            OwnerPengeluaranKasRow(
                expense = expense,
                onClick = { onExpenseClick(expense) }
            )
        },
        modifier = modifier.testTag("owner-cash-expenses-screen"),
        autoFocusSearch = autoFocusSearch,
        listState = listState,
        activeNavDestination = DashboardNavDestination.KEUANGAN,
        isFiltered = isFiltered
    )
}

@Composable
internal fun PengeluaranKasSummaryHero(
    summary: OwnerCashExpenseSummaryUiState,
    modifier: Modifier = Modifier,
    isTablet: Boolean = false
) {
    val countText = remember(summary.totalNotes) {
        formatHistoryCountLabel(summary.totalNotes, "catatan")
    }
    val averageText = remember(summary.averageAmount) {
        formatSalesColumnCompactRupiah(summary.averageAmount)
    }
    val sessionText = remember(summary.sessionCount) {
        formatHistoryCountLabel(summary.sessionCount.toLong(), "sesi")
    }

    OwnerHistoryHeroSummary(
        totalLabel = "Total pengeluaran",
        totalAmount = summary.totalAmount,
        totalTestTag = "expense-summary-total-amount",
        metrics = listOf(
            OwnerHistoryHeroMetric("Total catatan", countText, "expense-summary-count"),
            OwnerHistoryHeroMetric("Rata-rata", averageText, "expense-summary-average"),
            OwnerHistoryHeroMetric("Sesi kasir", sessionText, "expense-summary-sessions")
        ),
        modifier = modifier,
        isTablet = isTablet
    )
}

@Composable
internal fun OwnerPengeluaranKasRow(
    expense: CashExpense,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val titleText = expense.description.trim().ifEmpty { "Pengeluaran kas" }
    val amountText = remember(expense.amount) { formatRupiahWhole(expense.amount) }
    val cashierText = remember(expense.userName, expense.userId) {
        resolveExpenseCashierLabel(expense)
    }
    val dateText = remember(expense.createdAt) { formatCashExpenseDateTime(expense.createdAt) }
    val subtitleText = remember(expense.expenseNumber, expense.category, cashierText, dateText) {
        buildList {
            expense.expenseNumber?.takeIf(String::isNotBlank)?.let(::add)
            expense.category?.takeIf(String::isNotBlank)?.let(::add)
            add(cashierText)
            if (dateText.isNotBlank()) add(dateText)
        }.joinToString(" \u00B7 ")
    }
    val sessionShort = remember(expense.sessionNumber, expense.sessionId) {
        expense.sessionNumber?.takeIf(String::isNotBlank)
            ?: expense.sessionId.trim().take(8).ifEmpty { "-" }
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
                contentDescription = "$titleText, $amountText, $subtitleText, Sesi $sessionShort"
            }
            .testTag("expense-row-${expense.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(ChipBg)
                .border(1.dp, OwnerBorder, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            OwnerVectorIcon(
                imageVector = OwnerIcons.Banknote,
                tint = Brand,
                size = 22.dp
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = titleText,
                    style = ownerTextStyle(
                        fontSize = 16.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Medium,
                        color = Ink
                    ),
                    maxLines = 2,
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
                        .testTag("expense-amount-${expense.id}")
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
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
                        .testTag("expense-subtitle-${expense.id}")
                )

                Text(
                    text = "Sesi $sessionShort",
                    style = ownerTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Brand,
                        tabularNumbers = true
                    ),
                    maxLines = 1,
                    modifier = Modifier
                        .cssLineBoxHeight(18.dp)
                        .testTag("expense-session-${expense.id}")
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

internal fun sampleReferenceOwnerCashExpenses(): List<CashExpense> = listOf(
    CashExpense(
        id = "exp-1",
        sessionId = "ses-91a8b20c",
        userId = "u1",
        userName = "Kasir Shift Siang",
        amount = BigDecimal("180000"),
        description = "Beli solar truk pengantar pagi",
        createdAt = "2026-12-02T01:30:00Z"
    ),
    CashExpense(
        id = "exp-2",
        sessionId = "ses-91a8b20c",
        userId = "u1",
        userName = "Kasir Shift Siang",
        amount = BigDecimal("45000"),
        description = "Air mineral galon & kopi gudang",
        createdAt = "2026-12-02T03:15:00Z"
    ),
    CashExpense(
        id = "exp-3",
        sessionId = "ses-74c2d11e",
        userId = "u2",
        userName = "Siti Rahma",
        amount = BigDecimal("125000"),
        description = "Tambal ban gerobak & ongkos bongkar semen",
        createdAt = "2026-12-02T05:45:00Z"
    ),
    CashExpense(
        id = "exp-4",
        sessionId = "ses-74c2d11e",
        userId = "u2",
        userName = "Siti Rahma",
        amount = BigDecimal("95000"),
        description = "Beli plastik & lakban packing nota",
        createdAt = "2026-12-02T07:10:00Z"
    )
)

@Preview(
    name = "Owner Pengeluaran Kas - Ponsel",
    widthDp = 390,
    heightDp = 844,
    showBackground = true
)
@Composable
internal fun OwnerPengeluaranKasPhonePreview() {
    TbterminalappTheme {
        val sample = sampleReferenceOwnerCashExpenses()
        val summary = computeOwnerCashExpenseSummary(
            displayedExpenses = sample,
            totalLoadedSourceCount = sample.size,
            totalExpensesFromServer = 12L
        )
        OwnerPengeluaranKasDataScreen(
            summary = summary,
            expenses = sample,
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
            onExpenseClick = {},
            onLoadMore = {},
            onRetryLoadMore = {},
            onNavSelect = {}
        )
    }
}

@Preview(
    name = "Owner Pengeluaran Kas - Tablet",
    widthDp = 1024,
    heightDp = 768,
    showBackground = true
)
@Composable
internal fun OwnerPengeluaranKasTabletPreview() {
    TbterminalappTheme {
        val sample = sampleReferenceOwnerCashExpenses()
        val summary = computeOwnerCashExpenseSummary(
            displayedExpenses = sample,
            totalLoadedSourceCount = sample.size,
            totalExpensesFromServer = 12L
        )
        OwnerPengeluaranKasDataScreen(
            summary = summary,
            expenses = sample,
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
            onExpenseClick = {},
            onLoadMore = {},
            onRetryLoadMore = {},
            onNavSelect = {}
        )
    }
}
