package id.dagara.app.ui.dashboard.cashier

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PointOfSale
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.TbTerminalApplication
import id.dagara.app.data.auth.PinUnlockService
import id.dagara.app.data.local.database.DevicePreferences
import id.dagara.app.data.sync.BackendStatus
import id.dagara.app.data.sync.OfflineStatus
import id.dagara.app.navigation.LocalCashierSyncNavigator
import id.dagara.app.ui.auth.LocalPinUnlockService
import id.dagara.app.ui.auth.LocalQuickPinLockClockConfig
import id.dagara.app.ui.auth.QuickPinLockController
import id.dagara.app.ui.auth.QuickPinLockUiState
import id.dagara.app.ui.auth.QuickPinLockViewModel
import id.dagara.app.ui.common.AppBranding
import id.dagara.app.ui.common.LocalStoreIdentity
import id.dagara.app.ui.common.LocalTerminalIdentity
import id.dagara.app.ui.common.displayStoreName
import id.dagara.app.ui.common.displayTerminalCode
import id.dagara.app.ui.dashboard.BrandedRoleTopBar
import id.dagara.app.ui.dashboard.LocalBackofficePageNavigation
import id.dagara.app.ui.dashboard.RoleHeaderDropdownItem
import id.dagara.app.ui.dashboard.RoleHeaderMenuItem
import id.dagara.app.ui.dashboard.resolveRoleStatusBadge
import id.dagara.app.ui.dashboard.admin.AdminDestination
import id.dagara.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import id.dagara.app.ui.dashboard.owner.OwnerVectorIcon
import id.dagara.app.ui.dashboard.owner.ownerTextStyle
import id.dagara.app.ui.offline.OfflineStatusIndicatorHost
import id.dagara.app.ui.components.notifications.StatusBannerHost
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.BrandTint
import id.dagara.app.ui.theme.ChipBg
import id.dagara.app.ui.theme.FieldErrorColor
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.theme.OwnerAmberBg
import id.dagara.app.ui.theme.OwnerAmberInk
import id.dagara.app.ui.theme.OwnerAmberWarning
import id.dagara.app.ui.theme.OwnerBorder
import id.dagara.app.ui.theme.OwnerDivider
import id.dagara.app.ui.theme.OwnerGreenInk
import id.dagara.app.ui.theme.OwnerHeroGreen
import id.dagara.app.ui.theme.OwnerIconTintSoft
import id.dagara.app.ui.theme.OwnerLine
import id.dagara.app.ui.theme.OwnerOnlineDot
import id.dagara.app.ui.theme.OwnerPageBg
import id.dagara.app.ui.theme.OwnerTextMuted
import id.dagara.app.ui.theme.OwnerTextPrimary
import id.dagara.app.ui.theme.SurfaceWhite
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val CashierShellBackground = OwnerPageBg
private val CashierSidebarBackground = SurfaceWhite
private val CashierSidebarTextPrimary = OwnerTextPrimary
private val CashierSidebarTextSecondary = OwnerTextMuted
private val CashierSidebarLine = OwnerLine
private val CashierSidebarTeal = OwnerGreenInk
private val CashierSidebarSelected = OwnerIconTintSoft
internal val CashierExpandedBreakpoint = 840.dp

enum class CashierDestination {
    Dashboard,
    Pos,
    CashSession,
    TransactionHistory,
    Customers,
    Receivables,
    ReceivablePayments,
    SyncData,
    Menu,
    Profile,
    Settings
}

internal fun CashierDestination.isCashierRootDestination(): Boolean = when (this) {
    CashierDestination.Dashboard,
    CashierDestination.Pos,
    CashierDestination.CashSession,
    CashierDestination.TransactionHistory,
    CashierDestination.Receivables,
    CashierDestination.Menu -> true
    CashierDestination.Customers,
    CashierDestination.ReceivablePayments,
    CashierDestination.SyncData,
    CashierDestination.Profile,
    CashierDestination.Settings -> false
}

internal class CashierQuickPinLockHostState(
    val uiState: QuickPinLockUiState,
    val onLock: () -> Unit,
    val onPinChange: (String) -> Unit,
    val onUnlock: () -> Unit,
)

