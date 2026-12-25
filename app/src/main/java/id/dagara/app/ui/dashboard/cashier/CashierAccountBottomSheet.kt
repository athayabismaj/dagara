package id.dagara.app.ui.dashboard.cashier

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.BuildConfig
import id.dagara.app.data.local.database.DevicePreferences
import id.dagara.app.data.sync.BackendStatus
import id.dagara.app.data.sync.OfflineStatus
import id.dagara.app.ui.auth.DevServerConfigDialog
import id.dagara.app.ui.auth.LocalDevServerConfigStore
import id.dagara.app.ui.auth.LocalLogoutAllDevices
import id.dagara.app.ui.checkout.components.LocalUncertainOrders
import id.dagara.app.ui.checkout.components.UncertainOrdersReminder
import id.dagara.app.ui.common.AppBranding
import id.dagara.app.ui.components.AppAlertDialog
import id.dagara.app.ui.dashboard.AccountMenuItem
import id.dagara.app.ui.dashboard.AdaptiveAccountPopoverDialog
import id.dagara.app.ui.dashboard.AdaptiveAccountPopoverOverlay
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import id.dagara.app.ui.dashboard.owner.ownerTextStyle
import id.dagara.app.ui.theme.BrandTint
import id.dagara.app.ui.theme.ChipBg
import id.dagara.app.ui.theme.FieldErrorColor
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OwnerAmberBg
import id.dagara.app.ui.theme.OwnerAmberInk
import id.dagara.app.ui.theme.OwnerSyncDot

private data class CashierAccountPopoverSpec(
    val displayName: String,
    val userInitial: String,
    val headerSubtitle: String,
    val isNetworkHealthy: Boolean,
    val hasSyncIssues: Boolean,
    val accountUtilityItems: List<AccountMenuItem>,
    val storeSettingsItems: List<AccountMenuItem>,
)

@Suppress("UNUSED_PARAMETER")
@Composable
private fun rememberCashierAccountPopoverSpec(
    userName: String,
    offlineStatus: OfflineStatus,
    hasActiveShift: Boolean,
    devicePreferences: DevicePreferences,
    syncBadgeCount: Int,
    onDismiss: () -> Unit,
    onLockScreen: () -> Unit,
    onSwitchCashier: () -> Unit,
    onCashSessionClick: (() -> Unit)?,
    onSettingsClick: (() -> Unit)?,
): CashierAccountPopoverSpec {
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
    val isNetworkHealthy = offlineStatus.isInternetOnline && offlineStatus.backendStatus == BackendStatus.CONNECTED
    val hasSyncIssues = !isNetworkHealthy || syncBadgeCount > 0 || offlineStatus.totalSyncBadgeCount > 0
    val isPrinterConfigured = devicePreferences.printerBluetoothAddress.isNotBlank()

    val logoutAllClick = LocalLogoutAllDevices.current
    val devServerStore = LocalDevServerConfigStore.current
    var showDevServerDialog by remember { mutableStateOf(false) }

    val accountUtilityItems = buildList {
        if (logoutAllClick != null) {
            add(
                AccountMenuItem(
                    tag = "account-row-logout-all",
                    icon = OwnerIcons.LockClosed,
                    label = "Keluar semua perangkat",
                    onClick = {
                        onDismiss()
                        logoutAllClick()
                    }
                )
            )
        }
        if (BuildConfig.DEBUG && devServerStore?.isRuntimeOverrideEnabled == true) {
            add(
                AccountMenuItem(
                    tag = "account-row-dev-server",
                    icon = Icons.Outlined.Settings,
                    label = "Server Dev",
                    onClick = { showDevServerDialog = true },
                )
            )
        }
    }

    if (BuildConfig.DEBUG && showDevServerDialog && devServerStore?.isRuntimeOverrideEnabled == true) {
        DevServerConfigDialog(
            store = devServerStore,
            onDismiss = { showDevServerDialog = false },
        )
    }

    val storeSettingsItems = buildList {
        if (onSettingsClick != null) {
            add(
                AccountMenuItem(
                    tag = "account-row-device-settings",
                    icon = if (isPrinterConfigured) OwnerIcons.Printer else OwnerIcons.PrinterOff,
                    label = "Perangkat & printer",
                    statusText = if (isPrinterConfigured) "Siap" else "Atur",
                    statusDotColor = if (isPrinterConfigured) OwnerSyncDot else OwnerAmberInk,
                    statusTextColor = if (isPrinterConfigured) Muted else OwnerAmberInk,
                    onClick = {
                        onDismiss()
                        onSettingsClick()
                    }
                )
            )
        }
    }

    return CashierAccountPopoverSpec(
        displayName = displayName,
        userInitial = userInitial,
        headerSubtitle = "Kasir · Lihat profil",
        isNetworkHealthy = isNetworkHealthy,
        hasSyncIssues = hasSyncIssues,
        accountUtilityItems = accountUtilityItems,
        storeSettingsItems = storeSettingsItems,
    )
}

