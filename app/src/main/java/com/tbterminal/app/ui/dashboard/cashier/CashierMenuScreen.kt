package com.tbterminal.app.ui.dashboard.cashier

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tbterminal.app.TbTerminalApplication
import com.tbterminal.app.data.auth.PinUnlockService
import com.tbterminal.app.data.local.database.DevicePreferences
import com.tbterminal.app.data.remote.NetworkResult
import com.tbterminal.app.data.repository.AuthRepository
import com.tbterminal.app.data.repository.RepositoryResult
import com.tbterminal.app.data.repository.SyncMonitoringSnapshot
import com.tbterminal.app.data.sync.BackendStatus
import com.tbterminal.app.data.sync.OfflineStatus
import com.tbterminal.app.navigation.LocalCashierSyncNavigator
import com.tbterminal.app.ui.auth.AlertType
import com.tbterminal.app.ui.auth.AppAlert
import com.tbterminal.app.ui.common.LocalStoreIdentity
import com.tbterminal.app.ui.common.LocalTerminalIdentity
import com.tbterminal.app.ui.common.displayStoreName
import com.tbterminal.app.ui.common.displayTerminalCode
import com.tbterminal.app.ui.components.notifications.LocalOfflineStatus
import com.tbterminal.app.ui.dashboard.admin.AdminDestination
import com.tbterminal.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import com.tbterminal.app.ui.dashboard.owner.GreenCollapsingHeader
import com.tbterminal.app.ui.dashboard.owner.GreenHeaderAvatar
import com.tbterminal.app.ui.dashboard.owner.GreenTabletSplitScaffold
import com.tbterminal.app.ui.dashboard.owner.LocalOwnerAccountAnchorReporter
import com.tbterminal.app.ui.dashboard.owner.OwnerIcons
import com.tbterminal.app.ui.dashboard.owner.OwnerMenuNotificationButton
import com.tbterminal.app.ui.dashboard.owner.OwnerMenuProfileCard
import com.tbterminal.app.ui.dashboard.owner.OwnerMenuSection
import com.tbterminal.app.ui.dashboard.owner.OwnerMenuUiState
import com.tbterminal.app.ui.dashboard.owner.OwnerPlainMenuGroup
import com.tbterminal.app.ui.dashboard.owner.OwnerPlainMenuItem
import com.tbterminal.app.ui.dashboard.owner.formatMenuSyncSubtitle
import com.tbterminal.app.ui.dashboard.owner.resolveDisplayStoreName
import com.tbterminal.app.ui.theme.OwnerGreenInk
import com.tbterminal.app.ui.theme.OwnerPageBg
import com.tbterminal.app.ui.theme.OwnerTabletSheetBg
import com.tbterminal.app.ui.theme.SurfaceWhite
import com.tbterminal.app.ui.theme.TbterminalappTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val CASHIER_MENU_TABLET_BREAKPOINT = 600.dp

/**
 * Halaman penuh Menu Kasir untuk mode HP dan Tablet, senada dengan Menu Owner:
 * mengetuk avatar/kartu profil di header membuka pop-up [CashierAccountBottomSheet].
 */
