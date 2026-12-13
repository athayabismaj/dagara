package com.tbterminal.app.ui.dashboard.owner

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.tbterminal.app.data.repository.CashReconciliationRepository
import com.tbterminal.app.data.repository.PurchasingRepository
import com.tbterminal.app.data.repository.RepositoryResult
import com.tbterminal.app.data.repository.v1.ReportsRepository
import com.tbterminal.app.navigation.AppAccessPolicy
import com.tbterminal.app.navigation.AppCapability
import com.tbterminal.app.ui.auth.AlertType
import com.tbterminal.app.ui.auth.AppAlert
import com.tbterminal.app.ui.components.RefreshableContent
import com.tbterminal.app.ui.dashboard.admin.AdminDestination
import com.tbterminal.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import com.tbterminal.app.ui.theme.OwnerPageBg
import com.tbterminal.app.ui.theme.OwnerTabletSheetBg
import com.tbterminal.app.ui.theme.SurfaceWhite
import com.tbterminal.app.ui.theme.TbterminalappTheme
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

@Composable
internal fun OwnerTransaksiRoute(
    reportsRepository: ReportsRepository,
    cashReconciliationRepository: CashReconciliationRepository,
    purchasingRepository: PurchasingRepository,
    name: String = "Owner",
    role: String = "owner",
    onLogout: () -> Unit = {},
    onNewSaleClick: () -> Unit,
    onNewPurchaseClick: () -> Unit,
    onSalesHistoryClick: () -> Unit,
    onPurchasesHistoryClick: () -> Unit,
    onSaleItemClick: (String) -> Unit,
    onPurchaseItemClick: (String) -> Unit,
    onFallbackDashboard: () -> Unit,
    onFallbackFinance: () -> Unit,
    onFallbackStock: () -> Unit,
    onFallbackMenu: () -> Unit
) {
    var selectedTab by rememberSaveable { mutableStateOf(TransaksiTab.PENJUALAN) }
    var balanceHidden by rememberSaveable { mutableStateOf(false) }
    var showAccountSheet by rememberSaveable { mutableStateOf(false) }
    var refreshTrigger by rememberSaveable { mutableIntStateOf(0) }
    var uiState by remember { mutableStateOf(TransaksiUiState(loading = true)) }
    val accountContext = rememberOwnerAccountContextState()
    val displayName = remember(name) { normalizeOwnerDisplayName(name) }

    LaunchedEffect(refreshTrigger) {
        uiState = uiState.copy(loading = true, error = null)
        val today = LocalDate.now()
        val monthStart = today.withDayOfMonth(1).toString()
        val todayIso = today.toString()

        coroutineScope {
            val dashboardDeferred = async { reportsRepository.getDashboardReport() }
            val salesDeferred = async {
                cashReconciliationRepository.getTransactions(page = 1, limit = 8, sessionId = null)
            }
            val purchasesDeferred = async {
                purchasingRepository.getPurchases(
                    page = 1,
                    limit = 20,
                    startDate = monthStart,
                    endDate = todayIso
                )
            }
            val unpaidDeferred = async {
                purchasingRepository.getPayables(page = 1, limit = 50, status = "belum_lunas")
            }
            val partialDeferred = async {
                purchasingRepository.getPayables(page = 1, limit = 50, status = "sebagian")
            }

            val dashboardResult = dashboardDeferred.await()
            val salesResult = salesDeferred.await()
            val purchasesResult = purchasesDeferred.await()
            val unpaidResult = unpaidDeferred.await()
            val partialResult = partialDeferred.await()

            val unpaidPurchaseIds = buildSet {
                if (unpaidResult is RepositoryResult.Success) {
                    addAll(unpaidResult.data.data.mapNotNull { it.purchaseId })
                }
                if (partialResult is RepositoryResult.Success) {
                    addAll(partialResult.data.data.mapNotNull { it.purchaseId })
                }
            }

            val firstError = listOf(dashboardResult, salesResult, purchasesResult)
                .filterIsInstance<RepositoryResult.Error>()
                .firstOrNull()
                ?.message
                ?: listOf(dashboardResult, salesResult, purchasesResult)
                    .filterIsInstance<RepositoryResult.Exception>()
                    .firstOrNull()
                    ?.let { "Gagal memuat data transaksi." }

            val salesSummary = if (dashboardResult is RepositoryResult.Success) {
                val todayMetrics = dashboardResult.data.today
                TransaksiSummary(
                    label = "Ringkasan penjualan",
                    periodChip = "Hari ini",
                    amount = todayMetrics.netSales,
                    footerLabel = "Total transaksi",
                    footerValue = "${todayMetrics.transactionCount} struk"
                )
            } else {
                uiState.sales
            }

            val mappedSales = when (salesResult) {
                is RepositoryResult.Success -> salesResult.data.data.map { tx ->
                    val shortCode = tx.receiptId.ifBlank { tx.id.takeLast(4).padStart(4, '0') }
                    val timePart = formatIsoTimeHm(tx.createdAt)
                    val method = tx.paymentMethods.firstOrNull()
                        ?.let(::formatPaymentMethodLabel)
                        ?: "Tunai"
                    val subtitle = if (timePart.isNotEmpty()) "$timePart · $method" else method
                    TransaksiItemUi(
                        id = tx.id,
                        title = shortCode,
                        subtitle = subtitle,
                        amount = tx.total.toLongAmount(),
                        kind = TransaksiItemKind.SALE,
                        unpaid = false
                    )
                }
                else -> uiState.salesItems
            }

            val (purchasesSummary, mappedPurchases) = when (purchasesResult) {
                is RepositoryResult.Success -> {
                    val page = purchasesResult.data
                    val monthTotal = page.data.fold(0L) { acc, item -> acc + item.total.toLongAmount() }
                    val summary = TransaksiSummary(
                        label = "Total pembelian bulan ini",
                        periodChip = "Bulan berjalan",
                        amount = monthTotal,
                        footerLabel = "Total faktur masuk",
                        footerValue = "${page.total} faktur"
                    )
                    val items = page.data.take(6).map { p ->
                        val invNo = p.invoiceNo?.takeIf { it.isNotBlank() }
                            ?: "#${p.id.takeLast(4).uppercase()}"
                        val title = if (invNo.startsWith("Faktur", ignoreCase = true)) invNo else "Faktur $invNo"
                        val isUnpaid = p.id in unpaidPurchaseIds
                        val dateLabel = formatIsoDayMonth(p.receivedAt.ifBlank { p.createdAt })
                        val statusLabel = if (isUnpaid) "Belum lunas" else "Lunas"
                        val subtitle = if (dateLabel.isNotEmpty()) "$dateLabel · $statusLabel" else statusLabel
                        TransaksiItemUi(
                            id = p.id,
                            title = title,
                            subtitle = subtitle,
                            amount = p.total.toLongAmount(),
                            kind = TransaksiItemKind.PURCHASE,
                            unpaid = isUnpaid
                        )
                    }
                    summary to items
                }
                else -> uiState.purchases to uiState.purchaseItems
            }

            uiState = uiState.copy(
                sales = salesSummary,
                purchases = purchasesSummary,
                salesItems = mappedSales,
                purchaseItems = mappedPurchases,
                loading = false,
                error = firstError
            )
        }
    }

    val destinationNavigator = LocalAdminDestinationNavigator.current
    fun navigateDest(dest: AdminDestination, fallback: () -> Unit) {
        destinationNavigator?.invoke(dest) ?: fallback()
    }

    var barangMasukSuccessToast by remember { mutableStateOf<String?>(null) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                OwnerBarangMasukToastBridge.consumePendingSuccess()?.let { msg ->
                    barangMasukSuccessToast = msg
                    refreshTrigger++
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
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
            TransaksiScreen(
                state = uiState.copy(
                    userName = displayName,
                    synced = accountContext.isSynced,
                    tab = selectedTab,
                    balanceHidden = balanceHidden,
                    canCreateSale = AppAccessPolicy.can(role, AppCapability.POS)
                ),
                onTabChange = { selectedTab = it },
                onToggleHidden = { balanceHidden = !balanceHidden },
                onPrimaryAction = { tab ->
                    if (tab == TransaksiTab.PENJUALAN) {
                        if (AppAccessPolicy.can(role, AppCapability.POS)) onNewSaleClick()
                    } else {
                        onNewPurchaseClick()
                    }
                },
                onSeeHistory = { tab ->
                    if (tab == TransaksiTab.PENJUALAN) onSalesHistoryClick() else onPurchasesHistoryClick()
                },
                onItemClick = { id ->
                    if (selectedTab == TransaksiTab.PENJUALAN) onSaleItemClick(id) else onPurchaseItemClick(id)
                },
                onNavSelect = { nav ->
                    when (nav) {
                        DashboardNavDestination.BERANDA -> navigateDest(AdminDestination.Dashboard, onFallbackDashboard)
                        DashboardNavDestination.TRANSAKSI -> Unit
                        DashboardNavDestination.KEUANGAN -> navigateDest(AdminDestination.FinanceHub, onFallbackFinance)
                        DashboardNavDestination.STOK -> navigateDest(AdminDestination.StockHub, onFallbackStock)
                        DashboardNavDestination.MENU -> navigateDest(AdminDestination.MoreHub, onFallbackMenu)
                    }
                },
                onProfile = { showAccountSheet = true },
                onDismissError = { uiState = uiState.copy(error = null) },
                onRetryError = { refreshTrigger++ }
            )
        }

        AppAlert(
            type = AlertType.Success,
            title = barangMasukSuccessToast.orEmpty(),
            message = "",
            onDismiss = { barangMasukSuccessToast = null },
            visible = barangMasukSuccessToast != null,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 16.dp, start = 20.dp, end = 20.dp)
                .zIndex(99f)
        )
    }
}

