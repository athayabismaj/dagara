package id.dagara.app.ui.dashboard.cashier

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import id.dagara.app.TbTerminalApplication
import id.dagara.app.data.auth.PinUnlockService
import id.dagara.app.data.local.database.DevicePreferences
import id.dagara.app.data.sync.OfflineStatus
import id.dagara.app.navigation.LocalCashierSyncNavigator
import id.dagara.app.ui.common.LocalStoreIdentity
import id.dagara.app.ui.common.LocalTerminalIdentity
import id.dagara.app.ui.common.displayStoreName
import id.dagara.app.ui.common.displayTerminalCode
import id.dagara.app.ui.dashboard.admin.AdminDestination
import id.dagara.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Navigasi & chrome khusus role kasir yang disuntikkan ke layar `Owner*`
 * tanpa mengubah tampilan visual atau top bar layar Owner tersebut.
 */
internal data class CashierScreenChrome(
    val activeDestination: CashierDestination,
    val showPhoneBottomBar: Boolean,
    val onBack: () -> Unit,
    val onCustomersClick: () -> Unit,
    val onReceivablePaymentsClick: () -> Unit,
    val tabletSidebar: @Composable () -> Unit,
    val phoneBottomBar: @Composable () -> Unit,
)

internal val LocalCashierScreenChrome = staticCompositionLocalOf<CashierScreenChrome?> { null }

/**
 * Pembungkus layar `Owner*` saat dibuka oleh role kasir:
 * menyediakan [LocalCashierScreenChrome] (sidebar tablet, bottom bar HP, aksi back, dan pintasan),
 * status shift/offline, modal info terminal/akun, serta [QuickPinLockOverlay].
 */
