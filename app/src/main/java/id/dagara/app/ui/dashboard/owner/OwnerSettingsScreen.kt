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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.DagaraApplication
import id.dagara.app.data.hours.BusinessHours
import id.dagara.app.data.local.database.DevicePreferences
import id.dagara.app.data.model.DocumentSettings
import id.dagara.app.navigation.AppAccessPolicy
import id.dagara.app.navigation.effectiveCapabilitiesFor
import id.dagara.app.ui.auth.LocalOwnerSwitchTenant
import id.dagara.app.ui.auth.LogoutConfirmation
import id.dagara.app.ui.common.LocalStoreIdentity
import id.dagara.app.ui.common.displayStoreName
import id.dagara.app.ui.dashboard.admin.AdminDestination
import id.dagara.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import id.dagara.app.ui.dev.settingsDeveloperSection
import id.dagara.app.ui.settings.BusinessHoursForm
import id.dagara.app.ui.settings.SettingsRowValue
import id.dagara.app.ui.settings.StoreSummary
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.theme.LocalDagaraColors
import id.dagara.app.ui.theme.rememberDagaraColors
import java.math.BigDecimal
import java.time.ZoneId
import kotlinx.coroutines.launch

internal val LocalOwnerLockScreen = staticCompositionLocalOf<(() -> Unit)?> { null }

