package id.dagara.app.ui.dashboard.owner

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.BuildConfig
import id.dagara.app.DagaraApplication
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.v1.DashboardReport
import id.dagara.app.navigation.AppAccessPolicy
import id.dagara.app.navigation.AppCapability
import id.dagara.app.ui.auth.DevServerConfigDialog
import id.dagara.app.ui.auth.LocalDevServerConfigStore
import id.dagara.app.ui.auth.LocalLogoutAllDevices
import id.dagara.app.ui.auth.LocalOwnerSwitchTenant
import id.dagara.app.ui.common.LocalStoreIdentity
import id.dagara.app.ui.common.displayStoreName
import id.dagara.app.ui.dashboard.admin.AdminDestination
import id.dagara.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.theme.LocalDagaraColors
import id.dagara.app.ui.theme.rememberDagaraColors
import kotlinx.coroutines.launch

internal val LocalOwnerLockScreen = staticCompositionLocalOf<(() -> Unit)?> { null }

internal enum class OwnerSettingsItemId {
    CUSTOMERS,
    SUPPLIERS,
    QUOTATIONS,
    STORE_IDENTITY,
    USERS_ACCESS,
    DEVICES_PRINTER,
    RECEIPT_APPEARANCE,
    PROFILE,
    ACTIVITY_HISTORY,
    ACTIVE_SESSIONS,
    LOGOUT_ALL_DEVICES,
    SYNC,
    SYNC_REVIEWS,
    DATA_EXPORT,
    DATA_IMPORT,
    DEV_SERVER,
}

@Immutable
internal data class OwnerSettingsRowModel(
    val id: OwnerSettingsItemId,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val badgeText: String? = null,
    val badgeTone: OwnerSettingsBadgeTone = OwnerSettingsBadgeTone.NONE,
    val isDanger: Boolean = false,
)

internal enum class OwnerSettingsBadgeTone {
    NONE,
    WARNING,
    SUCCESS,
    PLAIN,
}

@Immutable
internal data class OwnerSettingsSectionModel(
    val title: String,
    val items: List<OwnerSettingsRowModel>,
)

@Immutable
internal data class OwnerSettingsUiState(
    val userName: String = "Pemilik Toko",
    val role: String = "OWNER",
    val storeName: String = "",
    val isSynced: Boolean = true,
    val isPrinterConfigured: Boolean = false,
    val pendingSyncReviewCount: Int = 0,
    val showDevServerOption: Boolean = false,
    val notifications: List<OwnerNotificationItem> = emptyList(),
)