@Composable
internal fun CashierOwnerScreenHost(
    userName: String,
    role: String,
    activeDestination: CashierDestination,
    showPhoneBottomBar: Boolean,
    onBack: () -> Unit,
    onLogout: () -> Unit,
    onDashboardClick: (() -> Unit)? = null,
    onPosClick: (() -> Unit)? = null,
    onCashSessionClick: (() -> Unit)? = null,
    onTransactionHistoryClick: (() -> Unit)? = null,
    onStockCheckClick: (() -> Unit)? = null,
    onReceivablesClick: (() -> Unit)? = null,
    onCustomersClick: (() -> Unit)? = null,
    onReceivablePaymentsClick: (() -> Unit)? = null,
    onProfileClick: (() -> Unit)? = null,
    onSettingsClick: (() -> Unit)? = null,
    onSyncDataClick: (() -> Unit)? = null,
    onMenuClick: (() -> Unit)? = null,
    onLockScreen: (() -> Unit)? = null,
    pinUnlockService: PinUnlockService? = null,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val app = context.applicationContext as? TbTerminalApplication
    val appContainer = app?.appContainer
    val offlineStatusFlow = remember(appContainer) { appContainer?.offlineStatusRepository?.status }
    val offlineStatus by (offlineStatusFlow?.collectAsState(initial = OfflineStatus()) ?: remember { mutableStateOf(OfflineStatus()) })
    var hasActiveShift by remember { mutableStateOf(false) }
    var devicePreferences by remember { mutableStateOf(DevicePreferences()) }
    LaunchedEffect(activeDestination, appContainer) {
        val session = withContext(Dispatchers.IO) {
            val cashierId = appContainer?.sessionManager?.resolveOwnerUserId()
            if (cashierId.isNullOrBlank()) {
                null
            } else {
                appContainer.cashSessionLocalDataSource.getLatestOpenSession(cashierId)
            }
        }
        hasActiveShift = (session != null)
        if (appContainer != null) {
            devicePreferences = withContext(Dispatchers.IO) {
                appContainer.localAppSettingsDataSource.getDevicePreferences()
            }
        }
    }

    var showAccountBottomSheet by rememberSaveable { mutableStateOf(false) }
    var showTerminalModal by rememberSaveable { mutableStateOf(false) }

    val adminNavigator = LocalAdminDestinationNavigator.current
    val cashierSyncNavigator = LocalCashierSyncNavigator.current
    val openDashboard: () -> Unit = onDashboardClick ?: {
        adminNavigator?.invoke(AdminDestination.Dashboard)
        Unit
    }
    val openPos: () -> Unit = onPosClick ?: {
        adminNavigator?.invoke(AdminDestination.NewTransaction)
        Unit
    }
    val openCashSession: () -> Unit = onCashSessionClick ?: {
        adminNavigator?.invoke(AdminDestination.CashierCashSession)
        Unit
    }
    val openTransactionHistory: () -> Unit = onTransactionHistoryClick ?: {
        adminNavigator?.invoke(AdminDestination.CashierTransactionHistory)
        Unit
    }
    val openReceivables: () -> Unit = onReceivablesClick ?: {
        adminNavigator?.invoke(AdminDestination.Receivables)
        Unit
    }
    val openCustomers: () -> Unit = onCustomersClick ?: {
        adminNavigator?.invoke(AdminDestination.Customers)
        Unit
    }
    val openReceivablePayments: () -> Unit = onReceivablePaymentsClick ?: {
        adminNavigator?.invoke(AdminDestination.ReceivablePayments)
        Unit
    }
    val openProfile: () -> Unit = onProfileClick ?: {
        adminNavigator?.invoke(AdminDestination.Profile)
        Unit
    }
    val openSettings: () -> Unit = onSettingsClick ?: {
        adminNavigator?.invoke(AdminDestination.DeviceSettings)
        Unit
    }
    val openSyncData: () -> Unit = onSyncDataClick ?: {
        cashierSyncNavigator?.invoke()
        Unit
    }
    val openMenu: () -> Unit = onMenuClick ?: {
        adminNavigator?.invoke(AdminDestination.MoreHub)
        Unit
    }
    val syncBadgeCount = offlineStatus.totalSyncBadgeCount

    val storeIdentity = LocalStoreIdentity.current
    val terminalIdentity = LocalTerminalIdentity.current
    val resolvedStoreName = storeIdentity.displayStoreName()
    val resolvedTerminalCode = terminalIdentity.displayTerminalCode()

    val lockHost = rememberCashierQuickPinLockHostState(
        keySuffix = "owner_host_${activeDestination.name}",
        onLockScreen = onLockScreen,
        pinUnlockService = pinUnlockService,
    )
    val handleLock = lockHost.onLock

    val chrome = CashierScreenChrome(
        activeDestination = activeDestination,
        showPhoneBottomBar = showPhoneBottomBar,
        onBack = onBack,
        onCustomersClick = openCustomers,
        onReceivablePaymentsClick = openReceivablePayments,
        tabletSidebar = {
            CashierPosTabletNavRail(
                activeDestination = activeDestination,
                onPosClick = openPos,
                onTransactionHistoryClick = openTransactionHistory,
                onReceivablesClick = openReceivables,
                onCashSessionClick = openCashSession,
                onMenuClick = openMenu,
                onTerminalInfoClick = { showTerminalModal = true },
                syncBadgeCount = syncBadgeCount,
            )
        },
        phoneBottomBar = {
            CashierBottomNavigation(
                activeDestination = activeDestination,
                onDashboardClick = openDashboard,
                onPosClick = openPos,
                onCashSessionClick = openCashSession,
                onTransactionHistoryClick = openTransactionHistory,
                onReceivablesClick = openReceivables,
                onMenuClick = openMenu,
                syncBadgeCount = syncBadgeCount,
            )
        }
    )

    Box(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize()) {
            CompositionLocalProvider(LocalCashierScreenChrome provides chrome) {
                content()
            }
        }

        if (showAccountBottomSheet) {
            CashierAccountBottomSheet(
                userName = userName,
                role = role,
                terminalId = resolvedTerminalCode,
                storeName = resolvedStoreName,
                offlineStatus = offlineStatus,
                hasActiveShift = hasActiveShift,
                onDismiss = { showAccountBottomSheet = false },
                onLockScreen = handleLock,
                onSwitchCashier = handleLock,
                onChangePin = openProfile,
                onSyncDataClick = openSyncData,
                syncBadgeCount = syncBadgeCount,
                onLogout = onLogout,
                devicePreferences = devicePreferences,
                onProfileClick = openProfile,
                onCashSessionClick = openCashSession,
                onSettingsClick = openSettings,
            )
        }

        if (showTerminalModal) {
            CashierTerminalInfoModalSheet(
                userName = userName,
                storeName = resolvedStoreName,
                terminalCode = resolvedTerminalCode,
                syncBadgeCount = syncBadgeCount,
                onSyncDataClick = openSyncData,
                onDismiss = { showTerminalModal = false }
            )
        }

        CashierQuickPinLockHostOverlay(
            userName = userName,
            enabled = onLockScreen == null,
            lockHost = lockHost,
        )
    }
}