@Composable
fun TransaksiScreen(
    state: TransaksiUiState,
    onTabChange: (TransaksiTab) -> Unit,
    onToggleHidden: () -> Unit,
    onPrimaryAction: (TransaksiTab) -> Unit,
    onSeeHistory: (TransaksiTab) -> Unit,
    onItemClick: (String) -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    modifier: Modifier = Modifier,
    onProfile: () -> Unit = {},
    onDismissError: () -> Unit = {},
    onRetryError: () -> Unit = {}
) {
    TransaksiScreenContent(
        state = state,
        onTabChange = onTabChange,
        onToggleHidden = onToggleHidden,
        onPrimaryAction = onPrimaryAction,
        onSeeHistory = onSeeHistory,
        onItemClick = onItemClick,
        onNavSelect = onNavSelect,
        modifier = modifier,
        onProfile = onProfile,
        onDismissError = onDismissError,
        onRetryError = onRetryError
    )
}

@Composable
internal fun TransaksiScreenContent(
    state: TransaksiUiState,
    onTabChange: (TransaksiTab) -> Unit,
    onToggleHidden: () -> Unit,
    onPrimaryAction: (TransaksiTab) -> Unit,
    onSeeHistory: (TransaksiTab) -> Unit,
    onItemClick: (String) -> Unit,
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
            TabletTransaksiLayout(
                state = state,
                onTabChange = onTabChange,
                onToggleHidden = onToggleHidden,
                onPrimaryAction = onPrimaryAction,
                onSeeHistory = onSeeHistory,
                onItemClick = onItemClick,
                onNavSelect = onNavSelect,
                onProfile = onProfile
            )
        } else {
            PhoneTransaksiLayout(
                state = state,
                onTabChange = onTabChange,
                onToggleHidden = onToggleHidden,
                onPrimaryAction = onPrimaryAction,
                onSeeHistory = onSeeHistory,
                onItemClick = onItemClick,
                onNavSelect = onNavSelect,
                onProfile = onProfile,
                scrollState = phoneScrollState ?: rememberScrollState(),
                initialHeaderCollapsed = initialPhoneHeaderCollapsed
            )
        }

        AppAlert(
            type = AlertType.Error,
            title = "Gagal memuat transaksi",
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
private fun PhoneTransaksiLayout(
    state: TransaksiUiState,
    onTabChange: (TransaksiTab) -> Unit,
    onToggleHidden: () -> Unit,
    onPrimaryAction: (TransaksiTab) -> Unit,
    onSeeHistory: (TransaksiTab) -> Unit,
    onItemClick: (String) -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    onProfile: () -> Unit,
    scrollState: ScrollState = rememberScrollState(),
    initialHeaderCollapsed: Boolean = false
) {
    val activeSummary = if (state.tab == TransaksiTab.PENJUALAN) state.sales else state.purchases
    val activeItems = if (state.tab == TransaksiTab.PENJUALAN) state.salesItems else state.purchaseItems
    val showPrimaryCta = state.tab == TransaksiTab.PEMBELIAN || (state.tab == TransaksiTab.PENJUALAN && state.canCreateSale)

    GreenCollapsingHeader(
        expandedTitle = "Transaksi",
        collapsedTitle = "Transaksi",
        expandedTitleFontSize = 24.sp,
        collapsedTitleFontSize = 20.sp,
        scrollState = scrollState,
        initialCollapsed = initialHeaderCollapsed,
        pinnedBottomPaddingCollapsed = 12.dp,
        heroTopPadding = 20.dp,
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
        pinnedSubHeader = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, top = 8.dp, end = 16.dp)
            ) {
                TransaksiSegmentedControl(
                    selectedTab = state.tab,
                    onTabChange = onTabChange
                )
            }
        },
        summaryContent = {
            GreenHeaderSummaryBlock(
                label = activeSummary.label,
                value = if (state.balanceHidden) "Rp •••••" else formatRupiahIdr(activeSummary.amount),
                balanceHidden = state.balanceHidden,
                onToggleHidden = onToggleHidden,
                isLoading = state.loading,
                isTablet = false,
                statusPill = {
                    GreenHeaderStatusPill(
                        label = activeSummary.periodChip,
                        isTablet = false
                    )
                }
            )
        },
        statsContent = {
            GreenHeaderSingleStatCard(
                label = activeSummary.footerLabel,
                value = activeSummary.footerValue,
                isTablet = false,
                isLoading = state.loading
            )
        },
        floatingAction = if (showPrimaryCta) {
            {
                OwnerSecondaryFloatingAddPill(
                    visible = true,
                    label = if (state.tab == TransaksiTab.PENJUALAN) "Catat jual" else "Barang masuk",
                    contentDescription = if (state.tab == TransaksiTab.PENJUALAN) "Catat jual" else "Tambah barang masuk",
                    testTag = "transaksi-floating-cta",
                    icon = if (state.tab == TransaksiTab.PENJUALAN) OwnerIcons.Cart else OwnerIcons.Plus,
                    bottomPadding = 96.dp,
                    onClick = { onPrimaryAction(state.tab) }
                )
            }
        } else {
            null
        },
        bottomBar = {
            OwnerPhoneBottomNav(
                activeDestination = state.selectedNav,
                onNavSelect = onNavSelect
            )
        }
    ) {
        TransaksiActivitySectionHeader(
            tab = state.tab,
            isTablet = false,
            onSeeHistory = { onSeeHistory(state.tab) }
        )

        TransaksiActivityList(
            tab = state.tab,
            items = activeItems,
            loading = state.loading,
            isTablet = false,
            onItemClick = onItemClick
        )
    }
}