internal fun buildOwnerSettingsSections(state: OwnerSettingsUiState): List<OwnerSettingsSectionModel> {
    val role = state.role
    val operationalItems = buildList {
        if (AppAccessPolicy.can(role, AppCapability.CUSTOMERS)) {
            add(
                OwnerSettingsRowModel(
                    id = OwnerSettingsItemId.CUSTOMERS,
                    title = "Pelanggan",
                    subtitle = "Data dan riwayat belanja pelanggan",
                    icon = OwnerIcons.Customers,
                )
            )
        }
        if (AppAccessPolicy.can(role, AppCapability.SUPPLIERS)) {
            add(
                OwnerSettingsRowModel(
                    id = OwnerSettingsItemId.SUPPLIERS,
                    title = "Supplier",
                    subtitle = "Kontak dan riwayat pembelian",
                    icon = OwnerIcons.SupplierTruck,
                )
            )
        }
        if (AppAccessPolicy.can(role, AppCapability.QUOTATIONS)) {
            add(
                OwnerSettingsRowModel(
                    id = OwnerSettingsItemId.QUOTATIONS,
                    title = "Penawaran",
                    subtitle = "Daftar penawaran harga untuk pelanggan",
                    icon = OwnerIcons.DocumentReport,
                )
            )
        }
        if (AppAccessPolicy.can(role, AppCapability.STORE_SETTINGS)) {
            add(
                OwnerSettingsRowModel(
                    id = OwnerSettingsItemId.STORE_IDENTITY,
                    title = "Identitas toko",
                    subtitle = "Nama dan informasi toko",
                    icon = OwnerIcons.Storefront,
                )
            )
        }
        if (AppAccessPolicy.can(role, AppCapability.USER_MANAGEMENT)) {
            add(
                OwnerSettingsRowModel(
                    id = OwnerSettingsItemId.USERS_ACCESS,
                    title = "Pengguna & akses",
                    subtitle = "Kasir, peran, dan PIN",
                    icon = OwnerIcons.UserSingle,
                )
            )
        }
        if (AppAccessPolicy.can(role, AppCapability.DEVICE_SETTINGS)) {
            add(
                OwnerSettingsRowModel(
                    id = OwnerSettingsItemId.DEVICES_PRINTER,
                    title = "Perangkat & printer",
                    subtitle = "Printer struk dan perangkat kasir",
                    icon = OwnerIcons.Printer,
                    badgeText = if (state.isPrinterConfigured) null else "Atur",
                    badgeTone = if (state.isPrinterConfigured) OwnerSettingsBadgeTone.NONE else OwnerSettingsBadgeTone.WARNING,
                )
            )
        }
        if (AppAccessPolicy.can(role, AppCapability.STORE_SETTINGS)) {
            add(
                OwnerSettingsRowModel(
                    id = OwnerSettingsItemId.RECEIPT_APPEARANCE,
                    title = "Tampilan struk",
                    subtitle = "Isi dan tata letak struk",
                    icon = OwnerIcons.Receipt,
                )
            )
        }
    }

    val accountItems = buildList {
        add(
            OwnerSettingsRowModel(
                id = OwnerSettingsItemId.PROFILE,
                title = "Profil",
                subtitle = "Nama dan data akun",
                icon = OwnerIcons.UserSingle,
            )
        )
        if (AppAccessPolicy.can(role, AppCapability.AUDIT)) {
            add(
                OwnerSettingsRowModel(
                    id = OwnerSettingsItemId.ACTIVITY_HISTORY,
                    title = "Riwayat aktivitas",
                    subtitle = "Catatan perubahan data",
                    icon = OwnerIcons.ActivityClock,
                )
            )
        }
        if (AppAccessPolicy.can(role, AppCapability.BACKOFFICE)) {
            add(
                OwnerSettingsRowModel(
                    id = OwnerSettingsItemId.ACTIVE_SESSIONS,
                    title = "Sesi login aktif",
                    subtitle = "Kelola perangkat masuk dan cabut akses",
                    icon = Icons.Outlined.Shield,
                )
            )
            add(
                OwnerSettingsRowModel(
                    id = OwnerSettingsItemId.LOGOUT_ALL_DEVICES,
                    title = "Keluar semua perangkat",
                    subtitle = "Keluar dari semua HP dan tablet",
                    icon = Icons.Outlined.Lock,
                    isDanger = true,
                )
            )
        }
    }

    val appItems = buildList {
        if (AppAccessPolicy.can(role, AppCapability.SYNC)) {
            add(
                OwnerSettingsRowModel(
                    id = OwnerSettingsItemId.SYNC,
                    title = "Sinkronisasi",
                    subtitle = "Kirim dan terima data antar perangkat",
                    icon = OwnerIcons.SyncArrows,
                    badgeText = if (state.isSynced) "Tersinkron" else "Menunggu",
                    badgeTone = if (state.isSynced) OwnerSettingsBadgeTone.SUCCESS else OwnerSettingsBadgeTone.WARNING,
                )
            )
            add(
                OwnerSettingsRowModel(
                    id = OwnerSettingsItemId.SYNC_REVIEWS,
                    title = "Perlu ditinjau",
                    subtitle = if (state.pendingSyncReviewCount > 0) {
                        "${state.pendingSyncReviewCount} konflik menunggu keputusan owner"
                    } else {
                        "Tinjau konflik sinkronisasi kasir"
                    },
                    icon = Icons.Outlined.Inbox,
                )
            )
        }
        if (AppAccessPolicy.can(role, AppCapability.FINANCIAL_ANALYTICS)) {
            add(
                OwnerSettingsRowModel(
                    id = OwnerSettingsItemId.DATA_EXPORT,
                    title = "Ekspor data",
                    subtitle = "Unduh laporan dalam format CSV",
                    icon = OwnerIcons.Download,
                )
            )
        }
        if (AppAccessPolicy.can(role, AppCapability.MANAGE_INVENTORY)) {
            add(
                OwnerSettingsRowModel(
                    id = OwnerSettingsItemId.DATA_IMPORT,
                    title = "Impor data",
                    subtitle = "Produk, pelanggan, supplier, dan saldo awal",
                    icon = OwnerIcons.Plus,
                )
            )
        }
        if (state.showDevServerOption) {
            add(
                OwnerSettingsRowModel(
                    id = OwnerSettingsItemId.DEV_SERVER,
                    title = "Server dev",
                    subtitle = "Hanya di versi pengembangan",
                    icon = Icons.Outlined.Settings,
                    badgeText = "Dev",
                    badgeTone = OwnerSettingsBadgeTone.PLAIN,
                )
            )
        }
    }

    return buildList {
        if (operationalItems.isNotEmpty()) {
            add(OwnerSettingsSectionModel(title = "Operasional", items = operationalItems))
        }
        if (accountItems.isNotEmpty()) {
            add(OwnerSettingsSectionModel(title = "Akun", items = accountItems))
        }
        if (appItems.isNotEmpty()) {
            add(OwnerSettingsSectionModel(title = "Aplikasi", items = appItems))
        }
    }
}