@Composable
fun CashierMenuScreen(
    name: String,
    role: String = "KASIR",
    authRepository: AuthRepository? = null,
    onPosClick: () -> Unit = {},
    onTransactionHistoryClick: () -> Unit = {},
    onReceivablesClick: (() -> Unit)? = null,
    onCashSessionClick: () -> Unit = {},
    onCustomersClick: (() -> Unit)? = null,
    onSyncDataClick: (() -> Unit)? = null,
    onProfileClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
    onLogout: () -> Unit,
    onLockScreen: (() -> Unit)? = null,
    pinUnlockService: PinUnlockService? = null,
) {
    val context = LocalContext.current
    val appContainer = (context.applicationContext as? TbTerminalApplication)?.appContainer
    val adminNavigator = LocalAdminDestinationNavigator.current
    val cashierSyncNavigator = LocalCashierSyncNavigator.current

    val fallbackOfflineStatus = LocalOfflineStatus.current
    val offlineStatusFlow = remember(appContainer) { appContainer?.offlineStatusRepository?.status }
    val offlineStatus by (
        offlineStatusFlow?.collectAsState(initial = fallbackOfflineStatus)
            ?: remember(fallbackOfflineStatus) { mutableStateOf(fallbackOfflineStatus) }
        )

    val syncSnapshotFlow = remember(appContainer) { appContainer?.syncMonitoringRepository?.observeSnapshot() }
    val syncSnapshot by (
        syncSnapshotFlow?.collectAsState(initial = SyncMonitoringSnapshot())
            ?: remember { mutableStateOf(SyncMonitoringSnapshot()) }
        )

    var hasActiveShift by remember { mutableStateOf(false) }
    var devicePreferences by remember { mutableStateOf(DevicePreferences()) }
    LaunchedEffect(appContainer) {
        if (appContainer != null) {
            val session = withContext(Dispatchers.IO) {
                val cashierId = appContainer.sessionManager.resolveOwnerUserId()
                if (cashierId.isNullOrBlank()) null
                else appContainer.cashSessionLocalDataSource.getLatestOpenSession(cashierId)
            }
            hasActiveShift = session != null
            devicePreferences = withContext(Dispatchers.IO) {
                appContainer.localAppSettingsDataSource.getDevicePreferences()
            }
        }
    }

    val initialStoreName = LocalStoreIdentity.current.displayStoreName()
    val terminalCode = LocalTerminalIdentity.current.displayTerminalCode()
    var resolvedName by remember(name) { mutableStateOf(name.trim().ifBlank { "Kasir" }) }
    var resolvedRole by remember(role) { mutableStateOf(role.ifBlank { "KASIR" }) }
    var storeName by remember(initialStoreName) { mutableStateOf(initialStoreName) }

    LaunchedEffect(authRepository, appContainer, name, role) {
        appContainer?.localAppSettingsDataSource?.let { settings ->
            val cachedName = runCatching { settings.getCachedStoreConfig().storeName }.getOrNull()
            resolveDisplayStoreName(cachedName)?.let { storeName = it }
        }

        if (authRepository != null) {
            val profileRes = runCatching { authRepository.getProfile() }.getOrNull()
            if (profileRes is RepositoryResult.Success) {
                if (profileRes.data.name.isNotBlank()) {
                    resolvedName = profileRes.data.name
                }
                if (profileRes.data.role.isNotBlank()) {
                    resolvedRole = profileRes.data.role
                }
            }
        }

        val storeRes = runCatching { appContainer?.storeSettingsRepository?.getStoreSettings() }.getOrNull()
        if (storeRes is RepositoryResult.Success) {
            resolveDisplayStoreName(storeRes.data.storeName)?.let { storeName = it }
        }
    }

    val openReceivables: () -> Unit = onReceivablesClick ?: {
        adminNavigator?.invoke(AdminDestination.Receivables)
        Unit
    }
    val openCustomers: () -> Unit = onCustomersClick ?: {
        adminNavigator?.invoke(AdminDestination.Customers)
        Unit
    }
    val openSyncData: () -> Unit = onSyncDataClick ?: {
        cashierSyncNavigator?.invoke()
        Unit
    }

    val isSynced = remember(offlineStatus, syncSnapshot) {
        val networkOk = offlineStatus.isInternetOnline && offlineStatus.backendStatus != BackendStatus.UNREACHABLE
        networkOk && offlineStatus.failedSyncCount == 0 && syncSnapshot.totalFailed == 0 && syncSnapshot.totalConflict == 0
    }
    val syncSubtitle = remember(offlineStatus, syncSnapshot, isSynced) {
        formatMenuSyncSubtitle(
            offlineStatus = offlineStatus,
            syncSnapshot = syncSnapshot,
            synced = isSynced
        )
    }

    val uiState = remember(resolvedName, resolvedRole, storeName, isSynced, syncSubtitle) {
        OwnerMenuUiState(
            userName = resolvedName,
            role = resolvedRole,
            storeName = storeName,
            photoUrl = null,
            synced = isSynced,
            syncSubtitle = syncSubtitle
        )
    }

    val lockHost = rememberCashierQuickPinLockHostState(
        keySuffix = CashierDestination.Menu.name,
        onLockScreen = onLockScreen,
        pinUnlockService = pinUnlockService,
    )

    var showAccountSheet by rememberSaveable { mutableStateOf(false) }
    var showTerminalModal by rememberSaveable { mutableStateOf(false) }
    var showNotificationAlert by rememberSaveable { mutableStateOf(false) }

    val hasSyncAttention = !isSynced ||
        syncSnapshot.totalFailed > 0 ||
        syncSnapshot.totalPending > 0 ||
        offlineStatus.pendingSyncCount > 0 ||
        offlineStatus.failedSyncCount > 0

    val syncBadgeCount = offlineStatus.totalSyncBadgeCount

    var avatarAnchorBounds by remember { mutableStateOf<IntRect?>(null) }
    val reportAnchor = remember {
        { bounds: IntRect -> avatarAnchorBounds = bounds }
    }

    CompositionLocalProvider(
        LocalOwnerAccountAnchorReporter provides reportAnchor
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            CashierMenuScreenContent(
                state = uiState,
                syncBadgeCount = syncBadgeCount,
                onProfileAvatarClick = { showAccountSheet = true },
                onNotificationClick = { showNotificationAlert = true },
                onTerminalInfoClick = { showTerminalModal = true },
                onPosClick = onPosClick,
                onTransactionHistoryClick = onTransactionHistoryClick,
                onReceivablesClick = openReceivables,
                onCashSessionClick = onCashSessionClick,
                onCustomersClick = openCustomers,
                onSyncDataClick = openSyncData,
                onSettingsClick = onSettingsClick,
                onProfileClick = onProfileClick,
                notificationVisible = showNotificationAlert,
                notificationType = if (hasSyncAttention) AlertType.Warning else AlertType.Success,
                notificationTitle = if (hasSyncAttention) "Perlu perhatian sinkronisasi" else "Semua sistem normal",
                notificationMessage = if (hasSyncAttention) {
                    syncSubtitle
                } else {
                    "Tidak ada notifikasi baru. Status sinkronisasi kasir aktif."
                },
                notificationActionLabel = if (hasSyncAttention) "Lihat" else null,
                onNotificationAction = {
                    showNotificationAlert = false
                    openSyncData()
                },
                onDismissNotification = { showNotificationAlert = false },
            )

            if (showAccountSheet) {
                CashierAccountBottomSheet(
                    userName = resolvedName,
                    role = resolvedRole,
                    terminalId = terminalCode,
                    storeName = storeName,
                    offlineStatus = offlineStatus,
                    hasActiveShift = hasActiveShift,
                    onDismiss = { showAccountSheet = false },
                    onLockScreen = lockHost.onLock,
                    onSwitchCashier = lockHost.onLock,
                    onChangePin = onProfileClick,
                    onSyncDataClick = openSyncData,
                    syncBadgeCount = syncBadgeCount,
                    onLogout = onLogout,
                    devicePreferences = devicePreferences,
                    onProfileClick = onProfileClick,
                    onCashSessionClick = onCashSessionClick,
                    onSettingsClick = onSettingsClick,
                    anchorBounds = avatarAnchorBounds,
                )
            }

            if (showTerminalModal) {
                CashierTerminalInfoModalSheet(
                    userName = resolvedName,
                    storeName = storeName,
                    terminalCode = terminalCode,
                    syncBadgeCount = syncBadgeCount,
                    onSyncDataClick = openSyncData,
                    onDismiss = { showTerminalModal = false }
                )
            }

            CashierQuickPinLockHostOverlay(
                userName = resolvedName,
                enabled = onLockScreen == null,
                lockHost = lockHost,
            )
        }
    }
}