@Composable
private fun TabletTransaksiLayout(
    state: TransaksiUiState,
    onTabChange: (TransaksiTab) -> Unit,
    onToggleHidden: () -> Unit,
    onPrimaryAction: (TransaksiTab) -> Unit,
    onSeeHistory: (TransaksiTab) -> Unit,
    onItemClick: (String) -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    onProfile: () -> Unit
) {
    val activeSummary = if (state.tab == TransaksiTab.PENJUALAN) state.sales else state.purchases
    val activeItems = if (state.tab == TransaksiTab.PENJUALAN) state.salesItems else state.purchaseItems

    GreenTabletSplitScaffold(
        navRail = {
            OwnerTabletNavRail(
                activeDestination = state.selectedNav,
                onNavSelect = onNavSelect
            )
        },
        title = "Transaksi",
        titleFontSize = 20.sp,
        avatar = {
            GreenHeaderAvatar(
                userName = state.userName,
                synced = state.synced,
                avatarSize = 40.dp,
                onClick = onProfile
            )
        },
        heroTopContent = {
            TransaksiSegmentedControl(
                selectedTab = state.tab,
                onTabChange = onTabChange
            )
        },
        summaryAtBottom = true,
        summaryContent = {
            GreenHeaderSummaryBlock(
                label = activeSummary.label,
                value = if (state.balanceHidden) "Rp •••••" else formatRupiahIdr(activeSummary.amount),
                balanceHidden = state.balanceHidden,
                onToggleHidden = onToggleHidden,
                isLoading = state.loading,
                isTablet = true,
                statusPill = {
                    GreenHeaderStatusPill(
                        label = activeSummary.periodChip,
                        isTablet = true
                    )
                }
            )
        },
        statsContent = {
            GreenHeaderSingleStatCard(
                label = activeSummary.footerLabel,
                value = activeSummary.footerValue,
                isTablet = true,
                isLoading = state.loading
            )
        },
        sheetBackgroundColor = OwnerTabletSheetBg,
        sheetTopPadding = if (state.tab == TransaksiTab.PEMBELIAN) 40.dp else 32.dp,
        sheetFillViewportContent = { minContentHeight ->
            TabletTransaksiSheetBody(
                state = state,
                activeSummary = activeSummary,
                activeItems = activeItems,
                minContentHeight = minContentHeight,
                onPrimaryAction = onPrimaryAction,
                onSeeHistory = onSeeHistory,
                onItemClick = onItemClick
            )
        }
    )
}

