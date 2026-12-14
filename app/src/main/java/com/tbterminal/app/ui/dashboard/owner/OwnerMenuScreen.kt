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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import com.tbterminal.app.TbTerminalApplication
import com.tbterminal.app.data.local.model.SyncStatus
import com.tbterminal.app.data.remote.NetworkResult
import com.tbterminal.app.data.repository.AuthRepository
import com.tbterminal.app.data.repository.RepositoryResult
import com.tbterminal.app.data.repository.SyncMonitoringSnapshot
import com.tbterminal.app.data.sync.BackendStatus
import com.tbterminal.app.data.sync.OfflineStatus
import com.tbterminal.app.navigation.AppAccessPolicy
import com.tbterminal.app.navigation.AppCapability
import com.tbterminal.app.ui.auth.AlertType
import com.tbterminal.app.ui.auth.AppAlert
import com.tbterminal.app.ui.common.LocalStoreIdentity
import com.tbterminal.app.ui.common.displayStoreName
import com.tbterminal.app.ui.dashboard.admin.AdminDestination
import com.tbterminal.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import com.tbterminal.app.ui.theme.OwnerPageBg
import com.tbterminal.app.ui.theme.OwnerTabletSheetBg
import com.tbterminal.app.ui.theme.SurfaceWhite
import com.tbterminal.app.ui.theme.TbterminalappTheme

private val OWNER_MENU_TABLET_BREAKPOINT = 600.dp

