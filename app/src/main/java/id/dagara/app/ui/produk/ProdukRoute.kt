package id.dagara.app.ui.produk

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.DagaraApplication
import id.dagara.app.data.repository.ProductCatalogRepository
import id.dagara.app.ui.auth.LocalOwnerSwitchTenant
import id.dagara.app.ui.common.LocalStoreIdentity
import id.dagara.app.ui.common.displayStoreName
import id.dagara.app.ui.dashboard.admin.AdminDestination
import id.dagara.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import id.dagara.app.ui.dashboard.owner.DashboardNavDestination
import id.dagara.app.ui.dashboard.owner.LocalOwnerLockScreen
import id.dagara.app.ui.dashboard.owner.normalizeOwnerDisplayName
import id.dagara.app.ui.dashboard.owner.rememberOwnerAccountContextState
import id.dagara.app.ui.produk.shared.OnScreenResumed
import id.dagara.app.ui.statussinkron.OnSyncSucceeded
import kotlinx.coroutines.launch

/**
 * Route halaman Produk. Ringkasan dimuat setiap halaman tampil lagi (termasuk kembali dari Edit harga,
 * opname, dan lainnya), saat tarik-untuk-muat, dan setelah sinkron selesai berhasil.
 */
@Composable
internal fun ProdukRoute(
    catalogRepository: ProductCatalogRepository,
    name: String,
    role: String,
    onAddProductClick: () -> Unit,
    onProductsClick: () -> Unit,
    onPriceManagementClick: () -> Unit,
    onStockReportClick: () -> Unit,
    onRestockProductsClick: () -> Unit,
    onStockOpnameClick: () -> Unit,
    onKategoriSatuanClick: () -> Unit,
    onDashboardClick: () -> Unit,
    onTransactionsClick: () -> Unit,
    onFinanceClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onProfileClick: () -> Unit,
    onLogout: () -> Unit,
) {
    val context = LocalContext.current
    val appContainer = (context.applicationContext as? DagaraApplication)?.appContainer
    val destinationNavigator = LocalAdminDestinationNavigator.current
    val switchTenantClick = LocalOwnerSwitchTenant.current
    val lockScreenClick = LocalOwnerLockScreen.current
    val accountContext = rememberOwnerAccountContextState()
    val scope = rememberCoroutineScope()

    val settingsDataSource = remember(appContainer) { appContainer?.localAppSettingsDataSource }
    val sidebarCollapsed by (
        settingsDataSource?.observeOwnerSidebarCollapsed()?.collectAsState(initial = false)
            ?: remember { mutableStateOf(false) }
        )
    val storeName = LocalStoreIdentity.current.displayStoreName()

    val viewModel: ProdukViewModel = viewModel(factory = ProdukViewModel.factory(catalogRepository))
    val summary by viewModel.state.collectAsStateWithLifecycle()

    OnScreenResumed(viewModel::refresh)
    // Stok bisa berubah setelah transaksi offline terkirim; angka ringkasan ikut diperbarui.
    OnSyncSucceeded(viewModel::refresh)

    fun navigateDest(dest: AdminDestination, fallback: () -> Unit) {
        destinationNavigator?.invoke(dest) ?: fallback()
    }

    val state = ProdukUiState(
        userName = normalizeOwnerDisplayName(name),
        role = role,
        storeName = storeName,
        isPrinterConfigured = accountContext.devicePreferences.printerBluetoothAddress.isNotBlank(),
        summary = summary,
    )

    ProdukScreen(
        state = state,
        onAction = { action ->
            when (action) {
                ProdukActionId.ADD_PRODUCT -> navigateDest(AdminDestination.AddProduct, onAddProductClick)
                ProdukActionId.PRODUCTS -> navigateDest(AdminDestination.Products, onProductsClick)
                ProdukActionId.PRICES -> navigateDest(AdminDestination.PriceManagement, onPriceManagementClick)
                ProdukActionId.STOCK_CARD -> navigateDest(AdminDestination.StockReport, onStockReportClick)
                ProdukActionId.PRODUCTS_RESTOCK -> onRestockProductsClick()
                ProdukActionId.ADJUST_STOCK -> navigateDest(AdminDestination.StockOpname, onStockOpnameClick)
                // Langsung membuka halaman bertab di tab terakhir yang dipakai.
                ProdukActionId.CATEGORIES_AND_UNITS -> onKategoriSatuanClick()
            }
        },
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
                DashboardNavDestination.STOK, DashboardNavDestination.MENU -> Unit
            }
        },
        onSettingsClick = onSettingsClick,
        onLockScreenClick = lockScreenClick,
        onProfileClick = onProfileClick,
        onLogoutConfirm = onLogout,
        onRefresh = viewModel::refresh,
        onDismissError = viewModel::dismissError,
        onRetryError = viewModel::refresh,
    )
}
