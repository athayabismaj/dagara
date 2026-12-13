package com.tbterminal.app.ui.dashboard.owner

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tbterminal.app.data.costing.MovingAverageCalculator
import com.tbterminal.app.data.repository.InventoryRepository
import com.tbterminal.app.data.repository.RepositoryResult
import com.tbterminal.app.data.repository.SyncMonitoringRepository
import com.tbterminal.app.ui.auth.AlertType
import com.tbterminal.app.ui.auth.AppAlert
import com.tbterminal.app.ui.components.RefreshableContent
import com.tbterminal.app.ui.dashboard.admin.AdminDestination
import com.tbterminal.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import com.tbterminal.app.ui.dashboard.loadAllProductStocks
import com.tbterminal.app.ui.theme.OwnerPageBg
import com.tbterminal.app.ui.theme.OwnerTabletSheetBg
import com.tbterminal.app.ui.theme.SurfaceWhite
import com.tbterminal.app.ui.theme.TbterminalappTheme
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

@Composable
internal fun OwnerStokRoute(
    inventoryRepository: InventoryRepository,
    syncMonitoringRepository: SyncMonitoringRepository?,
    name: String = "Owner",
    role: String = "owner",
    onLogout: () -> Unit = {},
    onAddProductClick: () -> Unit,
    onProductsClick: () -> Unit,
    onPriceManagementClick: () -> Unit,
    onStockReportClick: () -> Unit,
    onStockOpnameClick: () -> Unit,
    onCategoriesClick: () -> Unit,
    onUnitsClick: () -> Unit,
    onFallbackDashboard: () -> Unit,
    onFallbackTransactions: () -> Unit,
    onFallbackFinance: () -> Unit,
    onFallbackMenu: () -> Unit
) {
    var balanceHidden by rememberSaveable { mutableStateOf(false) }
    var showAccountSheet by rememberSaveable { mutableStateOf(false) }
    var refreshTrigger by rememberSaveable { mutableIntStateOf(0) }
    var uiState by remember { mutableStateOf(StokUiState(loading = true)) }
    val accountContext = rememberOwnerAccountContextState()
    val displayName = remember(name) { normalizeOwnerDisplayName(name) }

    LaunchedEffect(inventoryRepository, refreshTrigger) {
        uiState = uiState.copy(loading = true, error = null)
        coroutineScope {
            val stockDeferred = async { runCatching { loadAllProductStocks(inventoryRepository) } }
            val categoriesDeferred = async { runCatching { inventoryRepository.getCategories() } }
            val unitsDeferred = async { runCatching { inventoryRepository.getUnits() } }

            val stockRes = stockDeferred.await().getOrNull()
            val catRes = categoriesDeferred.await().getOrNull()
            val unitRes = unitsDeferred.await().getOrNull()

            var assetValuation = uiState.totalAssetValuation
            var hasHppValuation = uiState.hasHppValuation
            var totalProducts = uiState.totalProductsCount
            var lowStockCount = uiState.lowStockCount
            var totalCategories = uiState.totalCategoriesCount
            var totalUnits = uiState.totalUnitsCount

            if (stockRes is RepositoryResult.Success) {
                val aggregate = stockRes.data
                val products = aggregate.products
                val valuation = MovingAverageCalculator.calculateInventoryValuation(products)
                assetValuation = valuation.totalValuation.toDouble()
                hasHppValuation = products.any { it.effectiveAvgCost != null }
                lowStockCount = products.count { it.isActive && it.quantity <= it.minStock }
                totalProducts = aggregate.totalProducts
            }

            if (catRes is RepositoryResult.Success) {
                totalCategories = catRes.data.size
            }

            if (unitRes is RepositoryResult.Success) {
                totalUnits = unitRes.data.size
            }

            val repoResults = listOfNotNull(stockRes, catRes, unitRes)
            val firstError = repoResults.filterIsInstance<RepositoryResult.Error>().firstOrNull()?.message
                ?: repoResults.filterIsInstance<RepositoryResult.Exception>().firstOrNull()
                    ?.let { "Gagal memuat data stok." }

            uiState = uiState.copy(
                totalAssetValuation = assetValuation,
                hasHppValuation = hasHppValuation,
                totalProductsCount = totalProducts,
                lowStockCount = lowStockCount,
                totalCategoriesCount = totalCategories,
                totalUnitsCount = totalUnits,
                loading = false,
                error = firstError
            )
        }
    }

    LaunchedEffect(syncMonitoringRepository) {
        syncMonitoringRepository?.observeSnapshot()?.collect { snapshot ->
            val (statusText, healthy) = when {
                snapshot.totalFailed > 0 -> "${snapshot.totalFailed} Gagal" to false
                snapshot.totalPending > 0 || snapshot.totalSyncing > 0 ->
                    "${snapshot.totalPending + snapshot.totalSyncing} Menunggu" to false
                else -> "Tersinkron" to true
            }
            uiState = uiState.copy(syncStatusText = statusText, isSyncHealthy = healthy)
        }
    }

    val destinationNavigator = LocalAdminDestinationNavigator.current
    fun navigateDest(dest: AdminDestination, fallback: () -> Unit) {
        destinationNavigator?.invoke(dest) ?: fallback()
    }

    val handleAction: (StokActionId) -> Unit = { action ->
        when (action) {
            StokActionId.ADD_PRODUCT -> navigateDest(AdminDestination.AddProduct, onAddProductClick)
            StokActionId.PRODUCTS_STOCK -> navigateDest(AdminDestination.Products, onProductsClick)
            StokActionId.PRODUCT_PRICES -> navigateDest(AdminDestination.PriceManagement, onPriceManagementClick)
            StokActionId.STOCK_CARD -> navigateDest(AdminDestination.StockReport, onStockReportClick)
            StokActionId.ADJUST_STOCK -> navigateDest(AdminDestination.StockOpname, onStockOpnameClick)
            StokActionId.CATEGORIES -> navigateDest(AdminDestination.ProductCategories, onCategoriesClick)
            StokActionId.UNITS -> navigateDest(AdminDestination.ProductUnits, onUnitsClick)
        }
    }

    OwnerAccountPopoverContainer(
        showSheet = showAccountSheet,
        userName = displayName,
        role = role,
        offlineStatus = accountContext.offlineStatus,
        devicePreferences = accountContext.devicePreferences,
        onDismiss = { showAccountSheet = false },
        onNavigate = ::navigateDest,
        onLogout = onLogout
    ) {
        RefreshableContent(
            isRefreshing = uiState.loading,
            onRefresh = { refreshTrigger++ },
            modifier = Modifier.fillMaxSize()
        ) {
            StokScreen(
                state = uiState.copy(
                    userName = displayName,
                    synced = accountContext.isSynced && uiState.isSyncHealthy,
                    balanceHidden = balanceHidden
                ),
                onToggleHidden = { balanceHidden = !balanceHidden },
                onActionClick = handleAction,
                onNavSelect = { nav ->
                    when (nav) {
                        DashboardNavDestination.BERANDA -> navigateDest(AdminDestination.Dashboard, onFallbackDashboard)
                        DashboardNavDestination.TRANSAKSI ->
                            navigateDest(AdminDestination.TransactionsHub, onFallbackTransactions)
                        DashboardNavDestination.KEUANGAN -> navigateDest(AdminDestination.FinanceHub, onFallbackFinance)
                        DashboardNavDestination.STOK -> Unit
                        DashboardNavDestination.MENU -> navigateDest(AdminDestination.MoreHub, onFallbackMenu)
                    }
                },
                onProfile = { showAccountSheet = true },
                onDismissError = { uiState = uiState.copy(error = null) },
                onRetryError = { refreshTrigger++ }
            )
        }
    }
}