@Composable
internal fun rememberCashierQuickPinLockHostState(
    keySuffix: String,
    onLockScreen: (() -> Unit)? = null,
    pinUnlockService: PinUnlockService? = null,
): CashierQuickPinLockHostState {
    val context = LocalContext.current
    val appContainer = (context.applicationContext as? TbTerminalApplication)?.appContainer
    val effectivePinUnlockService = pinUnlockService ?: LocalPinUnlockService.current ?: appContainer?.pinUnlockService
    val clockConfig = LocalQuickPinLockClockConfig.current
    val viewModelStoreOwner = LocalViewModelStoreOwner.current
    val lockViewModel = if (onLockScreen == null && viewModelStoreOwner != null) {
        viewModel<QuickPinLockViewModel>(
            viewModelStoreOwner = viewModelStoreOwner,
            key = "cashier_quick_pin_lock_$keySuffix",
            factory = QuickPinLockViewModel.factory(
                pinUnlockService = effectivePinUnlockService,
                clockMillis = clockConfig.clockMillis,
                elapsedRealtimeMillis = clockConfig.elapsedRealtimeMillis,
                lockoutTickIntervalMillis = clockConfig.lockoutTickIntervalMillis,
            ),
        )
    } else {
        null
    }
    val fallbackScope = rememberCoroutineScope()
    val fallbackController = if (onLockScreen == null && lockViewModel == null) {
        remember(effectivePinUnlockService, clockConfig) {
            QuickPinLockController(
                scope = fallbackScope,
                pinUnlockService = effectivePinUnlockService,
                clockMillis = clockConfig.clockMillis,
                elapsedRealtimeMillis = clockConfig.elapsedRealtimeMillis,
                lockoutTickIntervalMillis = clockConfig.lockoutTickIntervalMillis,
            )
        }
    } else {
        null
    }
    if (fallbackController != null) {
        DisposableEffect(fallbackController) {
            onDispose { fallbackController.clear() }
        }
    }
    val quickPinLockState by (
        lockViewModel?.uiState ?: fallbackController?.uiState
        )?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(QuickPinLockUiState()) }

    val lifecycleOwner = LocalLifecycleOwner.current
    if (onLockScreen == null && quickPinLockState.isScreenLocked) {
        DisposableEffect(lifecycleOwner, lockViewModel, fallbackController) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    lockViewModel?.refreshLockout() ?: fallbackController?.refreshLockout()
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
            }
        }
    }

    return CashierQuickPinLockHostState(
        uiState = quickPinLockState,
        onLock = {
            if (onLockScreen != null) {
                onLockScreen()
            } else {
                lockViewModel?.lockScreen() ?: fallbackController?.lockScreen()
            }
        },
        onPinChange = { pin ->
            lockViewModel?.updatePinInput(pin) ?: fallbackController?.updatePinInput(pin)
        },
        onUnlock = {
            lockViewModel?.unlockScreen() ?: fallbackController?.unlockScreen()
        },
    )
}

@Composable
internal fun CashierQuickPinLockHostOverlay(
    userName: String,
    enabled: Boolean,
    lockHost: CashierQuickPinLockHostState,
) {
    if (enabled && lockHost.uiState.isScreenLocked) {
        id.dagara.app.ui.checkout.components.QuickPinLockOverlay(
            cashierName = userName,
            pinInput = lockHost.uiState.pinInput,
            errorMessage = lockHost.uiState.errorMessage,
            onPinChange = lockHost.onPinChange,
            onUnlock = lockHost.onUnlock,
            isLoading = lockHost.uiState.isUnlocking,
            isLockedOut = lockHost.uiState.isLockedOut,
        )
    }
}

