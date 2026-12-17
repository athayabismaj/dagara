package id.dagara.app.ui.produk

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import id.dagara.app.DagaraApplication
import id.dagara.app.data.model.ProductStock
import id.dagara.app.data.repository.InventoryRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.auth.LocalOwnerSwitchTenant
import id.dagara.app.ui.common.LocalStoreIdentity
import id.dagara.app.ui.common.displayStoreName
import id.dagara.app.ui.dashboard.admin.AdminDestination
import id.dagara.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import id.dagara.app.ui.dashboard.loadAllProductStocks
import id.dagara.app.ui.dashboard.owner.DashboardNavDestination
import id.dagara.app.ui.dashboard.owner.LocalOwnerLockScreen
import id.dagara.app.ui.dashboard.owner.normalizeOwnerDisplayName
import id.dagara.app.ui.dashboard.owner.rememberOwnerAccountContextState
import id.dagara.app.ui.statussinkron.OnSyncSucceeded
import kotlinx.coroutines.launch

/** Produk di bawah atau sama dengan stok minimum (hitungan sama dengan halaman Stok lama). */
internal fun countBelowMinimum(products: List<ProductStock>): Int =
    products.count { it.isActive && it.quantity <= it.minStock }

/**
 * Route halaman Produk. Memuat ringkasan setiap halaman dibuka, saat tarik-untuk-muat, dan setelah
 * sinkron selesai berhasil (logika data sama dengan halaman Stok lama), lalu memetakan aksi ke navigasi.
 */
@Composable
internal fun ProdukRoute(
    inventoryRepository: InventoryRepository,
    name: String,
    role: String,
    onAddProductClick: () -> Unit,
    onProductsClick: () -> Unit,
    onPriceManagementClick: () -> Unit,
    onStockReportClick: () -> Unit,
    onStockReportBelowMinimumClick: () -> Unit,
    onStockOpnameClick: () -> Unit,
    onCategoriesClick: () -> Unit,
    onUnitsClick: () -> Unit,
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

    var refreshTrigger by rememberSaveable { mutableIntStateOf(0) }
    var summary by remember { mutableStateOf(ProdukUiState(loading = true)) }

    // Stok bisa berubah setelah transaksi offline terkirim; angka ringkasan ikut diperbarui.
    OnSyncSucceeded { refreshTrigger++ }

    LaunchedEffect(inventoryRepository, refreshTrigger) {
        summary = summary.copy(loading = true, error = null)
        summary = when (val result = runCatching { loadAllProductStocks(inventoryRepository) }.getOrNull()) {
            is RepositoryResult.Success -> summary.copy(
                activeProductsCount = result.data.totalProducts,
                lowStockCount = countBelowMinimum(result.data.products),
                loading = false,
                error = null,
            )
            is RepositoryResult.Error -> summary.copy(loading = false, error = result.message)
            else -> summary.copy(loading = false, error = "Gagal memuat data produk.")
        }
    }

    fun navigateDest(dest: AdminDestination, fallback: () -> Unit) {
        destinationNavigator?.invoke(dest) ?: fallback()
    }

    val state = summary.copy(
        userName = normalizeOwnerDisplayName(name),
        role = role,
        storeName = storeName,
        isPrinterConfigured = accountContext.devicePreferences.printerBluetoothAddress.isNotBlank(),
    )

    ProdukScreen(
        state = state,
        onAction = { action ->
            when (action) {
                ProdukActionId.ADD_PRODUCT -> navigateDest(AdminDestination.AddProduct, onAddProductClick)
                ProdukActionId.PRODUCTS -> navigateDest(AdminDestination.Products, onProductsClick)
                ProdukActionId.PRICES -> navigateDest(AdminDestination.PriceManagement, onPriceManagementClick)
                ProdukActionId.CATEGORIES -> navigateDest(AdminDestination.ProductCategories, onCategoriesClick)
                ProdukActionId.UNITS -> navigateDest(AdminDestination.ProductUnits, onUnitsClick)
                ProdukActionId.STOCK_CARD -> navigateDest(AdminDestination.StockReport, onStockReportClick)
                ProdukActionId.STOCK_CARD_BELOW_MIN -> onStockReportBelowMinimumClick()
                ProdukActionId.ADJUST_STOCK -> navigateDest(AdminDestination.StockOpname, onStockOpnameClick)
                // Dibuka sebagai lembar di dalam ProdukScreen.
                ProdukActionId.CATEGORIES_AND_UNITS -> Unit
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
        onRefresh = { refreshTrigger++ },
        onDismissError = { summary = summary.copy(error = null) },
        onRetryError = { refreshTrigger++ },
    )
}
