package com.tbterminal.app.ui.dashboard.owner

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tbterminal.app.data.repository.CashReconciliationRepository
import com.tbterminal.app.data.repository.PurchasingRepository
import com.tbterminal.app.data.repository.ReceivableRepository
import com.tbterminal.app.data.repository.RepositoryResult
import com.tbterminal.app.data.repository.v1.CashSessionReportFilter
import com.tbterminal.app.data.repository.v1.ReportsRepository
import com.tbterminal.app.ui.auth.AlertType
import com.tbterminal.app.ui.auth.AppAlert
import com.tbterminal.app.ui.components.RefreshableContent
import com.tbterminal.app.ui.dashboard.admin.AdminDestination
import com.tbterminal.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import com.tbterminal.app.ui.theme.OwnerOnlineDot
import com.tbterminal.app.ui.theme.OwnerPageBg
import com.tbterminal.app.ui.theme.OwnerTabletSheetBg
import com.tbterminal.app.ui.theme.SurfaceWhite
import com.tbterminal.app.ui.theme.TbterminalappTheme
import java.math.BigDecimal
import java.time.LocalDate
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

@Composable
internal fun OwnerKeuanganRoute(
    reportsRepository: ReportsRepository,
    cashReconciliationRepository: CashReconciliationRepository,
    receivableRepository: ReceivableRepository,
    purchasingRepository: PurchasingRepository,
    name: String = "Owner",
    role: String = "owner",
    onLogout: () -> Unit = {},
    onDailyCashClick: () -> Unit,
    onCashExpensesClick: () -> Unit,
    onReceivablesClick: () -> Unit,
    onReceivablePaymentsClick: () -> Unit,
    onSupplierDebtsClick: () -> Unit,
    onReportsClick: () -> Unit,
    onFallbackDashboard: () -> Unit,
    onFallbackTransactions: () -> Unit,
    onFallbackStock: () -> Unit,
    onFallbackMenu: () -> Unit
) {
    var balanceHidden by rememberSaveable { mutableStateOf(false) }
    var showAccountSheet by rememberSaveable { mutableStateOf(false) }
    var refreshTrigger by rememberSaveable { mutableIntStateOf(0) }
    var uiState by remember { mutableStateOf(KeuanganUiState(loading = true)) }
    val accountContext = rememberOwnerAccountContextState()
    val displayName = remember(name) { normalizeOwnerDisplayName(name) }

    LaunchedEffect(refreshTrigger) {
        uiState = uiState.copy(loading = true, error = null)
        val todayStr = LocalDate.now().toString()

        coroutineScope {
            val dashboardDeferred = async { reportsRepository.getDashboardReport() }
            val sessionReportDeferred = async {
                reportsRepository.getCashSessionsReport(
                    CashSessionReportFilter(startDate = todayStr, endDate = todayStr)
                )
            }
            val receivablesUnpaidDeferred = async {
                receivableRepository.getReceivables(page = 1, limit = 50, status = "unpaid")
            }
            val receivablesPartialDeferred = async {
                receivableRepository.getReceivables(page = 1, limit = 50, status = "partial")
            }
            val payablesUnpaidDeferred = async {
                purchasingRepository.getPayables(page = 1, limit = 50, status = "belum_lunas")
            }
            val payablesPartialDeferred = async {
                purchasingRepository.getPayables(page = 1, limit = 50, status = "sebagian")
            }

            val dashboardRes = dashboardDeferred.await()
            val sessionReportRes = sessionReportDeferred.await()
            val receivablesUnpaidRes = receivablesUnpaidDeferred.await()
            val receivablesPartialRes = receivablesPartialDeferred.await()
            val payablesUnpaidRes = payablesUnpaidDeferred.await()
            val payablesPartialRes = payablesPartialDeferred.await()

            var loadedBalance = 0.0
            var loadedInflow = 0.0
            var loadedReceivables = 0.0
            var loadedReceivablesCount = 0
            var loadedPayables = 0.0
            var loadedPayablesCount = 0
            var loadedExpenses = 0.0
            var activeSession = false

            if (dashboardRes is RepositoryResult.Success) {
                val metrics = dashboardRes.data
                loadedInflow = metrics.today.totalBilled.toDouble()
                loadedReceivables = metrics.receivables.outstandingAmount.toDouble()
                loadedReceivablesCount = metrics.receivables.outstandingCount.toInt()
                loadedPayables = metrics.payables.outstandingAmount.toDouble()
                loadedPayablesCount = metrics.payables.outstandingCount.toInt()
                activeSession = metrics.openCashSessionCount > 0L
            }

            if (sessionReportRes is RepositoryResult.Success) {
                val rep = sessionReportRes.data
                loadedExpenses = rep.summary.totalExpenses.toDouble()
                val latestOpen = rep.sessions.firstOrNull { it.status.equals("OPEN", ignoreCase = true) }
                val latestAny = latestOpen ?: rep.sessions.firstOrNull()
                if (latestAny != null) {
                    loadedBalance = (latestAny.closingCash ?: latestAny.systemCash ?: latestAny.openingCash).toDouble()
                }
                if (rep.summary.totalCashSales > 0L) {
                    loadedInflow = rep.summary.totalCashSales.toDouble()
                }
                activeSession = activeSession || rep.summary.openCount > 0L
            }

            val receivablePages = listOfNotNull(
                (receivablesUnpaidRes as? RepositoryResult.Success)?.data,
                (receivablesPartialRes as? RepositoryResult.Success)?.data
            )
            if (receivablePages.isNotEmpty()) {
                loadedReceivablesCount = receivablePages.sumOf { it.total.toInt().coerceAtLeast(it.data.size) }
                loadedReceivables = receivablePages.flatMap { it.data }
                    .fold(BigDecimal.ZERO) { acc, item -> acc.add(item.remainingAmount) }
                    .toDouble()
            }

            val payablePages = listOfNotNull(
                (payablesUnpaidRes as? RepositoryResult.Success)?.data,
                (payablesPartialRes as? RepositoryResult.Success)?.data
            )
            if (payablePages.isNotEmpty()) {
                loadedPayablesCount = payablePages.sumOf { it.total.toInt().coerceAtLeast(it.data.size) }
                loadedPayables = payablePages.flatMap { it.data }
                    .fold(BigDecimal.ZERO) { acc, item -> acc.add(item.remainingAmount) }
                    .toDouble()
            }

            val repoErrors = listOf(
                dashboardRes,
                sessionReportRes,
                receivablesUnpaidRes,
                receivablesPartialRes,
                payablesUnpaidRes,
                payablesPartialRes
            )
            val firstError = repoErrors.filterIsInstance<RepositoryResult.Error>().firstOrNull()?.message
                ?: repoErrors.filterIsInstance<RepositoryResult.Exception>().firstOrNull()
                    ?.let { "Gagal memuat data keuangan." }

            uiState = uiState.copy(
                lastCashBalance = loadedBalance,
                hasActiveSession = activeSession,
                todayCashInflow = loadedInflow,
                activeReceivables = loadedReceivables,
                receivableNotesCount = loadedReceivablesCount,
                duePayables = loadedPayables,
                payableNotesCount = loadedPayablesCount,
                todayExpensesTotal = loadedExpenses,
                loading = false,
                error = firstError
            )
        }
    }

    val destinationNavigator = LocalAdminDestinationNavigator.current
    fun navigateDest(dest: AdminDestination, fallback: () -> Unit) {
        destinationNavigator?.invoke(dest) ?: fallback()
    }

    val handleAction: (KeuanganActionId) -> Unit = { action ->
        when (action) {
            KeuanganActionId.DAILY_CASH -> navigateDest(AdminDestination.CashReconciliation, onDailyCashClick)
            KeuanganActionId.CASH_EXPENSES -> navigateDest(AdminDestination.CashExpenses, onCashExpensesClick)
            KeuanganActionId.RECEIVABLES -> navigateDest(AdminDestination.Receivables, onReceivablesClick)
            KeuanganActionId.RECEIVABLE_PAYMENTS ->
                navigateDest(AdminDestination.ReceivablePayments, onReceivablePaymentsClick)
            KeuanganActionId.SUPPLIER_DEBTS -> navigateDest(AdminDestination.SupplierDebts, onSupplierDebtsClick)
            KeuanganActionId.FINANCE_REPORTS -> navigateDest(AdminDestination.Reports, onReportsClick)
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
        onLogout = onLogout,
        onReportsClick = onReportsClick
    ) {
        RefreshableContent(
            isRefreshing = uiState.loading,
            onRefresh = { refreshTrigger++ },
            modifier = Modifier.fillMaxSize()
        ) {
            KeuanganScreen(
                state = uiState.copy(
                    userName = displayName,
                    synced = accountContext.isSynced,
                    balanceHidden = balanceHidden
                ),
                onToggleHidden = { balanceHidden = !balanceHidden },
                onActionClick = handleAction,
                onNavSelect = { nav ->
                    when (nav) {
                        DashboardNavDestination.BERANDA -> navigateDest(AdminDestination.Dashboard, onFallbackDashboard)
                        DashboardNavDestination.TRANSAKSI ->
                            navigateDest(AdminDestination.TransactionsHub, onFallbackTransactions)
                        DashboardNavDestination.KEUANGAN -> Unit
                        DashboardNavDestination.STOK -> navigateDest(AdminDestination.StockHub, onFallbackStock)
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
fun KeuanganScreen(
    state: KeuanganUiState,
    onToggleHidden: () -> Unit,
    onActionClick: (KeuanganActionId) -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    modifier: Modifier = Modifier,
    onProfile: () -> Unit = {},
    onDismissError: () -> Unit = {},
    onRetryError: () -> Unit = {}
) {
    KeuanganScreenContent(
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
internal fun KeuanganScreenContent(
    state: KeuanganUiState,
    onToggleHidden: () -> Unit,
    onActionClick: (KeuanganActionId) -> Unit,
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
            TabletKeuanganLayout(
                state = state,
                onToggleHidden = onToggleHidden,
                onActionClick = onActionClick,
                onNavSelect = onNavSelect,
                onProfile = onProfile
            )
        } else {
            PhoneKeuanganLayout(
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
            title = "Gagal memuat keuangan",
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
private fun PhoneKeuanganLayout(
    state: KeuanganUiState,
    onToggleHidden: () -> Unit,
    onActionClick: (KeuanganActionId) -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    onProfile: () -> Unit,
    scrollState: ScrollState = rememberScrollState(),
    initialHeaderCollapsed: Boolean = false
) {
    val groups = remember(
        state.hasActiveSession,
        state.todayExpensesTotal,
        state.receivableNotesCount,
        state.activeReceivables,
        state.payableNotesCount,
        state.duePayables,
        state.balanceHidden
    ) { buildKeuanganMenuGroups(state) }

    val statsItems = remember(
        state.loading,
        state.balanceHidden,
        state.todayCashInflow,
        state.activeReceivables,
        state.duePayables
    ) { buildKeuanganHeaderStats(state, onActionClick) }

    val balanceLabel = if (state.hasActiveSession) "Saldo kas aktif" else "Saldo kas sesi terakhir"
    val statusChipLabel = if (state.hasActiveSession) "Kas aktif" else "Kas siap"
    val statusDotColor = OwnerOnlineDot
    val displayBalanceText = when {
        state.loading -> "—"
        state.balanceHidden -> "Rp ••••••"
        else -> formatRupiahSpaced(state.lastCashBalance)
    }

    GreenCollapsingHeader(
        expandedTitle = "Keuangan",
        collapsedTitle = "Keuangan",
        expandedTitleFontSize = 24.sp,
        collapsedTitleFontSize = 20.sp,
        scrollState = scrollState,
        initialCollapsed = initialHeaderCollapsed,
        heroTopPadding = 12.dp,
        heroBottomPadding = 32.dp,
        sheetBackgroundColor = OwnerPageBg,
        collapsedTrailingAction = {
            GreenHeaderStatusPill(
                label = displayBalanceText,
                isTablet = false,
                dotColor = statusDotColor,
                modifier = Modifier
                    .semantics { contentDescription = "Saldo kas $displayBalanceText" }
                    .testTag("keuangan-collapsed-balance-pill")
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
                label = balanceLabel,
                value = displayBalanceText,
                balanceHidden = state.balanceHidden,
                onToggleHidden = onToggleHidden,
                isLoading = state.loading,
                isTablet = false,
                valueTestTag = "keuangan-hero-balance",
                statusPill = {
                    GreenHeaderStatusPill(
                        label = statusChipLabel,
                        isTablet = false,
                        dotColor = statusDotColor,
                        modifier = Modifier.testTag("keuangan-status-pill")
                    )
                }
            )
        },
        statsContent = {
            GreenHeaderStatsCard(
                items = statsItems,
                verticalPadding = 16.dp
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
            KeuanganMenuSection(
                group = group,
                isTablet = false,
                onActionClick = onActionClick
            )
        }
    }
}

@Composable
private fun TabletKeuanganLayout(
    state: KeuanganUiState,
    onToggleHidden: () -> Unit,
    onActionClick: (KeuanganActionId) -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    onProfile: () -> Unit
) {
    val groups = remember(
        state.hasActiveSession,
        state.todayExpensesTotal,
        state.receivableNotesCount,
        state.activeReceivables,
        state.payableNotesCount,
        state.duePayables,
        state.balanceHidden
    ) { buildKeuanganMenuGroups(state) }

    val statsItems = remember(
        state.loading,
        state.balanceHidden,
        state.todayCashInflow,
        state.activeReceivables,
        state.duePayables
    ) { buildKeuanganHeaderStats(state, onActionClick) }

    val balanceLabel = if (state.hasActiveSession) "Saldo kas aktif" else "Saldo kas sesi terakhir"
    val statusChipLabel = if (state.hasActiveSession) "Kas aktif" else "Kas siap"
    val statusDotColor = OwnerOnlineDot
    val displayBalanceText = if (state.balanceHidden) "Rp ••••••" else formatRupiahSpaced(state.lastCashBalance)

    GreenTabletSplitScaffold(
        navRail = {
            OwnerTabletNavRail(
                activeDestination = state.selectedNav,
                onNavSelect = onNavSelect
            )
        },
        title = "Keuangan",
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
            GreenHeaderSummaryBlock(
                label = balanceLabel,
                value = displayBalanceText,
                balanceHidden = state.balanceHidden,
                onToggleHidden = onToggleHidden,
                isLoading = state.loading,
                isTablet = true,
                valueTestTag = "keuangan-hero-balance",
                statusPill = {
                    GreenHeaderStatusPill(
                        label = statusChipLabel,
                        isTablet = true,
                        dotColor = statusDotColor,
                        modifier = Modifier.testTag("keuangan-status-pill")
                    )
                }
            )
        },
        statsContent = {
            GreenHeaderStatsCard(
                items = statsItems,
                verticalPadding = 14.dp,
                columnHorizontalPadding = 12.dp
            )
        },
        sheetBackgroundColor = OwnerTabletSheetBg,
        sheetTopPadding = 36.dp
    ) {
        groups.forEachIndexed { index, group ->
            if (index > 0) {
                Spacer(modifier = Modifier.height(24.dp))
            }
            KeuanganMenuSection(
                group = group,
                isTablet = true,
                onActionClick = onActionClick
            )
        }
    }
}

@Preview(
    name = "Owner Keuangan - Ponsel Terbuka (412x915)",
    widthDp = 412,
    heightDp = 915,
    showBackground = true
)
@Composable
fun OwnerKeuanganPhonePreview() {
    TbterminalappTheme {
        KeuanganScreen(
            state = sampleReferenceKeuanganState(),
            onToggleHidden = {},
            onActionClick = {},
            onNavSelect = {}
        )
    }
}

@Preview(
    name = "Owner Keuangan - Ponsel Scrolled (412x915)",
    widthDp = 412,
    heightDp = 915,
    showBackground = true
)
@Composable
fun OwnerKeuanganPhoneScrolledPreview() {
    TbterminalappTheme {
        KeuanganScreenContent(
            state = sampleReferenceKeuanganState(),
            onToggleHidden = {},
            onActionClick = {},
            onNavSelect = {},
            initialPhoneHeaderCollapsed = true
        )
    }
}

@Preview(
    name = "Owner Keuangan - Tablet (1024x768)",
    widthDp = 1024,
    heightDp = 768,
    showBackground = true
)
@Composable
fun OwnerKeuanganTabletPreview() {
    TbterminalappTheme {
        KeuanganScreen(
            state = sampleReferenceKeuanganState(),
            onToggleHidden = {},
            onActionClick = {},
            onNavSelect = {}
        )
    }
}
