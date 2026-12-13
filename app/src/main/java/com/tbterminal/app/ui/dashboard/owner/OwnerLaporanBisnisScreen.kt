package com.tbterminal.app.ui.dashboard.owner

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.tbterminal.app.data.model.CashTransaction
import com.tbterminal.app.data.remote.CashierSalesSummaryDto
import com.tbterminal.app.data.remote.DailySalesSummaryDto
import com.tbterminal.app.data.remote.DashboardMetricsDto
import com.tbterminal.app.data.remote.PaymentMethodSummaryDto
import com.tbterminal.app.data.remote.SalesReceivableSummaryDto
import com.tbterminal.app.data.remote.SalesReportRangeDto
import com.tbterminal.app.data.remote.SalesReportResponseDto
import com.tbterminal.app.data.remote.SalesReportTotalsDto
import com.tbterminal.app.data.remote.StockLowSummaryDto
import com.tbterminal.app.data.remote.TopProductSalesDto
import com.tbterminal.app.data.remote.TransactionStatusSummaryDto
import com.tbterminal.app.data.repository.ReportCsvType
import com.tbterminal.app.ui.auth.AlertType
import com.tbterminal.app.ui.auth.AppAlert
import com.tbterminal.app.ui.auth.DotsPattern
import com.tbterminal.app.ui.auth.RingsPattern
import com.tbterminal.app.ui.components.RefreshableContent
import com.tbterminal.app.ui.components.offline.OfflineDataTimestampLabel
import com.tbterminal.app.ui.dashboard.LocalBackofficePageNavigation
import com.tbterminal.app.ui.dashboard.admin.AdminDestination
import com.tbterminal.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import com.tbterminal.app.ui.reports.AdminReportsUiState
import com.tbterminal.app.ui.theme.OnBrand
import com.tbterminal.app.ui.theme.OwnerLine
import com.tbterminal.app.ui.theme.OwnerOnGreenMuted
import com.tbterminal.app.ui.theme.OwnerOnGreenStatLabel
import com.tbterminal.app.ui.theme.SurfaceWhite
import com.tbterminal.app.ui.theme.TbterminalappTheme
import java.math.BigDecimal
import java.time.LocalDate

private val OWNER_LAPORAN_TABLET_BREAKPOINT = OWNER_SECONDARY_TABLET_BREAKPOINT