/**
 * Menu akun Kasir adaptif bergaya Owner:
 * - Ponsel (< 600dp): modal bottom sheet ringkas dari tepi bawah.
 * - Tablet (>= 600dp): floating dropdown popover ramping tertambat ke kartu/avatar akun.
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun CashierAccountBottomSheet(
    userName: String,
    role: String = "Kasir",
    terminalId: String = AppBranding.UNREGISTERED_TERMINAL_LABEL,
    storeName: String = "",
    offlineStatus: OfflineStatus,
    hasActiveShift: Boolean,
    onDismiss: () -> Unit,
    onLockScreen: () -> Unit,
    onSwitchCashier: () -> Unit,
    onChangePin: () -> Unit,
    onSyncDataClick: () -> Unit = {},
    syncBadgeCount: Int = offlineStatus.totalSyncBadgeCount,
    onLogout: () -> Unit,
    devicePreferences: DevicePreferences = DevicePreferences(),
    onProfileClick: (() -> Unit)? = null,
    onCashSessionClick: (() -> Unit)? = null,
    onSettingsClick: (() -> Unit)? = null,
    anchorBounds: IntRect? = null,
    modifier: Modifier = Modifier,
) {
    var showLogoutConfirmDialog by remember { mutableStateOf(false) }

    if (!showLogoutConfirmDialog) {
        val spec = rememberCashierAccountPopoverSpec(
            userName = userName,
            offlineStatus = offlineStatus,
            hasActiveShift = hasActiveShift,
            devicePreferences = devicePreferences,
            syncBadgeCount = syncBadgeCount,
            onDismiss = onDismiss,
            onLockScreen = onLockScreen,
            onSwitchCashier = onSwitchCashier,
            onCashSessionClick = onCashSessionClick,
            onSettingsClick = onSettingsClick,
        )
        val resolvedProfileClick = onProfileClick ?: onChangePin

        AdaptiveAccountPopoverDialog(
            displayName = spec.displayName,
            userInitial = spec.userInitial,
            headerSubtitle = spec.headerSubtitle,
            isNetworkHealthy = spec.isNetworkHealthy,
            hasSyncIssues = spec.hasSyncIssues,
            offlineStatus = offlineStatus,
            onDismiss = onDismiss,
            onProfileClick = {
                onDismiss()
                resolvedProfileClick()
            },
            onSyncClick = {
                onDismiss()
                onSyncDataClick()
            },
            accountUtilityItems = spec.accountUtilityItems,
            storeSettingsItems = spec.storeSettingsItems,
            onRequestLogout = { showLogoutConfirmDialog = true },
            anchorBounds = anchorBounds,
            animateEntrance = true,
            sheetTestTag = "cashier-account-bottom-sheet",
            modifier = modifier,
        )
    } else {
        CashierLogoutConfirmDialog(
            hasActiveShift = hasActiveShift,
            pendingSyncCount = offlineStatus.pendingSyncCount,
            onDismiss = { showLogoutConfirmDialog = false },
            onConfirmLogout = {
                showLogoutConfirmDialog = false
                onDismiss()
                onLogout()
            },
            onLeaveToCheck = {
                showLogoutConfirmDialog = false
                onDismiss()
            },
        )
    }
}

@Composable
internal fun CashierAccountPopoverOverlay(
    userName: String,
    offlineStatus: OfflineStatus,
    hasActiveShift: Boolean,
    devicePreferences: DevicePreferences = DevicePreferences(),
    syncBadgeCount: Int = offlineStatus.totalSyncBadgeCount,
    onDismiss: () -> Unit,
    onProfileClick: () -> Unit,
    onLockScreen: () -> Unit,
    onSwitchCashier: () -> Unit,
    onCashSessionClick: (() -> Unit)? = null,
    onSettingsClick: (() -> Unit)? = null,
    onSyncDataClick: () -> Unit = {},
    onRequestLogout: () -> Unit,
    anchorBounds: IntRect? = null,
    animateEntrance: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val spec = rememberCashierAccountPopoverSpec(
        userName = userName,
        offlineStatus = offlineStatus,
        hasActiveShift = hasActiveShift,
        devicePreferences = devicePreferences,
        syncBadgeCount = syncBadgeCount,
        onDismiss = onDismiss,
        onLockScreen = onLockScreen,
        onSwitchCashier = onSwitchCashier,
        onCashSessionClick = onCashSessionClick,
        onSettingsClick = onSettingsClick,
    )

    AdaptiveAccountPopoverOverlay(
        displayName = spec.displayName,
        userInitial = spec.userInitial,
        headerSubtitle = spec.headerSubtitle,
        isNetworkHealthy = spec.isNetworkHealthy,
        hasSyncIssues = spec.hasSyncIssues,
        offlineStatus = offlineStatus,
        onDismiss = onDismiss,
        onProfileClick = {
            onDismiss()
            onProfileClick()
        },
        onSyncClick = {
            onDismiss()
            onSyncDataClick()
        },
        accountUtilityItems = spec.accountUtilityItems,
        storeSettingsItems = spec.storeSettingsItems,
        onRequestLogout = onRequestLogout,
        anchorBounds = anchorBounds,
        animateEntrance = animateEntrance,
        sheetTestTag = "cashier-account-bottom-sheet",
        modifier = modifier,
    )
}

@Composable
internal fun CashierLogoutConfirmDialog(
    hasActiveShift: Boolean,
    pendingSyncCount: Int,
    onDismiss: () -> Unit,
    onConfirmLogout: () -> Unit,
    onLeaveToCheck: () -> Unit = onDismiss,
) {
    val hasWarnings = hasActiveShift || pendingSyncCount > 0 || LocalUncertainOrders.current.count > 0

    AppAlertDialog(
        title = if (hasWarnings) "Peringatan sebelum keluar" else "Keluar dari akun?",
        onDismiss = onDismiss,
        confirmText = if (hasWarnings) "Tetap keluar" else "Keluar",
        onConfirm = onConfirmLogout,
        dismissText = "Batal",
        icon = if (hasWarnings) Icons.Outlined.Warning else Icons.AutoMirrored.Outlined.Logout,
        iconTint = if (hasWarnings) FieldErrorColor else Ink,
        iconBackgroundColor = if (hasWarnings) FieldErrorColor.copy(alpha = 0.12f) else BrandTint,
        isDestructive = hasWarnings
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            UncertainOrdersReminder(onLeave = onLeaveToCheck)
            if (hasActiveShift) {
                Text(
                    text = "• Shift kasir saat ini masih aktif. Pastikan kasir pengganti mengetahui atau lakukan Tutup Shift terlebih dahulu.",
                    style = ownerTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Medium,
                        color = FieldErrorColor
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(FieldErrorColor.copy(alpha = 0.08f))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                )
            }
            if (pendingSyncCount > 0) {
                Text(
                    text = "• Terdapat $pendingSyncCount transaksi yang belum tersinkron ke server.",
                    style = ownerTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Medium,
                        color = OwnerAmberInk
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(OwnerAmberBg)
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                )
            }
            Text(
                text = if (hasWarnings) {
                    "Apakah Anda yakin tetap ingin keluar dari akun sekarang?"
                } else {
                    "Apakah Anda yakin ingin keluar dari akun kasir?"
                },
                style = ownerTextStyle(
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    color = Muted
                )
            )
        }
    }
}