@Composable
private fun TabletTransaksiSheetBody(
    state: TransaksiUiState,
    activeSummary: TransaksiSummary,
    activeItems: List<TransaksiItemUi>,
    minContentHeight: Dp,
    onPrimaryAction: (TransaksiTab) -> Unit,
    onSeeHistory: (TransaksiTab) -> Unit,
    onItemClick: (String) -> Unit
) {
    val density = LocalDensity.current
    val minHeightPx = with(density) { minContentHeight.roundToPx() }
    val showEmptyCentered = activeItems.isEmpty() && !state.loading

    Layout(
        content = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (state.tab == TransaksiTab.PEMBELIAN || (state.tab == TransaksiTab.PENJUALAN && state.canCreateSale)) {
                    TransaksiPrimaryCtaButton(
                        tab = state.tab,
                        onClick = { onPrimaryAction(state.tab) }
                    )

                    Spacer(modifier = Modifier.height(24.dp))
                }

                TransaksiActivitySectionHeader(
                    tab = state.tab,
                    isTablet = true,
                    onSeeHistory = { onSeeHistory(state.tab) },
                    tabletMetaText = if (state.tab == TransaksiTab.PENJUALAN && !state.loading) {
                        "${activeSummary.periodChip} · ${activeSummary.footerValue}"
                    } else {
                        null
                    }
                )
            }

            if (showEmptyCentered) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 96.dp),
                    contentAlignment = Alignment.Center
                ) {
                    TransaksiEmptyState(
                        tab = state.tab,
                        isTablet = true
                    )
                }
            } else {
                TransaksiActivityList(
                    tab = state.tab,
                    items = activeItems,
                    loading = state.loading,
                    isTablet = true,
                    onItemClick = onItemClick
                )
            }
        }
    ) { measurables, constraints ->
        val headerPlaceable = measurables[0].measure(constraints.copy(minHeight = 0))
        val remainingMinPx = if (showEmptyCentered) {
            (minHeightPx - headerPlaceable.height).coerceAtLeast(0)
        } else {
            0
        }
        val bodyPlaceable = measurables[1].measure(
            constraints.copy(minHeight = remainingMinPx)
        )
        val totalHeight = headerPlaceable.height + bodyPlaceable.height
        layout(constraints.maxWidth, totalHeight) {
            headerPlaceable.placeRelative(0, 0)
            bodyPlaceable.placeRelative(0, headerPlaceable.height)
        }
    }
}

