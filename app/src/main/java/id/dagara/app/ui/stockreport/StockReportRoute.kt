package id.dagara.app.ui.stockreport

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.repository.InventoryRepository
import id.dagara.app.ui.dashboard.owner.OwnerKartuStokRoute
import id.dagara.app.ui.dashboard.owner.rememberOwnerKartuStokSessionState

@Composable
fun AdminStockReportScreen(
    name: String,
    role: String,
    inventoryRepository: InventoryRepository,
    onDashboardClick: () -> Unit,
    onProductsClick: () -> Unit,
    onAddProductClick: () -> Unit,
    onProductCategoriesClick: () -> Unit,
    onProductUnitsClick: () -> Unit,
    onStockOpnameClick: () -> Unit,
    onStockOpnameFormClick: () -> Unit,
    onIncomingGoodsClick: () -> Unit,
    onIncomingGoodsFormClick: () -> Unit,
    onSuppliersClick: () -> Unit,
    onPurchaseHistoryClick: () -> Unit,
    onStockReportClick: () -> Unit,
    onSupplierDebtsClick: () -> Unit,
    onReceivablesClick: () -> Unit,
    onCustomersClick: () -> Unit,
    onReportsClick: () -> Unit,
    onOperationalAuditClick: () -> Unit,
    onLogout: () -> Unit,
    onBack: (() -> Unit)? = null,
    initialLowStockOnly: Boolean = false,
    viewModel: StockReportViewModel = viewModel(
        factory = StockReportViewModel.factory(inventoryRepository, initialLowStockOnly)
    )
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var isSearchExpanded by rememberSaveable { mutableStateOf(false) }
    var showFilterPopup by remember { mutableStateOf(false) }
    var showSummaryPopup by rememberSaveable { mutableStateOf(false) }
    val ownerStockCardSessionState = rememberOwnerKartuStokSessionState(uiState)
    OwnerKartuStokRoute(
        uiState = uiState,
        sessionState = ownerStockCardSessionState,
        isSearchExpanded = isSearchExpanded,
        showFilterPopup = showFilterPopup,
        onOpenSearch = { isSearchExpanded = true },
        onCloseSearch = {
            isSearchExpanded = false
            if (uiState.searchQuery.isNotEmpty()) {
                viewModel.onSearchChanged("")
            }
        },
        onSearchChanged = viewModel::onSearchChanged,
        onOpenFilter = { showFilterPopup = true },
        onDismissFilter = { showFilterPopup = false },
        onCategoryChanged = viewModel::onCategoryFilterChanged,
        onProductSelected = viewModel::selectProduct,
        onClearSelectedProduct = viewModel::clearSelectedProduct,
        onMovementPeriodSelected = viewModel::selectMovementPeriod,
        onMovementDateSelected = viewModel::selectMovementDate,
        onRefresh = { viewModel.loadStocks(page = 1) },
        onLoadNextPage = viewModel::nextPage,
        onRetryLoadMore = viewModel::loadStocks,
        onBack = onBack,
        onStockClick = onDashboardClick,
        onDashboardClick = onDashboardClick,
        onDismissError = viewModel::clearError,
        onOutletSelected = viewModel::onOutletSelected,
        onLowStockToggle = viewModel::onLowStockFilterChanged,
    )
}
