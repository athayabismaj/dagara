package id.dagara.app.ui.produk.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import id.dagara.app.DagaraApplication
import id.dagara.app.ui.auth.LocalOwnerSwitchTenant
import id.dagara.app.ui.common.LocalStoreIdentity
import id.dagara.app.ui.common.displayStoreName
import id.dagara.app.ui.dashboard.admin.AdminDestination
import id.dagara.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import id.dagara.app.ui.dashboard.owner.DashboardNavDestination
import id.dagara.app.ui.dashboard.owner.LocalOwnerLockScreen
import id.dagara.app.ui.dashboard.owner.OwnerBerandaDimens
import id.dagara.app.ui.dashboard.owner.OwnerBerandaLayoutMode
import id.dagara.app.ui.dashboard.owner.OwnerSidebarActiveItem
import id.dagara.app.ui.dashboard.owner.OwnerSidebarPanel
import id.dagara.app.ui.dashboard.owner.normalizeOwnerDisplayName
import id.dagara.app.ui.dashboard.owner.rememberOwnerAccountContextState
import id.dagara.app.ui.dashboard.owner.resolveOwnerBerandaLayoutMode
import id.dagara.app.ui.settings.ProfileLogoutConfirmDialog
import id.dagara.app.ui.statussinkron.SyncObstacleKind
import id.dagara.app.ui.statussinkron.syncButtonObstacle
import id.dagara.app.ui.theme.DagaraColorTokens
import kotlinx.coroutines.launch

/** Data dan aksi rel/sidebar pemilik di tablet. */
internal data class ProdukSidebarModel(
    val userName: String,
    val role: String,
    val storeName: String,
    val isPrinterConfigured: Boolean = true,
    val isLandscapeCollapsed: Boolean = false,
    val activeItem: OwnerSidebarActiveItem = OwnerSidebarActiveItem.STOK,
    val onToggleLandscapeCollapsed: () -> Unit = {},
    val onSwitchTenant: (() -> Unit)? = null,
    val onSelectPrimaryTab: (DashboardNavDestination) -> Unit = {},
    val onSettingsClick: () -> Unit = {},
    val onLockScreenClick: (() -> Unit)? = null,
    val onProfileClick: () -> Unit = {},
    val onLogoutClick: () -> Unit = {},
    val onOpenDestination: ((AdminDestination) -> Unit)? = null,
)

/** Semua jalan keluar lewat menu samping melewati pemeriksaan [leave] yang sama dengan tombol kembali. */
internal fun ProdukSidebarModel.guardedBy(leave: (() -> Unit) -> Unit) = copy(
    onSwitchTenant = onSwitchTenant?.let { action -> { leave(action) } },
    onSelectPrimaryTab = { destination -> leave { onSelectPrimaryTab(destination) } },
    onSettingsClick = { leave(onSettingsClick) },
    onProfileClick = { leave(onProfileClick) },
    onLogoutClick = { leave(onLogoutClick) },
    onOpenDestination = onOpenDestination?.let { open -> { destination -> leave { open(destination) } } },
)

/**
 * Kerangka halaman turunan Produk (Kategori & satuan, Daftar, Detail): HP isi penuh; tablet dengan
 * rel/sidebar pemilik di kiri. [content] menerima `isTablet`.
 */
