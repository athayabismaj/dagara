package id.dagara.app.ui.dashboard.owner

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.DagaraApplication
import id.dagara.app.data.model.CashTransaction
import id.dagara.app.data.remote.DailySalesSummaryDto
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.OfflineDashboardRepository
import id.dagara.app.data.repository.v1.OnboardingRepository
import id.dagara.app.data.repository.v1.OwnerSyncReviewRepository
import id.dagara.app.data.repository.v1.ReportsRepository
import id.dagara.app.ui.auth.AlertType
import id.dagara.app.ui.auth.AppAlert
import id.dagara.app.ui.auth.LocalOwnerSwitchTenant
import id.dagara.app.ui.common.LocalStoreIdentity
import id.dagara.app.ui.common.displayStoreName
import id.dagara.app.ui.components.RefreshableContent
import id.dagara.app.ui.dashboard.admin.AdminDashboardUiState
import id.dagara.app.ui.dashboard.admin.AdminDashboardViewModel
import id.dagara.app.ui.dashboard.admin.AdminDestination
import id.dagara.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import id.dagara.app.ui.dashboard.offline.OfflineDashboardViewModel
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.theme.LocalDagaraColors
import id.dagara.app.ui.theme.rememberDagaraColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

@Suppress("UNUSED_PARAMETER")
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
    onUserManagementClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
    onProfileClick: () -> Unit = {},
    onDeviceSettingsClick: () -> Unit = onSettingsClick,
    onLockScreenClick: (() -> Unit)? = null,
    ownerSyncReviewRepository: OwnerSyncReviewRepository? = null,
    onboardingRepository: OnboardingRepository? = null,
    dashboardViewModel: AdminDashboardViewModel = viewModel(
        factory = AdminDashboardViewModel.factory(
            reportsRepository = reportsRepository,
            cashReconciliationRepository = cashReconciliationRepository,
            includeFinancialSummary = true,
            ownerSyncReviewRepository = ownerSyncReviewRepository
                ?: (LocalContext.current.applicationContext as? DagaraApplication)?.appContainer?.ownerSyncReviewRepository,
            onboardingRepository = onboardingRepository
                ?: (LocalContext.current.applicationContext as? DagaraApplication)?.appContainer?.onboardingRepository,
            localAppSettingsDataSource = (LocalContext.current.applicationContext as? DagaraApplication)?.appContainer?.localAppSettingsDataSource,
            tenantIdProvider = (LocalContext.current.applicationContext as? DagaraApplication)
                .let { app -> { app?.appContainer?.sessionManager?.readSessionUser()?.tenantId } },
        )
    ),
    offlineDashboardViewModel: OfflineDashboardViewModel = viewModel(
        factory = OfflineDashboardViewModel.factory(offlineDashboardRepository)
    ),
) {
    val dashboardUiState by dashboardViewModel.uiState.collectAsStateWithLifecycle()
    val offlineUiState by offlineDashboardViewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val appContainer = (context.applicationContext as? DagaraApplication)?.appContainer
    val settingsDataSource = remember(appContainer) { appContainer?.localAppSettingsDataSource }
    val tenantId = remember(appContainer) {
        appContainer?.sessionManager?.readSessionUser()?.tenantId.orEmpty()
    }
    val storeName = LocalStoreIdentity.current.displayStoreName()
    val coroutineScope = rememberCoroutineScope()
    val switchTenantClick = LocalOwnerSwitchTenant.current
    val lockScreenClick = onLockScreenClick ?: LocalOwnerLockScreen.current

    var balanceHidden by rememberSaveable { mutableStateOf(false) }
    var sidebarCollapsed by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(settingsDataSource) {
        if (settingsDataSource != null) {
            launch {
                settingsDataSource.observeOwnerBalanceHidden().collect { persistedHidden ->
                    balanceHidden = persistedHidden
                }
            }
            launch {
                settingsDataSource.observeOwnerSidebarCollapsed().collect { collapsed ->
                    sidebarCollapsed = collapsed
                }
            }
        }
    }

    val readFingerprints by (
        if (settingsDataSource != null && tenantId.isNotBlank()) {
            settingsDataSource.observeOwnerNotificationReadFingerprints(tenantId)
                .collectAsState(initial = emptyMap())
        } else {
            remember { mutableStateOf(emptyMap()) }
        }
        )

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
    val isPrinterConfigured = accountContext.devicePreferences.printerBluetoothAddress.isNotBlank()

    val mappedState = remember(
        name,
        role,
        storeName,
        dashboardUiState,
        balanceHidden,
        isSynced,
        isPrinterConfigured,
        readFingerprints,
    ) {
        dashboardUiState.toDashboardUiState(
            rawName = name,
            balanceHidden = balanceHidden,
            synced = isSynced,
            storeName = storeName,
            isPrinterConfigured = isPrinterConfigured,
            role = role,
            readFingerprints = readFingerprints,
        )
    }

    val destinationNavigator = LocalAdminDestinationNavigator.current
    fun navigateDestination(dest: AdminDestination, fallback: () -> Unit = {}) {
        destinationNavigator?.invoke(dest) ?: fallback()
    }

    RefreshableContent(
        isRefreshing = dashboardUiState.isLoading && dashboardUiState.metrics != null,
        onRefresh = dashboardViewModel::refresh,
        modifier = Modifier.fillMaxSize(),
    ) {
        DashboardScreenContent(
            state = mappedState,
            role = role,
            isLandscapeSidebarCollapsed = sidebarCollapsed,
            onToggleLandscapeSidebarCollapsed = {
                val nextCollapsed = !sidebarCollapsed
                sidebarCollapsed = nextCollapsed
                if (settingsDataSource != null) {
                    coroutineScope.launch {
                        settingsDataSource.setOwnerSidebarCollapsed(nextCollapsed)
                    }
                }
            },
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
            onTileClick = { tile ->
                when (tile) {
                    DashboardTileType.PIUTANG_AKTIF -> onReceivablesClick()
                    DashboardTileType.STOK_KRITIS -> onProductsClick()
                }
            },
            onSeeAll = onSalesTransactionsClick,
            onTodaySalesClick = onSalesTransactionsClick,
            onMonthSalesClick = onReportsClick,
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
                        navigateDestination(AdminDestination.Settings, onSettingsClick)
                }
            },
            onSettingsClick = { navigateDestination(AdminDestination.Settings, onSettingsClick) },
            onProfile = { navigateDestination(AdminDestination.Profile, onProfileClick) },
            onSwitchTenant = switchTenantClick,
            onLockScreenClick = lockScreenClick,
            onLogoutConfirm = onLogout,
            onAddActionSelect = { action ->
                when (action) {
                    OwnerAddActionId.INCOMING_GOODS -> navigateDestination(AdminDestination.IncomingGoodsForm)
                    OwnerAddActionId.ADD_PRODUCT -> navigateDestination(AdminDestination.AddProduct, onProductsClick)
                    OwnerAddActionId.ADD_CUSTOMER -> navigateDestination(AdminDestination.CustomerForm)
                    OwnerAddActionId.ADD_SUPPLIER -> navigateDestination(AdminDestination.SupplierForm)
                    OwnerAddActionId.STOCK_OPNAME -> navigateDestination(AdminDestination.StockOpnameForm)
                }
            },
            onNotificationClick = { item ->
                if (settingsDataSource != null && tenantId.isNotBlank()) {
                    coroutineScope.launch {
                        val updated = readFingerprints.toMutableMap().apply {
                            put(item.id, item.fingerprint)
                        }
                        settingsDataSource.setOwnerNotificationReadFingerprints(tenantId, updated)
                    }
                }
                when (item.destination) {
                    OwnerNotificationDestination.LOW_STOCK -> navigateDestination(AdminDestination.ProductsRestock, onProductsClick)
                    OwnerNotificationDestination.RECEIVABLES_OVERDUE -> onReceivablesClick()
                    OwnerNotificationDestination.PAYABLES_OVERDUE -> onSupplierDebtsClick()
                    OwnerNotificationDestination.CASH_SESSIONS -> onCashReconciliationClick()
                    OwnerNotificationDestination.DEVICE_SETTINGS ->
                        navigateDestination(AdminDestination.DeviceSettings, onDeviceSettingsClick)
                }
            },
            onMarkAllNotificationsRead = {
                if (settingsDataSource != null && tenantId.isNotBlank()) {
                    coroutineScope.launch {
                        settingsDataSource.setOwnerNotificationReadFingerprints(
                            tenantId = tenantId,
                            map = OwnerNotificationsBuilder.fingerprintMapForAll(mappedState.notifications),
                        )
                    }
                }
            },
            onDismissError = dashboardViewModel::clearError,
            onRetryError = dashboardViewModel::refresh,
        )
    }
}

