package com.tbterminal.app.ui.dashboard.owner

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tbterminal.app.TbTerminalApplication
import com.tbterminal.app.data.model.CashTransaction
import com.tbterminal.app.data.remote.DailySalesSummaryDto
import com.tbterminal.app.data.repository.CashReconciliationRepository
import com.tbterminal.app.data.repository.OfflineDashboardRepository
import com.tbterminal.app.data.repository.v1.OwnerSyncReviewRepository
import com.tbterminal.app.data.repository.v1.ReportsRepository
import com.tbterminal.app.ui.auth.AlertType
import com.tbterminal.app.ui.auth.AppAlert
import com.tbterminal.app.ui.components.RefreshableContent
import com.tbterminal.app.ui.dashboard.admin.AdminDashboardUiState
import com.tbterminal.app.ui.dashboard.admin.AdminDashboardViewModel
import com.tbterminal.app.ui.dashboard.admin.AdminDestination
import com.tbterminal.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import com.tbterminal.app.ui.dashboard.offline.OfflineDashboardViewModel
import com.tbterminal.app.ui.theme.Brand
import com.tbterminal.app.ui.theme.BrandTint
import com.tbterminal.app.ui.theme.Ink
import com.tbterminal.app.ui.theme.Muted
import com.tbterminal.app.ui.theme.OwnerPageBg
import com.tbterminal.app.ui.theme.OwnerTabletSheetBg
import com.tbterminal.app.ui.theme.OwnerTextPrimary
import com.tbterminal.app.ui.theme.SurfaceWhite
import com.tbterminal.app.ui.theme.TbterminalappTheme
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToLong

