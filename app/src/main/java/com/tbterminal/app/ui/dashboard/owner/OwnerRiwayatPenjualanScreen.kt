package com.tbterminal.app.ui.dashboard.owner

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.tbterminal.app.data.model.CashTransaction
import com.tbterminal.app.data.remote.UserFacingErrorMapper
import com.tbterminal.app.ui.components.RefreshableContent
import com.tbterminal.app.ui.components.TopFloatingCapsule
import com.tbterminal.app.ui.dashboard.admin.AdminDestination
import com.tbterminal.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import com.tbterminal.app.ui.dashboard.cashier.LocalCashierScreenChrome
import com.tbterminal.app.ui.offline.LocalPendingTransactionUi
import com.tbterminal.app.ui.offline.LocalPendingTransactionsCard
import com.tbterminal.app.ui.salestransactions.AdminTransactionHistoryUiState
import com.tbterminal.app.ui.salestransactions.SalesHistoryError
import com.tbterminal.app.ui.salestransactions.SalesSortOrder
import com.tbterminal.app.ui.theme.Brand
import com.tbterminal.app.ui.theme.FieldErrorColor
import com.tbterminal.app.ui.theme.Muted
import com.tbterminal.app.ui.theme.OwnerAmberInk
import com.tbterminal.app.ui.theme.TbterminalappTheme
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

private val SALES_WIB_ZONE = ZoneId.of("Asia/Jakarta")

@Immutable
internal data class OwnerSalesEmptySpec(
    val title: String,
    val description: String?
)

internal fun ownerSalesEmptySpec(
    hasActiveFilterOrSearch: Boolean
): OwnerSalesEmptySpec = if (hasActiveFilterOrSearch) {
    OwnerSalesEmptySpec(
        title = "Transaksi tidak ditemukan",
        description = "Tidak ada transaksi yang cocok dengan filter atau kata kunci saat ini."
    )
} else {
    OwnerSalesEmptySpec(
        title = "Belum ada transaksi penjualan",
        description = "Transaksi penjualan yang tercatat akan muncul di sini."
    )
}

@Immutable
internal data class OwnerSaleStatusStyle(
    val label: String,
    val textColor: Color,
    val dotColor: Color,
    val iconTint: Color
)

internal fun resolveOwnerSaleStatusStyle(status: String): OwnerSaleStatusStyle {
    return when (status.trim().lowercase(Locale.ROOT)) {
        "lunas", "paid", "success", "completed" -> OwnerSaleStatusStyle(
            label = "Lunas",
            textColor = Brand,
            dotColor = OwnerHistoryLunasDotColor,
            iconTint = Brand
        )
        "dp", "partial", "pending" -> OwnerSaleStatusStyle(
            label = "DP",
            textColor = OwnerAmberInk,
            dotColor = OwnerHistoryAmberDotColor,
            iconTint = Brand
        )
        "hutang", "unpaid", "tempo", "belum lunas" -> OwnerSaleStatusStyle(
            label = "Hutang",
            textColor = OwnerAmberInk,
            dotColor = OwnerHistoryAmberDotColor,
            iconTint = Brand
        )
        "voided", "void", "cancelled", "dibatalkan" -> OwnerSaleStatusStyle(
            label = "Dibatalkan",
            textColor = Muted,
            dotColor = OwnerHistoryVoidedDotColor,
            iconTint = Muted
        )
        "refunded", "refund", "dikembalikan" -> OwnerSaleStatusStyle(
            label = "Dikembalikan",
            textColor = FieldErrorColor,
            dotColor = FieldErrorColor,
            iconTint = Brand
        )
        else -> OwnerSaleStatusStyle(
            label = status.trim().ifEmpty { "Lunas" }.replaceFirstChar { it.uppercase() },
            textColor = Muted,
            dotColor = OwnerHistoryVoidedDotColor,
            iconTint = Brand
        )
    }
}