private fun BigDecimal.toLongAmount(): Long =
    runCatching { setScale(0, java.math.RoundingMode.HALF_UP).toLong() }.getOrDefault(toLong())

private fun formatPaymentMethodLabel(raw: String): String = when (raw.uppercase()) {
    "CASH", "TUNAI" -> "Tunai"
    "QRIS" -> "QRIS"
    "TRANSFER", "BANK_TRANSFER" -> "Transfer"
    "CREDIT", "PIUTANG" -> "Piutang"
    else -> raw.lowercase().replaceFirstChar { it.uppercase() }
}

private fun formatIsoTimeHm(iso: String): String {
    val instant = runCatching { Instant.parse(iso) }.getOrNull() ?: return ""
    val localTime = instant.atZone(ZoneId.systemDefault()).toLocalTime()
    return localTime.format(DateTimeFormatter.ofPattern("HH:mm"))
}

private fun formatIsoDayMonth(iso: String): String {
    val months = listOf("Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des")
    val date = runCatching { Instant.parse(iso).atZone(ZoneId.systemDefault()).toLocalDate() }.getOrNull()
        ?: runCatching { LocalDate.parse(iso.take(10)) }.getOrNull()
        ?: return ""
    return "${date.dayOfMonth} ${months[(date.monthValue - 1).coerceIn(0, 11)]}"
}