@Composable
fun StokScreen(
    state: StokUiState,
    onToggleHidden: () -> Unit,
    onActionClick: (StokActionId) -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    modifier: Modifier = Modifier,
    onProfile: () -> Unit = {},
    onDismissError: () -> Unit = {},
    onRetryError: () -> Unit = {}
) {
    StokScreenContent(
        state = state,
        onToggleHidden = onToggleHidden,
        onActionClick = onActionClick,
        onNavSelect = onNavSelect,
        modifier = modifier,
        onProfile = onProfile,
        onDismissError = onDismissError,
        onRetryError = onRetryError
    )
}

@Composable
internal fun StokScreenContent(
    state: StokUiState,
    onToggleHidden: () -> Unit,
    onActionClick: (StokActionId) -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    modifier: Modifier = Modifier,
    onProfile: () -> Unit = {},
    onDismissError: () -> Unit = {},
    onRetryError: () -> Unit = {},
    phoneScrollState: ScrollState? = null,
    initialPhoneHeaderCollapsed: Boolean = false
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(SurfaceWhite)
    ) {
        val isTablet = maxWidth >= 600.dp

        if (isTablet) {
            TabletStokLayout(
                state = state,
                onToggleHidden = onToggleHidden,
                onActionClick = onActionClick,
                onNavSelect = onNavSelect,
                onProfile = onProfile
            )
        } else {
            PhoneStokLayout(
                state = state,
                onToggleHidden = onToggleHidden,
                onActionClick = onActionClick,
                onNavSelect = onNavSelect,
                onProfile = onProfile,
                scrollState = phoneScrollState ?: rememberScrollState(),
                initialHeaderCollapsed = initialPhoneHeaderCollapsed
            )
        }

        AppAlert(
            type = AlertType.Error,
            title = "Gagal memuat stok",
            message = state.error.orEmpty(),
            actionLabel = "Coba lagi",
            isRetrying = state.loading,
            onAction = onRetryError,
            onDismiss = onDismissError,
            visible = !state.error.isNullOrBlank(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 16.dp, end = 16.dp, bottom = if (isTablet) 24.dp else 96.dp)
        )
    }
}