@Composable
fun DashboardScreen(
    state: DashboardUiState,
    onPeriodChange: (Period, Pair<Long, Long>?) -> Unit,
    onToggleHidden: () -> Unit,
    onQuickAction: (QuickActionType) -> Unit = {},
    onTileClick: (DashboardTileType) -> Unit,
    onSeeAll: () -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    onProfile: () -> Unit,
    modifier: Modifier = Modifier,
    role: String = "OWNER",
    isLandscapeSidebarCollapsed: Boolean = false,
    onToggleLandscapeSidebarCollapsed: () -> Unit = {},
    onTodaySalesClick: () -> Unit = onSeeAll,
    onMonthSalesClick: () -> Unit = { onQuickAction(QuickActionType.LAPORAN) },
    onSettingsClick: () -> Unit = {},
    onSwitchTenant: (() -> Unit)? = null,
    onLockScreenClick: (() -> Unit)? = null,
    onLogoutConfirm: () -> Unit = {},
    onAddActionSelect: (OwnerAddActionId) -> Unit = {},
    onNotificationClick: (OwnerNotificationItem) -> Unit = {},
    onMarkAllNotificationsRead: () -> Unit = {},
    onDismissError: () -> Unit = {},
    onRetryError: () -> Unit = {},
    onSyncReviewsClick: () -> Unit = {},
    onOnboardingClick: () -> Unit = {},
    onPayablesClick: () -> Unit = {},
    onCashSessionsClick: () -> Unit = {},
) {
    DashboardScreenContent(
        state = state,
        role = role,
        isLandscapeSidebarCollapsed = isLandscapeSidebarCollapsed,
        onToggleLandscapeSidebarCollapsed = onToggleLandscapeSidebarCollapsed,
        onPeriodChange = onPeriodChange,
        onToggleHidden = onToggleHidden,
        onTileClick = onTileClick,
        onSeeAll = onSeeAll,
        onTodaySalesClick = onTodaySalesClick,
        onMonthSalesClick = onMonthSalesClick,
        onNavSelect = onNavSelect,
        onSettingsClick = onSettingsClick,
        onProfile = onProfile,
        onSwitchTenant = onSwitchTenant,
        onLockScreenClick = onLockScreenClick,
        onLogoutConfirm = onLogoutConfirm,
        onAddActionSelect = onAddActionSelect,
        onNotificationClick = onNotificationClick,
        onMarkAllNotificationsRead = onMarkAllNotificationsRead,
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
    onTileClick: (DashboardTileType) -> Unit,
    onSeeAll: () -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    onProfile: () -> Unit,
    modifier: Modifier = Modifier,
    role: String = "OWNER",
    isLandscapeSidebarCollapsed: Boolean = false,
    onToggleLandscapeSidebarCollapsed: () -> Unit = {},
    onTodaySalesClick: () -> Unit = onSeeAll,
    onMonthSalesClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
    onSwitchTenant: (() -> Unit)? = null,
    onLockScreenClick: (() -> Unit)? = null,
    onLogoutConfirm: () -> Unit = {},
    onAddActionSelect: (OwnerAddActionId) -> Unit = {},
    onNotificationClick: (OwnerNotificationItem) -> Unit = {},
    onMarkAllNotificationsRead: () -> Unit = {},
    onDismissError: () -> Unit = {},
    onRetryError: () -> Unit = {},
    onSyncReviewsClick: () -> Unit = {},
    onOnboardingClick: () -> Unit = {},
    onPayablesClick: () -> Unit = {},
    onCashSessionsClick: () -> Unit = {},
    scrollState: ScrollState? = null,
    initialDrawerOpen: Boolean = false,
    initialNotificationsOpen: Boolean = false,
    colors: DagaraColorTokens = rememberDagaraColors(),
) {
    val bodyScrollState = scrollState ?: rememberScrollState()
    val density = LocalDensity.current
    val shadowThresholdPx = with(density) { 4.dp.toPx() }
    val collapsedTitleThresholdPx = with(density) { 48.dp.toPx() }

    var showDateRangeDialog by remember { mutableStateOf(false) }
    var showNotifications by rememberSaveable(initialNotificationsOpen) {
        mutableStateOf(initialNotificationsOpen)
    }
    var showAddActionSheet by rememberSaveable { mutableStateOf(false) }
    var bellAnchorBounds by remember { mutableStateOf<IntRect?>(null) }

    LaunchedEffect(bodyScrollState.value) {
        if (bodyScrollState.value > shadowThresholdPx && showNotifications) {
            showNotifications = false
        }
    }

    val dateText = remember(state.businessDateText) {
        state.businessDateText.ifBlank { formatIndonesianFullDate(null) }
    }
    val hasUnread = remember(state.notifications) { state.notifications.any { !it.isRead } }
    val hasAddActions = remember(role) { buildOwnerAddActions(role).isNotEmpty() }

    Box(modifier = modifier.fillMaxSize()) {
        OwnerBerandaShell(
            userName = state.userName,
            role = role,
            storeName = state.storeName,
            activeSidebarItem = OwnerSidebarActiveItem.BERANDA,
            activeBottomTab = DashboardNavDestination.BERANDA,
            headerTitle = "Beranda",
            headerSubtitleTablet = "Halo, ${state.userName} · $dateText",
            isScrolled = bodyScrollState.value > shadowThresholdPx,
            showCollapsedTitleOnPhone = bodyScrollState.value > collapsedTitleThresholdPx,
            isPrinterConfigured = state.isPrinterConfigured,
            hasUnreadNotifications = hasUnread,
            showPrimaryAddAction = hasAddActions,
            isLandscapeSidebarCollapsed = isLandscapeSidebarCollapsed,
            onToggleLandscapeSidebarCollapsed = onToggleLandscapeSidebarCollapsed,
            onBellClick = { showNotifications = !showNotifications },
            onBellAnchorChanged = { bellAnchorBounds = it },
            onAddClick = { showAddActionSheet = true },
            onSwitchTenant = onSwitchTenant,
            onSelectPrimaryTab = onNavSelect,
            onSettingsClick = onSettingsClick,
            onLockScreenClick = onLockScreenClick,
            onProfileClick = onProfile,
            onLogoutConfirm = onLogoutConfirm,
            initialDrawerOpen = initialDrawerOpen,
            colors = colors,
            overlayContent = { layoutMode ->
                OwnerNotificationDropdownOverlay(
                    visible = showNotifications,
                    anchorBounds = bellAnchorBounds,
                    notifications = state.notifications,
                    colors = colors,
                    onDismiss = { showNotifications = false },
                    onMarkAllRead = onMarkAllNotificationsRead,
                    onNotificationClick = { item ->
                        showNotifications = false
                        onNotificationClick(item)
                    },
                )

                OwnerAddActionSheet(
                    visible = showAddActionSheet,
                    role = role,
                    isPhone = layoutMode == OwnerBerandaLayoutMode.PHONE,
                    colors = colors,
                    onDismiss = { showAddActionSheet = false },
                    onSelectAction = onAddActionSelect,
                )
            },
        ) { layoutMode, contentBottomPadding ->
            val isPhone = layoutMode == OwnerBerandaLayoutMode.PHONE
            val isTablet = !isPhone
            val isTabletLandscape = layoutMode == OwnerBerandaLayoutMode.TABLET_LANDSCAPE
            val horizontalPad = if (isPhone) OwnerBerandaDimens.tepiHP else OwnerBerandaDimens.tepiTablet
            val sectionGap = if (isPhone) OwnerBerandaDimens.antarBagianHP else OwnerBerandaDimens.antarBagianTablet

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(bodyScrollState)
                    .padding(
                        PaddingValues(
                            start = horizontalPad,
                            end = horizontalPad,
                            top = if (isPhone) 4.dp else 12.dp,
                            bottom = contentBottomPadding + 16.dp,
                        )
                    )
                    .testTag("owner-beranda-scroll"),
            ) {
                // Sapaan besar HP ikut tergulir (Putaran 16)
                if (isPhone) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 20.dp)
                            .testTag("owner-beranda-greeting"),
                    ) {
                        Text(
                            text = "Halo, ${state.userName}",
                            style = berandaTextStyle(
                                fontSize = 28.sp,
                                lineHeight = 36.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.teks,
                                letterSpacing = (-0.5).sp,
                            ),
                            modifier = Modifier.semantics { heading() },
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = dateText,
                            style = berandaTextStyle(
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                color = colors.teksKedua,
                            ),
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(sectionGap)) {
                    OwnerNetSalesCard(
                        state = state,
                        isTabletLandscape = isTabletLandscape,
                        isTablet = isTablet,
                        colors = colors,
                        onSelectPeriod = { period ->
                            if (period != state.period) {
                                onPeriodChange(period, null)
                            }
                        },
                        onOpenCalendar = { showDateRangeDialog = true },
                        onToggleHidden = onToggleHidden,
                    )

                    OwnerAttentionSection(
                        state = state,
                        colors = colors,
                        onReceivablesClick = { onTileClick(DashboardTileType.PIUTANG_AKTIF) },
                        onStockClick = { onTileClick(DashboardTileType.STOK_KRITIS) },
                        onSyncReviewsClick = onSyncReviewsClick,
                        onOnboardingClick = onOnboardingClick,
                    )

                    state.v1Summary?.let { summary ->
                        OwnerSummaryCardsSection(
                            summary = summary,
                            openSessionsCashIn = state.openSessionsCashIn,
                            balanceHidden = state.balanceHidden,
                            isTablet = isTablet,
                            colors = colors,
                            onTodaySalesClick = onTodaySalesClick,
                            onMonthSalesClick = onMonthSalesClick,
                            onReceivablesClick = { onTileClick(DashboardTileType.PIUTANG_AKTIF) },
                            onPayablesClick = onPayablesClick,
                            onCashSessionsClick = onCashSessionsClick,
                            onLowStockClick = { onTileClick(DashboardTileType.STOK_KRITIS) },
                        )
                    }

                    if (isTabletLandscape) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(24.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            OwnerSalesTrendLineCard(
                                chart = state.chart,
                                balanceHidden = state.balanceHidden,
                                isLoading = state.isLoading,
                                colors = colors,
                                modifier = Modifier.weight(1.15f),
                            )
                            OwnerRecentTransactionsCard(
                                recent = state.recent,
                                balanceHidden = state.balanceHidden,
                                isLoading = state.isLoading,
                                colors = colors,
                                onSeeAll = onSeeAll,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    } else {
                        OwnerSalesTrendLineCard(
                            chart = state.chart,
                            balanceHidden = state.balanceHidden,
                            isLoading = state.isLoading,
                            colors = colors,
                        )
                        OwnerRecentTransactionsCard(
                            recent = state.recent,
                            balanceHidden = state.balanceHidden,
                            isLoading = state.isLoading,
                            colors = colors,
                            onSeeAll = onSeeAll,
                        )
                    }
                }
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
                .padding(start = 16.dp, end = 16.dp, bottom = 96.dp),
        )

        if (showDateRangeDialog) {
            OwnerCustomDateRangeDialog(
                initialRange = state.customRange,
                colors = colors,
                onDismiss = { showDateRangeDialog = false },
                onConfirm = { startMillis, endMillis ->
                    showDateRangeDialog = false
                    onPeriodChange(Period.KUSTOM, startMillis to endMillis)
                },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OwnerCustomDateRangeDialog(
    initialRange: Pair<Long, Long>?,
    colors: DagaraColorTokens,
    onDismiss: () -> Unit,
    onConfirm: (Long, Long) -> Unit,
) {
    val pickerState = rememberDateRangePickerState(
        initialSelectedStartDateMillis = initialRange?.first,
        initialSelectedEndDateMillis = initialRange?.second,
    )
    val startMillis = pickerState.selectedStartDateMillis
    val endMillis = pickerState.selectedEndDateMillis
    val canConfirm = startMillis != null && endMillis != null

    DatePickerDialog(
        onDismissRequest = onDismiss,
        colors = DatePickerDefaults.colors(containerColor = colors.permukaan),
        confirmButton = {
            TextButton(
                enabled = canConfirm,
                onClick = {
                    if (startMillis != null && endMillis != null) {
                        onConfirm(startMillis, endMillis)
                    }
                },
            ) {
                Text(
                    text = "Terapkan",
                    style = berandaTextStyle(
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (canConfirm) colors.hijau else colors.teks.copy(alpha = 0.38f),
                    ),
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = "Batal",
                    style = berandaTextStyle(
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.teks,
                    ),
                )
            }
        },
    ) {
        DateRangePicker(
            state = pickerState,
            title = {
                Text(
                    text = "Pilih rentang tanggal",
                    style = berandaTextStyle(
                        fontSize = 14.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.teksKedua,
                    ),
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp),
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
                    style = berandaTextStyle(
                        fontSize = 20.sp,
                        lineHeight = 26.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.teks,
                        tabularNumbers = true,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp),
                )
            },
            showModeToggle = false,
            colors = DatePickerDefaults.colors(
                containerColor = colors.permukaan,
                titleContentColor = colors.teksKedua,
                headlineContentColor = colors.teks,
                weekdayContentColor = colors.teksKedua,
                subheadContentColor = colors.teksKedua,
                navigationContentColor = colors.teks,
                yearContentColor = colors.teks,
                currentYearContentColor = colors.hijau,
                selectedYearContainerColor = colors.tombol,
                selectedYearContentColor = colors.teksTombol,
                dayContentColor = colors.teks,
                disabledDayContentColor = colors.teksKedua.copy(alpha = 0.4f),
                selectedDayContainerColor = colors.tombol,
                selectedDayContentColor = colors.teksTombol,
                todayDateBorderColor = colors.hijau,
                todayContentColor = colors.hijau,
                dayInSelectionRangeContainerColor = colors.latarHijau,
                dayInSelectionRangeContentColor = colors.teks,
            ),
        )
    }
}

internal fun AdminDashboardUiState.toDashboardUiState(
    rawName: String,
    balanceHidden: Boolean,
    synced: Boolean,
    storeName: String = "",
    isPrinterConfigured: Boolean = false,
    role: String = "OWNER",
    readFingerprints: Map<String, String> = emptyMap(),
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

    // Tanpa angka periode terpilih (sedang dimuat / gagal) kartu tampil "—", bukan angka periode lain.
    // Hari boleh memakai dashboard.today selama tidak sedang memuat ulang.
    val netSalesUnavailable = financialTotals == null && (period != Period.HARI || isLoading)
    val netSales = financialTotals?.netRevenue?.toDouble()
        ?: metrics?.totalRevenueToday?.toDouble()
        ?: 0.0
    val prevSales = previousPeriodNetRevenue
    val deltaPercent = if (!netSalesUnavailable && !previousPeriodUnavailable && prevSales != null && prevSales > 0.0) {
        ((netSales - prevSales) / prevSales) * 100.0
    } else {
        null
    }
    val deltaUnavailable = !isLoading && (previousPeriodUnavailable || netSalesUnavailable)

    val lowCount = metrics?.lowStockCount ?: 0L
    val stockStatus = if (lowCount > 0L) StockStatus.Critical(lowCount) else StockStatus.Safe

    val chartPoints = dailySalesTrend.toChartDayPoints()
    val recentUi = recentTransactions.map { it.toTransactionUi() }
    val notifications = OwnerNotificationsBuilder.build(
        dashboard = v1Dashboard,
        isPrinterConfigured = isPrinterConfigured,
        role = role,
        readFingerprints = readFingerprints,
    )

    return DashboardUiState(
        userName = displayName,
        storeName = storeName,
        businessDateText = formatIndonesianFullDate(v1Dashboard?.businessDate),
        period = period,
        customRange = customRange,
        balanceHidden = balanceHidden,
        netSales = netSales,
        netSalesUnavailable = netSalesUnavailable,
        deltaPercent = deltaPercent,
        deltaUnavailable = deltaUnavailable,
        transactionCount = financialTotals?.transactionCount ?: 0L,
        estimatedProfit = financialTotals?.grossProfit?.toDouble() ?: 0.0,
        // Catatan 1: /reports/dashboard & /reports/sales belum menyediakan total kas masuk
        // (pembayaran tunai/transfer/QRIS + pembayaran piutang); tampilkan "—" daripada totalBilled.
        cashIn = null,
        openSessionsCashIn = openCashSessionsCashIn?.toDouble(),
        receivables = metrics?.totalActiveReceivables?.toDouble() ?: 0.0,
        stockStatus = stockStatus,
        pendingSyncReviewCount = pendingSyncReviewCount,
        onboardingReady = onboardingStatus?.ready ?: true,
        onboardingCompletedRequired = onboardingStatus?.completedRequired ?: 0,
        onboardingTotalRequired = onboardingStatus?.totalRequired ?: 0,
        isPrinterConfigured = isPrinterConfigured,
        notifications = notifications,
        v1Summary = v1Dashboard,
        chart = chartPoints,
        recent = recentUi,
        synced = synced,
        isLoading = isLoading && metrics == null,
        error = error,
    )
}

private fun List<DailySalesSummaryDto>.toChartDayPoints(): List<DayPoint> {
    if (isEmpty()) return emptyList()
    // Jumlah hari mengikuti beranda-dagara.html: 5 hari terakhir.
    val lastFive = takeLast(5)
    return lastFive.mapIndexed { index, summary ->
        DayPoint(
            dateLabel = formatChartDateLabel(summary.date),
            revenue = summary.totalRevenue.toDouble(),
            isToday = index == lastFive.lastIndex,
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
        amount = total.toDouble(),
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

@Preview(name = "Beranda Pemilik - HP Terang (390x844)", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
fun OwnerDashboardPhoneReferencePreview() {
    val state = sampleReferenceDashboardState(recentCount = 5)
    CompositionLocalProvider(LocalDagaraColors provides LightDagaraColors) {
        DashboardScreen(
            state = state,
            onPeriodChange = { _, _ -> },
            onToggleHidden = {},
            onTileClick = {},
            onSeeAll = {},
            onNavSelect = {},
            onProfile = {},
        )
    }
}

@Preview(name = "Beranda Pemilik - HP Gelap (390x844)", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
fun OwnerDashboardPhoneDarkPreview() {
    val state = sampleReferenceDashboardState(recentCount = 5)
    CompositionLocalProvider(LocalDagaraColors provides DarkDagaraColors) {
        DashboardScreen(
            state = state,
            onPeriodChange = { _, _ -> },
            onToggleHidden = {},
            onTileClick = {},
            onSeeAll = {},
            onNavSelect = {},
            onProfile = {},
        )
    }
}

@Preview(name = "Beranda Pemilik - Tablet Mendatar (1180x820)", widthDp = 1180, heightDp = 820, showBackground = true)
@Composable
fun OwnerDashboardTabletReferencePreview() {
    val state = sampleReferenceDashboardState(recentCount = 5)
    CompositionLocalProvider(LocalDagaraColors provides LightDagaraColors) {
        DashboardScreen(
            state = state,
            onPeriodChange = { _, _ -> },
            onToggleHidden = {},
            onTileClick = {},
            onSeeAll = {},
            onNavSelect = {},
            onProfile = {},
        )
    }
}