// ═════════════════════════════════════════════════════════════════════════════
// PREVIEWS (5 KONDISI: PONSEL 412x915 PENJUALAN/PEMBELIAN/SCROLLED & TABLET 1024x768)
// ═════════════════════════════════════════════════════════════════════════════
@Preview(
    name = "Owner Transaksi - Penjualan Ponsel (412x915)",
    widthDp = 412,
    heightDp = 915,
    showBackground = true
)
@Composable
fun OwnerTransaksiSalesPhonePreview() {
    TbterminalappTheme {
        TransaksiScreen(
            state = sampleReferenceTransaksiState(tab = TransaksiTab.PENJUALAN, isTablet = false),
            onTabChange = {},
            onToggleHidden = {},
            onPrimaryAction = {},
            onSeeHistory = {},
            onItemClick = {},
            onNavSelect = {}
        )
    }
}

@Preview(
    name = "Owner Transaksi - Pembelian Ponsel (412x915)",
    widthDp = 412,
    heightDp = 915,
    showBackground = true
)
@Composable
fun OwnerTransaksiPurchasePhonePreview() {
    TbterminalappTheme {
        TransaksiScreen(
            state = sampleReferenceTransaksiState(
                tab = TransaksiTab.PEMBELIAN,
                isTablet = false,
                purchaseEmpty = true
            ),
            onTabChange = {},
            onToggleHidden = {},
            onPrimaryAction = {},
            onSeeHistory = {},
            onItemClick = {},
            onNavSelect = {}
        )
    }
}

@Preview(
    name = "Owner Transaksi - Penjualan Ponsel Scrolled (412x915)",
    widthDp = 412,
    heightDp = 915,
    showBackground = true
)
@Composable
fun OwnerTransaksiSalesPhoneScrolledPreview() {
    TbterminalappTheme {
        TransaksiScreenContent(
            state = sampleReferenceTransaksiState(tab = TransaksiTab.PENJUALAN, isTablet = false),
            onTabChange = {},
            onToggleHidden = {},
            onPrimaryAction = {},
            onSeeHistory = {},
            onItemClick = {},
            onNavSelect = {},
            initialPhoneHeaderCollapsed = true
        )
    }
}

@Preview(
    name = "Owner Transaksi - Pembelian Ponsel Scrolled (412x915)",
    widthDp = 412,
    heightDp = 915,
    showBackground = true
)
@Composable
fun OwnerTransaksiPurchasePhoneScrolledPreview() {
    TbterminalappTheme {
        TransaksiScreenContent(
            state = sampleReferenceTransaksiState(tab = TransaksiTab.PEMBELIAN, isTablet = false),
            onTabChange = {},
            onToggleHidden = {},
            onPrimaryAction = {},
            onSeeHistory = {},
            onItemClick = {},
            onNavSelect = {},
            initialPhoneHeaderCollapsed = true
        )
    }
}

@Preview(
    name = "Owner Transaksi - Penjualan Tablet (1024x768)",
    widthDp = 1024,
    heightDp = 768,
    showBackground = true
)
@Composable
fun OwnerTransaksiSalesTabletPreview() {
    TbterminalappTheme {
        TransaksiScreen(
            state = sampleReferenceTransaksiState(tab = TransaksiTab.PENJUALAN, isTablet = true),
            onTabChange = {},
            onToggleHidden = {},
            onPrimaryAction = {},
            onSeeHistory = {},
            onItemClick = {},
            onNavSelect = {}
        )
    }
}

@Preview(
    name = "Owner Transaksi - Pembelian Tablet (1024x768)",
    widthDp = 1024,
    heightDp = 768,
    showBackground = true
)
@Composable
fun OwnerTransaksiPurchaseTabletPreview() {
    TbterminalappTheme {
        TransaksiScreen(
            state = sampleReferenceTransaksiState(
                tab = TransaksiTab.PEMBELIAN,
                isTablet = true,
                purchaseEmpty = true
            ),
            onTabChange = {},
            onToggleHidden = {},
            onPrimaryAction = {},
            onSeeHistory = {},
            onItemClick = {},
            onNavSelect = {}
        )
    }
}