@Suppress("UNUSED_PARAMETER")
@Composable
internal fun OwnerLaporanBisnisScreen(
    uiState: AdminReportsUiState,
    onDateRangeChanged: (LocalDate, LocalDate) -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onSalesReportRetry: () -> Unit,
    onTransactionsRetry: () -> Unit,
    onPreviousTransactionPage: () -> Unit,
    onNextTransactionPage: () -> Unit,
    onExportCsv: (ReportCsvType) -> Unit,
    onDashboardClick: () -> Unit,
    onSalesTransactionsClick: () -> Unit,
    onBackToPrevious: (() -> Unit)? = null,
    onTransactionClick: ((String) -> Unit)? = null,
    onDismissFeedback: () -> Unit = {},
    onLoadCashSessionsReport: () -> Unit = {},
    onLoadStockValuationReport: () -> Unit = {},
    onLoadAgingReports: () -> Unit = {},
    onApplySalesFilter: (String?, String?, String?, String?, String?, String?) -> Unit = { _, _, _, _, _, _ -> },
    onApplyCashSessionFilter: (String?, String?, String?, String?) -> Unit = { _, _, _, _ -> },
    onSelectValuationOutlet: (String?) -> Unit = {},
    onValuationSearchChanged: (String) -> Unit = {},
    onValuationIncludeZeroChanged: (Boolean) -> Unit = {},
    onCashSessionClick: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val destinationNavigator = LocalAdminDestinationNavigator.current
    val pageNavigation = LocalBackofficePageNavigation.current
    val navigateBack: () -> Unit = onBackToPrevious ?: pageNavigation.onBack ?: {
        destinationNavigator?.invoke(AdminDestination.FinanceHub) ?: onDashboardClick()
    }

    var reportMode by rememberSaveable { mutableStateOf(LaporanReportMode.PENJUALAN) }
    var agingKind by rememberSaveable { mutableStateOf(LaporanAgingKind.RECEIVABLES) }
    var selectedTab by rememberSaveable { mutableStateOf(LaporanBisnisTab.RINGKASAN) }
    var showFilterModal by rememberSaveable { mutableStateOf(false) }
    var showAdvancedFilterModal by rememberSaveable { mutableStateOf(false) }
    var showMetricInfoModal by rememberSaveable { mutableStateOf(false) }

    val rangeKey = remember(uiState.startDate, uiState.endDate) {
        uiState.startDate to uiState.endDate
    }
    var accumulatedTransactions by remember {
        mutableStateOf(
            if (!uiState.isTransactionsLoading && uiState.transactionsError == null && uiState.transactionPage <= 1) {
                uiState.transactions
            } else {
                emptyList()
            }
        )
    }
    var lastLoadedPage by remember {
        mutableIntStateOf(
            if (!uiState.isTransactionsLoading && uiState.transactionsError == null && uiState.transactionPage <= 1) 1 else 0
        )
    }
    var lastRangeKey by remember { mutableStateOf(rangeKey) }
    var pendingLoadMorePage by remember { mutableIntStateOf(0) }

    LaunchedEffect(
        uiState.transactions,
        uiState.transactionPage,
        uiState.isTransactionsLoading,
        uiState.transactionsError,
        rangeKey
    ) {
        if (rangeKey != lastRangeKey) {
            accumulatedTransactions = emptyList()
            lastLoadedPage = 0
            pendingLoadMorePage = 0
            lastRangeKey = rangeKey
        }
        if (!uiState.isTransactionsLoading && uiState.transactionsError == null) {
            pendingLoadMorePage = 0
            if (uiState.transactionPage <= 1) {
                accumulatedTransactions = uiState.transactions
                lastLoadedPage = 1
            } else if (uiState.transactionPage > lastLoadedPage) {
                accumulatedTransactions = (accumulatedTransactions + uiState.transactions).distinctBy { it.id }
                lastLoadedPage = uiState.transactionPage
            } else if (uiState.transactionPage == lastLoadedPage) {
                val updatedById = uiState.transactions.associateBy { it.id }
                accumulatedTransactions = accumulatedTransactions.map { existing ->
                    updatedById[existing.id] ?: existing
                }
            }
        }
    }

    val hasMoreTransactionPages = uiState.transactionPage < uiState.transactionTotalPages
    val isLoadingNextTransactionPage = uiState.isTransactionsLoading &&
        (pendingLoadMorePage > lastLoadedPage || uiState.transactionPage > lastLoadedPage)
    val isTransactionLoadMoreError = uiState.transactionsError != null &&
        accumulatedTransactions.isNotEmpty() &&
        !uiState.isTransactionsLoading &&
        (pendingLoadMorePage > lastLoadedPage || uiState.transactionPage > lastLoadedPage)
    val transactionFooterStatus = when {
        accumulatedTransactions.isEmpty() -> PelangganFooterStatus.NONE
        isLoadingNextTransactionPage -> PelangganFooterStatus.LOADING
        isTransactionLoadMoreError -> PelangganFooterStatus.ERROR
        !hasMoreTransactionPages -> PelangganFooterStatus.END_OF_LIST
        else -> PelangganFooterStatus.NONE
    }

    val phoneListState = rememberLazyListState()
    val tabletListState = rememberLazyListState()

    val handleNavSelect: (DashboardNavDestination) -> Unit = { nav ->
        when (nav) {
            DashboardNavDestination.BERANDA ->
                destinationNavigator?.invoke(AdminDestination.Dashboard) ?: onDashboardClick()
            DashboardNavDestination.TRANSAKSI ->
                destinationNavigator?.invoke(AdminDestination.TransactionsHub) ?: onSalesTransactionsClick()
            DashboardNavDestination.KEUANGAN ->
                destinationNavigator?.invoke(AdminDestination.FinanceHub) ?: navigateBack()
            DashboardNavDestination.STOK ->
                destinationNavigator?.invoke(AdminDestination.StockHub) ?: Unit
            DashboardNavDestination.MENU ->
                destinationNavigator?.invoke(AdminDestination.MoreHub) ?: Unit
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(SurfaceWhite)
            .testTag("owner-laporan-bisnis-screen")
    ) {
        val isTablet = maxWidth >= OWNER_LAPORAN_TABLET_BREAKPOINT
        val activeListState = if (isTablet) tabletListState else phoneListState
        var previousTab by remember { mutableStateOf(selectedTab) }

        LaunchedEffect(selectedTab) {
            if (selectedTab != previousTab) {
                previousTab = selectedTab
                activeListState.scrollToItem(0)
            }
        }

        LaunchedEffect(
            activeListState,
            selectedTab,
            accumulatedTransactions.size,
            hasMoreTransactionPages,
            transactionFooterStatus
        ) {
            if (selectedTab != LaporanBisnisTab.TRANSAKSI) return@LaunchedEffect
            snapshotFlow {
                val lastVisible = activeListState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
                val totalItems = activeListState.layoutInfo.totalItemsCount
                lastVisible >= (totalItems - 3).coerceAtLeast(0) && totalItems > 1
            }.collect { nearBottom ->
                if (nearBottom && hasMoreTransactionPages && transactionFooterStatus == PelangganFooterStatus.NONE) {
                    val targetPage = (uiState.transactionPage + 1).coerceAtLeast(lastLoadedPage + 1)
                    if (pendingLoadMorePage < targetPage) {
                        pendingLoadMorePage = targetPage
                        onNextTransactionPage()
                    }
                }
            }
        }

        val periodLabel = remember(uiState.startDate, uiState.endDate) {
            formatLaporanPeriodChipLabel(uiState.startDate, uiState.endDate)
        }

        val hasAnyReportData = uiState.salesReport != null ||
            uiState.dailySales.isNotEmpty() ||
            uiState.dashboardMetrics != null

        RefreshableContent(
            isRefreshing = uiState.isLoading && !isLoadingNextTransactionPage && hasAnyReportData,
            onRefresh = {
                pendingLoadMorePage = 0
                onRefresh()
            },
            modifier = Modifier.fillMaxSize()
        ) {
            OwnerSecondaryLazyDetailScaffold(
                title = "Laporan bisnis",
                listTestTag = "reports-lazy-list",
                topBar = {
                    LaporanTopBar(
                        periodLabel = periodLabel,
                        filterExpanded = showFilterModal,
                        onBack = navigateBack,
                        onOpenFilter = { showFilterModal = true }
                    )
                },
                heroTopContent = {
                    if (reportMode == LaporanReportMode.PENJUALAN) {
                        OwnerLaporanSegmentedTabs(
                            selectedTab = selectedTab,
                            transactionTotal = uiState.transactionTotal,
                            onSelectTab = { selectedTab = it }
                        )
                    }
                },
                pinnedSubHeader = {
                    if (reportMode == LaporanReportMode.PENJUALAN) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, top = 8.dp, end = 16.dp)
                        ) {
                            OwnerLaporanSegmentedTabs(
                                selectedTab = selectedTab,
                                transactionTotal = uiState.transactionTotal,
                                onSelectTab = { selectedTab = it }
                            )
                        }
                    }
                },
                pinnedBottomPaddingCollapsed = 12.dp,
                heroTopPadding = 20.dp,
                summaryContent = { heroIsTablet ->
                    LaporanHeroContent(
                        uiState = uiState,
                        isTablet = heroIsTablet,
                        onOpenMetricInfo = { showMetricInfoModal = true }
                    )
                },
                onNavSelect = handleNavSelect,
                listState = activeListState,
                activeNavDestination = DashboardNavDestination.KEUANGAN
            ) { heroIsTablet ->
                val sidePad = if (heroIsTablet) 0.dp else 21.dp
                val handleRetryLoadMoreTransactions: () -> Unit = {
                    pendingLoadMorePage = (uiState.transactionPage + 1).coerceAtLeast(lastLoadedPage + 1)
                    onTransactionsRetry()
                }

                laporanBodyItems(
                    uiState = uiState,
                    isTablet = heroIsTablet,
                    accumulatedTransactions = accumulatedTransactions,
                    transactionFooterStatus = transactionFooterStatus,
                    reportMode = reportMode,
                    agingKind = agingKind,
                    selectedTab = selectedTab,
                    horizontalPadding = sidePad,
                    onSelectMode = { nextMode ->
                        reportMode = nextMode
                        when (nextMode) {
                            LaporanReportMode.SESI_KAS -> {
                                if (uiState.cashSessionsReport == null && !uiState.isLoadingCashSessions) {
                                    onLoadCashSessionsReport()
                                }
                            }
                            LaporanReportMode.VALUASI_STOK -> {
                                if (uiState.stockValuationReport == null && !uiState.isLoadingStockValuation) {
                                    onLoadStockValuationReport()
                                }
                            }
                            LaporanReportMode.AGING -> {
                                if (uiState.receivablesAging == null && uiState.payablesAging == null && !uiState.isLoadingAging) {
                                    onLoadAgingReports()
                                }
                            }
                            LaporanReportMode.PENJUALAN -> Unit
                        }
                    },
                    onOpenAdvancedFilter = { showAdvancedFilterModal = true },
                    onSelectAgingKind = { agingKind = it },
                    onRetry = onRetry,
                    onSalesReportRetry = onSalesReportRetry,
                    onTransactionsRetry = onTransactionsRetry,
                    onCashSessionsRetry = onLoadCashSessionsReport,
                    onStockValuationRetry = onLoadStockValuationReport,
                    onAgingRetry = onLoadAgingReports,
                    onSelectValuationOutlet = onSelectValuationOutlet,
                    onValuationSearchChanged = onValuationSearchChanged,
                    onValuationIncludeZeroChanged = onValuationIncludeZeroChanged,
                    onRetryLoadMoreTransactions = handleRetryLoadMoreTransactions,
                    onOpenFilter = { showFilterModal = true },
                    onTransactionClick = onTransactionClick,
                    onCashSessionClick = onCashSessionClick,
                )
            }
        }

        val toastMessage = uiState.exportMessage ?: if (hasAnyReportData) uiState.error else null
        AppAlert(
            type = if (uiState.exportMessage != null) AlertType.Success else AlertType.Error,
            title = toastMessage.orEmpty(),
            message = "",
            onDismiss = onDismissFeedback,
            visible = !toastMessage.isNullOrBlank(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 16.dp, start = 20.dp, end = 20.dp)
                .zIndex(99f)
        )

        if (showFilterModal) {
            OwnerLaporanFilterModal(
                startDate = uiState.startDate,
                endDate = uiState.endDate,
                isTablet = isTablet,
                onSelectDateRange = onDateRangeChanged,
                onDismiss = { showFilterModal = false }
            )
        }

        if (showAdvancedFilterModal) {
            OwnerLaporanAdvancedFilterSheet(
                mode = reportMode,
                outlets = uiState.outletOptions,
                cashiers = uiState.cashierOptions,
                terminals = uiState.terminalOptions,
                customers = uiState.customerOptions,
                categories = uiState.categoryOptions,
                products = uiState.productOptions,
                selectedOutletId = if (reportMode == LaporanReportMode.SESI_KAS) uiState.sessionOutletId else uiState.salesOutletId,
                selectedCashierId = if (reportMode == LaporanReportMode.SESI_KAS) uiState.sessionCashierId else uiState.salesCashierId,
                selectedTerminalId = uiState.sessionTerminalId,
                selectedCustomerId = uiState.salesCustomerId,
                selectedCategoryId = uiState.salesCategoryId,
                selectedProductId = uiState.salesProductId,
                selectedPaymentMethod = uiState.salesPaymentMethod,
                selectedSessionStatus = uiState.sessionStatus,
                onApplySalesFilter = onApplySalesFilter,
                onApplyCashSessionFilter = onApplyCashSessionFilter,
                onDismiss = { showAdvancedFilterModal = false },
            )
        }

        if (showMetricInfoModal) {
            OwnerLaporanMetricInfoModal(
                isTablet = isTablet,
                onDismiss = { showMetricInfoModal = false }
            )
        }
    }
}