@Composable
fun OwnerDashboardScreen(
    name: String,
    role: String,
    reportsRepository: ReportsRepository,
    cashReconciliationRepository: CashReconciliationRepository? = null,
    offlineDashboardRepository: OfflineDashboardRepository,
    onLogout: () -> Unit,
    onReportsClick: () -> Unit = {},
    onStockReportClick: () -> Unit = {},
    onReceivablesClick: () -> Unit = {},
    onSupplierDebtsClick: () -> Unit = {},
    onCashReconciliationClick: () -> Unit = {},
    onSalesTransactionsClick: () -> Unit = {},
    onNewTransactionClick: () -> Unit = onSalesTransactionsClick,
    onProductsClick: () -> Unit = onStockReportClick,
    onOperationalAuditClick: () -> Unit = {},
    onSyncCenterClick: () -> Unit = {},
    onSyncReviewsClick: () -> Unit = {},
    onOnboardingClick: () -> Unit = {},
    onUserManagementClick: () -> Unit,
    onSettingsClick: () -> Unit = {},
    ownerSyncReviewRepository: OwnerSyncReviewRepository? = null,
    onboardingRepository: com.tbterminal.app.data.repository.v1.OnboardingRepository? = null,
    dashboardViewModel: AdminDashboardViewModel = viewModel(
        factory = AdminDashboardViewModel.factory(
            reportsRepository = reportsRepository,
            cashReconciliationRepository = cashReconciliationRepository,
            includeFinancialSummary = true,
            ownerSyncReviewRepository = ownerSyncReviewRepository
                ?: (LocalContext.current.applicationContext as? TbTerminalApplication)?.appContainer?.ownerSyncReviewRepository,
            onboardingRepository = onboardingRepository
                ?: (LocalContext.current.applicationContext as? TbTerminalApplication)?.appContainer?.onboardingRepository,
            localAppSettingsDataSource = (LocalContext.current.applicationContext as? TbTerminalApplication)?.appContainer?.localAppSettingsDataSource,
            tenantIdProvider = (LocalContext.current.applicationContext as? TbTerminalApplication)
                .let { app -> { app?.appContainer?.sessionManager?.readSessionUser()?.tenantId } },
        )
    ),
    offlineDashboardViewModel: OfflineDashboardViewModel = viewModel(
        factory = OfflineDashboardViewModel.factory(offlineDashboardRepository)
    )
) {
    val dashboardUiState by dashboardViewModel.uiState.collectAsStateWithLifecycle()
    val offlineUiState by offlineDashboardViewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val appContainer = (context.applicationContext as? TbTerminalApplication)?.appContainer
    val settingsDataSource = remember(appContainer) { appContainer?.localAppSettingsDataSource }
    val coroutineScope = rememberCoroutineScope()
    var balanceHidden by rememberSaveable { mutableStateOf(false) }
    var showAccountSheet by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(settingsDataSource) {
        if (settingsDataSource != null) {
            settingsDataSource.observeOwnerBalanceHidden().collect { persistedHidden ->
                balanceHidden = persistedHidden
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    var hasResumedOnce by remember { mutableStateOf(false) }
    DisposableEffect(lifecycleOwner, dashboardViewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                if (hasResumedOnce) {
                    dashboardViewModel.refreshPendingSyncReviewCount()
                    dashboardViewModel.refreshOnboardingStatus(checkAutoLaunch = false)
                } else {
                    hasResumedOnce = true
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(dashboardUiState.shouldAutoLaunchOnboarding) {
        if (dashboardUiState.shouldAutoLaunchOnboarding) {
            dashboardViewModel.consumeAutoLaunchOnboarding()
            onOnboardingClick()
        }
    }

    val accountContext = rememberOwnerAccountContextState()
    val isSynced = remember(accountContext.isNetworkHealthy, offlineUiState) {
        accountContext.isNetworkHealthy && offlineUiState.failedSyncCount == 0
    }

    val mappedState = remember(name, dashboardUiState, balanceHidden, isSynced) {
        dashboardUiState.toDashboardUiState(
            rawName = name,
            balanceHidden = balanceHidden,
            synced = isSynced
        )
    }

    val destinationNavigator = LocalAdminDestinationNavigator.current
    fun navigateDestination(dest: AdminDestination, fallback: () -> Unit) {
        destinationNavigator?.invoke(dest) ?: fallback()
    }

    OwnerAccountPopoverContainer(
        showSheet = showAccountSheet,
        userName = mappedState.userName,
        role = role,
        offlineStatus = accountContext.offlineStatus,
        devicePreferences = accountContext.devicePreferences,
        onDismiss = { showAccountSheet = false },
        onNavigate = ::navigateDestination,
        onLogout = onLogout,
        onSettingsClick = onSettingsClick,
        onSyncCenterClick = onSyncCenterClick,
        onReportsClick = onReportsClick
    ) {
        RefreshableContent(
            isRefreshing = dashboardUiState.isLoading && dashboardUiState.metrics != null,
            onRefresh = dashboardViewModel::refresh,
            modifier = Modifier.fillMaxSize()
        ) {
            DashboardScreen(
                state = mappedState,
                onPeriodChange = { period, customRange ->
                    when (period) {
                        Period.HARI -> dashboardViewModel.setPeriod(1)
                        Period.MINGGU -> dashboardViewModel.setPeriod(7)
                        Period.BULAN -> dashboardViewModel.setPeriod(30)
                        Period.KUSTOM -> {
                            if (customRange != null) {
                                dashboardViewModel.setCustomRange(customRange.first, customRange.second)
                            }
                        }
                    }
                },
                onToggleHidden = {
                    val nextHidden = !balanceHidden
                    balanceHidden = nextHidden
                    if (settingsDataSource != null) {
                        coroutineScope.launch {
                            settingsDataSource.setOwnerBalanceHidden(nextHidden)
                        }
                    }
                },
                onQuickAction = { action ->
                    when (action) {
                        QuickActionType.CATAT_BELI -> onSupplierDebtsClick()
                        QuickActionType.CEK_STOK -> onProductsClick()
                        QuickActionType.LAPORAN -> onReportsClick()
                    }
                },
                onTileClick = { tile ->
                    when (tile) {
                        DashboardTileType.PIUTANG_AKTIF -> onReceivablesClick()
                        DashboardTileType.STOK_KRITIS -> onProductsClick()
                    }
                },
                onSeeAll = onSalesTransactionsClick,
                onSyncReviewsClick = {
                    navigateDestination(AdminDestination.SyncReviews, onSyncReviewsClick)
                },
                onOnboardingClick = onOnboardingClick,
                onPayablesClick = onSupplierDebtsClick,
                onCashSessionsClick = onCashReconciliationClick,
                onNavSelect = { nav ->
                    when (nav) {
                        DashboardNavDestination.BERANDA -> Unit
                        DashboardNavDestination.TRANSAKSI ->
                            navigateDestination(AdminDestination.TransactionsHub, onSalesTransactionsClick)
                        DashboardNavDestination.KEUANGAN ->
                            navigateDestination(AdminDestination.FinanceHub, onReceivablesClick)
                        DashboardNavDestination.STOK ->
                            navigateDestination(AdminDestination.StockHub, onProductsClick)
                        DashboardNavDestination.MENU ->
                            navigateDestination(AdminDestination.MoreHub, onSettingsClick)
                    }
                },
                onProfile = { showAccountSheet = true },
                onDismissError = dashboardViewModel::clearError,
                onRetryError = dashboardViewModel::refresh
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    state: DashboardUiState,
    onPeriodChange: (Period, Pair<Long, Long>?) -> Unit,
    onToggleHidden: () -> Unit,
    onQuickAction: (QuickActionType) -> Unit,
    onTileClick: (DashboardTileType) -> Unit,
    onSeeAll: () -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    onProfile: () -> Unit,
    modifier: Modifier = Modifier,
    onDismissError: () -> Unit = {},
    onRetryError: () -> Unit = {},
    onSyncReviewsClick: () -> Unit = {},
    onOnboardingClick: () -> Unit = {},
    onPayablesClick: () -> Unit = {},
    onCashSessionsClick: () -> Unit = {},
) {
    DashboardScreenContent(
        state = state,
        onPeriodChange = onPeriodChange,
        onToggleHidden = onToggleHidden,
        onQuickAction = onQuickAction,
        onTileClick = onTileClick,
        onSeeAll = onSeeAll,
        onNavSelect = onNavSelect,
        onProfile = onProfile,
        modifier = modifier,
        onDismissError = onDismissError,
        onRetryError = onRetryError,
        onSyncReviewsClick = onSyncReviewsClick,
        onOnboardingClick = onOnboardingClick,
        onPayablesClick = onPayablesClick,
        onCashSessionsClick = onCashSessionsClick,
    )
}

@Composable
internal fun DashboardScreenContent(
    state: DashboardUiState,
    onPeriodChange: (Period, Pair<Long, Long>?) -> Unit,
    onToggleHidden: () -> Unit,
    onQuickAction: (QuickActionType) -> Unit,
    onTileClick: (DashboardTileType) -> Unit,
    onSeeAll: () -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    onProfile: () -> Unit,
    modifier: Modifier = Modifier,
    onDismissError: () -> Unit = {},
    onRetryError: () -> Unit = {},
    onSyncReviewsClick: () -> Unit = {},
    onOnboardingClick: () -> Unit = {},
    onPayablesClick: () -> Unit = {},
    onCashSessionsClick: () -> Unit = {},
    initialPeriodSelectorExpanded: Boolean = false,
    renderPeriodSelectorInOverlay: Boolean = false,
    phoneScrollState: ScrollState? = null,
    initialPhoneHeaderCollapsed: Boolean = false
) {
    var showDateRangeDialog by remember { mutableStateOf(false) }
    var periodSelectorExpanded by rememberSaveable { mutableStateOf(initialPeriodSelectorExpanded) }
    var periodSelectorOpenedOnce by remember { mutableStateOf(false) }
    val periodDropdownFocusRequester = remember { FocusRequester() }

    LaunchedEffect(periodSelectorExpanded) {
        if (!periodSelectorExpanded && periodSelectorOpenedOnce) {
            periodSelectorOpenedOnce = false
            runCatching { periodDropdownFocusRequester.requestFocus() }
        }
    }

    val openPeriodSelector: () -> Unit = {
        periodSelectorOpenedOnce = true
        periodSelectorExpanded = true
    }

    val handlePeriodSelect: (Period) -> Unit = { period ->
        periodSelectorExpanded = false
        if (period == Period.KUSTOM) {
            showDateRangeDialog = true
        } else if (period != state.period) {
            onPeriodChange(period, null)
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(SurfaceWhite)
    ) {
        val isTablet = maxWidth >= 600.dp

        if (isTablet) {
            TabletOwnerDashboardLayout(
                state = state,
                periodDropdownExpanded = periodSelectorExpanded,
                periodDropdownFocusRequester = periodDropdownFocusRequester,
                onOpenPeriodSelector = openPeriodSelector,
                onToggleHidden = onToggleHidden,
                onQuickAction = onQuickAction,
                onTileClick = onTileClick,
                onSeeAll = onSeeAll,
                onNavSelect = onNavSelect,
                onProfile = onProfile,
                onSyncReviewsClick = onSyncReviewsClick,
                onOnboardingClick = onOnboardingClick,
                onPayablesClick = onPayablesClick,
                onCashSessionsClick = onCashSessionsClick,
            )
        } else {
            PhoneOwnerDashboardLayout(
                state = state,
                periodDropdownExpanded = periodSelectorExpanded,
                periodDropdownFocusRequester = periodDropdownFocusRequester,
                onOpenPeriodSelector = openPeriodSelector,
                onToggleHidden = onToggleHidden,
                onQuickAction = onQuickAction,
                onTileClick = onTileClick,
                onSeeAll = onSeeAll,
                onNavSelect = onNavSelect,
                onProfile = onProfile,
                onSyncReviewsClick = onSyncReviewsClick,
                onOnboardingClick = onOnboardingClick,
                onPayablesClick = onPayablesClick,
                onCashSessionsClick = onCashSessionsClick,
                scrollState = phoneScrollState ?: rememberScrollState(),
                initialHeaderCollapsed = initialPhoneHeaderCollapsed
            )
        }

        if (periodSelectorExpanded) {
            if (renderPeriodSelectorInOverlay) {
                OwnerPeriodSelectorFrame(
                    selectedPeriod = state.period,
                    customRange = state.customRange,
                    isTablet = isTablet,
                    onSelect = handlePeriodSelect,
                    onDismiss = { periodSelectorExpanded = false }
                )
            } else {
                OwnerPeriodSelector(
                    selectedPeriod = state.period,
                    customRange = state.customRange,
                    isTablet = isTablet,
                    onSelect = handlePeriodSelect,
                    onDismiss = { periodSelectorExpanded = false }
                )
            }
        }

        AppAlert(
            type = AlertType.Error,
            title = "Gagal memuat data",
            message = state.error.orEmpty(),
            actionLabel = "Coba lagi",
            isRetrying = state.isLoading,
            onAction = onRetryError,
            onDismiss = onDismissError,
            visible = !state.error.isNullOrBlank(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 16.dp, end = 16.dp, bottom = if (isTablet) 24.dp else 96.dp)
        )

        if (showDateRangeDialog) {
            OwnerCustomDateRangeDialog(
                initialRange = state.customRange,
                onDismiss = { showDateRangeDialog = false },
                onConfirm = { startMillis, endMillis ->
                    showDateRangeDialog = false
                    onPeriodChange(Period.KUSTOM, startMillis to endMillis)
                }
            )
        }
    }
}

@Composable
private fun buildBerandaHeaderStats(state: DashboardUiState): List<GreenHeaderStatSpec> = remember(
    state.transactionCount,
    state.estimatedProfit,
    state.cashIn,
    state.balanceHidden,
    state.isLoading
) {
    listOf(
        GreenHeaderStatSpec(
            label = "Transaksi",
            value = if (state.isLoading) "—" else state.transactionCount.toString()
        ),
        GreenHeaderStatSpec(
            label = "Estimasi laba",
            value = when {
                state.isLoading -> "—"
                state.balanceHidden -> "Rp ••••••"
                else -> formatRupiahCompact(state.estimatedProfit)
            }
        ),
        GreenHeaderStatSpec(
            label = "Kas masuk",
            value = when {
                state.isLoading -> "—"
                state.balanceHidden -> "Rp ••••••"
                else -> formatRupiahCompact(state.cashIn)
            }
        )
    )
}

@Composable
private fun PhoneOwnerDashboardLayout(
    state: DashboardUiState,
    periodDropdownExpanded: Boolean,
    periodDropdownFocusRequester: FocusRequester,
    onOpenPeriodSelector: () -> Unit,
    onToggleHidden: () -> Unit,
    onQuickAction: (QuickActionType) -> Unit,
    onTileClick: (DashboardTileType) -> Unit,
    onSeeAll: () -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    onProfile: () -> Unit,
    onSyncReviewsClick: () -> Unit = {},
    onOnboardingClick: () -> Unit = {},
    onPayablesClick: () -> Unit = {},
    onCashSessionsClick: () -> Unit = {},
    scrollState: ScrollState = rememberScrollState(),
    initialHeaderCollapsed: Boolean = false
) {
    val statsItems = buildBerandaHeaderStats(state)

    GreenCollapsingHeader(
        expandedTitle = "Halo, ${state.userName}",
        collapsedTitle = "Beranda",
        scrollState = scrollState,
        initialCollapsed = initialHeaderCollapsed,
        sheetBackgroundColor = OwnerPageBg,
        trailingAction = {
            OwnerPeriodDropdown(
                selectedPeriod = state.period,
                customRange = state.customRange,
                expanded = periodDropdownExpanded,
                onClick = onOpenPeriodSelector,
                modifier = Modifier.focusRequester(periodDropdownFocusRequester)
            )
        },
        avatar = { avatarSize ->
            GreenHeaderAvatar(
                userName = state.userName,
                synced = state.synced,
                avatarSize = avatarSize,
                onClick = onProfile
            )
        },
        summaryContent = {
            GreenHeaderSummaryBlock(
                label = "Penjualan bersih",
                value = if (state.balanceHidden) "Rp ••••••" else formatRupiahSpaced(state.netSales),
                balanceHidden = state.balanceHidden,
                onToggleHidden = onToggleHidden,
                isLoading = state.isLoading,
                isTablet = false,
                statusPill = state.deltaPercent?.let { delta ->
                    {
                        OwnerDeltaChip(
                            deltaPercent = delta,
                            period = state.period
                        )
                    }
                }
            )
        },
        statsContent = {
            GreenHeaderStatsCard(items = statsItems)
        },
        floatingAction = {
            OwnerSecondarySpeedDial(
                visible = true,
                actions = listOf(
                    OwnerSpeedDialAction(
                        label = "Laporan",
                        icon = OwnerIcons.Chart,
                        onClick = { onQuickAction(QuickActionType.LAPORAN) },
                        testTag = "dashboard-speed-dial-LAPORAN"
                    ),
                    OwnerSpeedDialAction(
                        label = "Cek stok",
                        icon = OwnerIcons.Box,
                        onClick = { onQuickAction(QuickActionType.CEK_STOK) },
                        testTag = "dashboard-speed-dial-CEK_STOK"
                    ),
                    OwnerSpeedDialAction(
                        label = "Catat beli",
                        icon = OwnerIcons.Truck,
                        onClick = { onQuickAction(QuickActionType.CATAT_BELI) },
                        testTag = "dashboard-speed-dial-CATAT_BELI",
                        isPrimary = true
                    )
                ),
                mainButtonTestTag = "dashboard-speed-dial-fab",
                mainContentDescription = "Aksi cepat",
                bottomPadding = 96.dp
            )
        },
        bottomBar = {
            OwnerPhoneBottomNav(
                activeDestination = DashboardNavDestination.BERANDA,
                onNavSelect = onNavSelect
            )
        }
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 21.dp)
        ) {
            Text(
                text = "Perlu perhatian",
                style = ownerTextStyle(
                    fontSize = 17.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = OwnerTextPrimary
                ),
                modifier = Modifier.padding(bottom = 12.dp)
            )

            if (!state.onboardingReady && state.onboardingTotalRequired > 0) {
                OwnerOnboardingBannerCard(
                    completedRequired = state.onboardingCompletedRequired,
                    totalRequired = state.onboardingTotalRequired,
                    onClick = onOnboardingClick,
                )
                Spacer(modifier = Modifier.height(12.dp))
            }

            if (state.pendingSyncReviewCount > 0) {
                OwnerSyncReviewAttentionCard(
                    pendingCount = state.pendingSyncReviewCount,
                    onClick = onSyncReviewsClick,
                )
                Spacer(modifier = Modifier.height(12.dp))
            }

            OwnerAttentionTilesRow(
                receivables = state.receivables,
                stockStatus = state.stockStatus,
                balanceHidden = state.balanceHidden,
                isLoading = state.isLoading,
                onTileClick = onTileClick,
                isTablet = false
            )

            state.v1Summary?.let { v1Summary ->
                Spacer(modifier = Modifier.height(12.dp))
                OwnerDashboardV1OverviewSection(
                    summary = v1Summary,
                    balanceHidden = state.balanceHidden,
                    isTablet = false,
                    onReceivablesClick = { onTileClick(DashboardTileType.PIUTANG_AKTIF) },
                    onPayablesClick = onPayablesClick,
                    onCashSessionsClick = onCashSessionsClick,
                    onLowStockClick = { onTileClick(DashboardTileType.STOK_KRITIS) },
                )
            }

            Spacer(modifier = Modifier.height(32.dp))

            OwnerSalesTrendChart(
                chart = state.chart,
                balanceHidden = state.balanceHidden,
                isLoading = state.isLoading,
                onGreenBackground = false
            )

            Spacer(modifier = Modifier.height(32.dp))

            OwnerRecentTransactionsSection(
                recent = state.recent,
                isTablet = false,
                isLoading = state.isLoading,
                balanceHidden = state.balanceHidden,
                onSeeAll = onSeeAll
            )
        }
    }
}

@Composable
private fun TabletOwnerDashboardLayout(
    state: DashboardUiState,
    periodDropdownExpanded: Boolean,
    periodDropdownFocusRequester: FocusRequester,
    onOpenPeriodSelector: () -> Unit,
    onToggleHidden: () -> Unit,
    onQuickAction: (QuickActionType) -> Unit,
    onTileClick: (DashboardTileType) -> Unit,
    onSeeAll: () -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    onProfile: () -> Unit,
    onSyncReviewsClick: () -> Unit = {},
    onOnboardingClick: () -> Unit = {},
    onPayablesClick: () -> Unit = {},
    onCashSessionsClick: () -> Unit = {},
) {
    val statsItems = buildBerandaHeaderStats(state)

    GreenTabletSplitScaffold(
        navRail = {
            OwnerTabletNavRail(
                activeDestination = DashboardNavDestination.BERANDA,
                onNavSelect = onNavSelect
            )
        },
        title = "Halo, ${state.userName}",
        trailingAction = {
            OwnerPeriodDropdown(
                selectedPeriod = state.period,
                customRange = state.customRange,
                expanded = periodDropdownExpanded,
                onClick = onOpenPeriodSelector,
                modifier = Modifier.focusRequester(periodDropdownFocusRequester)
            )
        },
        avatar = {
            GreenHeaderAvatar(
                userName = state.userName,
                synced = state.synced,
                avatarSize = 40.dp,
                onClick = onProfile
            )
        },
        summaryContent = {
            GreenHeaderSummaryBlock(
                label = "Penjualan bersih",
                value = if (state.balanceHidden) "Rp ••••••" else formatRupiahSpaced(state.netSales),
                balanceHidden = state.balanceHidden,
                onToggleHidden = onToggleHidden,
                isLoading = state.isLoading,
                isTablet = true,
                statusPill = state.deltaPercent?.let { delta ->
                    {
                        OwnerDeltaChip(
                            deltaPercent = delta,
                            period = state.period
                        )
                    }
                }
            )
        },
        statsContent = {
            GreenHeaderStatsCard(items = statsItems)
        },
        bottomHeroContent = {
            OwnerSalesTrendChart(
                chart = state.chart,
                balanceHidden = state.balanceHidden,
                isLoading = state.isLoading,
                onGreenBackground = true
            )
        },
        sheetBackgroundColor = OwnerTabletSheetBg
    ) {
        OwnerQuickActionsRow(
            isTablet = true,
            onQuickAction = onQuickAction
        )

        Spacer(modifier = Modifier.height(28.dp))

        Text(
            text = "Perlu perhatian",
            style = ownerTextStyle(
                fontSize = 16.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.SemiBold,
                color = OwnerTextPrimary
            ),
            modifier = Modifier.padding(bottom = 12.dp)
        )

        if (!state.onboardingReady && state.onboardingTotalRequired > 0) {
            OwnerOnboardingBannerCard(
                completedRequired = state.onboardingCompletedRequired,
                totalRequired = state.onboardingTotalRequired,
                onClick = onOnboardingClick,
            )
            Spacer(modifier = Modifier.height(12.dp))
        }

        if (state.pendingSyncReviewCount > 0) {
            OwnerSyncReviewAttentionCard(
                pendingCount = state.pendingSyncReviewCount,
                onClick = onSyncReviewsClick,
            )
            Spacer(modifier = Modifier.height(12.dp))
        }

        OwnerAttentionTilesRow(
            receivables = state.receivables,
            stockStatus = state.stockStatus,
            balanceHidden = state.balanceHidden,
            isLoading = state.isLoading,
            onTileClick = onTileClick,
            isTablet = true
        )

        state.v1Summary?.let { v1Summary ->
            Spacer(modifier = Modifier.height(12.dp))
            OwnerDashboardV1OverviewSection(
                summary = v1Summary,
                balanceHidden = state.balanceHidden,
                isTablet = true,
                onReceivablesClick = { onTileClick(DashboardTileType.PIUTANG_AKTIF) },
                onPayablesClick = onPayablesClick,
                onCashSessionsClick = onCashSessionsClick,
                onLowStockClick = { onTileClick(DashboardTileType.STOK_KRITIS) },
            )
        }

        Spacer(modifier = Modifier.height(28.dp))

        OwnerRecentTransactionsSection(
            recent = state.recent,
            isTablet = true,
            isLoading = state.isLoading,
            balanceHidden = state.balanceHidden,
            onSeeAll = onSeeAll
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OwnerCustomDateRangeDialog(
    initialRange: Pair<Long, Long>?,
    onDismiss: () -> Unit,
    onConfirm: (Long, Long) -> Unit
) {
    val pickerState = rememberDateRangePickerState(
        initialSelectedStartDateMillis = initialRange?.first,
        initialSelectedEndDateMillis = initialRange?.second
    )
    val startMillis = pickerState.selectedStartDateMillis
    val endMillis = pickerState.selectedEndDateMillis
    val canConfirm = startMillis != null && endMillis != null

    DatePickerDialog(
        onDismissRequest = onDismiss,
        colors = DatePickerDefaults.colors(containerColor = SurfaceWhite),
        confirmButton = {
            TextButton(
                enabled = canConfirm,
                onClick = {
                    if (startMillis != null && endMillis != null) {
                        onConfirm(startMillis, endMillis)
                    }
                }
            ) {
                Text(
                    text = "Terapkan",
                    style = ownerTextStyle(
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (canConfirm) Brand else Ink.copy(alpha = 0.38f)
                    )
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = "Batal",
                    style = ownerTextStyle(
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Ink
                    )
                )
            }
        }
    ) {
        DateRangePicker(
            state = pickerState,
            title = {
                Text(
                    text = "Pilih rentang tanggal",
                    style = ownerTextStyle(
                        fontSize = 14.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Medium,
                        color = Muted
                    ),
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp)
                )
            },
            headline = {
                val preview = if (startMillis != null && endMillis != null) {
                    formatCustomRangeChipLabel(startMillis to endMillis)
                } else {
                    "Pilih tanggal mulai"
                }
                Text(
                    text = preview,
                    style = ownerTextStyle(
                        fontSize = 20.sp,
                        lineHeight = 26.sp,
                        fontWeight = FontWeight.Bold,
                        color = Ink,
                        tabularNumbers = true
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp)
                )
            },
            showModeToggle = false,
            colors = DatePickerDefaults.colors(
                containerColor = SurfaceWhite,
                selectedDayContainerColor = Brand,
                todayDateBorderColor = Brand,
                dayInSelectionRangeContainerColor = com.tbterminal.app.ui.theme.BrandTint
            )
        )
    }
}

// ═════════════════════════════════════════════════════════════════════════════
// MAPPER FROM AdminDashboardUiState -> DashboardUiState
// ═════════════════════════════════════════════════════════════════════════════
internal fun AdminDashboardUiState.toDashboardUiState(
    rawName: String,
    balanceHidden: Boolean,
    synced: Boolean
): DashboardUiState {
    val displayName = normalizeOwnerDisplayName(rawName)

    val period = when {
        selectedPeriodDays == 0 && customStartDateMillis != null && customEndDateMillis != null -> Period.KUSTOM
        selectedPeriodDays == 7 -> Period.MINGGU
        selectedPeriodDays == 30 -> Period.BULAN
        else -> Period.HARI
    }
    val customRange = if (customStartDateMillis != null && customEndDateMillis != null) {
        customStartDateMillis to customEndDateMillis
    } else {
        null
    }

    // Display-only conversion for chart/UI state; never used for calculations, storage, or server submission (see docs/BACKLOG.md).
    val netSales = financialTotals?.netRevenue?.toDouble()
        ?: metrics?.totalRevenueToday?.toDouble()
        ?: 0.0
    val prevSales = previousPeriodNetRevenue
    val deltaPercent = if (prevSales != null && prevSales > 0.0) {
        ((netSales - prevSales) / prevSales) * 100.0
    } else {
        null
    }

    val lowCount = metrics?.lowStockCount ?: 0L
    val stockStatus = if (lowCount > 0L) StockStatus.Critical(lowCount) else StockStatus.Safe

    val chartPoints = dailySalesTrend.toChartDayPoints()
    val recentUi = recentTransactions.map { it.toTransactionUi() }

    return DashboardUiState(
        userName = displayName,
        period = period,
        customRange = customRange,
        balanceHidden = balanceHidden,
        netSales = netSales,
        deltaPercent = deltaPercent,
        transactionCount = financialTotals?.transactionCount ?: 0L,
        estimatedProfit = financialTotals?.grossProfit?.toDouble() ?: 0.0,
        cashIn = financialTotals?.paidAmount?.toDouble() ?: 0.0,
        // Display-only conversion for UI state; never used for calculations, storage, or server submission (see docs/BACKLOG.md).
        receivables = metrics?.totalActiveReceivables?.toDouble() ?: 0.0,
        stockStatus = stockStatus,
        pendingSyncReviewCount = pendingSyncReviewCount,
        onboardingReady = onboardingStatus?.ready ?: true,
        onboardingCompletedRequired = onboardingStatus?.completedRequired ?: 0,
        onboardingTotalRequired = onboardingStatus?.totalRequired ?: 0,
        v1Summary = v1Dashboard,
        chart = chartPoints,
        recent = recentUi,
        synced = synced,
        isLoading = isLoading && metrics == null,
        error = error
    )
}

private fun List<DailySalesSummaryDto>.toChartDayPoints(): List<DayPoint> {
    if (isEmpty()) return emptyList()
    val lastFive = takeLast(5)
    return lastFive.mapIndexed { index, summary ->
        DayPoint(
            dateLabel = formatChartDateLabel(summary.date),
            // Display-only conversion for chart bar height/label; never used for calculations, storage, or server submission (see docs/BACKLOG.md).
            revenue = summary.totalRevenue.toDouble(),
            isToday = index == lastFive.lastIndex
        )
    }
}

private fun formatChartDateLabel(isoDate: String): String {
    return runCatching {
        val date = LocalDate.parse(isoDate.take(10))
        "${date.dayOfMonth} ${indonesianShortMonth(date.monthValue)}"
    }.getOrElse { isoDate }
}

private fun CashTransaction.toTransactionUi(): TransactionUi {
    val shortNo = if (receiptId.isNotBlank()) {
        "#${receiptId.takeLast(4).uppercase()}"
    } else {
        "#${id.takeLast(4).uppercase()}"
    }
    val timeText = formatTrxTime(createdAt)
    val rawMethod = paymentMethods.firstOrNull().orEmpty().trim()
    val methodText = when (rawMethod.uppercase()) {
        "QRIS" -> "QRIS"
        "TRANSFER" -> "Transfer"
        "CASH", "TUNAI", "" -> "Tunai"
        else -> rawMethod.lowercase().replaceFirstChar { it.uppercase() }
    }
    return TransactionUi(
        id = id,
        title = "Penjualan $shortNo",
        subtitle = "$timeText · $methodText",
        amount = total.toDouble()
    )
}

private fun formatTrxTime(isoString: String): String {
    return runCatching {
        val instant = Instant.parse(isoString)
        instant.atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm"))
    }.getOrElse {
        isoString.substringAfter('T', "").take(5).ifEmpty { "00:00" }
    }
}

// ═════════════════════════════════════════════════════════════════════════════
// PREVIEWS (390x1320 PONSEL FULL HEIGHT & 1024x768 TABLET)
// ═════════════════════════════════════════════════════════════════════════════
@Preview(
    name = "Owner Dashboard - Ponsel (390x1320)",
    widthDp = 390,
    heightDp = 1320,
    showBackground = true
)
@Composable
fun OwnerDashboardPhoneReferencePreview() {
    val state = sampleReferenceDashboardState(recentCount = 3).copy(
        chart = listOf(
            DayPoint("16 Nov", 1_130_769.0, isToday = false),
            DayPoint("17 Nov", 1_696_154.0, isToday = false),
            DayPoint("18 Nov", 942_308.0, isToday = false),
            DayPoint("19 Nov", 2_073_077.0, isToday = false),
            DayPoint("20 Nov", 2_450_000.0, isToday = true)
        )
    )
    TbterminalappTheme {
        DashboardScreen(
            state = state,
            onPeriodChange = { _, _ -> },
            onToggleHidden = {},
            onQuickAction = {},
            onTileClick = {},
            onSeeAll = {},
            onNavSelect = {},
            onProfile = {}
        )
    }
}

@Preview(
    name = "Owner Dashboard - Ponsel Scrolled (412x915)",
    widthDp = 412,
    heightDp = 915,
    showBackground = true
)
@Composable
fun OwnerDashboardPhoneScrolledPreview() {
    val state = sampleReferenceDashboardState(recentCount = 5).copy(
        chart = listOf(
            DayPoint("16 Nov", 1_075_610.0, isToday = false),
            DayPoint("17 Nov", 1_613_415.0, isToday = false),
            DayPoint("18 Nov", 956_098.0, isToday = false),
            DayPoint("19 Nov", 2_031_707.0, isToday = false),
            DayPoint("20 Nov", 2_450_000.0, isToday = true)
        )
    )
    TbterminalappTheme {
        DashboardScreenContent(
            state = state,
            onPeriodChange = { _, _ -> },
            onToggleHidden = {},
            onQuickAction = {},
            onTileClick = {},
            onSeeAll = {},
            onNavSelect = {},
            onProfile = {},
            initialPhoneHeaderCollapsed = true
        )
    }
}

@Preview(
    name = "Owner Dashboard - Ponsel Terbuka (412x915)",
    widthDp = 412,
    heightDp = 915,
    showBackground = true
)
@Composable
fun OwnerDashboardPhoneExpandedPreview() {
    val state = sampleReferenceDashboardState(recentCount = 5).copy(
        chart = listOf(
            DayPoint("16 Nov", 1_075_610.0, isToday = false),
            DayPoint("17 Nov", 1_613_415.0, isToday = false),
            DayPoint("18 Nov", 956_098.0, isToday = false),
            DayPoint("19 Nov", 2_031_707.0, isToday = false),
            DayPoint("20 Nov", 2_450_000.0, isToday = true)
        )
    )
    TbterminalappTheme {
        DashboardScreen(
            state = state,
            onPeriodChange = { _, _ -> },
            onToggleHidden = {},
            onQuickAction = {},
            onTileClick = {},
            onSeeAll = {},
            onNavSelect = {},
            onProfile = {}
        )
    }
}

@Preview(
    name = "Owner Dashboard - Tablet (1024x768)",
    widthDp = 1024,
    heightDp = 768,
    showBackground = true
)
@Composable
fun OwnerDashboardTabletReferencePreview() {
    val state = sampleReferenceDashboardState(recentCount = 5).copy(
        chart = listOf(
            DayPoint("16 Nov", 1_075_610.0, isToday = false),
            DayPoint("17 Nov", 1_613_415.0, isToday = false),
            DayPoint("18 Nov", 956_098.0, isToday = false),
            DayPoint("19 Nov", 2_031_707.0, isToday = false),
            DayPoint("20 Nov", 2_450_000.0, isToday = true)
        )
    )
    TbterminalappTheme {
        DashboardScreen(
            state = state,
            onPeriodChange = { _, _ -> },
            onToggleHidden = {},
            onQuickAction = {},
            onTileClick = {},
            onSeeAll = {},
            onNavSelect = {},
            onProfile = {}
        )
    }
}

@Composable
internal fun OwnerDashboardPeriodOpenReferenceFrame(isTablet: Boolean) {
    DashboardScreenContent(
        state = sampleReferenceDashboardState(recentCount = if (isTablet) 5 else 3),
        onPeriodChange = { _, _ -> },
        onToggleHidden = {},
        onQuickAction = {},
        onTileClick = {},
        onSeeAll = {},
        onNavSelect = {},
        onProfile = {},
        initialPeriodSelectorExpanded = true,
        renderPeriodSelectorInOverlay = true
    )
}

@Preview(
    name = "Owner Dashboard - Filter Periode Terbuka Ponsel (390x844)",
    widthDp = 390,
    heightDp = 844,
    showBackground = true
)
@Composable
fun OwnerDashboardPeriodOpenPhonePreview() {
    TbterminalappTheme {
        OwnerDashboardPeriodOpenReferenceFrame(isTablet = false)
    }
}

@Preview(
    name = "Owner Dashboard - Filter Periode Terbuka Tablet (1024x768)",
    widthDp = 1024,
    heightDp = 768,
    showBackground = true
)
@Composable
fun OwnerDashboardPeriodOpenTabletPreview() {
    TbterminalappTheme {
        OwnerDashboardPeriodOpenReferenceFrame(isTablet = true)
    }
}