@Composable
fun CashierDashboardShell(
    userName: String,
    role: String,
    activeDestination: CashierDestination,
    onDashboardClick: () -> Unit,
    onPosClick: () -> Unit,
    onCashSessionClick: () -> Unit = {},
    onTransactionHistoryClick: () -> Unit = {},
    onStockCheckClick: (() -> Unit)? = null,
    onReceivablesClick: (() -> Unit)? = null,
    onCustomersClick: (() -> Unit)? = null,
    onReceivablePaymentsClick: (() -> Unit)? = null,
    onProfileClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
    onSyncDataClick: (() -> Unit)? = null,
    onMenuClick: (() -> Unit)? = null,
    onBackClick: (() -> Unit)? = null,
    onLogout: () -> Unit,
    onLockScreen: (() -> Unit)? = null,
    pinUnlockService: PinUnlockService? = null,
    showHeader: Boolean = true,
    showBottomBar: Boolean = true,
    showProfileMenu: Boolean = false,
    pageTitle: String? = null,
    topBarActions: (@Composable () -> Unit)? = null,
    content: @Composable (Modifier) -> Unit
) {
    val context = LocalContext.current
    val app = context.applicationContext as? TbTerminalApplication
    val appContainer = app?.appContainer
    val offlineStatusFlow = remember(appContainer) { appContainer?.offlineStatusRepository?.status }
    val offlineStatus by (offlineStatusFlow?.collectAsState(initial = OfflineStatus()) ?: remember { mutableStateOf(OfflineStatus()) })
    var devicePreferences by remember { mutableStateOf(DevicePreferences()) }
    LaunchedEffect(appContainer) {
        devicePreferences = withContext(Dispatchers.IO) {
            appContainer?.localAppSettingsDataSource?.getDevicePreferences() ?: DevicePreferences()
        }
    }
    var hasActiveShift by remember { mutableStateOf(false) }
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
    }

    var showAccountBottomSheet by rememberSaveable { mutableStateOf(false) }
    val effectiveShowProfileMenu = false
    val adminNavigator = LocalAdminDestinationNavigator.current
    val cashierSyncNavigator = LocalCashierSyncNavigator.current
    val openSyncData: () -> Unit = onSyncDataClick ?: {
        cashierSyncNavigator?.invoke()
        Unit
    }
    val syncBadgeCount = offlineStatus.totalSyncBadgeCount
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
    val openMenu: () -> Unit = onMenuClick ?: {
        adminNavigator?.invoke(AdminDestination.MoreHub)
        Unit
    }

    var showTerminalModal by rememberSaveable { mutableStateOf(false) }
    val storeIdentity = LocalStoreIdentity.current
    val terminalIdentity = LocalTerminalIdentity.current
    val resolvedStoreName = storeIdentity.displayStoreName()
    val resolvedTerminalCode = terminalIdentity.displayTerminalCode()
    val lockHost = rememberCashierQuickPinLockHostState(
        keySuffix = activeDestination.name,
        onLockScreen = onLockScreen,
        pinUnlockService = pinUnlockService,
    )
    val handleLock = lockHost.onLock

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(CashierShellBackground)
    ) {
        val isExpandedScreen = maxWidth >= CashierExpandedBreakpoint

        if (isExpandedScreen) {
            Row(modifier = Modifier.fillMaxSize()) {
                CashierPosTabletNavRail(
                    activeDestination = activeDestination,
                    onPosClick = onPosClick,
                    onTransactionHistoryClick = onTransactionHistoryClick,
                    onReceivablesClick = openReceivables,
                    onCashSessionClick = onCashSessionClick,
                    onMenuClick = openMenu,
                    onTerminalInfoClick = { showTerminalModal = true },
                    syncBadgeCount = syncBadgeCount,
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    StatusBannerHost(offlineStatus = offlineStatus, onBannerClick = openSyncData)
                    content(Modifier.weight(1f))
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                if (showHeader) {
                    if (activeDestination == CashierDestination.CashSession) {
                        CashierKasTopBar(
                            userName = userName,
                            role = role,
                            title = pageTitle ?: "Kas Harian & Shift",
                            subtitle = resolvedStoreName.ifBlank { AppBranding.PRODUCT_NAME },
                            offlineStatus = offlineStatus,
                            devicePreferences = devicePreferences,
                            onAccountClick = { showAccountBottomSheet = true },
                            onSettingsClick = onSettingsClick,
                            onSyncDataClick = openSyncData,
                            onLockClick = handleLock
                        )
                    } else {
                        CashierCompactTopBar(
                            userName = userName,
                            role = role,
                            offlineStatus = offlineStatus,
                            title = pageTitle ?: when (activeDestination) {
                                CashierDestination.TransactionHistory -> "Riwayat Transaksi"
                                CashierDestination.Pos -> "Transaksi Kasir (POS)"
                                CashierDestination.Receivables -> "Piutang Pelanggan"
                                CashierDestination.ReceivablePayments -> "Riwayat Pembayaran Piutang"
                                CashierDestination.Customers -> "Pelanggan"
                                CashierDestination.SyncData -> "Sinkron Data"
                                CashierDestination.Menu -> "Menu"
                                else -> "POS"
                            },
                            subtitle = resolvedStoreName.ifBlank { AppBranding.PRODUCT_NAME },
                            storeName = resolvedStoreName,
                            topBarActions = topBarActions,
                            showProfileMenu = false,
                            onBackClick = onBackClick,
                            onTerminalInfoClick = { showTerminalModal = true },
                            onProfileClick = onProfileClick,
                            onSettingsClick = onSettingsClick,
                            onLogout = onLogout,
                            onLockClick = handleLock
                        )
                    }
                }
                StatusBannerHost(offlineStatus = offlineStatus, onBannerClick = openSyncData)
                content(Modifier.weight(1f))
                if (showBottomBar) {
                    CashierBottomNavigation(
                        activeDestination = activeDestination,
                        onDashboardClick = onDashboardClick,
                        onPosClick = onPosClick,
                        onCashSessionClick = onCashSessionClick,
                        onTransactionHistoryClick = onTransactionHistoryClick,
                        onReceivablesClick = openReceivables,
                        onMenuClick = openMenu,
                        syncBadgeCount = syncBadgeCount,
                    )
                }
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
                onChangePin = onProfileClick,
                onSyncDataClick = openSyncData,
                syncBadgeCount = syncBadgeCount,
                onLogout = onLogout,
                devicePreferences = devicePreferences,
                onProfileClick = onProfileClick,
                onCashSessionClick = onCashSessionClick,
                onSettingsClick = onSettingsClick,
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

@Composable
internal fun CashierKasTopBar(
    userName: String,
    role: String,
    title: String,
    subtitle: String,
    offlineStatus: OfflineStatus,
    devicePreferences: DevicePreferences,
    onAccountClick: () -> Unit,
    onSettingsClick: () -> Unit = onAccountClick,
    onSyncDataClick: () -> Unit = onAccountClick,
    onLockClick: () -> Unit
) {
    val displayName = remember(userName) {
        val trimmed = userName.trim()
        if (trimmed.isEmpty() || trimmed.equals("kasir", ignoreCase = true)) {
            "Kasir"
        } else {
            trimmed
        }
    }
    val userInitial = remember(displayName) {
        displayName.firstOrNull()?.uppercase() ?: "K"
    }

    Surface(
        color = SurfaceWhite,
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                val strokePx = 1.dp.toPx()
                drawLine(
                    color = OwnerLine,
                    start = Offset(0f, size.height - strokePx / 2f),
                    end = Offset(size.width, size.height - strokePx / 2f),
                    strokeWidth = strokePx
                )
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
        ) {
            // Baris 1: Judul Halaman + Chip Identitas Kasir + Tombol Gembok Kunci PIN
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f, fill = false)) {
                    Text(
                        text = title,
                        style = ownerTextStyle(
                            fontSize = 18.sp,
                            lineHeight = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = Ink
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        style = ownerTextStyle(
                            fontSize = 11.5.sp,
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = Muted
                        ),
                        maxLines = 1
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Chip Identitas Kasir (Membuka Bottom Sheet Akun)
                    Surface(
                        onClick = onAccountClick,
                        shape = RoundedCornerShape(20.dp),
                        color = ChipBg,
                        border = BorderStroke(1.dp, OwnerBorder),
                        modifier = Modifier.heightIn(min = 36.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(BrandTint),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = userInitial,
                                    style = ownerTextStyle(
                                        fontSize = 10.sp,
                                        lineHeight = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = OwnerGreenInk
                                    )
                                )
                            }
                            Text(
                                text = displayName,
                                style = ownerTextStyle(
                                    fontSize = 12.sp,
                                    lineHeight = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Ink
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Ikon Gembok Kecil (Akses Cepat 1 Ketukan Kunci PIN)
                    IconButton(
                        onClick = onLockClick,
                        modifier = Modifier.size(44.dp)
                    ) {
                        OwnerVectorIcon(
                            imageVector = OwnerIcons.LockClosed,
                            contentDescription = "Kunci Layar (PIN)",
                            tint = Ink,
                            size = 20.dp
                        )
                    }
                }
            }

            // Baris 2: Chip Status Permanen (Jaringan/Sync + Printer)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CashierNetworkStatusChip(status = offlineStatus, onClick = onSyncDataClick)
                CashierPrinterStatusChip(preferences = devicePreferences, onClick = onSettingsClick)
            }
        }
    }
}

@Composable
fun CashierNetworkStatusChip(
    status: OfflineStatus,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val isOnline = status.isInternetOnline && status.backendStatus == BackendStatus.CONNECTED
    val syncCount = status.totalSyncBadgeCount
    val hasPending = syncCount > 0
    val dotColor = when {
        !status.isInternetOnline || status.backendStatus == BackendStatus.UNREACHABLE -> OwnerAmberInk
        hasPending -> Brand
        else -> OwnerGreenInk
    }
    val chipBg = when {
        !isOnline || hasPending -> OwnerAmberBg
        else -> BrandTint
    }
    val chipBorder = when {
        !isOnline || hasPending -> Color(0xFFEBD39E)
        else -> OwnerBorder
    }
    val textColor = when {
        !isOnline || hasPending -> OwnerAmberInk
        else -> OwnerGreenInk
    }
    val label = when {
        !status.isInternetOnline -> "Offline"
        status.backendStatus == BackendStatus.UNREACHABLE -> "Server Terputus"
        hasPending -> "Sync ($syncCount)"
        else -> "Online"
    }

    Surface(
        onClick = { onClick?.invoke() },
        enabled = onClick != null,
        shape = RoundedCornerShape(20.dp),
        color = chipBg,
        border = BorderStroke(1.dp, chipBorder),
        modifier = modifier.heightIn(min = 30.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = textColor
            )
        }
    }
}

@Composable
fun CashierPrinterStatusChip(
    preferences: DevicePreferences,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val isConfigured = preferences.printerBluetoothAddress.isNotBlank()
    val chipBg = if (isConfigured) ChipBg else OwnerAmberBg
    val chipBorder = if (isConfigured) OwnerBorder else Color(0xFFEBD39E)
    val textColor = if (isConfigured) Ink else OwnerAmberInk
    val label = if (isConfigured) "${preferences.paperSize} Siap" else "Printer Belum Diatur"

    Surface(
        onClick = { onClick?.invoke() },
        enabled = onClick != null,
        shape = RoundedCornerShape(20.dp),
        color = chipBg,
        border = BorderStroke(1.dp, chipBorder),
        modifier = modifier.heightIn(min = 30.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            OwnerVectorIcon(
                imageVector = if (isConfigured) OwnerIcons.Printer else OwnerIcons.PrinterOff,
                tint = textColor,
                size = 13.dp
            )
            Text(
                text = label,
                style = ownerTextStyle(
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = textColor
                )
            )
        }
    }
}

@Composable
private fun CashierCompactTopBar(
    userName: String,
    role: String,
    offlineStatus: OfflineStatus = OfflineStatus(),
    title: String = AppBranding.PRODUCT_NAME,
    subtitle: String = "Terminal Kasir",
    storeName: String = "",
    topBarActions: (@Composable () -> Unit)? = null,
    showProfileMenu: Boolean = true,
    onBackClick: (() -> Unit)? = null,
    onTerminalInfoClick: () -> Unit,
    onProfileClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onLogout: () -> Unit,
    onLockClick: () -> Unit = {}
) {
    val displayName = remember(userName) {
        val trimmed = userName.trim()
        if (trimmed.isEmpty() || trimmed.equals("kasir", ignoreCase = true)) {
            "Kasir"
        } else {
            trimmed
        }
    }

    val barActions: (@Composable RowScope.() -> Unit)? = if (topBarActions != null) {
        { topBarActions() }
    } else {
        null
    }

    val roleSubtitle = remember(storeName) {
        storeName.trim().takeIf(String::isNotBlank)?.let { "KASIR · ${it.uppercase()}" } ?: "KASIR"
    }
    val statusBadge = remember(offlineStatus) {
        resolveRoleStatusBadge(offlineStatus = offlineStatus, onlineLabel = "Online")
    }

    BrandedRoleTopBar(
        displayName = displayName,
        defaultInitial = "K",
        roleSubtitle = roleSubtitle,
        statusBadgeText = statusBadge.text,
        statusBadgeDotColor = statusBadge.dotColor,
        statusBadgeTextColor = statusBadge.textColor,
        title = title,
        subtitle = subtitle,
        onBackClick = onBackClick,
        onBrandClick = onTerminalInfoClick,
        showProfileMenu = showProfileMenu,
        actions = barActions,
        menuItems = listOf(
            RoleHeaderMenuItem(
                icon = Icons.Outlined.Person,
                label = "Profil Saya",
                textColor = Color(0xFF334155),
                iconColor = Color(0xFF64748B),
                onClick = onProfileClick,
            ),
            RoleHeaderMenuItem(
                icon = Icons.Outlined.Settings,
                label = "Pengaturan",
                textColor = Color(0xFF334155),
                iconColor = Color(0xFF64748B),
                onClick = onSettingsClick,
            ),
            RoleHeaderMenuItem(
                icon = Icons.Outlined.Lock,
                label = "Kunci Layar (PIN)",
                textColor = Color(0xFF334155),
                iconColor = Color(0xFF64748B),
                showDividerBefore = true,
                trailingBadge = "Shift",
                onClick = onLockClick,
            ),
            RoleHeaderMenuItem(
                icon = Icons.AutoMirrored.Outlined.Logout,
                label = "Keluar",
                textColor = Color(0xFFE11D48),
                iconColor = Color(0xFFE11D48),
                onClick = onLogout,
            ),
        ),
    )
}

@Suppress("UNUSED_PARAMETER")
@Composable
internal fun CashierBottomNavigation(
    activeDestination: CashierDestination,
    onDashboardClick: () -> Unit,
    onPosClick: () -> Unit,
    onCashSessionClick: () -> Unit,
    onTransactionHistoryClick: () -> Unit,
    onReceivablesClick: () -> Unit,
    onMenuClick: () -> Unit = {},
    syncBadgeCount: Int = 0,
    modifier: Modifier = Modifier,
) {
    val items = cashierPrimaryNavItems(
        onPosClick = onPosClick,
        onTransactionHistoryClick = onTransactionHistoryClick,
        onReceivablesClick = onReceivablesClick,
        onCashSessionClick = onCashSessionClick,
    )
    val isMenuSelected = isCashierSecondaryMenuSelected(activeDestination)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(OwnerPageBg)
            .drawBehind {
                val strokePx = 1.dp.toPx()
                drawLine(
                    color = OwnerLine,
                    start = Offset(0f, strokePx / 2f),
                    end = Offset(size.width, strokePx / 2f),
                    strokeWidth = strokePx
                )
            }
            .navigationBarsPadding()
            .height(80.dp)
            .padding(start = 8.dp, top = 8.dp, end = 8.dp, bottom = 16.dp)
            .testTag("cashier-bottom-nav"),
        verticalAlignment = Alignment.Top
    ) {
        items.forEach { item ->
            val selected = isCashierPrimaryNavSelected(item.destination, activeDestination)

            Column(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 56.dp)
                    .clickable(
                        role = Role.Tab,
                        onClick = item.onClick
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier.size(width = 56.dp, height = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    OwnerVectorIcon(
                        imageVector = item.icon,
                        contentDescription = item.label,
                        tint = if (selected) OwnerGreenInk else OwnerTextMuted,
                        size = 24.dp
                    )
                }
                Text(
                    text = item.label,
                    style = ownerTextStyle(
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (selected) OwnerGreenInk else OwnerTextMuted
                    ),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 56.dp)
                .clickable(
                    role = Role.Button,
                    onClick = onMenuClick
                )
                .testTag("cashier-bottom-nav-menu"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier.size(width = 56.dp, height = 32.dp),
                contentAlignment = Alignment.Center
            ) {
                OwnerVectorIcon(
                    imageVector = OwnerIcons.MenuGrid,
                    contentDescription = "Menu kasir",
                    tint = if (isMenuSelected) OwnerGreenInk else OwnerTextMuted,
                    size = 24.dp
                )
                if (syncBadgeCount > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 2.dp, end = 12.dp)
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(OwnerAmberWarning)
                            .border(1.5.dp, OwnerPageBg, CircleShape)
                    )
                }
            }
            Text(
                text = "Menu",
                style = ownerTextStyle(
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = if (isMenuSelected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (isMenuSelected) OwnerGreenInk else OwnerTextMuted
                ),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private data class CashierBottomNavItem(
    val destination: CashierDestination,
    val label: String,
    val icon: ImageVector,
    val onClick: () -> Unit
)

private fun cashierPrimaryNavItems(
    onPosClick: () -> Unit,
    onTransactionHistoryClick: () -> Unit,
    onReceivablesClick: () -> Unit,
    onCashSessionClick: () -> Unit,
): List<CashierBottomNavItem> = listOf(
    CashierBottomNavItem(CashierDestination.Pos, "POS", OwnerIcons.Cart, onPosClick),
    CashierBottomNavItem(CashierDestination.TransactionHistory, "Riwayat", OwnerIcons.Receipt, onTransactionHistoryClick),
    CashierBottomNavItem(CashierDestination.Receivables, "Piutang", OwnerIcons.Wallet, onReceivablesClick),
    CashierBottomNavItem(CashierDestination.CashSession, "Kas", OwnerIcons.Banknote, onCashSessionClick),
)

private fun isCashierPrimaryNavSelected(
    itemDestination: CashierDestination,
    activeDestination: CashierDestination,
): Boolean = activeDestination == itemDestination ||
    (itemDestination == CashierDestination.Receivables &&
        activeDestination == CashierDestination.ReceivablePayments)

private fun isCashierSecondaryMenuSelected(activeDestination: CashierDestination): Boolean =
    activeDestination in setOf(
        CashierDestination.Menu,
        CashierDestination.Customers,
        CashierDestination.SyncData,
        CashierDestination.Profile,
        CashierDestination.Settings,
    )

@Composable
internal fun CashierPosTabletNavRail(
    activeDestination: CashierDestination,
    onPosClick: () -> Unit,
    onTransactionHistoryClick: () -> Unit,
    onReceivablesClick: () -> Unit,
    onCashSessionClick: () -> Unit,
    onMenuClick: () -> Unit = {},
    onTerminalInfoClick: () -> Unit,
    syncBadgeCount: Int = 0,
    modifier: Modifier = Modifier,
) {
    val primaryItems = cashierPrimaryNavItems(
        onPosClick = onPosClick,
        onTransactionHistoryClick = onTransactionHistoryClick,
        onReceivablesClick = onReceivablesClick,
        onCashSessionClick = onCashSessionClick,
    )
    val isSecondaryMenuDestination = isCashierSecondaryMenuSelected(activeDestination)

    Column(
        modifier = modifier
            .width(88.dp)
            .fillMaxHeight()
            .background(SurfaceWhite)
            .drawBehind {
                val strokePx = 1.dp.toPx()
                drawLine(
                    color = OwnerLine,
                    start = Offset(size.width - strokePx / 2f, 0f),
                    end = Offset(size.width - strokePx / 2f, size.height),
                    strokeWidth = strokePx
                )
            }
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(top = 16.dp, bottom = 20.dp)
            .testTag("cashier-tablet-nav-rail"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .padding(bottom = 16.dp)
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(OwnerHeroGreen)
                .clickable(role = Role.Button, onClick = onTerminalInfoClick),
            contentAlignment = Alignment.Center
        ) {
            OwnerVectorIcon(
                imageVector = OwnerIcons.Storefront,
                contentDescription = "Info Terminal",
                tint = OnBrand,
                size = 20.dp
            )
        }

        primaryItems.forEach { item ->
            val selected = isCashierPrimaryNavSelected(item.destination, activeDestination)
            Column(
                modifier = Modifier
                    .width(72.dp)
                    .heightIn(min = 64.dp)
                    .clickable(role = Role.Tab, onClick = item.onClick),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier.size(width = 56.dp, height = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    OwnerVectorIcon(
                        imageVector = item.icon,
                        contentDescription = item.label,
                        tint = if (selected) OwnerGreenInk else OwnerTextMuted,
                        size = 22.dp
                    )
                }
                Text(
                    text = item.label,
                    style = ownerTextStyle(
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) OwnerGreenInk else OwnerTextMuted
                    ),
                    maxLines = 1
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        Column(
            modifier = Modifier
                .width(72.dp)
                .heightIn(min = 64.dp)
                .clickable(
                    role = Role.Button,
                    onClick = onMenuClick
                )
                .testTag("cashier-tablet-nav-rail-menu"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier.size(width = 56.dp, height = 32.dp),
                contentAlignment = Alignment.Center
            ) {
                OwnerVectorIcon(
                    imageVector = OwnerIcons.MenuGrid,
                    contentDescription = "Menu kasir",
                    tint = if (isSecondaryMenuDestination) OwnerGreenInk else OwnerTextMuted,
                    size = 22.dp
                )
                if (syncBadgeCount > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 2.dp, end = 12.dp)
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(OwnerAmberWarning)
                            .border(1.5.dp, SurfaceWhite, CircleShape)
                    )
                }
            }
            Text(
                text = "Menu",
                style = ownerTextStyle(
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = if (isSecondaryMenuDestination) FontWeight.Bold else FontWeight.Medium,
                    color = if (isSecondaryMenuDestination) OwnerGreenInk else OwnerTextMuted
                ),
                maxLines = 1
            )
        }
    }
}

@Suppress("UNUSED_PARAMETER")
@Composable
internal fun CashierShellSidebar(
    userName: String,
    role: String,
    storeName: String = "",
    activeDestination: CashierDestination,
    onDashboardClick: () -> Unit,
    onPosClick: () -> Unit,
    onCashSessionClick: () -> Unit,
    onTransactionHistoryClick: () -> Unit,
    onStockCheckClick: () -> Unit = {},
    onCustomersClick: () -> Unit,
    onReceivablesClick: () -> Unit,
    onReceivablePaymentsClick: () -> Unit,
    onProfileClick: () -> Unit = {},
    onSettingsClick: () -> Unit,
    onSyncDataClick: () -> Unit = {},
    syncBadgeCount: Int = 0,
    onLogout: () -> Unit,
    onLockClick: () -> Unit = {},
    onTerminalInfoClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(CashierSidebarBackground)
            .drawBehind {
                val strokePx = 1.dp.toPx()
                drawLine(
                    color = CashierSidebarLine,
                    start = Offset(size.width - strokePx / 2f, 0f),
                    end = Offset(size.width - strokePx / 2f, size.height),
                    strokeWidth = strokePx
                )
            }
            .statusBarsPadding()
    ) {
        CashierSidebarBrand(
            storeName = storeName,
            onTerminalInfoClick = onTerminalInfoClick,
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            CashierSidebarSectionHeader("TRANSAKSI")
            CashierShellSidebarItem(
                icon = OwnerIcons.Cart,
                text = "POS",
                isActive = activeDestination == CashierDestination.Pos,
                onClick = onPosClick
            )
            CashierShellSidebarItem(
                icon = OwnerIcons.Receipt,
                text = "Riwayat Transaksi",
                isActive = activeDestination == CashierDestination.TransactionHistory,
                onClick = onTransactionHistoryClick
            )

            Spacer(modifier = Modifier.height(14.dp))
            CashierSidebarSectionHeader("PELANGGAN & PIUTANG")
            CashierShellSidebarItem(
                icon = OwnerIcons.Wallet,
                text = "Piutang Pelanggan",
                isActive = activeDestination == CashierDestination.Receivables,
                onClick = onReceivablesClick
            )
            CashierShellSidebarItem(
                icon = OwnerIcons.CreditCard,
                text = "Pembayaran Piutang",
                isActive = activeDestination == CashierDestination.ReceivablePayments,
                onClick = onReceivablePaymentsClick
            )
            CashierShellSidebarItem(
                icon = OwnerIcons.Customers,
                text = "Pelanggan",
                isActive = activeDestination == CashierDestination.Customers,
                onClick = onCustomersClick
            )

            Spacer(modifier = Modifier.height(14.dp))
            CashierSidebarSectionHeader("SHIFT & SISTEM")
            CashierShellSidebarItem(
                icon = OwnerIcons.Banknote,
                text = "Kas Harian & Shift",
                isActive = activeDestination == CashierDestination.CashSession,
                onClick = onCashSessionClick
            )
            CashierShellSidebarItem(
                icon = OwnerIcons.SyncArrows,
                text = "Sinkron Data",
                isActive = activeDestination == CashierDestination.SyncData,
                badgeCount = syncBadgeCount,
                onClick = onSyncDataClick
            )
        }
        OfflineStatusIndicatorHost(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            onClick = onSyncDataClick,
        )
        HorizontalDivider(color = OwnerDivider)
        CashierSidebarProfileSection(
            userName = userName,
            role = role,
            storeName = storeName,
            onProfileClick = onProfileClick,
            onSettingsClick = onSettingsClick,
            onLogout = onLogout,
            onLockClick = onLockClick
        )
    }
}

@Composable
private fun CashierSidebarSectionHeader(title: String) {
    Text(
        text = title,
        style = ownerTextStyle(
            fontSize = 10.5.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = CashierSidebarTextSecondary,
            letterSpacing = 0.6.sp
        ),
        modifier = Modifier.padding(start = 12.dp, top = 4.dp, bottom = 6.dp)
    )
}

@Composable
private fun CashierSidebarBrand(
    storeName: String = "",
    onTerminalInfoClick: () -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onTerminalInfoClick)
            .padding(start = 18.dp, top = 16.dp, end = 16.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.size(40.dp)) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .align(Alignment.TopStart)
                    .clip(RoundedCornerShape(11.dp))
                    .background(OwnerHeroGreen),
                contentAlignment = Alignment.Center
            ) {
                OwnerVectorIcon(
                    imageVector = OwnerIcons.Storefront,
                    tint = OnBrand,
                    size = 20.dp
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(11.dp)
                    .background(SurfaceWhite, CircleShape)
                    .padding(1.5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(OwnerOnlineDot)
                )
            }
        }
        Spacer(modifier = Modifier.width(11.dp))
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = storeName.trim().ifBlank { AppBranding.PRODUCT_NAME },
                style = ownerTextStyle(
                    fontSize = 15.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Ink
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "Terminal Kasir",
                style = ownerTextStyle(
                    fontSize = 11.5.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = Muted
                )
            )
        }
    }
}