@Composable
internal fun OwnerSettingsRoute(
    name: String,
    role: String,
    onDashboardClick: () -> Unit,
    onTransactionsClick: () -> Unit,
    onFinanceClick: () -> Unit,
    onStockClick: () -> Unit,
    onProfileClick: () -> Unit,
    onLogout: () -> Unit,
    onLockScreenClick: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val appContainer = (context.applicationContext as? DagaraApplication)?.appContainer
    val destinationNavigator = LocalAdminDestinationNavigator.current
    val switchTenantClick = LocalOwnerSwitchTenant.current
    val logoutAllClick = LocalLogoutAllDevices.current
    val devServerStore = LocalDevServerConfigStore.current
    val lockScreenClick = onLockScreenClick ?: LocalOwnerLockScreen.current
    val accountContext = rememberOwnerAccountContextState()
    val scope = rememberCoroutineScope()

    val storeIdentityName = LocalStoreIdentity.current.displayStoreName()
    val tenantId = remember(appContainer) {
        appContainer?.sessionManager?.readSessionUser()?.tenantId.orEmpty()
    }
    val settingsDataSource = remember(appContainer) { appContainer?.localAppSettingsDataSource }
    val sidebarCollapsed by (
        settingsDataSource?.observeOwnerSidebarCollapsed()?.collectAsState(initial = false)
            ?: remember { mutableStateOf(false) }
        )
    val readMap by (
        if (settingsDataSource != null && tenantId.isNotBlank()) {
            settingsDataSource.observeOwnerNotificationReadFingerprints(tenantId)
                .collectAsState(initial = emptyMap())
        } else {
            remember { mutableStateOf(emptyMap()) }
        }
        )

    var dashboardReport by remember { mutableStateOf<DashboardReport?>(null) }
    var pendingSyncReviewCount by remember { mutableStateOf(0) }
    LaunchedEffect(appContainer) {
        if (appContainer != null) {
            val dashRes = runCatching { appContainer.reportsRepository.getDashboardReport() }.getOrNull()
            if (dashRes is RepositoryResult.Success) {
                dashboardReport = dashRes.data
            }
            val revRes = runCatching { appContainer.ownerSyncReviewRepository.getPendingCount() }.getOrNull()
            if (revRes is RepositoryResult.Success) {
                pendingSyncReviewCount = revRes.data
            }
        }
    }

    val isPrinterConfigured = accountContext.devicePreferences.printerBluetoothAddress.isNotBlank()
    val notifications = remember(dashboardReport, isPrinterConfigured, role, readMap) {
        OwnerNotificationsBuilder.build(
            dashboard = dashboardReport,
            isPrinterConfigured = isPrinterConfigured,
            role = role,
            readFingerprints = readMap,
        )
    }

    var showDevServerDialog by remember { mutableStateOf(false) }
    val showDevServerOption = BuildConfig.DEBUG && devServerStore?.isRuntimeOverrideEnabled == true

    val uiState = remember(
        name,
        role,
        storeIdentityName,
        accountContext.isSynced,
        isPrinterConfigured,
        pendingSyncReviewCount,
        showDevServerOption,
        notifications,
    ) {
        OwnerSettingsUiState(
            userName = normalizeOwnerDisplayName(name),
            role = role,
            storeName = storeIdentityName,
            isSynced = accountContext.isSynced,
            isPrinterConfigured = isPrinterConfigured,
            pendingSyncReviewCount = pendingSyncReviewCount,
            showDevServerOption = showDevServerOption,
            notifications = notifications,
        )
    }

    fun navigateDest(dest: AdminDestination) {
        destinationNavigator?.invoke(dest)
    }

    OwnerSettingsScreen(
        state = uiState,
        isLandscapeSidebarCollapsed = sidebarCollapsed,
        onToggleLandscapeSidebarCollapsed = {
            scope.launch { settingsDataSource?.setOwnerSidebarCollapsed(!sidebarCollapsed) }
        },
        onSwitchTenant = switchTenantClick,
        onSelectPrimaryTab = { dest ->
            when (dest) {
                DashboardNavDestination.BERANDA -> onDashboardClick()
                DashboardNavDestination.TRANSAKSI -> onTransactionsClick()
                DashboardNavDestination.KEUANGAN -> onFinanceClick()
                DashboardNavDestination.STOK -> onStockClick()
                DashboardNavDestination.MENU -> Unit
            }
        },
        onLockScreenClick = lockScreenClick,
        onProfileClick = onProfileClick,
        onLogoutConfirm = onLogout,
        onMarkAllNotificationsRead = {
            if (settingsDataSource != null && tenantId.isNotBlank()) {
                scope.launch {
                    settingsDataSource.setOwnerNotificationReadFingerprints(
                        tenantId = tenantId,
                        map = OwnerNotificationsBuilder.fingerprintMapForAll(notifications),
                    )
                }
            }
        },
        onNotificationClick = { item ->
            if (settingsDataSource != null && tenantId.isNotBlank()) {
                scope.launch {
                    val updated = readMap.toMutableMap().apply { put(item.id, item.fingerprint) }
                    settingsDataSource.setOwnerNotificationReadFingerprints(tenantId, updated)
                }
            }
            when (item.destination) {
                OwnerNotificationDestination.LOW_STOCK -> navigateDest(AdminDestination.ProductsRestock)
                OwnerNotificationDestination.RECEIVABLES_OVERDUE -> navigateDest(AdminDestination.Receivables)
                OwnerNotificationDestination.PAYABLES_OVERDUE -> navigateDest(AdminDestination.SupplierDebts)
                OwnerNotificationDestination.CASH_SESSIONS -> navigateDest(AdminDestination.CashReconciliation)
                OwnerNotificationDestination.DEVICE_SETTINGS -> navigateDest(AdminDestination.DeviceSettings)
            }
        },
        onItemClick = { itemId ->
            when (itemId) {
                OwnerSettingsItemId.CUSTOMERS -> navigateDest(AdminDestination.Customers)
                OwnerSettingsItemId.SUPPLIERS -> navigateDest(AdminDestination.Suppliers)
                OwnerSettingsItemId.QUOTATIONS -> navigateDest(AdminDestination.Quotations)
                OwnerSettingsItemId.STORE_IDENTITY -> navigateDest(AdminDestination.StoreSettings)
                OwnerSettingsItemId.USERS_ACCESS -> navigateDest(AdminDestination.UserManagement)
                OwnerSettingsItemId.DEVICES_PRINTER -> navigateDest(AdminDestination.DeviceSettings)
                OwnerSettingsItemId.RECEIPT_APPEARANCE -> navigateDest(AdminDestination.ReceiptSettings)
                OwnerSettingsItemId.PROFILE -> navigateDest(AdminDestination.Profile)
                OwnerSettingsItemId.ACTIVITY_HISTORY -> navigateDest(AdminDestination.OperationalAudit)
                OwnerSettingsItemId.ACTIVE_SESSIONS -> navigateDest(AdminDestination.ActiveSessions)
                OwnerSettingsItemId.LOGOUT_ALL_DEVICES -> logoutAllClick?.invoke()
                OwnerSettingsItemId.SYNC -> navigateDest(AdminDestination.SyncCenter)
                OwnerSettingsItemId.SYNC_REVIEWS -> navigateDest(AdminDestination.SyncReviews)
                OwnerSettingsItemId.DATA_EXPORT -> navigateDest(AdminDestination.ExportData)
                OwnerSettingsItemId.DATA_IMPORT -> navigateDest(AdminDestination.ImportData)
                OwnerSettingsItemId.DEV_SERVER -> showDevServerDialog = true
            }
        },
    )

    if (showDevServerDialog && devServerStore != null) {
        DevServerConfigDialog(
            store = devServerStore,
            onDismiss = { showDevServerDialog = false },
        )
    }
}

