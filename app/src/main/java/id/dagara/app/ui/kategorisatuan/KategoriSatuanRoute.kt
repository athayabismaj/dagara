package id.dagara.app.ui.kategorisatuan

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.DagaraApplication
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.repository.InventoryRepository
import id.dagara.app.ui.auth.LocalOwnerSwitchTenant
import id.dagara.app.ui.common.LocalStoreIdentity
import id.dagara.app.ui.common.displayStoreName
import id.dagara.app.ui.dashboard.admin.AdminDestination
import id.dagara.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import id.dagara.app.ui.dashboard.owner.DashboardNavDestination
import id.dagara.app.ui.dashboard.owner.LocalOwnerLockScreen
import id.dagara.app.ui.dashboard.owner.normalizeOwnerDisplayName
import id.dagara.app.ui.dashboard.owner.rememberOwnerAccountContextState
import id.dagara.app.ui.settings.ProfileLogoutConfirmDialog
import id.dagara.app.ui.theme.rememberDagaraColors
import kotlinx.coroutines.launch

/** Tab terakhir disimpan di tabel app_settings (bukan data rahasia). */
internal class LocalKategoriSatuanTabPreference(
    private val dataSource: LocalAppSettingsDataSource,
) : KategoriSatuanTabPreference {
    override suspend fun read(): String? = dataSource.getKategoriSatuanLastTab()
    override suspend fun write(key: String) = dataSource.setKategoriSatuanLastTab(key)
}

/**
 * Route halaman "Kategori & satuan". [tabArg] dari tautan halaman lain (`kategori`/`satuan`);
 * null = buka tab terakhir (pertama kali Kategori).
 */
@Composable
internal fun KategoriSatuanRoute(
    inventoryRepository: InventoryRepository,
    name: String,
    role: String,
    tabArg: String?,
    onBack: () -> Unit,
    onProfileClick: () -> Unit,
    onLogout: () -> Unit,
) {
    val context = LocalContext.current
    val appContainer = (context.applicationContext as? DagaraApplication)?.appContainer
    val settingsDataSource = remember(appContainer) { appContainer?.localAppSettingsDataSource }
    val viewModel: KategoriSatuanViewModel = viewModel(
        factory = KategoriSatuanViewModel.factory(
            inventoryRepository = inventoryRepository,
            tabPreference = settingsDataSource?.let(::LocalKategoriSatuanTabPreference),
            initialTab = KategoriSatuanTab.fromKey(tabArg),
        ),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    val destinationNavigator = LocalAdminDestinationNavigator.current
    val switchTenantClick = LocalOwnerSwitchTenant.current
    val lockScreenClick = LocalOwnerLockScreen.current
    val accountContext = rememberOwnerAccountContextState()
    val scope = rememberCoroutineScope()
    val colors = rememberDagaraColors()
    val sidebarCollapsed by (
        settingsDataSource?.observeOwnerSidebarCollapsed()?.collectAsState(initial = false)
            ?: remember { mutableStateOf(false) }
        )
    val storeName = LocalStoreIdentity.current.displayStoreName()
    var showLogoutConfirm by rememberSaveable { mutableStateOf(false) }

    val actions = remember(viewModel, onBack) {
        KategoriSatuanActions(
            onBack = onBack,
            onSelectTab = viewModel::selectTab,
            onOpenSearch = viewModel::openSearch,
            onCloseSearch = viewModel::closeSearch,
            onQueryChange = viewModel::onQueryChange,
            onSearchEscape = viewModel::onSearchEscape,
            onAdd = viewModel::openAdd,
            onEdit = viewModel::openEdit,
            onRetry = viewModel::retry,
            onNameChange = viewModel::onNameChange,
            onSymbolChange = viewModel::onSymbolChange,
            onSubmit = viewModel::submit,
            onDismissForm = viewModel::dismissForm,
            onRequestDelete = viewModel::requestDelete,
            onConfirmDelete = viewModel::confirmDelete,
            onDismissDeleteDialog = viewModel::dismissDeleteDialog,
            onConsumeToast = viewModel::consumeToast,
            onConsumeHighlight = viewModel::consumeHighlight,
        )
    }

    KategoriSatuanScreen(
        state = state,
        actions = actions,
        colors = colors,
        sidebar = KategoriSatuanSidebarModel(
            userName = normalizeOwnerDisplayName(name),
            role = role,
            storeName = storeName,
            isPrinterConfigured = accountContext.devicePreferences.printerBluetoothAddress.isNotBlank(),
            isLandscapeCollapsed = sidebarCollapsed,
            onToggleLandscapeCollapsed = {
                scope.launch { settingsDataSource?.setOwnerSidebarCollapsed(!sidebarCollapsed) }
            },
            onSwitchTenant = switchTenantClick,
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
            onLockScreenClick = lockScreenClick,
            onProfileClick = onProfileClick,
            onLogoutClick = { showLogoutConfirm = true },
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