@Composable
private fun PhoneStokLayout(
    state: StokUiState,
    onToggleHidden: () -> Unit,
    onActionClick: (StokActionId) -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    onProfile: () -> Unit,
    scrollState: ScrollState = rememberScrollState(),
    initialHeaderCollapsed: Boolean = false
) {
    val groups = remember(
        state.totalProductsCount,
        state.lowStockCount,
        state.totalCategoriesCount,
        state.totalUnitsCount
    ) { buildStokMenuGroups(state) }

    val statsItems = remember(
        state.loading,
        state.totalProductsCount,
        state.lowStockCount,
        state.syncStatusText,
        state.isSyncHealthy
    ) { buildStokHeaderStats(state, onActionClick) }

    val displayAssetText = when {
        state.loading -> "—"
        state.balanceHidden -> "Rp ••••••"
        else -> formatRupiahSpaced(state.totalAssetValuation)
    }

    GreenCollapsingHeader(
        expandedTitle = "Stok",
        collapsedTitle = "Stok",
        expandedTitleFontSize = 24.sp,
        collapsedTitleFontSize = 20.sp,
        scrollState = scrollState,
        initialCollapsed = initialHeaderCollapsed,
        heroTopPadding = 12.dp,
        heroBottomPadding = 32.dp,
        sheetBackgroundColor = OwnerPageBg,
        avatar = { avatarSize ->
            GreenHeaderAvatar(
                userName = state.userName,
                synced = state.synced,
                avatarSize = avatarSize,
                onClick = onProfile
            )
        },
        summaryContent = {
            if (state.loading || state.hasHppValuation) {
                GreenHeaderSummaryBlock(
                    label = "Total nilai aset (HPP)",
                    value = displayAssetText,
                    balanceHidden = state.balanceHidden,
                    onToggleHidden = onToggleHidden,
                    isLoading = state.loading,
                    isTablet = false,
                    valueTestTag = "stok-hero-valuation",
                    statusPill = {
                        StokStatusPill(
                            lowStockCount = state.lowStockCount,
                            isTablet = false,
                            modifier = Modifier.testTag("stok-status-pill")
                        )
                    }
                )
            } else {
                StokStatusPill(
                    lowStockCount = state.lowStockCount,
                    isTablet = false,
                    modifier = Modifier.testTag("stok-status-pill")
                )
            }
        },
        statsContent = {
            GreenHeaderStatsCard(
                items = statsItems,
                verticalPadding = 16.dp,
                columnHorizontalPadding = 10.dp
            )
        },
        floatingAction = {
            OwnerSecondaryFloatingAddPill(
                visible = true,
                label = "Tambah produk",
                contentDescription = "Tambah produk",
                testTag = "stok-floating-cta",
                bottomPadding = 96.dp,
                onClick = { onActionClick(StokActionId.ADD_PRODUCT) }
            )
        },
        bottomBar = {
            OwnerPhoneBottomNav(
                activeDestination = state.selectedNav,
                onNavSelect = onNavSelect
            )
        }
    ) {
        groups.forEachIndexed { index, group ->
            if (index > 0) {
                Spacer(modifier = Modifier.height(32.dp))
            }
            StokMenuSection(
                group = group,
                isTablet = false,
                onActionClick = onActionClick
            )
        }
    }
}

