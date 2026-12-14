package id.dagara.app.ui.dashboard.owner

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntRect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.dagara.app.TbTerminalApplication
import id.dagara.app.data.local.database.DevicePreferences
import id.dagara.app.data.repository.SyncMonitoringSnapshot
import id.dagara.app.data.sync.BackendStatus
import id.dagara.app.data.sync.OfflineStatus
import id.dagara.app.ui.dashboard.BackofficeAccountBottomSheet
import id.dagara.app.ui.dashboard.admin.AdminDestination
import kotlin.math.roundToInt

@Immutable
internal data class OwnerAccountContextState(
    val offlineStatus: OfflineStatus = OfflineStatus(),
    val devicePreferences: DevicePreferences = DevicePreferences(),
    val isNetworkHealthy: Boolean = true,
    val failedSyncCount: Int = 0
) {
    val isSynced: Boolean
        get() = isNetworkHealthy && failedSyncCount == 0
}

/**
 * Membaca status konektivitas offline, preferensi perangkat, dan antrean sinkronisasi
 * agar avatar & sheet akun di hub Owner selalu konsisten dengan Beranda.
 */
@Composable
internal fun rememberOwnerAccountContextState(): OwnerAccountContextState {
    val context = LocalContext.current
    val appContainer = (context.applicationContext as? TbTerminalApplication)?.appContainer
    val offlineStatusFlow = remember(appContainer) { appContainer?.offlineStatusRepository?.status }
    val syncSnapshotFlow = remember(appContainer) { appContainer?.syncMonitoringRepository?.observeSnapshot() }

    val offlineStatus by (
        offlineStatusFlow?.collectAsState(initial = OfflineStatus())
            ?: remember { mutableStateOf(OfflineStatus()) }
        )
    val syncSnapshot by (
        syncSnapshotFlow?.collectAsState(initial = null)
            ?: remember { mutableStateOf<SyncMonitoringSnapshot?>(null) }
        )
    var devicePreferences by remember { mutableStateOf(DevicePreferences()) }
    LaunchedEffect(appContainer) {
        devicePreferences = appContainer?.localAppSettingsDataSource?.getDevicePreferences() ?: DevicePreferences()
    }

    val isNetworkHealthy = remember(offlineStatus) {
        offlineStatus.isInternetOnline && offlineStatus.backendStatus != BackendStatus.UNREACHABLE
    }

    val failedSyncCount = syncSnapshot?.totalFailed ?: 0

    return remember(offlineStatus, devicePreferences, isNetworkHealthy, failedSyncCount) {
        OwnerAccountContextState(
            offlineStatus = offlineStatus,
            devicePreferences = devicePreferences,
            isNetworkHealthy = isNetworkHealthy,
            failedSyncCount = failedSyncCount
        )
    }
}

internal val LocalOwnerAccountAnchorReporter = staticCompositionLocalOf<((IntRect) -> Unit)?> { null }

@Composable
internal fun Modifier.reportOwnerAvatarAnchor(
    onAnchorChanged: ((IntRect) -> Unit)?
): Modifier {
    if (onAnchorChanged == null) return this
    val view = LocalView.current
    val screenLoc = remember { IntArray(2) }
    return this.onGloballyPositioned { coords ->
        if (!coords.isAttached) return@onGloballyPositioned
        view.getLocationOnScreen(screenLoc)
        val rootBounds = coords.boundsInRoot()
        onAnchorChanged(
            IntRect(
                left = screenLoc[0] + rootBounds.left.roundToInt(),
                top = screenLoc[1] + rootBounds.top.roundToInt(),
                right = screenLoc[0] + rootBounds.right.roundToInt(),
                bottom = screenLoc[1] + rootBounds.bottom.roundToInt()
            )
        )
    }
}

/**
 * Host bersama untuk menampilkan [BackofficeAccountBottomSheet] dari header hub Owner.
 */
@Composable
internal fun OwnerAccountSheetHost(
    visible: Boolean,
    userName: String,
    role: String,
    offlineStatus: OfflineStatus,
    devicePreferences: DevicePreferences,
    onDismiss: () -> Unit,
    onNavigate: (AdminDestination, () -> Unit) -> Unit,
    onLogout: () -> Unit,
    onSettingsClick: () -> Unit = {},
    onSyncCenterClick: () -> Unit = {},
    onReportsClick: () -> Unit = {},
    anchorBounds: IntRect? = null
) {
    if (!visible) return

    BackofficeAccountBottomSheet(
        userName = userName,
        role = role,
        offlineStatus = offlineStatus,
        devicePreferences = devicePreferences,
        onDismiss = onDismiss,
        onProfileClick = { onNavigate(AdminDestination.Profile, onSettingsClick) },
        onSettingsClick = { onNavigate(AdminDestination.DeviceSettings, onSettingsClick) },
        onSyncCenterClick = { onNavigate(AdminDestination.SyncCenter, onSyncCenterClick) },
        onReportsClick = { onNavigate(AdminDestination.Reports, onReportsClick) },
        onStoreSettingsClick = { onNavigate(AdminDestination.StoreSettings, onSettingsClick) },
        onDeviceSettingsClick = { onNavigate(AdminDestination.DeviceSettings, onSettingsClick) },
        onReceiptSettingsClick = { onNavigate(AdminDestination.ReceiptSettings, onSettingsClick) },
        onLogout = onLogout,
        anchorBounds = anchorBounds
    )
}

@Composable
internal fun OwnerAccountPopoverContainer(
    showSheet: Boolean,
    userName: String,
    role: String,
    offlineStatus: OfflineStatus,
    devicePreferences: DevicePreferences,
    onDismiss: () -> Unit,
    onNavigate: (AdminDestination, () -> Unit) -> Unit,
    onLogout: () -> Unit,
    onSettingsClick: () -> Unit = {},
    onSyncCenterClick: () -> Unit = {},
    onReportsClick: () -> Unit = {},
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    var avatarAnchorBounds by remember { mutableStateOf<IntRect?>(null) }
    val reportAnchor = remember {
        { bounds: IntRect -> avatarAnchorBounds = bounds }
    }

    CompositionLocalProvider(
        LocalOwnerAccountAnchorReporter provides reportAnchor
    ) {
        Box(modifier = modifier.fillMaxSize()) {
            content()
            OwnerAccountSheetHost(
                visible = showSheet,
                userName = userName,
                role = role,
                offlineStatus = offlineStatus,
                devicePreferences = devicePreferences,
                onDismiss = onDismiss,
                onNavigate = onNavigate,
                onLogout = onLogout,
                onSettingsClick = onSettingsClick,
                onSyncCenterClick = onSyncCenterClick,
                onReportsClick = onReportsClick,
                anchorBounds = avatarAnchorBounds
            )
        }
    }
}