internal fun buildCashierMenuGroups(
    syncSubtitle: String,
    onCustomersClick: () -> Unit,
    onSyncDataClick: () -> Unit,
): List<OwnerPlainMenuGroup> = listOf(
    OwnerPlainMenuGroup(
        title = "Data & operasional",
        items = listOf(
            OwnerPlainMenuItem(
                tag = "cashier-menu-item-customers",
                title = "Pelanggan",
                subtitle = "Data & riwayat belanja pelanggan",
                icon = OwnerIcons.Customers,
                iconTint = OwnerGreenInk,
                onClick = onCustomersClick
            ),
            OwnerPlainMenuItem(
                tag = "cashier-menu-item-sync",
                title = "Sinkron Data",
                subtitle = syncSubtitle,
                icon = OwnerIcons.SyncArrows,
                iconTint = OwnerGreenInk,
                onClick = onSyncDataClick
            ),
        )
    ),
)

@Suppress("UNUSED_PARAMETER")
@Composable
internal fun CashierMenuScreenContent(
    state: OwnerMenuUiState,
    syncBadgeCount: Int = 0,
    onProfileAvatarClick: () -> Unit,
    onNotificationClick: () -> Unit = {},
    onTerminalInfoClick: () -> Unit = {},
    onPosClick: () -> Unit,
    onTransactionHistoryClick: () -> Unit,
    onReceivablesClick: () -> Unit,
    onCashSessionClick: () -> Unit,
    onCustomersClick: () -> Unit,
    onSyncDataClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onProfileClick: () -> Unit,
    modifier: Modifier = Modifier,
    notificationVisible: Boolean = false,
    notificationType: AlertType = AlertType.Success,
    notificationTitle: String = "",
    notificationMessage: String = "",
    notificationActionLabel: String? = null,
    onNotificationAction: () -> Unit = {},
    onDismissNotification: () -> Unit = {},
    phoneScrollState: ScrollState? = null,
    initialPhoneHeaderCollapsed: Boolean = false,
) {
    val groups = remember(
        state.syncSubtitle,
        onCustomersClick,
        onSyncDataClick,
    ) {
        buildCashierMenuGroups(
            syncSubtitle = state.syncSubtitle,
            onCustomersClick = onCustomersClick,
            onSyncDataClick = onSyncDataClick,
        )
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(SurfaceWhite)
    ) {
        val isTablet = maxWidth >= CASHIER_MENU_TABLET_BREAKPOINT
        if (isTablet) {
            GreenTabletSplitScaffold(
                navRail = {
                    CashierPosTabletNavRail(
                        activeDestination = CashierDestination.Menu,
                        onPosClick = onPosClick,
                        onTransactionHistoryClick = onTransactionHistoryClick,
                        onReceivablesClick = onReceivablesClick,
                        onCashSessionClick = onCashSessionClick,
                        onMenuClick = {},
                        onTerminalInfoClick = onTerminalInfoClick,
                        syncBadgeCount = syncBadgeCount,
                    )
                },
                title = "Menu",
                titleFontSize = 20.sp,
                trailingAction = {
                    OwnerMenuNotificationButton(onClick = onNotificationClick)
                },
                avatar = {},
                summaryAtBottom = true,
                summaryContent = {
                    OwnerMenuProfileCard(
                        state = state,
                        isTablet = true,
                        onClick = onProfileAvatarClick,
                    )
                },
                sheetBackgroundColor = OwnerTabletSheetBg,
                sheetTopPadding = 36.dp,
            ) {
                groups.forEachIndexed { index, group ->
                    if (index > 0) {
                        Spacer(modifier = Modifier.height(24.dp))
                    }
                    OwnerMenuSection(
                        group = group,
                        isTablet = true,
                    )
                }
            }
        } else {
            GreenCollapsingHeader(
                expandedTitle = "Menu",
                collapsedTitle = "Menu",
                expandedTitleFontSize = 24.sp,
                collapsedTitleFontSize = 20.sp,
                scrollState = phoneScrollState ?: rememberScrollState(),
                initialCollapsed = initialPhoneHeaderCollapsed,
                heroTopPadding = 8.dp,
                heroBottomPadding = 28.dp,
                sheetBackgroundColor = OwnerPageBg,
                trailingAction = {
                    OwnerMenuNotificationButton(onClick = onNotificationClick)
                },
                collapsedTrailingAction = {
                    GreenHeaderAvatar(
                        userName = state.userName,
                        synced = state.synced,
                        avatarSize = 36.dp,
                        onClick = onProfileAvatarClick,
                        testTag = "cashier-menu-collapsed-avatar-btn",
                    )
                },
                avatar = {},
                summaryContent = {
                    OwnerMenuProfileCard(
                        state = state,
                        isTablet = false,
                        onClick = onProfileAvatarClick,
                    )
                },
                bottomBar = {
                    CashierBottomNavigation(
                        activeDestination = CashierDestination.Menu,
                        onDashboardClick = onPosClick,
                        onPosClick = onPosClick,
                        onCashSessionClick = onCashSessionClick,
                        onTransactionHistoryClick = onTransactionHistoryClick,
                        onReceivablesClick = onReceivablesClick,
                        onMenuClick = {},
                        syncBadgeCount = syncBadgeCount,
                    )
                },
            ) {
                groups.forEachIndexed { index, group ->
                    if (index > 0) {
                        Spacer(modifier = Modifier.height(24.dp))
                    }
                    OwnerMenuSection(
                        group = group,
                        isTablet = false,
                    )
                }
            }
        }

        AppAlert(
            type = notificationType,
            title = notificationTitle,
            message = notificationMessage,
            actionLabel = notificationActionLabel,
            onAction = onNotificationAction,
            onDismiss = onDismissNotification,
            visible = notificationVisible,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 16.dp, end = 16.dp, bottom = if (isTablet) 24.dp else 96.dp)
        )
    }
}