@Composable
private fun TabletStokLayout(
    state: StokUiState,
    onToggleHidden: () -> Unit,
    onActionClick: (StokActionId) -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    onProfile: () -> Unit
) {
    val groups = remember(
        state.totalProductsCount,
        state.lowStockCount,
        state.totalCategoriesCount,
        state.totalUnitsCount
    ) { buildStokMenuGroups(state) }

    val statsItems = remember(
        state.loading,
        state.totalProductsCount,
        state.lowStockCount,
        state.syncStatusText,
        state.isSyncHealthy
    ) { buildStokHeaderStats(state, onActionClick) }

    val displayAssetText = if (state.balanceHidden) "Rp ••••••" else formatRupiahSpaced(state.totalAssetValuation)

    GreenTabletSplitScaffold(
        navRail = {
            OwnerTabletNavRail(
                activeDestination = state.selectedNav,
                onNavSelect = onNavSelect
            )
        },
        title = "Stok",
        titleFontSize = 20.sp,
        avatar = {
            GreenHeaderAvatar(
                userName = state.userName,
                synced = state.synced,
                avatarSize = 40.dp,
                onClick = onProfile
            )
        },
        summaryAtBottom = true,
        summaryContent = {
            if (state.loading || state.hasHppValuation) {
                GreenHeaderSummaryBlock(
                    label = "Total nilai aset (HPP)",
                    value = displayAssetText,
                    balanceHidden = state.balanceHidden,
                    onToggleHidden = onToggleHidden,
                    isLoading = state.loading,
                    isTablet = true,
                    valueTestTag = "stok-hero-valuation",
                    statusPill = {
                        StokStatusPill(
                            lowStockCount = state.lowStockCount,
                            isTablet = true,
                            modifier = Modifier.testTag("stok-status-pill")
                        )
                    }
                )
            } else {
                StokStatusPill(
                    lowStockCount = state.lowStockCount,
                    isTablet = true,
                    modifier = Modifier.testTag("stok-status-pill")
                )
            }
        },
        statsContent = {
            GreenHeaderStatsCard(
                items = statsItems,
                verticalPadding = 14.dp,
                columnHorizontalPadding = 10.dp
            )
        },
        sheetBackgroundColor = OwnerTabletSheetBg,
        sheetTopPadding = 36.dp
    ) {
        StokAddProductButton(
            onClick = { onActionClick(StokActionId.ADD_PRODUCT) }
        )

        Spacer(modifier = Modifier.height(24.dp))

        groups.forEachIndexed { index, group ->
            if (index > 0) {
                Spacer(modifier = Modifier.height(24.dp))
            }
            StokMenuSection(
                group = group,
                isTablet = true,
                onActionClick = onActionClick
            )
        }
    }
}

@Preview(
    name = "Owner Stok - Ponsel Terbuka (412x915)",
    widthDp = 412,
    heightDp = 915,
    showBackground = true
)
@Composable
fun OwnerStokPhonePreview() {
    TbterminalappTheme {
        StokScreen(
            state = sampleReferenceStokState(),
            onToggleHidden = {},
            onActionClick = {},
            onNavSelect = {}
        )
    }
}

@Preview(
    name = "Owner Stok - Ponsel Scrolled (412x915)",
    widthDp = 412,
    heightDp = 915,
    showBackground = true
)
@Composable
fun OwnerStokPhoneScrolledPreview() {
    TbterminalappTheme {
        StokScreenContent(
            state = sampleReferenceStokState(),
            onToggleHidden = {},
            onActionClick = {},
            onNavSelect = {},
            initialPhoneHeaderCollapsed = true
        )
    }
}

@Preview(
    name = "Owner Stok - Tablet (1024x768)",
    widthDp = 1024,
    heightDp = 768,
    showBackground = true
)
@Composable
fun OwnerStokTabletPreview() {
    TbterminalappTheme {
        StokScreen(
            state = sampleReferenceStokState(),
            onToggleHidden = {},
            onActionClick = {},
            onNavSelect = {}
        )
    }
}
