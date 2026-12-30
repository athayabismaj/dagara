package id.dagara.app.ui.keuangan

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.DagaraApplication
import id.dagara.app.data.session.SessionUser
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.v1.ReportsRepository
import id.dagara.app.navigation.AppAccessPolicy
import id.dagara.app.navigation.AppCapability
import id.dagara.app.ui.auth.LocalOwnerSwitchTenant
import id.dagara.app.ui.common.LocalStoreIdentity
import id.dagara.app.ui.common.displayStoreName
import id.dagara.app.ui.dashboard.owner.DashboardNavDestination
import id.dagara.app.ui.dashboard.owner.LocalOwnerLockScreen
import id.dagara.app.ui.dashboard.owner.normalizeOwnerDisplayName
import id.dagara.app.ui.dashboard.owner.rememberOwnerAccountContextState
import id.dagara.app.ui.produk.shared.OnScreenReturned
import id.dagara.app.ui.statussinkron.OnSyncSucceeded
import kotlinx.coroutines.launch

/** Route halaman Keuangan pemilik, menyaring kartu & menu sesuai capability efektif sesi. */
@Composable
internal fun KeuanganRoute(
    reportsRepository: ReportsRepository,
    cashReconciliationRepository: CashReconciliationRepository,
    sessionUser: SessionUser?,
    name: String,
    role: String,
    onDailyCashClick: () -> Unit,
    onReportsClick: () -> Unit,
    onReceivablesClick: () -> Unit,
    onSupplierDebtsClick: () -> Unit,
    onDashboardClick: () -> Unit,
    onTransactionsClick: () -> Unit,
    onStockClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onProfileClick: () -> Unit,
    onLogout: () -> Unit,
) {
    val context = LocalContext.current
    val appContainer = (context.applicationContext as? DagaraApplication)?.appContainer
    val switchTenantClick = LocalOwnerSwitchTenant.current
    val lockScreenClick = LocalOwnerLockScreen.current
    val accountContext = rememberOwnerAccountContextState()
    val scope = rememberCoroutineScope()

    val settingsDataSource = remember(appContainer) { appContainer?.localAppSettingsDataSource }
    val sidebarCollapsed by (
        settingsDataSource?.observeOwnerSidebarCollapsed()?.collectAsState(initial = false)
            ?: remember { mutableStateOf(false) }
        )
    val storeName = LocalStoreIdentity.current.displayStoreName()

    val capabilities = remember(sessionUser, role) {
        KeuanganCapabilities(
            canViewCashSessions = sessionUser?.let { AppAccessPolicy.can(it, AppCapability.CASH_SESSIONS) }
                ?: AppAccessPolicy.can(role, AppCapability.CASH_SESSIONS),
            canViewReports = sessionUser?.let { AppAccessPolicy.can(it, AppCapability.FINANCIAL_ANALYTICS) }
                ?: AppAccessPolicy.can(role, AppCapability.FINANCIAL_ANALYTICS),
            canViewReceivables = sessionUser?.let { AppAccessPolicy.can(it, AppCapability.RECEIVABLES) }
                ?: AppAccessPolicy.can(role, AppCapability.RECEIVABLES),
            canViewPayables = sessionUser?.let { AppAccessPolicy.can(it, AppCapability.PAYABLES) }
                ?: AppAccessPolicy.can(role, AppCapability.PAYABLES),
        )
    }

    val vmKey = "keuangan-${sessionUser?.tenantId.orEmpty()}-${sessionUser?.userId ?: role}-${capabilities.hashCode()}"
    val viewModel: KeuanganViewModel = viewModel(
        key = vmKey,
        factory = KeuanganViewModel.factory(
            reportsRepository = reportsRepository,
            cashReconciliationRepository = cashReconciliationRepository,
            capabilities = capabilities,
        ),
    )
    val vmState by viewModel.uiState.collectAsState()

    OnSyncSucceeded { viewModel.refresh() }
    OnScreenReturned(key = vmKey, onReturned = viewModel::refresh)

    val state = vmState.copy(
        userName = normalizeOwnerDisplayName(name),
        role = role,
        storeName = storeName,
        isPrinterConfigured = accountContext.devicePreferences.isPrinterConfigured,
        capabilities = capabilities,
    )

    KeuanganScreen(
        state = state,
        onAction = { action ->
            when (action) {
                KeuanganActionId.DAILY_CASH -> onDailyCashClick()
                KeuanganActionId.REPORTS -> onReportsClick()
                KeuanganActionId.RECEIVABLES -> onReceivablesClick()
                KeuanganActionId.SUPPLIER_DEBTS -> onSupplierDebtsClick()
            }
        },
        isLandscapeSidebarCollapsed = sidebarCollapsed,
        onToggleLandscapeSidebarCollapsed = {
            scope.launch { settingsDataSource?.setOwnerSidebarCollapsed(!sidebarCollapsed) }
        },
        onSwitchTenant = switchTenantClick,
        onSelectPrimaryTab = { dest ->
            when (dest) {
                DashboardNavDestination.BERANDA -> onDashboardClick()
                DashboardNavDestination.TRANSAKSI -> onTransactionsClick()
                DashboardNavDestination.KEUANGAN, DashboardNavDestination.MENU -> Unit
                DashboardNavDestination.STOK -> onStockClick()
            }
        },
        onSettingsClick = onSettingsClick,
        onLockScreenClick = lockScreenClick,
        onProfileClick = onProfileClick,
        onLogoutConfirm = onLogout,
        onRefresh = viewModel::refresh,
        onDismissError = viewModel::dismissError,
        onRetryError = viewModel::refresh,
    )
}
