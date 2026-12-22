package id.dagara.app.ui.transaksi

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.PurchasingRepository
import id.dagara.app.data.session.SessionUser
import id.dagara.app.data.sync.OfflineStatusRepository
import id.dagara.app.navigation.AppAccessPolicy
import id.dagara.app.navigation.AppCapability
import id.dagara.app.ui.common.LocalStoreIdentity
import id.dagara.app.ui.common.displayStoreName
import id.dagara.app.ui.dashboard.owner.DashboardNavDestination
import id.dagara.app.ui.dashboard.owner.OwnerAccountPopoverContainer
import id.dagara.app.ui.dashboard.owner.OwnerBarangMasukToastBridge
import id.dagara.app.ui.dashboard.owner.normalizeOwnerDisplayName
import id.dagara.app.ui.dashboard.owner.rememberOwnerAccountContextState
import kotlinx.coroutines.delay

@Composable
internal fun TransaksiRoute(
    sessionUser: SessionUser,
    cashReconciliationRepository: CashReconciliationRepository,
    purchasingRepository: PurchasingRepository,
    offlineStatusRepository: OfflineStatusRepository? = null,
    onSalesHistoryClick: () -> Unit,
    onPurchasesHistoryClick: () -> Unit,
    onSaleItemClick: (String) -> Unit,
    onPurchaseItemClick: (String) -> Unit,
    onNewPurchaseClick: () -> Unit,
    onSelectPrimaryTab: (DashboardNavDestination) -> Unit,
    onSettingsClick: () -> Unit = {},
    onProfileClick: () -> Unit = {},
    onSwitchTenant: (() -> Unit)? = null,
    onLockScreenClick: (() -> Unit)? = null,
    onLogout: () -> Unit = {},
) {
    val canViewPurchases = remember(sessionUser) {
        AppAccessPolicy.can(sessionUser, AppCapability.PURCHASES)
    }
    val viewModel: TransaksiViewModel = viewModel(
        factory = TransaksiViewModel.factory(
            cashReconciliationRepository = cashReconciliationRepository,
            purchasingRepository = purchasingRepository,
            canViewPurchases = canViewPurchases,
            offlineStatusRepository = offlineStatusRepository,
        )
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val accountContext = rememberOwnerAccountContextState()
    val storeIdentity = LocalStoreIdentity.current
    val displayName = remember(sessionUser.name) { normalizeOwnerDisplayName(sessionUser.name) }
    var isSidebarCollapsed by rememberSaveable { mutableStateOf(false) }
    var showAccountSheet by rememberSaveable { mutableStateOf(false) }
    var toastMessage by remember { mutableStateOf<String?>(null) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                OwnerBarangMasukToastBridge.consumePendingSuccess()?.let { msg ->
                    toastMessage = msg
                    viewModel.loadAll()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(toastMessage) {
        if (toastMessage != null) {
            delay(2600L)
            toastMessage = null
        }
    }

    OwnerAccountPopoverContainer(
        showSheet = showAccountSheet,
        userName = displayName,
        role = sessionUser.role,
        offlineStatus = accountContext.offlineStatus,
        devicePreferences = accountContext.devicePreferences,
        onDismiss = { showAccountSheet = false },
        onNavigate = { _, fallback -> fallback() },
        onLogout = onLogout,
    ) {
        TransaksiScreen(
            state = state.copy(
                userName = displayName,
                role = sessionUser.role,
                storeName = storeIdentity.displayStoreName(),
                isPrinterConfigured = accountContext.devicePreferences.printerBluetoothAddress.isNotBlank(),
            ),
            onSelectTab = viewModel::selectTab,
            onToggleHideAmounts = viewModel::toggleHideAmounts,
            onViewSalesHistory = onSalesHistoryClick,
            onViewPurchasesHistory = onPurchasesHistoryClick,
            onSaleClick = onSaleItemClick,
            onPurchaseClick = onPurchaseItemClick,
            onAddIncomingGoods = onNewPurchaseClick,
            onRefresh = viewModel::refresh,
            onRetryError = viewModel::refresh,
            onDismissError = viewModel::dismissError,
            toastMessage = toastMessage,
            isLandscapeSidebarCollapsed = isSidebarCollapsed,
            onToggleLandscapeSidebarCollapsed = { isSidebarCollapsed = !isSidebarCollapsed },
            onSwitchTenant = onSwitchTenant,
            onSelectPrimaryTab = onSelectPrimaryTab,
            onSettingsClick = onSettingsClick,
            onLockScreenClick = onLockScreenClick,
            onProfileClick = onProfileClick,
            onLogoutConfirm = onLogout,
        )
    }
}