@Composable
private fun CashierShellSidebarItem(
    icon: ImageVector,
    text: String,
    isActive: Boolean = false,
    tint: Color = CashierSidebarTextPrimary,
    badgeCount: Int = 0,
    onClick: () -> Unit
) {
    val contentColor = if (isActive) CashierSidebarTeal else tint

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (isActive) CashierSidebarSelected else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OwnerVectorIcon(
            imageVector = icon,
            tint = if (isActive) CashierSidebarTeal else CashierSidebarTextSecondary,
            contentDescription = text,
            size = 20.dp
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = text,
            style = ownerTextStyle(
                fontSize = 13.5.sp,
                lineHeight = 18.sp,
                fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                color = contentColor
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (badgeCount > 0) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(OwnerAmberBg)
                    .padding(horizontal = 7.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = badgeCount.toString(),
                    style = ownerTextStyle(
                        fontSize = 11.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = OwnerAmberInk,
                        tabularNumbers = true
                    )
                )
            }
        }
    }
}

@Suppress("UNUSED_PARAMETER")
@Composable
private fun CashierSidebarProfileSection(
    userName: String,
    role: String,
    storeName: String = "",
    onProfileClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onLogout: () -> Unit,
    onLockClick: () -> Unit = {}
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val displayName = remember(userName) {
        val trimmed = userName.trim()
        if (trimmed.isEmpty() || trimmed.equals("kasir", ignoreCase = true)) {
            "Kasir"
        } else {
            trimmed
        }
    }
    val userInitial = remember(displayName) {
        displayName.firstOrNull()?.uppercase() ?: "K"
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        if (expanded) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                shape = RoundedCornerShape(16.dp),
                color = SurfaceWhite,
                border = BorderStroke(1.dp, OwnerBorder),
                shadowElevation = 2.dp
            ) {
                Column(
                    modifier = Modifier.padding(6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    RoleHeaderDropdownItem(
                        icon = Icons.Outlined.Person,
                        label = "Profil Saya",
                        textColor = Ink,
                        iconColor = Muted,
                        onClick = {
                            expanded = false
                            onProfileClick()
                        }
                    )
                    RoleHeaderDropdownItem(
                        icon = Icons.Outlined.Settings,
                        label = "Pengaturan",
                        textColor = Ink,
                        iconColor = Muted,
                        onClick = {
                            expanded = false
                            onSettingsClick()
                        }
                    )
                    HorizontalDivider(
                        color = OwnerDivider,
                        thickness = 1.dp,
                        modifier = Modifier.padding(vertical = 2.dp)
                    )
                    RoleHeaderDropdownItem(
                        icon = Icons.Outlined.Lock,
                        label = "Kunci Layar (PIN)",
                        textColor = Ink,
                        iconColor = Muted,
                        trailingBadge = "Shift",
                        onClick = {
                            expanded = false
                            onLockClick()
                        }
                    )
                    RoleHeaderDropdownItem(
                        icon = Icons.AutoMirrored.Outlined.Logout,
                        label = "Keluar",
                        textColor = FieldErrorColor,
                        iconColor = FieldErrorColor,
                        onClick = {
                            expanded = false
                            onLogout()
                        }
                    )
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(BrandTint),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = userInitial,
                    style = ownerTextStyle(
                        fontSize = 14.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = OwnerGreenInk
                    )
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = displayName,
                    style = ownerTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Ink
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = storeName.trim().takeIf(String::isNotBlank)?.let { "KASIR · ${it.uppercase()}" } ?: "KASIR",
                    style = ownerTextStyle(
                        fontSize = 10.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = Muted
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.Outlined.ExpandMore,
                contentDescription = null,
                tint = if (expanded) OwnerGreenInk else Muted,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
fun CashierTerminalInfoModalSheet(
    userName: String,
    storeName: String = "",
    terminalCode: String = AppBranding.UNREGISTERED_TERMINAL_LABEL,
    syncBadgeCount: Int = 0,
    onSyncDataClick: () -> Unit = {},
    onDismiss: () -> Unit
) {
    id.dagara.app.ui.components.AppSheetModal(
        title = "Detail Terminal Kasir",
        subtitle = "Online · Sinkronisasi Berjalan",
        onDismiss = onDismiss,
        maxPhoneHeightFraction = id.dagara.app.ui.dashboard.owner.OWNER_FILTER_MAX_PHONE_HEIGHT_FRACTION,
        footer = { isTablet ->
            id.dagara.app.ui.components.AppSheetFooter(
                isTablet = isTablet,
                primaryText = "Tutup",
                onPrimaryClick = onDismiss,
                secondaryText = if (syncBadgeCount > 0) "Sinkron Data ($syncBadgeCount)" else "Sinkron Data",
                onSecondaryClick = {
                    onDismiss()
                    onSyncDataClick()
                },
                secondaryWeight = 1.2f,
                primaryWeight = 1f
            )
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Status Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(BrandTint)
                    .border(1.dp, OwnerBorder, RoundedCornerShape(14.dp))
                    .padding(14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "STATUS JARINGAN & TERMINAL",
                        style = ownerTextStyle(
                            fontSize = 10.sp,
                            lineHeight = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Muted,
                            letterSpacing = 0.5.sp
                        )
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "ONLINE",
                            style = ownerTextStyle(
                                fontSize = 14.5.sp,
                                lineHeight = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = OwnerGreenInk
                            )
                        )
                        Text(
                            text = "· Tersambung Cloud Server",
                            style = ownerTextStyle(
                                fontSize = 12.sp,
                                lineHeight = 15.sp,
                                fontWeight = FontWeight.Medium,
                                color = Muted
                            )
                        )
                    }
                    Text(
                        text = "Transaksi kasir otomatis tersinkronisasi langsung ke cloud dan data stok terintegrasi real-time.",
                        style = ownerTextStyle(
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.Normal,
                            color = Muted
                        )
                    )
                }
            }

            // List Info Cards
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TerminalDetailRow(
                    label = "Nama Toko",
                    value = storeName.trim().ifBlank { "-" },
                    subValue = ""
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(ChipBg)
                            .border(1.dp, OwnerBorder, RoundedCornerShape(12.dp))
                            .padding(12.dp)
                    ) {
                        Column {
                            Text(
                                text = "ID Terminal",
                                style = ownerTextStyle(
                                    fontSize = 11.sp,
                                    lineHeight = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Muted
                                )
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "$terminalCode ",
                                    style = ownerTextStyle(
                                        fontSize = 12.sp,
                                        lineHeight = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Ink
                                    )
                                )
                                Text(
                                    text = "(Kasir)",
                                    style = ownerTextStyle(
                                        fontSize = 10.sp,
                                        lineHeight = 13.sp,
                                        fontWeight = FontWeight.Normal,
                                        color = Muted
                                    )
                                )
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(ChipBg)
                            .border(1.dp, OwnerBorder, RoundedCornerShape(12.dp))
                            .padding(12.dp)
                    ) {
                        Column {
                            Text(
                                text = "Versi Aplikasi",
                                style = ownerTextStyle(
                                    fontSize = 11.sp,
                                    lineHeight = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Muted
                                )
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "v1.0.0 ",
                                    style = ownerTextStyle(
                                        fontSize = 12.sp,
                                        lineHeight = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Ink
                                    )
                                )
                                Text(
                                    text = "(Build 1)",
                                    style = ownerTextStyle(
                                        fontSize = 10.sp,
                                        lineHeight = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = OwnerGreenInk
                                    )
                                )
                            }
                        }
                    }
                }

                TerminalDetailRow(
                    label = "Perangkat & IP",
                    value = "Terminal Android POS",
                    subValue = "(Online)"
                )

                TerminalDetailRow(
                    label = "Kasir Bertugas",
                    value = userName.ifBlank { "Kasir" },
                    subValue = "(Shift Aktif)"
                )
            }
        }
    }
}

@Composable
private fun TerminalDetailRow(
    label: String,
    value: String,
    subValue: String = ""
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ChipBg)
            .border(1.dp, OwnerBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = ownerTextStyle(
                    fontSize = 12.sp,
                    lineHeight = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = Muted
                )
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = value,
                    style = ownerTextStyle(
                        fontSize = 12.sp,
                        lineHeight = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Ink
                    )
                )
                if (subValue.isNotEmpty()) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = subValue,
                        style = ownerTextStyle(
                            fontSize = 10.5.sp,
                            lineHeight = 13.sp,
                            fontWeight = FontWeight.Normal,
                            color = Muted
                        )
                    )
                }
            }
        }
    }
}