@Preview(
    name = "Menu Kasir - Ponsel (412x915)",
    showBackground = true,
    widthDp = 412,
    heightDp = 915
)
@Composable
internal fun CashierMenuPhonePreview() {
    TbterminalappTheme {
        CashierMenuScreenContent(
            state = OwnerMenuUiState(
                userName = "Andi Pratama",
                role = "KASIR",
                storeName = "TB Maju Jaya",
                synced = true,
                syncSubtitle = "Semua data tersinkron",
            ),
            onProfileAvatarClick = {},
            onPosClick = {},
            onTransactionHistoryClick = {},
            onReceivablesClick = {},
            onCashSessionClick = {},
            onCustomersClick = {},
            onSyncDataClick = {},
            onSettingsClick = {},
            onProfileClick = {},
        )
    }
}

@Preview(
    name = "Menu Kasir - Tablet (1024x768)",
    showBackground = true,
    widthDp = 1024,
    heightDp = 768
)
@Composable
internal fun CashierMenuTabletPreview() {
    TbterminalappTheme {
        CashierMenuScreenContent(
            state = OwnerMenuUiState(
                userName = "Andi Pratama",
                role = "KASIR",
                storeName = "TB Maju Jaya",
                synced = true,
                syncSubtitle = "Semua data tersinkron",
            ),
            onProfileAvatarClick = {},
            onPosClick = {},
            onTransactionHistoryClick = {},
            onReceivablesClick = {},
            onCashSessionClick = {},
            onCustomersClick = {},
            onSyncDataClick = {},
            onSettingsClick = {},
            onProfileClick = {},
        )
    }
}