@Composable
internal fun ProdukPageShell(
    sidebar: ProdukSidebarModel?,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.(isTablet: Boolean) -> Unit,
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize().background(colors.latar)) {
        val layoutMode = resolveOwnerBerandaLayoutMode(maxWidth)
        val isTablet = layoutMode != OwnerBerandaLayoutMode.PHONE
        Row(modifier = Modifier.fillMaxSize()) {
            if (isTablet && sidebar != null) {
                val isRail = layoutMode == OwnerBerandaLayoutMode.TABLET_PORTRAIT || sidebar.isLandscapeCollapsed
                OwnerSidebarPanel(
                    userName = sidebar.userName,
                    role = sidebar.role,
                    storeName = sidebar.storeName,
                    activeItem = sidebar.activeItem,
                    isPrinterConfigured = sidebar.isPrinterConfigured,
                    colors = colors,
                    isPhone = false,
                    isRail = isRail,
                    showPrimaryTabs = true,
                    onToggleOrClose = sidebar.onToggleLandscapeCollapsed,
                    onSwitchTenant = sidebar.onSwitchTenant,
                    onSelectPrimaryTab = sidebar.onSelectPrimaryTab,
                    onSettingsClick = sidebar.onSettingsClick,
                    onLockScreenClick = sidebar.onLockScreenClick,
                    onProfileClick = sidebar.onProfileClick,
                    onLogoutClick = sidebar.onLogoutClick,
                    onOpenDestination = sidebar.onOpenDestination,
                    modifier = Modifier
                        .width(if (isRail) OwnerBerandaDimens.relTablet else OwnerBerandaDimens.sidebarTabletMendatar)
                        .syncButtonObstacle(SyncObstacleKind.CONTENT_START)
                        .testTag(if (isRail) "owner-sidebar-rail" else "owner-sidebar-full"),
                )
                Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(colors.garis))
            }
            Box(modifier = Modifier.weight(1f).fillMaxHeight()) { content(isTablet) }
        }
    }
}

/** Menyiapkan sidebar dari sesi dan pengaturan, termasuk konfirmasi keluar, lalu menampilkan [content]. */
@Composable
internal fun ProdukSidebarHost(
    name: String,
    role: String,
    onBack: () -> Unit,
    onProfileClick: () -> Unit,
    onLogout: () -> Unit,
    colors: DagaraColorTokens,
    content: @Composable (ProdukSidebarModel) -> Unit,
) {
    val context = LocalContext.current
    val settingsDataSource = remember(context) {
        (context.applicationContext as? DagaraApplication)?.appContainer?.localAppSettingsDataSource
    }
    val destinationNavigator = LocalAdminDestinationNavigator.current
    val accountContext = rememberOwnerAccountContextState()
    val scope = rememberCoroutineScope()
    val sidebarCollapsed by (
        settingsDataSource?.observeOwnerSidebarCollapsed()?.collectAsState(initial = false)
            ?: remember { mutableStateOf(false) }
        )
    var showLogoutConfirm by rememberSaveable { mutableStateOf(false) }

    content(
        ProdukSidebarModel(
            userName = normalizeOwnerDisplayName(name),
            role = role,
            storeName = LocalStoreIdentity.current.displayStoreName(),
            isPrinterConfigured = accountContext.devicePreferences.isPrinterConfigured,
            isLandscapeCollapsed = sidebarCollapsed,
            onToggleLandscapeCollapsed = {
                scope.launch { settingsDataSource?.setOwnerSidebarCollapsed(!sidebarCollapsed) }
            },
            onSwitchTenant = LocalOwnerSwitchTenant.current,
            onSelectPrimaryTab = { dest ->
                val target = when (dest) {
                    DashboardNavDestination.BERANDA -> AdminDestination.Dashboard
                    DashboardNavDestination.TRANSAKSI -> AdminDestination.TransactionsHub
                    DashboardNavDestination.KEUANGAN -> AdminDestination.FinanceHub
                    DashboardNavDestination.STOK -> AdminDestination.StockHub
                    DashboardNavDestination.MENU -> AdminDestination.Settings
                }
                destinationNavigator?.invoke(target) ?: onBack()
            },
            onSettingsClick = { destinationNavigator?.invoke(AdminDestination.Settings) },
            onLockScreenClick = LocalOwnerLockScreen.current,
            onProfileClick = onProfileClick,
            onLogoutClick = { showLogoutConfirm = true },
            onOpenDestination = destinationNavigator,
        ),
    )

    if (showLogoutConfirm) {
        ProfileLogoutConfirmDialog(
            isBusy = false,
            onDismiss = { showLogoutConfirm = false },
            onConfirm = {
                showLogoutConfirm = false
                onLogout()
            },
            colors = colors,
        )
    }
}
