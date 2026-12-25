package id.dagara.app.ui.dashboard.cashier

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.DagaraApplication
import id.dagara.app.data.auth.PinUnlockService
import id.dagara.app.data.repository.AuthRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.SyncMonitoringSnapshot
import id.dagara.app.data.sync.BackendStatus
import id.dagara.app.navigation.LocalCashierSyncNavigator
import id.dagara.app.ui.auth.AlertType
import id.dagara.app.ui.auth.AppAlert
import id.dagara.app.ui.auth.LogoutConfirmation
import id.dagara.app.ui.common.LocalStoreIdentity
import id.dagara.app.ui.common.displayStoreName
import id.dagara.app.ui.components.notifications.LocalOfflineStatus
import id.dagara.app.ui.dashboard.AccountSheet
import id.dagara.app.ui.dashboard.admin.AdminDestination
import id.dagara.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import id.dagara.app.ui.dashboard.owner.GreenCollapsingHeader
import id.dagara.app.ui.dashboard.owner.GreenHeaderAvatar
import id.dagara.app.ui.dashboard.owner.GreenTabletSplitScaffold
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import id.dagara.app.ui.dashboard.owner.OwnerMenuNotificationButton
import id.dagara.app.ui.dashboard.owner.OwnerMenuProfileCard
import id.dagara.app.ui.dashboard.owner.OwnerMenuSection
import id.dagara.app.ui.dashboard.owner.OwnerMenuUiState
import id.dagara.app.ui.dashboard.owner.OwnerPlainMenuGroup
import id.dagara.app.ui.dashboard.owner.OwnerPlainMenuItem
import id.dagara.app.ui.dashboard.owner.formatMenuSyncSubtitle
import id.dagara.app.ui.settings.resolveProfileStoreName
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.OwnerGreenInk
import id.dagara.app.ui.theme.OwnerPageBg
import id.dagara.app.ui.theme.OwnerTabletSheetBg
import id.dagara.app.ui.theme.SurfaceWhite
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val CASHIER_MENU_TABLET_BREAKPOINT = 600.dp