@Composable
internal fun OwnerSettingsScreen(
    state: OwnerSettingsUiState,
    isLandscapeSidebarCollapsed: Boolean = false,
    onToggleLandscapeSidebarCollapsed: () -> Unit = {},
    onSwitchTenant: (() -> Unit)? = null,
    onSelectPrimaryTab: (DashboardNavDestination) -> Unit = {},
    onLockScreenClick: (() -> Unit)? = null,
    onProfileClick: () -> Unit = {},
    onLogoutConfirm: () -> Unit = {},
    onMarkAllNotificationsRead: () -> Unit = {},
    onNotificationClick: (OwnerNotificationItem) -> Unit = {},
    onItemClick: (OwnerSettingsItemId) -> Unit = {},
    initialDrawerOpen: Boolean = false,
    colors: DagaraColorTokens = rememberDagaraColors(),
) {
    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    val headerScrollShadowThresholdPx = with(density) { 4.dp.toPx() }
    val collapsedTitleThresholdPx = with(density) { 48.dp.toPx() }

    var showNotifications by rememberSaveable { mutableStateOf(false) }
    var bellAnchorBounds by remember { mutableStateOf<IntRect?>(null) }

    LaunchedEffect(scrollState.value) {
        if (scrollState.value > headerScrollShadowThresholdPx && showNotifications) {
            showNotifications = false
        }
    }

    val sections = remember(state) { buildOwnerSettingsSections(state) }
    val hasUnread = remember(state.notifications) { state.notifications.any { !it.isRead } }

    OwnerBerandaShell(
        userName = state.userName,
        role = state.role,
        storeName = state.storeName,
        activeSidebarItem = OwnerSidebarActiveItem.PENGATURAN,
        activeBottomTab = null, // HP: bilah bawah tetap tampil tanpa tab aktif
        headerTitle = "Pengaturan",
        headerSubtitleTablet = "Operasional, akun, dan aplikasi",
        isScrolled = scrollState.value > headerScrollShadowThresholdPx,
        showCollapsedTitleOnPhone = scrollState.value > collapsedTitleThresholdPx,
        isPrinterConfigured = state.isPrinterConfigured,
        hasUnreadNotifications = hasUnread,
        showPrimaryAddAction = false,
        isLandscapeSidebarCollapsed = isLandscapeSidebarCollapsed,
        onToggleLandscapeSidebarCollapsed = onToggleLandscapeSidebarCollapsed,
        onBellClick = { showNotifications = !showNotifications },
        onBellAnchorChanged = { bellAnchorBounds = it },
        onAddClick = {},
        onSwitchTenant = onSwitchTenant,
        onSelectPrimaryTab = onSelectPrimaryTab,
        onSettingsClick = {},
        onLockScreenClick = onLockScreenClick,
        onProfileClick = onProfileClick,
        onLogoutConfirm = onLogoutConfirm,
        initialDrawerOpen = initialDrawerOpen,
        colors = colors,
        overlayContent = { _ ->
            OwnerNotificationDropdownOverlay(
                visible = showNotifications,
                anchorBounds = bellAnchorBounds,
                notifications = state.notifications,
                colors = colors,
                onDismiss = { showNotifications = false },
                onMarkAllRead = onMarkAllNotificationsRead,
                onNotificationClick = { item ->
                    showNotifications = false
                    onNotificationClick(item)
                },
            )
        },
    ) { layoutMode, _ ->
        val isPhone = layoutMode == OwnerBerandaLayoutMode.PHONE
        val horizontalPad = if (isPhone) OwnerBerandaDimens.tepiHP else OwnerBerandaDimens.tepiTablet
        val sectionGap = if (isPhone) OwnerBerandaDimens.antarBagianHP else OwnerBerandaDimens.antarBagianTablet

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(
                    PaddingValues(
                        start = horizontalPad,
                        end = horizontalPad,
                        top = if (isPhone) 4.dp else 16.dp,
                        bottom = 32.dp,
                    )
                )
                .testTag("owner-settings-content"),
        ) {
            if (isPhone) {
                Column(modifier = Modifier.padding(bottom = 20.dp)) {
                    Text(
                        text = "Pengaturan",
                        style = berandaTextStyle(
                            fontSize = 28.sp,
                            lineHeight = 36.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.teks,
                            letterSpacing = (-0.5).sp,
                        ),
                        modifier = Modifier.semantics { heading() },
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Operasional, akun, dan aplikasi",
                        style = berandaTextStyle(
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            color = colors.teksKedua,
                        ),
                    )
                }
            }

            Column(
                modifier = if (isPhone) {
                    Modifier.fillMaxWidth()
                } else {
                    Modifier.widthIn(max = OwnerBerandaDimens.pengaturanMaxLebar).fillMaxWidth()
                },
                verticalArrangement = Arrangement.spacedBy(sectionGap),
            ) {
                sections.forEach { section ->
                    OwnerSettingsSectionCard(
                        section = section,
                        colors = colors,
                        onItemClick = onItemClick,
                    )
                }
            }
        }
    }
}