@Suppress("UNUSED_PARAMETER")
@Composable
fun OwnerMenuScreen(
    name: String,
    role: String,
    authRepository: AuthRepository,
    onDashboardClick: () -> Unit,
    onProfileClick: () -> Unit,
    onLogout: () -> Unit,
    onFallbackTransactions: () -> Unit = {},
    onFallbackFinance: () -> Unit = {},
    onFallbackStock: () -> Unit = {},
) {
    val context = LocalContext.current
    val appContainer = (context.applicationContext as? TbTerminalApplication)?.appContainer
    val destinationNavigator = LocalAdminDestinationNavigator.current
    val accountContext = rememberOwnerAccountContextState()
    var showAccountSheet by rememberSaveable { mutableStateOf(false) }
    var showNotificationAlert by rememberSaveable { mutableStateOf(false) }

    val offlineStatusFlow = remember(appContainer) { appContainer?.offlineStatusRepository?.status }
    val offlineStatus by (
        offlineStatusFlow?.collectAsState(initial = OfflineStatus())
            ?: remember { mutableStateOf(OfflineStatus()) }
        )

    val syncSnapshotFlow = remember(appContainer) { appContainer?.syncMonitoringRepository?.observeSnapshot() }
    val syncSnapshot by (
        syncSnapshotFlow?.collectAsState(initial = SyncMonitoringSnapshot())
            ?: remember { mutableStateOf(SyncMonitoringSnapshot()) }
        )

    val initialStoreName = LocalStoreIdentity.current.displayStoreName()
    var resolvedName by remember(name) { mutableStateOf(name.ifBlank { "Pemilik Toko" }) }
    var resolvedRole by remember(role) { mutableStateOf(role) }
    var storeName by remember(initialStoreName) { mutableStateOf(initialStoreName) }
    var pendingSyncReviewCount by remember { mutableStateOf(0) }
    val observedReviewCountFlow = remember(appContainer) { appContainer?.ownerSyncReviewRepository?.pendingCountFlow }
    val observedReviewCount by (
        observedReviewCountFlow?.collectAsStateWithLifecycle()
            ?: remember { mutableStateOf<Int?>(null) }
        )
    LaunchedEffect(observedReviewCount) {
        observedReviewCount?.let { pendingSyncReviewCount = it }
    }

    val menuScope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasResumedMenuOnce by remember { mutableStateOf(false) }
    DisposableEffect(lifecycleOwner, appContainer, role) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                if (hasResumedMenuOnce) {
                    if (AppAccessPolicy.can(role, AppCapability.SYNC)) {
                        menuScope.launch {
                            val countRes = runCatching {
                                appContainer?.ownerSyncReviewRepository?.getPendingCount()
                            }.getOrNull()
                            if (countRes is RepositoryResult.Success) {
                                pendingSyncReviewCount = countRes.data
                            }
                        }
                    }
                } else {
                    hasResumedMenuOnce = true
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(authRepository, appContainer, name, role) {
        appContainer?.localAppSettingsDataSource?.let { settings ->
            val cachedName = runCatching { settings.getCachedStoreConfig().storeName }.getOrNull()
            resolveDisplayStoreName(cachedName)?.let { storeName = it }
        }

        if (AppAccessPolicy.can(role, AppCapability.SYNC)) {
            val countRes = runCatching { appContainer?.ownerSyncReviewRepository?.getPendingCount() }.getOrNull()
            if (countRes is RepositoryResult.Success) {
                pendingSyncReviewCount = countRes.data
            }
        }

        val profileRes = runCatching { authRepository.getProfile() }.getOrNull()
        if (profileRes is RepositoryResult.Success) {
            val profile = profileRes.data
            if (profile.name.isNotBlank()) {
                resolvedName = profile.name
            }
            if (profile.role.isNotBlank()) {
                resolvedRole = profile.role
            }
        }

        val storeRes = runCatching { appContainer?.storeSettingsRepository?.getStoreSettings() }.getOrNull()
        if (storeRes is RepositoryResult.Success) {
            resolveDisplayStoreName(storeRes.data.storeName)?.let { storeName = it }
        }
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

    val uiState = remember(resolvedName, resolvedRole, storeName, isSynced, syncSubtitle, pendingSyncReviewCount) {
        OwnerMenuUiState(
            userName = resolvedName,
            role = resolvedRole,
            storeName = storeName,
            photoUrl = null,
            synced = isSynced,
            syncSubtitle = syncSubtitle,
            pendingSyncReviewCount = pendingSyncReviewCount,
        )
    }

    fun handleNavSelect(destination: DashboardNavDestination) {
        when (destination) {
            DashboardNavDestination.BERANDA ->
                destinationNavigator?.invoke(AdminDestination.Dashboard) ?: onDashboardClick()
            DashboardNavDestination.TRANSAKSI ->
                destinationNavigator?.invoke(AdminDestination.TransactionsHub) ?: onFallbackTransactions()
            DashboardNavDestination.KEUANGAN ->
                destinationNavigator?.invoke(AdminDestination.FinanceHub) ?: onFallbackFinance()
            DashboardNavDestination.STOK ->
                destinationNavigator?.invoke(AdminDestination.StockHub) ?: onFallbackStock()
            DashboardNavDestination.MENU -> Unit
        }
    }

    fun navigateDest(dest: AdminDestination, fallback: () -> Unit) {
        destinationNavigator?.invoke(dest)
            ?: if (dest == AdminDestination.Profile) onProfileClick() else fallback()
    }

    OwnerAccountPopoverContainer(
        showSheet = showAccountSheet,
        userName = resolvedName,
        role = resolvedRole,
        offlineStatus = accountContext.offlineStatus,
        devicePreferences = accountContext.devicePreferences,
        onDismiss = { showAccountSheet = false },
        onNavigate = ::navigateDest,
        onLogout = onLogout
    ) {
        val hasSyncAttention = !isSynced ||
            syncSnapshot.totalFailed > 0 ||
            syncSnapshot.totalPending > 0 ||
            offlineStatus.pendingSyncCount > 0 ||
            offlineStatus.failedSyncCount > 0

        MenuScreenContent(
            state = uiState,
            onProfileClick = { showAccountSheet = true },
            onDestinationClick = { destination -> destinationNavigator?.invoke(destination) },
            onNavSelect = ::handleNavSelect,
            onNotificationClick = { showNotificationAlert = true },
            notificationVisible = showNotificationAlert,
            notificationType = if (hasSyncAttention) AlertType.Warning else AlertType.Success,
            notificationTitle = if (hasSyncAttention) "Perlu perhatian sinkronisasi" else "Semua sistem normal",
            notificationMessage = if (hasSyncAttention) {
                syncSubtitle
            } else {
                "Tidak ada notifikasi baru. Status sinkronisasi toko aktif."
            },
            notificationActionLabel = if (hasSyncAttention) "Lihat" else null,
            onNotificationAction = {
                showNotificationAlert = false
                destinationNavigator?.invoke(AdminDestination.SyncCenter)
            },
            onDismissNotification = { showNotificationAlert = false }
        )
    }
}

internal fun formatMenuSyncSubtitle(
    offlineStatus: OfflineStatus,
    syncSnapshot: SyncMonitoringSnapshot,
    synced: Boolean,
    nowMillis: Long = System.currentTimeMillis()
): String {
    if (syncSnapshot.totalSyncing > 0) {
        return "Sedang menyinkronkan..."
    }
    val failed = maxOf(syncSnapshot.totalFailed, offlineStatus.failedSyncCount)
    if (failed > 0) {
        return "$failed item gagal sinkron"
    }
    val pending = maxOf(syncSnapshot.totalPending, offlineStatus.pendingSyncCount)
    if (pending > 0) {
        return "$pending antrean menunggu"
    }
    val latestSyncedAt = syncSnapshot.queueItems
        .asSequence()
        .filter { it.syncStatus == SyncStatus.SYNCED }
        .maxOfOrNull { it.updatedAt }
    if (latestSyncedAt != null && latestSyncedAt > 0L) {
        val elapsedMinutes = ((nowMillis - latestSyncedAt) / 60_000L).coerceAtLeast(0L)
        return when {
            elapsedMinutes < 1L -> "Terakhir baru saja"
            elapsedMinutes < 60L -> "Terakhir $elapsedMinutes menit lalu"
            elapsedMinutes < 24L * 60L -> "Terakhir ${elapsedMinutes / 60L} jam lalu"
            else -> "Terakhir ${elapsedMinutes / (24L * 60L)} hari lalu"
        }
    }
    return when {
        synced -> "Semua data tersinkron"
        !offlineStatus.isInternetOnline -> "Menunggu koneksi internet"
        else -> "Status sinkronisasi aktif"
    }
}

@Composable
internal fun MenuScreenContent(
    state: OwnerMenuUiState,
    onProfileClick: () -> Unit,
    onDestinationClick: (AdminDestination) -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    modifier: Modifier = Modifier,
    onNotificationClick: () -> Unit = {},
    notificationVisible: Boolean = false,
    notificationType: AlertType = AlertType.Success,
    notificationTitle: String = "",
    notificationMessage: String = "",
    notificationActionLabel: String? = null,
    onNotificationAction: () -> Unit = {},
    onDismissNotification: () -> Unit = {},
    phoneScrollState: ScrollState? = null,
    initialPhoneHeaderCollapsed: Boolean = false
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(SurfaceWhite)
    ) {
        val isTablet = maxWidth >= OWNER_MENU_TABLET_BREAKPOINT
        if (isTablet) {
            TabletMenuLayout(
                state = state,
                onProfileClick = onProfileClick,
                onNotificationClick = onNotificationClick,
                onDestinationClick = onDestinationClick,
                onNavSelect = onNavSelect
            )
        } else {
            PhoneMenuLayout(
                state = state,
                onProfileClick = onProfileClick,
                onNotificationClick = onNotificationClick,
                onDestinationClick = onDestinationClick,
                onNavSelect = onNavSelect,
                scrollState = phoneScrollState ?: rememberScrollState(),
                initialHeaderCollapsed = initialPhoneHeaderCollapsed
            )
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

@Composable
private fun PhoneMenuLayout(
    state: OwnerMenuUiState,
    onProfileClick: () -> Unit,
    onNotificationClick: () -> Unit,
    onDestinationClick: (AdminDestination) -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    scrollState: ScrollState = rememberScrollState(),
    initialHeaderCollapsed: Boolean = false
) {
    val groups = remember(state.role, state.syncSubtitle, state.pendingSyncReviewCount, onDestinationClick) {
        buildOwnerMenuGroups(
            role = state.role,
            syncSubtitle = state.syncSubtitle,
            pendingSyncReviewCount = state.pendingSyncReviewCount,
            onDestinationClick = onDestinationClick
        )
    }

    GreenCollapsingHeader(
        expandedTitle = "Menu",
        collapsedTitle = "Menu",
        expandedTitleFontSize = 24.sp,
        collapsedTitleFontSize = 20.sp,
        scrollState = scrollState,
        initialCollapsed = initialHeaderCollapsed,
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
                onClick = onProfileClick,
                testTag = "owner-menu-collapsed-avatar-btn"
            )
        },
        avatar = {},
        summaryContent = {
            OwnerMenuProfileCard(
                state = state,
                isTablet = false,
                onClick = onProfileClick
            )
        },
        bottomBar = {
            OwnerPhoneBottomNav(
                activeDestination = DashboardNavDestination.MENU,
                onNavSelect = onNavSelect
            )
        }
    ) {
        groups.forEachIndexed { index, group ->
            if (index > 0) {
                Spacer(modifier = Modifier.height(32.dp))
            }
            OwnerMenuSection(
                group = group,
                isTablet = false
            )
        }
    }
}

@Composable
private fun TabletMenuLayout(
    state: OwnerMenuUiState,
    onProfileClick: () -> Unit,
    onNotificationClick: () -> Unit,
    onDestinationClick: (AdminDestination) -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit
) {
    val groups = remember(state.role, state.syncSubtitle, state.pendingSyncReviewCount, onDestinationClick) {
        buildOwnerMenuGroups(
            role = state.role,
            syncSubtitle = state.syncSubtitle,
            pendingSyncReviewCount = state.pendingSyncReviewCount,
            onDestinationClick = onDestinationClick
        )
    }

    GreenTabletSplitScaffold(
        navRail = {
            OwnerTabletNavRail(
                activeDestination = DashboardNavDestination.MENU,
                onNavSelect = onNavSelect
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
                onClick = onProfileClick
            )
        },
        sheetBackgroundColor = OwnerTabletSheetBg,
        sheetTopPadding = 36.dp
    ) {
        groups.forEachIndexed { index, group ->
            if (index > 0) {
                Spacer(modifier = Modifier.height(24.dp))
            }
            OwnerMenuSection(
                group = group,
                isTablet = true
            )
        }
    }
}

@Preview(
    name = "Menu Owner - Ponsel Terbuka (412x915)",
    showBackground = true,
    widthDp = 412,
    heightDp = 915
)
@Composable
internal fun OwnerMenuPhonePreview() {
    TbterminalappTheme {
        MenuScreenContent(
            state = sampleReferenceMenuState(),
            onProfileClick = {},
            onDestinationClick = {},
            onNavSelect = {}
        )
    }
}

@Preview(
    name = "Menu Owner - Ponsel Scrolled (412x915)",
    showBackground = true,
    widthDp = 412,
    heightDp = 915
)
@Composable
internal fun OwnerMenuPhoneScrolledPreview() {
    TbterminalappTheme {
        MenuScreenContent(
            state = sampleReferenceMenuState(),
            onProfileClick = {},
            onDestinationClick = {},
            onNavSelect = {},
            initialPhoneHeaderCollapsed = true
        )
    }
}

@Preview(
    name = "Menu Owner - Tablet (1024x768)",
    showBackground = true,
    widthDp = 1024,
    heightDp = 768
)
@Composable
internal fun OwnerMenuTabletPreview() {
    TbterminalappTheme {
        MenuScreenContent(
            state = sampleReferenceMenuState(),
            onProfileClick = {},
            onDestinationClick = {},
            onNavSelect = {}
        )
    }
}