@Immutable
internal data class OwnerSettingsUiState(
    val userName: String = "Pemilik Toko",
    val role: String = "OWNER",
    /** Hak akses efektif dari sesi, sumber yang sama dengan penjaga halaman. */
    val capabilities: Set<String> = AppAccessPolicy.defaultCapabilitiesForRole(role),
    val storeName: String = "",
    val values: OwnerSettingsValues = OwnerSettingsValues(),
    /** Printer yang sudah diatur gagal saat terakhir dipakai. */
    val isPrinterFailing: Boolean = false,
    /** Data dari HP ini yang belum sampai ke server. */
    val unsentCount: Int = 0,
    val notifications: List<OwnerNotificationItem> = emptyList(),
) {
    /** Selama belum terbaca, printer tidak ditandai. */
    val isPrinterConfigured: Boolean get() = values.device?.isPrinterConfigured != false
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
    val lockScreenClick = onLockScreenClick ?: LocalOwnerLockScreen.current
    val accountContext = rememberOwnerAccountContextState()
    val scope = rememberCoroutineScope()

    val capabilities = effectiveCapabilitiesFor(role)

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

    val viewModel: OwnerSettingsViewModel? = appContainer?.let { container ->
        viewModel(factory = remember(container) { OwnerSettingsViewModel.factory(AppOwnerSettingsSource(container)) })
    }
    LaunchedEffect(viewModel, capabilities) { viewModel?.refresh(capabilities) }
    val values = viewModel?.values?.collectAsState()?.value ?: OwnerSettingsValues()
    val dashboardReport = viewModel?.dashboard?.collectAsState()?.value
    val printerProblem = appContainer?.thermalPrinterManager?.problem?.collectAsState()?.value

    val base = OwnerSettingsUiState(
        userName = normalizeOwnerDisplayName(name),
        role = role,
        capabilities = capabilities,
        storeName = storeIdentityName,
        values = values,
        isPrinterFailing = values.device?.let { printerProblem?.isAbout(it) } == true,
        unsentCount = maxOf(accountContext.offlineStatus.totalSyncBadgeCount, accountContext.failedSyncCount),
    )
    val notifications = remember(dashboardReport, base.isPrinterConfigured, role, readMap) {
        OwnerNotificationsBuilder.build(
            dashboard = dashboardReport,
            isPrinterConfigured = base.isPrinterConfigured,
            role = role,
            readFingerprints = readMap,
        )
    }
    val uiState = base.copy(notifications = notifications)

    fun navigateDest(dest: AdminDestination) {
        destinationNavigator?.invoke(dest)
    }

    OwnerSettingsScreen(
        state = uiState,
        developerSection = remember { settingsDeveloperSection() },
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
        onItemClick = { item -> item.destination?.let(::navigateDest) },
    )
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
    developerSection: (@Composable () -> Unit)? = null,
    colors: DagaraColorTokens = rememberDagaraColors(),
) {
    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    val headerScrollShadowThresholdPx = with(density) { 4.dp.toPx() }
    val collapsedTitleThresholdPx = with(density) { 48.dp.toPx() }

    var showNotifications by rememberSaveable { mutableStateOf(false) }
    var showLogout by rememberSaveable { mutableStateOf(false) }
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
        headerSubtitleTablet = "Toko, penjualan, karyawan, dan akun",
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
                        text = "Toko, penjualan, karyawan, dan akun",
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
                        onItemClick = { if (it == OwnerSettingsItemId.LOGOUT) showLogout = true else onItemClick(it) },
                    )
                }
                developerSection?.invoke()
            }
        }
    }

    if (showLogout) LogoutConfirmation(onDismiss = { showLogout = false }, onLogout = onLogoutConfirm, colors = colors)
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
    val isLogout = row.id == OwnerSettingsItemId.LOGOUT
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
            tint = if (isLogout) colors.merah else colors.teksKedua,
            modifier = Modifier.size(20.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = row.title,
                style = berandaTextStyle(
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isLogout) colors.merah else colors.teks,
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            row.subtitle?.let {
                Text(
                    text = it,
                    style = berandaTextStyle(
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        color = colors.teksKedua,
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        row.value?.let { OwnerSettingsValue(it, colors) }
        // Panah berarti membuka halaman; Keluar menanyakan dulu di tempat.
        if (!isLogout) Icon(
            imageVector = OwnerIcons.ChevronRight,
            contentDescription = null,
            tint = colors.teksKedua,
            modifier = Modifier.size(20.dp),
        )
    }
}

/** Nilai sekarang: titik hanya untuk status, supaya yang perlu ditindak tetap menonjol. */
@Composable
private fun OwnerSettingsValue(value: SettingsRowValue, colors: DagaraColorTokens) {
    val tint = when (value.tone) {
        SettingsRowValue.Tone.PLAIN -> colors.teksKedua
        SettingsRowValue.Tone.OK -> colors.hijau
        SettingsRowValue.Tone.WARNING -> colors.teksPeringatan
    }
    Row(
        modifier = Modifier.widthIn(max = 132.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (value.tone != SettingsRowValue.Tone.PLAIN) {
            val dot = if (value.tone == SettingsRowValue.Tone.WARNING) colors.kuning else tint
            Box(modifier = Modifier.size(6.dp).background(dot, CircleShape))
        }
        Text(
            text = value.text,
            style = berandaTextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, color = tint)
                .copy(textAlign = TextAlign.End),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

internal fun sampleOwnerSettingsUiState(): OwnerSettingsUiState = OwnerSettingsUiState(
    userName = "Hendra Wijaya",
    role = "OWNER",
    storeName = "Toko Bahan Maju",
    values = OwnerSettingsValues(
        store = StoreSummary(
            name = "Toko Bahan Maju", isTaxed = true, taxRate = BigDecimal("11.00"), cashRoundingUnit = 500,
            cashierDiscountLimit = BigDecimal("10.00"), hasReceiptLogo = true, hasQris = true,
        ),
        hours = BusinessHours(
            outletId = "outlet", isEnabled = true, zone = ZoneId.of("Asia/Jakarta"), days = BusinessHoursForm().days,
        ),
        documents = DocumentSettings(invoiceTerms = listOf("Barang yang sudah dibeli tidak bisa ditukar.")),
        device = DevicePreferences(autoLockMinutes = 5, ownerBiometricUnlock = true),
        activeAccountCount = 2,
        userCount = 4,
        cashierPhoneCount = 2,
        reviewCount = 0,
    ),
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
        OwnerSettingsScreen(state = sampleOwnerSettingsUiState())
    }
}

@Preview(name = "Pengaturan Pemilik - Tablet Mendatar (1180x820)", widthDp = 1180, heightDp = 820, showBackground = true)
@Composable
internal fun OwnerSettingsTabletPreview() {
    androidx.compose.runtime.CompositionLocalProvider(LocalDagaraColors provides LightDagaraColors) {
        OwnerSettingsScreen(state = sampleOwnerSettingsUiState())
    }
}