@Composable
private fun OwnerSettingsSectionCard(
    section: OwnerSettingsSectionModel,
    colors: DagaraColorTokens,
    onItemClick: (OwnerSettingsItemId) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = section.title,
            style = berandaTextStyle(
                fontSize = 16.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.Bold,
                color = colors.teks,
            ),
            modifier = Modifier
                .semantics { heading() }
                .padding(bottom = 12.dp),
        )
        Surface(
            color = colors.permukaan,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, colors.garis),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column {
                section.items.forEachIndexed { idx, row ->
                    if (idx > 0) {
                        HorizontalDivider(thickness = 1.dp, color = colors.garis)
                    }
                    OwnerSettingsRow(
                        row = row,
                        colors = colors,
                        onClick = { onItemClick(row.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun OwnerSettingsRow(
    row: OwnerSettingsRowModel,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp)
            .testTag("owner-settings-item-${row.id.name}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = row.icon,
            contentDescription = null,
            tint = if (row.isDanger) colors.merah else colors.teksKedua,
            modifier = Modifier.size(20.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = row.title,
                style = berandaTextStyle(
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (row.isDanger) colors.merah else colors.teks,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = row.subtitle,
                style = berandaTextStyle(
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = colors.teksKedua,
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        row.badgeText?.let { badge ->
            OwnerSettingsBadge(
                text = badge,
                tone = row.badgeTone,
                colors = colors,
            )
        }
        Icon(
            imageVector = OwnerIcons.ChevronRight,
            contentDescription = null,
            tint = colors.teksKedua,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun OwnerSettingsBadge(
    text: String,
    tone: OwnerSettingsBadgeTone,
    colors: DagaraColorTokens,
) {
    when (tone) {
        OwnerSettingsBadgeTone.NONE -> Unit
        OwnerSettingsBadgeTone.PLAIN -> {
            Box(
                modifier = Modifier
                    .border(1.dp, colors.garis, RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Text(
                    text = text,
                    style = berandaTextStyle(
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.teksKedua,
                    ),
                )
            }
        }
        OwnerSettingsBadgeTone.WARNING,
        OwnerSettingsBadgeTone.SUCCESS -> {
            val dotColor = if (tone == OwnerSettingsBadgeTone.WARNING) colors.kuning else colors.hijau
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(dotColor),
                )
                Text(
                    text = text,
                    style = berandaTextStyle(
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = dotColor,
                    ),
                )
            }
        }
    }
}

internal fun sampleOwnerSettingsUiState(
    showDevServerOption: Boolean = false,
): OwnerSettingsUiState = OwnerSettingsUiState(
    userName = "Hendra Wijaya",
    role = "OWNER",
    storeName = "Toko Bahan Maju",
    isSynced = true,
    isPrinterConfigured = false,
    pendingSyncReviewCount = 0,
    showDevServerOption = showDevServerOption,
    notifications = OwnerNotificationsBuilder.build(
        dashboard = sampleReferenceDashboardState().v1Summary,
        isPrinterConfigured = false,
        role = "OWNER",
        readFingerprints = emptyMap(),
    ),
)

@Preview(name = "Pengaturan Pemilik - HP (390x844)", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
internal fun OwnerSettingsPhonePreview() {
    androidx.compose.runtime.CompositionLocalProvider(LocalDagaraColors provides LightDagaraColors) {
        OwnerSettingsScreen(state = sampleOwnerSettingsUiState(showDevServerOption = true))
    }
}

@Preview(name = "Pengaturan Pemilik - Tablet Mendatar (1180x820)", widthDp = 1180, heightDp = 820, showBackground = true)
@Composable
internal fun OwnerSettingsTabletPreview() {
    androidx.compose.runtime.CompositionLocalProvider(LocalDagaraColors provides LightDagaraColors) {
        OwnerSettingsScreen(state = sampleOwnerSettingsUiState(showDevServerOption = true))
    }
}