private fun LazyListScope.laporanBodyItems(
    uiState: AdminReportsUiState,
    isTablet: Boolean,
    accumulatedTransactions: List<CashTransaction>,
    transactionFooterStatus: PelangganFooterStatus,
    reportMode: LaporanReportMode,
    agingKind: LaporanAgingKind,
    selectedTab: LaporanBisnisTab,
    horizontalPadding: Dp,
    onSelectMode: (LaporanReportMode) -> Unit,
    onOpenAdvancedFilter: () -> Unit,
    onSelectAgingKind: (LaporanAgingKind) -> Unit,
    onRetry: () -> Unit,
    onSalesReportRetry: () -> Unit,
    onTransactionsRetry: () -> Unit,
    onCashSessionsRetry: () -> Unit,
    onStockValuationRetry: () -> Unit,
    onAgingRetry: () -> Unit,
    onSelectValuationOutlet: (String?) -> Unit,
    onValuationSearchChanged: (String) -> Unit,
    onValuationIncludeZeroChanged: (Boolean) -> Unit,
    onRetryLoadMoreTransactions: () -> Unit,
    onOpenFilter: () -> Unit,
    onTransactionClick: ((String) -> Unit)?,
    onCashSessionClick: ((String) -> Unit)?,
) {
    if (uiState.isV1Enabled) {
        item(key = "reports-v1-mode-strip") {
            val activeFilterCount = if (reportMode == LaporanReportMode.SESI_KAS) {
                listOfNotNull(uiState.sessionOutletId, uiState.sessionCashierId, uiState.sessionTerminalId, uiState.sessionStatus).size
            } else {
                listOfNotNull(
                    uiState.salesOutletId,
                    uiState.salesCashierId,
                    uiState.salesCustomerId,
                    uiState.salesProductId,
                    uiState.salesCategoryId,
                    uiState.salesPaymentMethod,
                ).size
            }
            Column(modifier = Modifier.padding(horizontal = horizontalPadding)) {
                OwnerLaporanModeStrip(
                    selectedMode = reportMode,
                    activeFilterCount = activeFilterCount,
                    onSelectMode = onSelectMode,
                    onOpenAdvancedFilter = onOpenAdvancedFilter,
                )
                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }

    when (reportMode) {
        LaporanReportMode.SESI_KAS -> {
            item(key = "reports-v1-cash-sessions-body") {
                Box(modifier = Modifier.padding(horizontal = horizontalPadding)) {
                    LaporanCashSessionsReportSection(
                        report = uiState.cashSessionsReport,
                        isLoading = uiState.isLoadingCashSessions,
                        error = uiState.cashSessionsError,
                        onRetry = onCashSessionsRetry,
                        onSessionClick = onCashSessionClick,
                    )
                }
            }
            return
        }
        LaporanReportMode.VALUASI_STOK -> {
            item(key = "reports-v1-stock-valuation-body") {
                Box(modifier = Modifier.padding(horizontal = horizontalPadding)) {
                    LaporanStockValuationSection(
                        report = uiState.stockValuationReport,
                        isLoading = uiState.isLoadingStockValuation,
                        error = uiState.stockValuationError,
                        outlets = uiState.outletOptions,
                        selectedOutletId = uiState.valuationOutletId,
                        searchQuery = uiState.valuationSearch,
                        includeZero = uiState.valuationIncludeZero,
                        onSelectOutlet = onSelectValuationOutlet,
                        onSearchChanged = onValuationSearchChanged,
                        onToggleIncludeZero = onValuationIncludeZeroChanged,
                        onRetry = onStockValuationRetry,
                    )
                }
            }
            return
        }
        LaporanReportMode.AGING -> {
            item(key = "reports-v1-aging-body") {
                val activeAging = if (agingKind == LaporanAgingKind.RECEIVABLES) {
                    uiState.receivablesAging
                } else {
                    uiState.payablesAging
                }
                Box(modifier = Modifier.padding(horizontal = horizontalPadding)) {
                    LaporanAgingSection(
                        kind = agingKind,
                        report = activeAging,
                        isLoading = uiState.isLoadingAging,
                        error = uiState.agingError,
                        onSelectKind = onSelectAgingKind,
                        onRetry = onAgingRetry,
                    )
                }
            }
            return
        }
        LaporanReportMode.PENJUALAN -> Unit
    }

    val hasAnyReportData = uiState.salesReport != null ||
        uiState.dailySales.isNotEmpty() ||
        uiState.dashboardMetrics != null

    when {
        uiState.isLoading && !hasAnyReportData -> {
            item(key = "reports-loading") {
                Box(modifier = Modifier.padding(horizontal = horizontalPadding)) {
                    LaporanLoadingSkeletons()
                }
            }
        }
        uiState.error != null && !hasAnyReportData -> {
            item(key = "reports-error") {
                Box(modifier = Modifier.padding(horizontal = horizontalPadding)) {
                    LaporanErrorCard(message = uiState.error, onRetry = onRetry)
                }
            }
        }
        selectedTab == LaporanBisnisTab.RINGKASAN -> {
            val report = uiState.salesReport
            when {
                uiState.salesReportError != null && report == null -> {
                    item(key = "reports-sales-error") {
                        Column(modifier = Modifier.padding(horizontal = horizontalPadding)) {
                            LaporanErrorCard(
                                message = uiState.salesReportError,
                                onRetry = onSalesReportRetry,
                                retryTag = "reports-sales-retry-btn"
                            )
                            Spacer(modifier = Modifier.height(24.dp))
                        }
                    }
                }
                uiState.isLoadingSalesReport && report == null -> {
                    item(key = "reports-sales-loading") {
                        Column(modifier = Modifier.padding(horizontal = horizontalPadding)) {
                            LaporanLoadingSkeletons()
                            Spacer(modifier = Modifier.height(24.dp))
                        }
                    }
                }
                report != null && report.totals.transactionCount == 0L && uiState.dailySales.isEmpty() -> {
                    item(key = "reports-period-empty") {
                        Box(modifier = Modifier.padding(horizontal = horizontalPadding)) {
                            LaporanEmptyCard(
                                title = "Belum ada transaksi pada periode ini",
                                subtitle = "Tidak ada penjualan tercatat pada ${formatLaporanRangeText(uiState.startDate, uiState.endDate)}. Pilih rentang tanggal lain untuk melihat laporan.",
                                modifier = Modifier.testTag("reports-period-empty"),
                                actionLabel = "Ubah periode",
                                actionTag = "reports-empty-change-period",
                                onAction = onOpenFilter
                            )
                        }
                    }
                }
                else -> {
                    if (report != null) {
                        item(key = "reports-financial-summary") {
                            Column(modifier = Modifier.padding(horizontal = horizontalPadding)) {
                                LaporanPeriodHighlightsSection(
                                    report = report,
                                    startDate = uiState.startDate,
                                    endDate = uiState.endDate,
                                    isTablet = isTablet
                                )
                                Spacer(modifier = Modifier.height(26.dp))
                            }
                        }

                        uiState.v1SalesReport?.let { v1Report ->
                            item(key = "reports-v1-sales-breakdown") {
                                Column(modifier = Modifier.padding(horizontal = horizontalPadding)) {
                                    LaporanSalesV1BreakdownSection(report = v1Report)
                                    Spacer(modifier = Modifier.height(26.dp))
                                }
                            }
                        }

                        item(key = "reports-payment-methods") {
                            Column(modifier = Modifier.padding(horizontal = horizontalPadding)) {
                                LaporanPaymentMethodsSection(paymentMethods = report.paymentMethods)
                                Spacer(modifier = Modifier.height(26.dp))
                            }
                        }
                    }

                    item(key = "reports-daily-sales") {
                        Box(modifier = Modifier.padding(horizontal = horizontalPadding)) {
                            val v1Report = uiState.v1SalesReport
                            if (v1Report != null) {
                                LaporanDailySalesV1Section(
                                    startDate = uiState.startDate,
                                    endDate = uiState.endDate,
                                    daily = v1Report.daily,
                                )
                            } else {
                                LaporanDailySalesSection(
                                    startDate = uiState.startDate,
                                    endDate = uiState.endDate,
                                    dailySales = uiState.dailySales
                                )
                            }
                        }
                    }
                }
            }
        }
        selectedTab == LaporanBisnisTab.PRODUK_KASIR -> {
            val report = uiState.salesReport
            when {
                uiState.salesReportError != null && report == null -> {
                    item(key = "reports-products-error") {
                        Box(modifier = Modifier.padding(horizontal = horizontalPadding)) {
                            LaporanErrorCard(
                                message = uiState.salesReportError,
                                onRetry = onSalesReportRetry,
                                retryTag = "reports-sales-retry-btn"
                            )
                        }
                    }
                }
                uiState.isLoadingSalesReport && report == null -> {
                    item(key = "reports-products-loading") {
                        Box(modifier = Modifier.padding(horizontal = horizontalPadding)) {
                            LaporanLoadingSkeletons()
                        }
                    }
                }
                report == null || (report.topProducts.isEmpty() && report.cashiers.isEmpty()) -> {
                    item(key = "reports-products-cashiers-empty") {
                        Box(modifier = Modifier.padding(horizontal = horizontalPadding)) {
                            LaporanEmptyCard(
                                title = "Belum ada data produk atau kasir",
                                subtitle = "Belum ada produk terjual atau aktivitas kasir pada ${formatLaporanRangeText(uiState.startDate, uiState.endDate)}.",
                                modifier = Modifier.testTag("reports-products-cashiers-empty"),
                                actionLabel = "Ubah periode",
                                actionTag = "reports-products-empty-change-period",
                                onAction = onOpenFilter
                            )
                        }
                    }
                }
                else -> {
                    item(key = "reports-top-products") {
                        Column(modifier = Modifier.padding(horizontal = horizontalPadding)) {
                            LaporanTopProductsSection(products = report.topProducts)
                            Spacer(modifier = Modifier.height(26.dp))
                        }
                    }
                    val v1Categories = uiState.v1SalesReport?.byCategory.orEmpty()
                    if (v1Categories.isNotEmpty()) {
                        item(key = "reports-v1-by-category") {
                            Column(modifier = Modifier.padding(horizontal = horizontalPadding)) {
                                LaporanByCategorySection(categories = v1Categories)
                                Spacer(modifier = Modifier.height(26.dp))
                            }
                        }
                    }
                    item(key = "reports-cashiers") {
                        Box(modifier = Modifier.padding(horizontal = horizontalPadding)) {
                            LaporanCashierPerformanceSection(cashiers = report.cashiers)
                        }
                    }
                }
            }
        }
        else -> {
            when {
                uiState.isTransactionsLoading && accumulatedTransactions.isEmpty() -> {
                    item(key = "reports-tx-loading") {
                        Box(modifier = Modifier.padding(horizontal = horizontalPadding)) {
                            LaporanLoadingSkeletons()
                        }
                    }
                }
                uiState.transactionsError != null && accumulatedTransactions.isEmpty() -> {
                    item(key = "reports-tx-error") {
                        Box(modifier = Modifier.padding(horizontal = horizontalPadding)) {
                            LaporanErrorCard(
                                message = uiState.transactionsError,
                                onRetry = onTransactionsRetry,
                                retryTag = "reports-tx-retry-btn"
                            )
                        }
                    }
                }
                accumulatedTransactions.isEmpty() -> {
                    item(key = "reports-tx-empty") {
                        Box(modifier = Modifier.padding(horizontal = horizontalPadding)) {
                            LaporanEmptyCard(
                                title = "Belum ada transaksi penjualan",
                                subtitle = "Transaksi pada rentang ${formatLaporanRangeText(uiState.startDate, uiState.endDate)} akan muncul di sini.",
                                actionLabel = "Ubah periode",
                                actionTag = "reports-tx-empty-change-period",
                                onAction = onOpenFilter
                            )
                        }
                    }
                }
                else -> {
                    item(key = "reports-tx-header") {
                        Column(modifier = Modifier.padding(horizontal = horizontalPadding)) {
                            LaporanSectionHeader(
                                title = "Daftar transaksi",
                                trailingText = formatLaporanCount(uiState.transactionTotal, "transaksi")
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                        }
                    }

                    itemsIndexed(
                        items = accumulatedTransactions,
                        key = { _, tx -> tx.id }
                    ) { index, transaction ->
                        Column(modifier = Modifier.padding(horizontal = horizontalPadding)) {
                            if (index > 0) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 42.dp)
                                        .height(1.dp)
                                        .background(OwnerLine)
                                )
                            }
                            LaporanSalesTransactionRow(
                                transaction = transaction,
                                onClick = onTransactionClick?.let { click -> { click(transaction.id) } }
                            )
                        }
                    }
                    item(key = "reports-tx-footer") {
                        Box(modifier = Modifier.padding(horizontal = horizontalPadding, vertical = 8.dp)) {
                            ListFooterState(
                                status = transactionFooterStatus,
                                onRetry = onRetryLoadMoreTransactions,
                                loadingText = "Memuat transaksi lainnya\u2026",
                                endText = "Semua transaksi sudah ditampilkan",
                                footerTestTag = "reports-tx-footer",
                                retryTestTag = "reports-tx-footer-retry"
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LaporanTopBar(
    periodLabel: String,
    filterExpanded: Boolean,
    onBack: () -> Unit,
    onOpenFilter: () -> Unit
) {
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .layout { measurable, constraints ->
                val startOutsetPx = 12.dp.roundToPx()
                val expandedWidth = if (constraints.hasBoundedWidth) {
                    constraints.maxWidth + startOutsetPx
                } else {
                    constraints.maxWidth
                }
                val placeable = measurable.measure(
                    Constraints(
                        minWidth = if (constraints.hasFixedWidth) expandedWidth else 0,
                        maxWidth = expandedWidth,
                        minHeight = constraints.minHeight,
                        maxHeight = constraints.maxHeight
                    )
                )
                val layoutWidth = if (constraints.hasBoundedWidth) constraints.maxWidth else placeable.width
                layout(layoutWidth, placeable.height) {
                    placeable.placeRelative(x = -startOutsetPx, y = 0)
                }
            }
            .height(48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = onBack
                )
                .semantics { contentDescription = "Kembali" }
                .testTag("reports-back-btn"),
            contentAlignment = Alignment.Center
        ) {
            OwnerVectorIcon(
                imageVector = OwnerIcons.ChevronLeft,
                tint = OnBrand,
                size = 24.dp
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .padding(start = 4.dp, end = 8.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            var maxTitleWidthPx by remember { mutableIntStateOf(0) }
            val titleSize = remember(maxTitleWidthPx, density.fontScale) {
                if (maxTitleWidthPx <= 0) {
                    18.sp
                } else {
                    pickFittingSingleLineFontSize(
                        candidatesSp = listOf(18f, 16f, 15f, 14f),
                        maxWidthPx = maxTitleWidthPx
                    ) { candidate ->
                        textMeasurer.measure(
                            text = "Laporan bisnis",
                            style = ownerTextStyle(
                                fontSize = candidate,
                                lineHeight = (candidate.value * 1.22f).sp,
                                fontWeight = FontWeight.SemiBold,
                                color = OnBrand,
                                letterSpacing = (-0.01).em
                            ),
                            maxLines = 1,
                            softWrap = false
                        ).size.width
                    }
                }
            }
            Text(
                text = "Laporan bisnis",
                style = ownerTextStyle(
                    fontSize = titleSize,
                    lineHeight = (titleSize.value * 1.22f).sp,
                    fontWeight = FontWeight.SemiBold,
                    color = OnBrand,
                    letterSpacing = (-0.01).em
                ),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { maxTitleWidthPx = it.width }
                    .semantics { heading() }
            )
        }

        OwnerHeaderDropdownCapsule(
            label = periodLabel,
            expanded = filterExpanded,
            contentDescription = "Periode laporan: $periodLabel",
            testTag = "reports-open-filter",
            onClick = onOpenFilter
        )
    }
}

@Composable
private fun LaporanHeroContent(
    uiState: AdminReportsUiState,
    isTablet: Boolean,
    onOpenMetricInfo: () -> Unit,
) {
    val report = uiState.salesReport
    val isLoadingHero = report == null && (uiState.isLoading || uiState.isLoadingSalesReport)
    val totalLabel = if (isLoadingHero) "Memuat laporan..." else "Penjualan bersih"
    val totalAmount = report?.totals?.netRevenue ?: BigDecimal.ZERO

    val heroAmountText = remember(totalAmount) { formatSalesHeroAmount(totalAmount) }
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.height(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = totalLabel,
                style = ownerTextStyle(
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Normal,
                    color = OwnerOnGreenMuted
                ),
                maxLines = 1,
                modifier = Modifier.cssLineBoxHeight(20.dp)
            )
            if (!isLoadingHero) {
                Box(
                    modifier = Modifier.size(width = 36.dp, height = 20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .requiredSize(44.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Button,
                                onClick = onOpenMetricInfo
                            )
                            .semantics { contentDescription = "Cara hitung penjualan bersih" }
                            .testTag("reports-net-revenue-info-btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = null,
                            tint = OwnerOnGreenMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        if (isLoadingHero) {
            Box(
                modifier = Modifier
                    .width(210.dp)
                    .height(if (isTablet) 54.dp else 46.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White.copy(alpha = 0.20f))
                    .testTag("reports-hero-amount")
            )
        } else {
            var heroRowWidthPx by remember { mutableIntStateOf(0) }
            val rpWidthPx = remember(density.fontScale) {
                textMeasurer.measure(
                    text = "Rp",
                    style = ownerTextStyle(
                        fontSize = 20.sp,
                        lineHeight = 26.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = OwnerOnGreenMuted
                    ),
                    maxLines = 1,
                    softWrap = false
                ).size.width
            }
            val gapPx = with(density) { 6.dp.roundToPx() }
            val availableNumberWidthPx = (heroRowWidthPx - rpWidthPx - gapPx).coerceAtLeast(1)
            val baseHeroSp = if (isTablet) 44 else 38
            val heroFontSize = remember(heroAmountText, heroRowWidthPx, availableNumberWidthPx, density.fontScale, isTablet) {
                if (heroRowWidthPx <= 0) {
                    baseHeroSp.sp
                } else {
                    pickFittingSingleLineFontSize(
                        candidatesSp = (baseHeroSp downTo 26 step 2).map { it.toFloat() },
                        maxWidthPx = availableNumberWidthPx
                    ) { candidate ->
                        textMeasurer.measure(
                            text = heroAmountText,
                            style = ownerTextStyle(
                                fontSize = candidate,
                                lineHeight = (candidate.value * 1.15f).sp,
                                fontWeight = FontWeight.Bold,
                                color = OnBrand,
                                letterSpacing = (-0.03).em,
                                tabularNumbers = true
                            ),
                            maxLines = 1,
                            softWrap = false
                        ).size.width
                    }
                }
            }
            val heroLineHeight = (heroFontSize.value * 1.15f).sp

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { heroRowWidthPx = it.width },
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Rp",
                    style = ownerTextStyle(
                        fontSize = 20.sp,
                        lineHeight = 26.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = OwnerOnGreenMuted
                    ),
                    maxLines = 1,
                    modifier = Modifier.padding(bottom = 5.dp)
                )
                Text(
                    text = if (report != null) heroAmountText else "\u2014",
                    style = ownerTextStyle(
                        fontSize = heroFontSize,
                        lineHeight = heroLineHeight,
                        fontWeight = FontWeight.Bold,
                        color = OnBrand,
                        letterSpacing = (-0.03).em,
                        tabularNumbers = true
                    ),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip,
                    modifier = Modifier.testTag("reports-hero-amount")
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        val paidDisplay = if (report != null) formatLaporanShortCurrency(report.totals.paidAmount) else "\u2014"
        val profitDisplay = if (report != null) formatLaporanShortCurrency(report.totals.grossProfit) else "\u2014"
        val receivableDisplay = if (report != null) formatLaporanShortCurrency(report.totals.outstandingAmount) else "\u2014"

        GreenHeaderStatsCard(
            items = listOf(
                GreenHeaderStatSpec(
                    label = "Diterima",
                    value = paidDisplay,
                    valueTestTag = "reports-hero-paid"
                ),
                GreenHeaderStatSpec(
                    label = "Laba kotor",
                    value = profitDisplay,
                    valueTestTag = "reports-hero-profit"
                ),
                GreenHeaderStatSpec(
                    label = "Piutang",
                    value = receivableDisplay,
                    valueTestTag = "reports-hero-receivable"
                )
            ),
            verticalPadding = if (isTablet) 14.dp else 16.dp,
            columnHorizontalPadding = 12.dp
        )

        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "Laba kotor dihitung sebelum biaya operasional",
            style = ownerTextStyle(
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Normal,
                color = OwnerOnGreenStatLabel
            ),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        uiState.cachedDataTimestampMillis?.let { cachedAt ->
            Spacer(modifier = Modifier.height(6.dp))
            OfflineDataTimestampLabel(
                timestampMillis = cachedAt,
                color = OwnerOnGreenStatLabel,
                modifier = Modifier.testTag("reports-cached-timestamp")
            )
        }
    }
}

internal fun sampleReferenceLaporanBisnisState(
    today: LocalDate = LocalDate.of(2026, 11, 20)
): AdminReportsUiState {
    val startStr = today.minusDays(6).toString()
    val endStr = today.toString()
    return AdminReportsUiState(
        isLoading = false,
        dashboardMetrics = DashboardMetricsDto(
            totalRevenueToday = BigDecimal("2450000"),
            totalRevenueThisMonth = BigDecimal("48600000"),
            totalActiveReceivables = BigDecimal("1850000"),
            activeReceivableCount = 5,
            lowStockCount = 2,
            lowStockItems = listOf(
                StockLowSummaryDto("p1", "BR-001", "Beras Pandan Wangi 5kg", BigDecimal("4"), BigDecimal("10")),
                StockLowSummaryDto("p2", "MY-003", "Minyak Goreng 2L", BigDecimal("6"), BigDecimal("12"))
            )
        ),
        dailySales = listOf(
            DailySalesSummaryDto(endStr, 24, BigDecimal("2450000"), BigDecimal("200000"), 1, BigDecimal("45000")),
            DailySalesSummaryDto(today.minusDays(1).toString(), 31, BigDecimal("3120000"), BigDecimal("150000")),
            DailySalesSummaryDto(today.minusDays(2).toString(), 19, BigDecimal("1890000"), BigDecimal.ZERO)
        ),
        startDate = startStr,
        endDate = endStr,
        salesReport = SalesReportResponseDto(
            range = SalesReportRangeDto(startStr, endStr),
            totals = SalesReportTotalsDto(
                transactionCount = 74,
                grossRevenue = BigDecimal("7460000"),
                paidAmount = BigDecimal("6910000"),
                outstandingAmount = BigDecimal("550000"),
                grossProfit = BigDecimal("1790000")
            ),
            paymentMethods = listOf(
                PaymentMethodSummaryDto("CASH", 52, BigDecimal("4850000")),
                PaymentMethodSummaryDto("QRIS", 16, BigDecimal("1460000")),
                PaymentMethodSummaryDto("TRANSFER", 6, BigDecimal("600000"))
            ),
            transactionStatuses = listOf(
                TransactionStatusSummaryDto("PAID", 68, BigDecimal("6520000"), BigDecimal("6520000")),
                TransactionStatusSummaryDto("DP", 4, BigDecimal("640000"), BigDecimal("390000")),
                TransactionStatusSummaryDto("DEBT", 2, BigDecimal("300000"), BigDecimal.ZERO)
            ),
            topProducts = listOf(
                TopProductSalesDto("p1", "Beras Pandan Wangi 5kg", BigDecimal("38"), BigDecimal("2850000"), BigDecimal("456000")),
                TopProductSalesDto("p2", "Gula Pasir 1kg", BigDecimal("65"), BigDecimal("1170000"), BigDecimal("260000")),
                TopProductSalesDto("p3", "Minyak Goreng 2L", BigDecimal("29"), BigDecimal("1044000"), BigDecimal("174000"))
            ),
            cashiers = listOf(
                CashierSalesSummaryDto("u1", "Siti Aminah", 46, BigDecimal("4580000"), BigDecimal("1090000")),
                CashierSalesSummaryDto("u2", "Rudi Hartono", 28, BigDecimal("2880000"), BigDecimal("700000"))
            ),
            receivables = SalesReceivableSummaryDto(
                createdReceivableAmount = BigDecimal("940000"),
                paidAmount = BigDecimal("390000"),
                remainingAmount = BigDecimal("550000"),
                receivableCount = 6
            )
        ),
        transactions = listOf(
            CashTransaction(
                id = "tx-1",
                receiptId = "TRX-201126-01-024",
                sessionId = "s1",
                customerId = null,
                customerName = "Warung Maju",
                cashierName = "Siti Aminah",
                paymentMethods = listOf("CASH"),
                type = "SALE",
                status = "PAID",
                total = BigDecimal("185000"),
                paidAmount = BigDecimal("185000"),
                remainingAmount = BigDecimal.ZERO,
                createdAt = "2026-11-20T10:42:00+07:00"
            ),
            CashTransaction(
                id = "tx-2",
                receiptId = "TRX-201126-01-023",
                sessionId = "s1",
                customerId = "c1",
                customerName = "Toko Berkah",
                cashierName = "Rudi Hartono",
                paymentMethods = listOf("DP"),
                type = "SALE",
                status = "DP",
                total = BigDecimal("450000"),
                paidAmount = BigDecimal("200000"),
                remainingAmount = BigDecimal("250000"),
                createdAt = "2026-11-20T09:58:00+07:00"
            )
        ),
        transactionPage = 1,
        transactionLimit = 10,
        transactionTotal = 74,
        transactionTotalPages = 8
    )
}

@Preview(name = "Owner Laporan Bisnis - Ponsel (390x844)", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun OwnerLaporanBisnisPhonePreview() {
    TbterminalappTheme {
        OwnerLaporanBisnisScreen(
            uiState = sampleReferenceLaporanBisnisState(),
            onDateRangeChanged = { _, _ -> },
            onRefresh = {},
            onRetry = {},
            onSalesReportRetry = {},
            onTransactionsRetry = {},
            onPreviousTransactionPage = {},
            onNextTransactionPage = {},
            onExportCsv = {},
            onDashboardClick = {},
            onSalesTransactionsClick = {},
            onBackToPrevious = {}
        )
    }
}

@Preview(name = "Owner Laporan Bisnis - Tablet (1024x768)", showBackground = true, widthDp = 1024, heightDp = 768)
@Composable
private fun OwnerLaporanBisnisTabletPreview() {
    TbterminalappTheme {
        OwnerLaporanBisnisScreen(
            uiState = sampleReferenceLaporanBisnisState(),
            onDateRangeChanged = { _, _ -> },
            onRefresh = {},
            onRetry = {},
            onSalesReportRetry = {},
            onTransactionsRetry = {},
            onPreviousTransactionPage = {},
            onNextTransactionPage = {},
            onExportCsv = {},
            onDashboardClick = {},
            onSalesTransactionsClick = {},
            onBackToPrevious = {}
        )
    }
}