@Composable
internal fun OwnerRiwayatPenjualanRoute(
    uiState: AdminTransactionHistoryUiState,
    isSearchExpanded: Boolean,
    showFilterPopup: Boolean,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchChanged: (String) -> Unit,
    onOpenFilter: () -> Unit,
    onDismissFilter: () -> Unit,
    onApplyFilter: (String, String, String?, String?, String?, SalesSortOrder) -> Unit,
    onResetAllFilters: () -> Unit,
    onSyncClick: (Long) -> Unit,
    onSyncAllClick: () -> Unit,
    onRefresh: () -> Unit,
    onLoadNextPage: () -> Unit,
    onRetryLoadMore: (Int) -> Unit,
    onReceiptClick: (String) -> Unit,
    onBack: (() -> Unit)?,
    onDashboardClick: () -> Unit,
    onProductsClick: () -> Unit,
    onReceivablesClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onDismissError: () -> Unit,
    autoFocusSearch: Boolean = true,
    topActionContent: (@Composable () -> Unit)? = null,
    onQuotationsClick: (() -> Unit)? = null,
    onApplyFilterWithFlags: ((String, String, String?, String?, String?, SalesSortOrder, List<String>) -> Unit)? = null,
    businessZone: ZoneId = SALES_WIB_ZONE,
) {
    val cashierChrome = LocalCashierScreenChrome.current
    val showBackButton = cashierChrome == null
    val trailingTopBarAction = onQuotationsClick?.let { openQuotations ->
        OwnerTopBarIconAction(
            icon = OwnerIcons.DocumentReport,
            contentDescription = "Daftar Penawaran (RAB)",
            testTag = "cashier-history-quotations",
            onClick = openQuotations,
        )
    }
    val destinationNavigator = LocalAdminDestinationNavigator.current
    val navigateBack: () -> Unit = onBack ?: {
        destinationNavigator?.invoke(AdminDestination.TransactionsHub) ?: onDashboardClick()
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
                navigateBack()
            DashboardNavDestination.KEUANGAN ->
                destinationNavigator?.invoke(AdminDestination.FinanceHub) ?: onReceivablesClick()
            DashboardNavDestination.STOK ->
                destinationNavigator?.invoke(AdminDestination.StockHub) ?: onProductsClick()
            DashboardNavDestination.MENU ->
                destinationNavigator?.invoke(AdminDestination.MoreHub) ?: onSettingsClick()
        }
    }

    val serverQueryKey = remember(
        uiState.statusFilter,
        uiState.paymentMethodFilter,
        uiState.selectedPreset,
        uiState.startDate,
        uiState.endDate,
        uiState.sortOrder,
        uiState.selectedFlags,
    ) {
        listOf(
            uiState.statusFilter,
            uiState.paymentMethodFilter,
            uiState.selectedPreset,
            uiState.startDate,
            uiState.endDate,
            uiState.sortOrder,
            uiState.selectedFlags,
        )
    }
    var accumulatedTransactions by remember {
        mutableStateOf(
            if (!uiState.isLoading && uiState.error == null && uiState.page <= 1) {
                uiState.transactions
            } else {
                emptyList()
            }
        )
    }
    var lastLoadedPage by remember {
        mutableIntStateOf(
            if (!uiState.isLoading && uiState.error == null && uiState.page <= 1) 1 else 0
        )
    }
    var lastQueryKey by remember { mutableStateOf(serverQueryKey) }
    var lastSearchQuery by remember { mutableStateOf(uiState.query) }
    var pendingLoadMorePage by remember { mutableIntStateOf(0) }

    LaunchedEffect(
        uiState.transactions,
        uiState.page,
        uiState.isLoading,
        uiState.error,
        uiState.query,
        serverQueryKey
    ) {
        if (serverQueryKey != lastQueryKey) {
            accumulatedTransactions = emptyList()
            lastLoadedPage = 0
            pendingLoadMorePage = 0
            lastQueryKey = serverQueryKey
        }
        if (uiState.query != lastSearchQuery && uiState.isLoading) {
            accumulatedTransactions = emptyList()
            lastLoadedPage = 0
            pendingLoadMorePage = 0
            lastSearchQuery = uiState.query
        }
        if (!uiState.isLoading && uiState.error == null) {
            lastSearchQuery = uiState.query
            pendingLoadMorePage = 0
            if (uiState.page <= 1) {
                accumulatedTransactions = uiState.transactions
                lastLoadedPage = 1
            } else if (uiState.page > lastLoadedPage) {
                accumulatedTransactions = (accumulatedTransactions + uiState.transactions).distinctBy { it.id }
                lastLoadedPage = uiState.page
            } else if (uiState.page == lastLoadedPage) {
                val updatedById = uiState.transactions.associateBy { it.id }
                accumulatedTransactions = accumulatedTransactions.map { existing ->
                    updatedById[existing.id] ?: existing
                }
            }
        }
    }

    val todayStr = remember(businessZone) { LocalDate.now(businessZone).toString() }
    val isNonDefaultDate = (uiState.selectedPreset != "Hari ini" && uiState.selectedPreset != "Semua") ||
        (uiState.selectedPreset != "Semua" && ((uiState.startDate != null && uiState.startDate != todayStr) || (uiState.endDate != null && uiState.endDate != todayStr)))
    val hasActiveFilterOrSearch = uiState.query.isNotBlank() ||
        uiState.statusFilter != "Semua" ||
        uiState.paymentMethodFilter != "Semua" ||
        uiState.selectedFlags.isNotEmpty() ||
        isNonDefaultDate

    val emptySpec = remember(hasActiveFilterOrSearch) {
        ownerSalesEmptySpec(hasActiveFilterOrSearch = hasActiveFilterOrSearch)
    }
    val summary = remember(accumulatedTransactions, uiState.total) {
        computeOwnerSalesSummary(
            displayedTransactions = accumulatedTransactions,
            totalTransactionsFromServer = uiState.total
        )
    }
    val sortLabel = remember(uiState.sortOrder) {
        salesSortOrderShortLabel(uiState.sortOrder)
    }

    val hasMorePages = uiState.page < uiState.totalPages
    val isLoadingNextPage = uiState.isLoading && (pendingLoadMorePage > lastLoadedPage || uiState.page > lastLoadedPage)
    val isLoadMoreError = uiState.error != null &&
        accumulatedTransactions.isNotEmpty() &&
        !uiState.isLoading &&
        (pendingLoadMorePage > lastLoadedPage || uiState.page > lastLoadedPage)
    val footerStatus = when {
        accumulatedTransactions.isEmpty() -> PelangganFooterStatus.NONE
        isLoadingNextPage -> PelangganFooterStatus.LOADING
        isLoadMoreError -> PelangganFooterStatus.ERROR
        !hasMorePages -> PelangganFooterStatus.END_OF_LIST
        else -> PelangganFooterStatus.NONE
    }

    val isInitialLoading = uiState.isLoading && accumulatedTransactions.isEmpty()
    val isInitialError = uiState.error != null && accumulatedTransactions.isEmpty() && !uiState.isLoading
    val showEmptyState = !isInitialLoading && !isInitialError && accumulatedTransactions.isEmpty()

    Box(modifier = Modifier.fillMaxSize()) {
        RefreshableContent(
            isRefreshing = uiState.isLoading && !isLoadingNextPage && accumulatedTransactions.isNotEmpty(),
            onRefresh = {
                pendingLoadMorePage = 0
                onRefresh()
            },
            modifier = Modifier.fillMaxSize()
        ) {
            if (isInitialLoading || isInitialError || showEmptyState) {
                OwnerRiwayatPenjualanScreen(
                    summary = summary,
                    sortLabel = sortLabel,
                    isSearchExpanded = isSearchExpanded,
                    searchQuery = uiState.query,
                    isLoading = isInitialLoading,
                    errorMessage = if (isInitialError) uiState.error else null,
                    transactions = emptyList(),
                    emptyTitle = emptySpec.title,
                    emptyDescription = emptySpec.description,
                    onBack = navigateBack,
                    onOpenSearch = onOpenSearch,
                    onCloseSearch = onCloseSearch,
                    onSearchChanged = onSearchChanged,
                    onOpenFilter = onOpenFilter,
                    onNavSelect = ::handleNavSelect,
                    onRetry = onRefresh,
                    offlineDataLabel = uiState.offlineDataLabel,
                    autoFocusSearch = autoFocusSearch,
                    isFiltered = hasActiveFilterOrSearch,
                    topActionContent = topActionContent,
                    showBackButton = showBackButton,
                    trailingTopBarAction = trailingTopBarAction,
                )
            } else {
                OwnerRiwayatPenjualanDataScreen(
                    summary = summary,
                    transactions = accumulatedTransactions,
                    sortLabel = sortLabel,
                    footerStatus = footerStatus,
                    hasMorePages = hasMorePages,
                    isSearchExpanded = isSearchExpanded,
                    searchQuery = uiState.query,
                    offlineDataLabel = uiState.offlineDataLabel,
                    localPendingTransactions = uiState.localPendingTransactions,
                    localSyncMessage = uiState.localSyncMessage,
                    bulkSyncProgressMessage = uiState.bulkSyncProgressMessage,
                    isBulkSyncing = uiState.isBulkSyncing,
                    onBack = navigateBack,
                    onOpenSearch = onOpenSearch,
                    onCloseSearch = onCloseSearch,
                    onSearchChanged = onSearchChanged,
                    onOpenFilter = onOpenFilter,
                    onSyncClick = onSyncClick,
                    onSyncAllClick = onSyncAllClick,
                    onTransactionClick = onReceiptClick,
                    onLoadMore = {
                        pendingLoadMorePage = (lastLoadedPage + 1).coerceAtLeast(2)
                        onLoadNextPage()
                    },
                    onRetryLoadMore = {
                        val retryPage = maxOf(pendingLoadMorePage, uiState.page, lastLoadedPage + 1).coerceAtLeast(2)
                        pendingLoadMorePage = retryPage
                        onRetryLoadMore(retryPage)
                    },
                    onNavSelect = ::handleNavSelect,
                    autoFocusSearch = autoFocusSearch,
                    isFiltered = hasActiveFilterOrSearch,
                    topActionContent = topActionContent,
                    showBackButton = showBackButton,
                    trailingTopBarAction = trailingTopBarAction,
                )
            }
        }

        if (accumulatedTransactions.isNotEmpty() && !isLoadMoreError) {
            val isSalesRetryable = UserFacingErrorMapper.isNetworkOrServerMessage(uiState.error)
            TopFloatingCapsule(
                message = null,
                error = uiState.error,
                actionLabel = if (isSalesRetryable) "Coba lagi" else null,
                onAction = if (isSalesRetryable) onRefresh else null,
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
        OwnerSalesFilterModal(
            state = uiState,
            onDismiss = onDismissFilter,
            onApplyFilter = { status, payment, start, end, preset, sortOrder ->
                onApplyFilter(status, payment, start, end, preset, sortOrder)
                onDismissFilter()
            },
            onApplyFilterWithFlags = onApplyFilterWithFlags?.let { handler ->
                { status, payment, start, end, preset, sortOrder, flags ->
                    handler(status, payment, start, end, preset, sortOrder, flags)
                    onDismissFilter()
                }
            },
            businessZone = businessZone,
        )
    }
}

@Composable
internal fun OwnerRiwayatPenjualanScreen(
    summary: OwnerSalesSummaryUiState,
    sortLabel: String,
    isSearchExpanded: Boolean,
    searchQuery: String,
    isLoading: Boolean,
    errorMessage: String?,
    transactions: List<CashTransaction>,
    emptyTitle: String,
    emptyDescription: String?,
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchChanged: (String) -> Unit,
    onOpenFilter: () -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    modifier: Modifier = Modifier,
    autoFocusSearch: Boolean = true,
    onRetry: () -> Unit = {},
    dataContent: @Composable (isTablet: Boolean) -> Unit = {},
    offlineDataLabel: String? = null,
    isFiltered: Boolean = false,
    topActionContent: (@Composable () -> Unit)? = null,
    showBackButton: Boolean = true,
    trailingTopBarAction: OwnerTopBarIconAction? = null,
) {
    OwnerHistoryResponsiveLayout(
        title = "Riwayat Penjualan",
        panelTitle = "Daftar transaksi",
        sortLabel = sortLabel,
        sortLabelTestTag = "sales-history-sort-label",
        searchPlaceholder = "Cari struk, pelanggan, atau kasir...",
        backTestTag = "sales-history-back-btn",
        searchTestTag = "sales-history-toggle-search",
        filterTestTag = "sales-history-open-filters",
        searchBackTestTag = "sales-history-search-back",
        searchInputTestTag = "sales-history-search",
        searchClearTestTag = "sales-history-search-clear",
        searchContentDescription = "Cari transaksi",
        filterContentDescription = "Filter transaksi",
        isSearchExpanded = isSearchExpanded,
        searchQuery = searchQuery,
        isLoading = isLoading,
        errorMessage = errorMessage,
        isEmpty = transactions.isEmpty(),
        emptyTitle = emptyTitle,
        emptyDescription = emptyDescription,
        onBack = onBack,
        onOpenSearch = onOpenSearch,
        onCloseSearch = onCloseSearch,
        onSearchChanged = onSearchChanged,
        onOpenFilter = onOpenFilter,
        onNavSelect = onNavSelect,
        heroSummary = { isTablet -> SalesSummary(summary = summary, isTablet = isTablet) },
        loadingContent = { isTablet -> OwnerHistoryLoadingSkeleton(compact = !isTablet) },
        errorContent = { message -> SalesHistoryError(message = message, onRetry = onRetry) },
        dataContent = dataContent,
        modifier = modifier,
        autoFocusSearch = autoFocusSearch,
        offlineDataLabel = offlineDataLabel,
        isFiltered = isFiltered,
        topActionContent = topActionContent,
        showBackButton = showBackButton,
        trailingTopBarAction = trailingTopBarAction,
    )
}

@Composable
internal fun OwnerRiwayatPenjualanDataScreen(
    summary: OwnerSalesSummaryUiState,
    transactions: List<CashTransaction>,
    sortLabel: String,
    footerStatus: PelangganFooterStatus,
    hasMorePages: Boolean,
    isSearchExpanded: Boolean,
    searchQuery: String,
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchChanged: (String) -> Unit,
    onOpenFilter: () -> Unit,
    onTransactionClick: (String) -> Unit,
    onLoadMore: () -> Unit,
    onRetryLoadMore: () -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    modifier: Modifier = Modifier,
    offlineDataLabel: String? = null,
    localPendingTransactions: List<LocalPendingTransactionUi> = emptyList(),
    localSyncMessage: String? = null,
    bulkSyncProgressMessage: String? = null,
    isBulkSyncing: Boolean = false,
    onSyncClick: (Long) -> Unit = {},
    onSyncAllClick: () -> Unit = {},
    autoFocusSearch: Boolean = true,
    listState: LazyListState = rememberLazyListState(),
    isFiltered: Boolean = false,
    topActionContent: (@Composable () -> Unit)? = null,
    showBackButton: Boolean = true,
    trailingTopBarAction: OwnerTopBarIconAction? = null,
) {
    val showPendingCard = localPendingTransactions.isNotEmpty() ||
        !localSyncMessage.isNullOrBlank() ||
        !bulkSyncProgressMessage.isNullOrBlank() ||
        isBulkSyncing

    OwnerHistoryDataLayout(
        items = transactions,
        itemKey = { it.id },
        title = "Riwayat Penjualan",
        panelTitle = "Daftar transaksi",
        sortLabel = sortLabel,
        sortLabelTestTag = "sales-history-sort-label",
        searchPlaceholder = "Cari struk, pelanggan, atau kasir...",
        backTestTag = "sales-history-back-btn",
        searchTestTag = "sales-history-toggle-search",
        filterTestTag = "sales-history-open-filters",
        searchBackTestTag = "sales-history-search-back",
        searchInputTestTag = "sales-history-search",
        searchClearTestTag = "sales-history-search-clear",
        searchContentDescription = "Cari transaksi",
        filterContentDescription = "Filter transaksi",
        listTestTag = "owner-sales-lazy-list",
        headerCapKey = "sales-header-cap",
        topControlsKey = "sales-top-controls",
        footerKey = "sales-footer",
        loadingText = "Memuat transaksi lainnya\u2026",
        endText = "Semua transaksi sudah ditampilkan",
        footerTestTag = "sales-list-footer",
        retryTestTag = "sales-footer-retry",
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
        heroSummary = { isTablet -> SalesSummary(summary = summary, isTablet = isTablet) },
        itemContent = { transaction ->
            SalesRow(
                transaction = transaction,
                onClick = { onTransactionClick(transaction.id) }
            )
        },
        modifier = modifier,
        autoFocusSearch = autoFocusSearch,
        listState = listState,
        offlineDataLabel = offlineDataLabel,
        isFiltered = isFiltered,
        topActionContent = topActionContent,
        showBackButton = showBackButton,
        trailingTopBarAction = trailingTopBarAction,
        topNoticeContent = if (showPendingCard) {
            {
                LocalPendingTransactionsCard(
                    transactions = localPendingTransactions,
                    message = localSyncMessage,
                    bulkProgressMessage = bulkSyncProgressMessage,
                    isBulkSyncing = isBulkSyncing,
                    onSyncClick = onSyncClick,
                    onSyncAllClick = onSyncAllClick
                )
            }
        } else {
            null
        }
    )
}

@Composable
internal fun SalesRow(
    transaction: CashTransaction,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val customerTitle = transaction.customerName?.trim()?.takeIf { it.isNotEmpty() } ?: "Pelanggan Umum"
    val baseReceiptLabel = transaction.receiptId.trim().takeIf { it.isNotEmpty() }
        ?: transaction.id.trim().takeIf { it.isNotEmpty() }
        ?: "Tanpa no. struk"
    val flagSummary = transaction.flags
        .map { ownerTransactionFlagLabel(it) }
        .distinct()
        .joinToString(", ")
    val receiptLabel = if (flagSummary.isNotEmpty()) {
        "$baseReceiptLabel · $flagSummary"
    } else {
        baseReceiptLabel
    }
    val statusStyle = resolveOwnerSaleStatusStyle(transaction.status)
    val totalLabel = formatRupiahWhole(transaction.total)
    val dateLabel = formatSalesShortDateTime(transaction.createdAt)

    OwnerHistoryTransactionRow(
        title = customerTitle,
        codeLabel = receiptLabel,
        statusLabel = statusStyle.label,
        statusTextColor = statusStyle.textColor,
        statusDotColor = statusStyle.dotColor,
        icon = OwnerIcons.Receipt,
        iconTint = statusStyle.iconTint,
        iconSize = 20.dp,
        totalLabel = totalLabel,
        dateLabel = dateLabel,
        rowTestTag = "sales-row-${transaction.id}",
        onClick = onClick,
        modifier = modifier
    )
}

internal fun ownerTransactionFlagLabel(flag: String): String = when (flag.trim().uppercase(Locale.ROOT)) {
    "CREDIT_LIMIT_EXCEEDED_OFFLINE" -> "Limit Kredit"
    "CUSTOMER_INACTIVE_OFFLINE" -> "Pelanggan Nonaktif"
    "PRODUCT_INACTIVE_OFFLINE" -> "Produk Nonaktif"
    "CLIENT_VALUES_ACCEPTED_BY_OWNER" -> "Nilai Kasir"
    "OCCURRED_AT_ADJUSTED_BY_OWNER" -> "Waktu Disesuaikan"
    else -> flag
}

internal fun formatSalesShortDateTime(
    raw: String,
    currentYear: Int = LocalDate.now(SALES_WIB_ZONE).year
): String = formatHistoryShortDateTime(raw = raw, currentYear = currentYear)

internal fun sampleReferenceSalesTransactions(): List<CashTransaction> = listOf(
    CashTransaction(
        id = "t1",
        receiptId = "TRX-20261123-001",
        sessionId = "s1",
        customerId = "c1",
        customerName = "Pak Hendra",
        cashierName = "Dian",
        paymentMethods = listOf("tunai"),
        type = "SALE",
        status = "Lunas",
        total = BigDecimal("380000"),
        paidAmount = BigDecimal("380000"),
        remainingAmount = BigDecimal.ZERO,
        createdAt = "2026-11-23T11:32:00Z"
    ),
    CashTransaction(
        id = "t2",
        receiptId = "TRX-20261122-003",
        sessionId = "s1",
        customerId = "c2",
        customerName = "CV Karya Mandiri",
        cashierName = "Dian",
        paymentMethods = listOf("dp"),
        type = "SALE",
        status = "DP",
        total = BigDecimal("2600000"),
        paidAmount = BigDecimal("1000000"),
        remainingAmount = BigDecimal("1600000"),
        createdAt = "2026-11-22T09:41:00Z"
    ),
    CashTransaction(
        id = "t3",
        receiptId = "TRX-20261122-002",
        sessionId = "s1",
        customerId = null,
        customerName = null,
        cashierName = "Dian",
        paymentMethods = listOf("qris"),
        type = "SALE",
        status = "Lunas",
        total = BigDecimal("1250000"),
        paidAmount = BigDecimal("1250000"),
        remainingAmount = BigDecimal.ZERO,
        createdAt = "2026-11-22T07:05:00Z"
    ),
    CashTransaction(
        id = "t4",
        receiptId = "TRX-20261121-001",
        sessionId = "s1",
        customerId = "c4",
        customerName = "Toko Jaya Abadi",
        cashierName = "Rina",
        paymentMethods = listOf("hutang"),
        type = "SALE",
        status = "Hutang",
        total = BigDecimal("4200000"),
        paidAmount = BigDecimal.ZERO,
        remainingAmount = BigDecimal("4200000"),
        createdAt = "2026-11-21T02:48:00Z"
    ),
    CashTransaction(
        id = "t5",
        receiptId = "TRX-20261120-002",
        sessionId = "s1",
        customerId = "c5",
        customerName = "Pelanggan Contoh",
        cashierName = "Dian",
        paymentMethods = listOf("transfer"),
        type = "SALE",
        status = "Lunas",
        total = BigDecimal("1850000"),
        paidAmount = BigDecimal("1850000"),
        remainingAmount = BigDecimal.ZERO,
        createdAt = "2026-11-20T09:20:00Z"
    ),
    CashTransaction(
        id = "t6",
        receiptId = "TRX-20261119-001",
        sessionId = "s1",
        customerId = null,
        customerName = null,
        cashierName = "Rina",
        paymentMethods = listOf("tunai"),
        type = "SALE",
        status = "Voided",
        total = BigDecimal("540000"),
        paidAmount = BigDecimal.ZERO,
        remainingAmount = BigDecimal.ZERO,
        createdAt = "2026-11-19T03:12:00Z"
    )
)

@Preview(
    name = "Owner Riwayat Penjualan - Hasil Kosong Ponsel (390x844)",
    widthDp = 390,
    heightDp = 844,
    showBackground = true
)
@Composable
internal fun OwnerRiwayatPenjualanEmptyPhonePreview() {
    TbterminalappTheme {
        val spec = ownerSalesEmptySpec(hasActiveFilterOrSearch = true)
        OwnerRiwayatPenjualanScreen(
            summary = OwnerSalesSummaryUiState(),
            sortLabel = "Urut: Terbaru",
            isSearchExpanded = false,
            searchQuery = "",
            isLoading = false,
            errorMessage = null,
            transactions = emptyList(),
            emptyTitle = spec.title,
            emptyDescription = spec.description,
            onBack = {},
            onOpenSearch = {},
            onCloseSearch = {},
            onSearchChanged = {},
            onOpenFilter = {},
            onNavSelect = {},
            autoFocusSearch = false
        )
    }
}

@Preview(
    name = "Owner Riwayat Penjualan - Hasil Kosong Tablet (1024x768)",
    widthDp = 1024,
    heightDp = 768,
    showBackground = true
)
@Composable
internal fun OwnerRiwayatPenjualanEmptyTabletPreview() {
    TbterminalappTheme {
        val spec = ownerSalesEmptySpec(hasActiveFilterOrSearch = true)
        OwnerRiwayatPenjualanScreen(
            summary = OwnerSalesSummaryUiState(),
            sortLabel = "Urut: Terbaru",
            isSearchExpanded = false,
            searchQuery = "",
            isLoading = false,
            errorMessage = null,
            transactions = emptyList(),
            emptyTitle = spec.title,
            emptyDescription = spec.description,
            onBack = {},
            onOpenSearch = {},
            onCloseSearch = {},
            onSearchChanged = {},
            onOpenFilter = {},
            onNavSelect = {},
            autoFocusSearch = false
        )
    }
}

@Preview(
    name = "Owner Riwayat Penjualan - Data Ponsel (390x880)",
    widthDp = 390,
    heightDp = 880,
    showBackground = true
)
@Composable
internal fun OwnerRiwayatPenjualanDataPhonePreview() {
    TbterminalappTheme {
        val sample = sampleReferenceSalesTransactions()
        val summary = computeOwnerSalesSummary(
            displayedTransactions = sample,
            totalTransactionsFromServer = sample.size.toLong()
        )
        OwnerRiwayatPenjualanDataScreen(
            summary = summary,
            transactions = sample,
            sortLabel = "Urut: Terbaru",
            footerStatus = PelangganFooterStatus.END_OF_LIST,
            hasMorePages = false,
            isSearchExpanded = false,
            searchQuery = "",
            onBack = {},
            onOpenSearch = {},
            onCloseSearch = {},
            onSearchChanged = {},
            onOpenFilter = {},
            onTransactionClick = {},
            onLoadMore = {},
            onRetryLoadMore = {},
            onNavSelect = {},
            autoFocusSearch = false
        )
    }
}

@Preview(
    name = "Owner Riwayat Penjualan - Data Tablet (1024x768)",
    widthDp = 1024,
    heightDp = 768,
    showBackground = true
)
@Composable
internal fun OwnerRiwayatPenjualanDataTabletPreview() {
    TbterminalappTheme {
        val sample = sampleReferenceSalesTransactions()
        val summary = computeOwnerSalesSummary(
            displayedTransactions = sample,
            totalTransactionsFromServer = sample.size.toLong()
        )
        OwnerRiwayatPenjualanDataScreen(
            summary = summary,
            transactions = sample,
            sortLabel = "Urut: Terbaru",
            footerStatus = PelangganFooterStatus.END_OF_LIST,
            hasMorePages = false,
            isSearchExpanded = false,
            searchQuery = "",
            onBack = {},
            onOpenSearch = {},
            onCloseSearch = {},
            onSearchChanged = {},
            onOpenFilter = {},
            onTransactionClick = {},
            onLoadMore = {},
            onRetryLoadMore = {},
            onNavSelect = {},
            autoFocusSearch = false
        )
    }
}