/**
 * Halaman penuh Menu Kasir untuk mode HP dan Tablet, senada dengan Menu Owner:
 * mengetuk avatar/kartu profil di header membuka [AccountSheet].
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
    val appContainer = (context.applicationContext as? DagaraApplication)?.appContainer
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

    var isPrinterConfigured by remember { mutableStateOf(true) }
    LaunchedEffect(appContainer) {
        if (appContainer != null) {
            isPrinterConfigured = withContext(Dispatchers.IO) {
                appContainer.localAppSettingsDataSource.getDevicePreferences().isPrinterConfigured
            }
        }
    }

    val initialStoreName = LocalStoreIdentity.current.displayStoreName()
    var resolvedName by remember(name) { mutableStateOf(name.trim().ifBlank { "Kasir" }) }
    var resolvedRole by remember(role) { mutableStateOf(role.ifBlank { "KASIR" }) }
    var storeName by remember(initialStoreName) { mutableStateOf(initialStoreName) }

    LaunchedEffect(authRepository, appContainer, name, role) {
        appContainer?.localAppSettingsDataSource?.let { settings ->
            val cachedName = runCatching { settings.getCachedStoreConfig().storeName }.getOrNull()
            resolveProfileStoreName(cachedName)?.let { storeName = it }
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
            resolveProfileStoreName(storeRes.data.storeName)?.let { storeName = it }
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
    var showLogoutConfirm by rememberSaveable { mutableStateOf(false) }
    var showNotificationAlert by rememberSaveable { mutableStateOf(false) }

    val hasSyncAttention = !isSynced ||
        syncSnapshot.totalFailed > 0 ||
        syncSnapshot.totalPending > 0 ||
        offlineStatus.pendingSyncCount > 0 ||
        offlineStatus.failedSyncCount > 0

    val syncBadgeCount = offlineStatus.totalSyncBadgeCount

    val openHelp: () -> Unit = { adminNavigator?.invoke(AdminDestination.Help) }

    Box(modifier = Modifier.fillMaxSize()) {
        CashierMenuScreenContent(
            state = uiState,
            syncBadgeCount = syncBadgeCount,
            onProfileAvatarClick = { showAccountSheet = true },
            onNotificationClick = { showNotificationAlert = true },
            onHelpClick = openHelp,
            onAboutClick = { adminNavigator?.invoke(AdminDestination.About) },
            onLockScreenClick = lockHost.onLock,
            onLogoutClick = { showLogoutConfirm = true },
            isPrinterConfigured = isPrinterConfigured,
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
            AccountSheet(
                userName = resolvedName,
                role = resolvedRole,
                unsentCount = syncBadgeCount,
                onDismiss = { showAccountSheet = false },
                onProfileClick = onProfileClick,
                onLockScreen = lockHost.onLock,
                onSyncClick = openSyncData,
                onLogout = onLogout,
            )
        }

        if (showLogoutConfirm) {
            LogoutConfirmation(onDismiss = { showLogoutConfirm = false }, onLogout = onLogout)
        }

        CashierQuickPinLockHostOverlay(
            userName = resolvedName,
            enabled = onLockScreen == null,
            lockHost = lockHost,
        )
    }
}

internal data class CashierMenuActions(
    val onCustomers: () -> Unit = {},
    val onSync: () -> Unit = {},
    val onDeviceSettings: () -> Unit = {},
    val onProfile: () -> Unit = {},
    val onLockScreen: () -> Unit = {},
    val onHelp: () -> Unit = {},
    val onAbout: () -> Unit = {},
    val onLogout: () -> Unit = {},
)

internal fun buildCashierMenuGroups(
    syncSubtitle: String,
    isPrinterConfigured: Boolean,
    actions: CashierMenuActions,
): List<OwnerPlainMenuGroup> {
    fun item(tag: String, title: String, subtitle: String, icon: ImageVector, onClick: () -> Unit) =
        OwnerPlainMenuItem("cashier-menu-item-$tag", title, subtitle, icon, OwnerGreenInk, onClick)

    return listOf(
        OwnerPlainMenuGroup(
            title = "Tugas",
            items = listOf(
                item("customers", "Pelanggan", "Data dan riwayat belanja pelanggan", OwnerIcons.Customers, actions.onCustomers),
                item("sync", "Sinkronisasi", syncSubtitle, OwnerIcons.SyncArrows, actions.onSync),
            ),
        ),
        OwnerPlainMenuGroup(
            title = "HP ini",
            items = listOf(
                item(
                    tag = "device-settings",
                    title = "Perangkat & printer",
                    subtitle = if (isPrinterConfigured) "Printer, pemindai, dan kunci layar" else "Printer belum diatur",
                    icon = if (isPrinterConfigured) OwnerIcons.Printer else OwnerIcons.PrinterOff,
                    onClick = actions.onDeviceSettings,
                ),
            ),
        ),
        OwnerPlainMenuGroup(
            title = "Akun",
            items = listOf(
                item("profile", "Profil", "Kata sandi dan PIN", OwnerIcons.UserSingle, actions.onProfile),
                item("pin-lock", "Kunci layar", "Buka lagi dengan PIN", OwnerIcons.LockClosed, actions.onLockScreen),
            ),
        ),
        OwnerPlainMenuGroup(
            title = "Bantuan",
            items = listOf(
                item("help", "Bantuan & dukungan", "Salin info aplikasi untuk bantuan", Icons.AutoMirrored.Outlined.HelpOutline, actions.onHelp),
                item("about", "Tentang Dagara", "Versi aplikasi", Icons.Outlined.Info, actions.onAbout),
            ),
        ),
        OwnerPlainMenuGroup(
            title = "Keluar",
            items = listOf(
                item("logout", "Keluar dari akun", "Kamu perlu masuk lagi untuk berjualan", OwnerIcons.Logout, actions.onLogout),
            ),
        ),
    )
}

@Composable
internal fun CashierMenuScreenContent(
    state: OwnerMenuUiState,
    syncBadgeCount: Int = 0,
    onProfileAvatarClick: () -> Unit,
    onNotificationClick: () -> Unit = {},
    onHelpClick: () -> Unit = {},
    onAboutClick: () -> Unit = {},
    onLockScreenClick: () -> Unit = {},
    onLogoutClick: () -> Unit = {},
    isPrinterConfigured: Boolean = true,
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
    val groups = buildCashierMenuGroups(
        syncSubtitle = state.syncSubtitle,
        isPrinterConfigured = isPrinterConfigured,
        actions = CashierMenuActions(
            onCustomers = onCustomersClick,
            onSync = onSyncDataClick,
            onDeviceSettings = onSettingsClick,
            onProfile = onProfileClick,
            onLockScreen = onLockScreenClick,
            onHelp = onHelpClick,
            onAbout = onAboutClick,
            onLogout = onLogoutClick,
        ),
    )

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
                        onHelpClick = onHelpClick,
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
    DagaraTheme {
        CashierMenuScreenContent(
            state = OwnerMenuUiState(
                userName = "Andi Pratama",
                role = "KASIR",
                storeName = "TB Maju Jaya",
                synced = true,
                syncSubtitle = "Semua data terkirim",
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
    DagaraTheme {
        CashierMenuScreenContent(
            state = OwnerMenuUiState(
                userName = "Andi Pratama",
                role = "KASIR",
                storeName = "TB Maju Jaya",
                synced = true,
                syncSubtitle = "Semua data terkirim",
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
