package id.dagara.app.ui.products

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.repository.InventoryRepository
import id.dagara.app.ui.dashboard.owner.OwnerSatuanRoute
import id.dagara.app.ui.dashboard.owner.OwnerTambahSatuanRoute

@Composable
fun AdminProductUnitsScreen(
    name: String,
    role: String,
    inventoryRepository: InventoryRepository,
    onDashboardClick: () -> Unit,
    onProductsClick: () -> Unit,
    onStockClick: () -> Unit,
    onAddProductClick: () -> Unit,
    onProductCategoriesClick: () -> Unit,
    onProductUnitsClick: () -> Unit,
    onCashReconciliationClick: () -> Unit = {},
    onSalesTransactionsClick: () -> Unit = {},
    onReportsClick: () -> Unit = {},
    onPriceManagementClick: () -> Unit = {},
    onStockOpnameClick: () -> Unit,
    onStockOpnameFormClick: () -> Unit,
    onIncomingGoodsClick: () -> Unit,
    onIncomingGoodsFormClick: () -> Unit,
    onSupplierDebtsClick: () -> Unit = {},
    onReceivablesClick: () -> Unit = {},
    onCustomersClick: () -> Unit = {},
    onOperationalAuditClick: () -> Unit = {},
    onProfileClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
    onLogout: () -> Unit,
    viewModel: ProductUnitViewModel = viewModel(
        factory = ProductUnitViewModel.factory(inventoryRepository)
    )
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var isSearchExpanded by rememberSaveable { mutableStateOf(false) }

    if (uiState.isFormVisible) {
        OwnerTambahSatuanRoute(
            uiState = uiState,
            onNameChanged = viewModel::onNameChanged,
            onSymbolChanged = viewModel::onSymbolChanged,
            onSave = viewModel::save,
            onDelete = viewModel::delete,
            onCancel = viewModel::cancelEdit,
            onStockClick = onStockClick,
            onDashboardClick = onDashboardClick,
            onDismissMessage = viewModel::clearMessage
        )
    } else {
        OwnerSatuanRoute(
            uiState = uiState,
            isSearchExpanded = isSearchExpanded,
            onOpenSearch = { isSearchExpanded = true },
            onCloseSearch = {
                isSearchExpanded = false
                if (uiState.searchQuery.isNotEmpty()) {
                    viewModel.onSearchChanged("")
                }
            },
            onSearchChanged = viewModel::onSearchChanged,
            onAddUnitClick = viewModel::openAddForm,
            onUnitClick = viewModel::edit,
            onRefresh = viewModel::refresh,
            onLoadNextPage = viewModel::nextPage,
            onRetryLoadMore = { viewModel.loadUnits(uiState.page) },
            onBack = null,
            onStockClick = onStockClick,
            onDashboardClick = onDashboardClick,
            onDismissMessage = viewModel::clearMessage
        )
    }
}
