package com.tbterminal.app.ui.stockopname

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tbterminal.app.data.repository.InventoryRepository
import com.tbterminal.app.ui.dashboard.owner.OwnerSesuaikanStokFormRoute
import com.tbterminal.app.ui.dashboard.owner.OwnerSesuaikanStokRoute

@Composable
fun AdminStockOpnameScreen(
    name: String,
    role: String,
    inventoryRepository: InventoryRepository,
    onStockClick: () -> Unit,
    onDashboardClick: () -> Unit,
    onProductsClick: () -> Unit,
    onAddProductClick: () -> Unit,
    onProductCategoriesClick: () -> Unit,
    onProductUnitsClick: () -> Unit,
    onCashReconciliationClick: () -> Unit = {},
    onSalesTransactionsClick: () -> Unit = {},
    onReportsClick: () -> Unit = {},
    onPriceManagementClick: () -> Unit = {},
    onStockOpnameClick: () -> Unit,
    onStockOpnameFormClick: (String?) -> Unit,
    onIncomingGoodsClick: () -> Unit,
    onIncomingGoodsFormClick: () -> Unit,
    onSupplierDebtsClick: () -> Unit = {},
    onReceivablesClick: () -> Unit = {},
    onCustomersClick: () -> Unit = {},
    onOperationalAuditClick: () -> Unit = {},
    onProfileClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
    onLogout: () -> Unit,
    viewModel: StockOpnameViewModel = viewModel(
        factory = StockOpnameViewModel.factory(
            inventoryRepository = inventoryRepository,
            autoSelectFirst = false
        )
    )
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var isSearchExpanded by rememberSaveable { mutableStateOf(false) }
    var showFilterPopup by remember { mutableStateOf(false) }
    val isFiltered = uiState.categoryFilter != null

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, viewModel) {
        var leftCompositionOnce = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> leftCompositionOnce = true
                Lifecycle.Event.ON_RESUME -> {
                    if (leftCompositionOnce) {
                        leftCompositionOnce = false
                        viewModel.refreshSilently()
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    OwnerSesuaikanStokRoute(
        uiState = uiState,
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
        onCategoryFilterChanged = viewModel::onCategoryFilterChanged,
        onOpenForm = { onStockOpnameFormClick(null) },
        onSelectProduct = { product -> onStockOpnameFormClick(product.productId) },
        onRefresh = viewModel::loadProducts,
        onLoadNextPage = viewModel::loadNextServerPage,
        onRetryLoadMore = viewModel::retryLoadMore,
        onBack = onStockClick,
        onStockClick = onStockClick,
        onDashboardClick = onDashboardClick,
        onDismissMessage = viewModel::clearMessage,
        onOutletSelected = viewModel::onOutletSelected
    )
}

@Composable
fun AdminStockOpnameFormScreen(
    name: String,
    role: String,
    inventoryRepository: InventoryRepository,
    productId: String?,
    onDashboardClick: () -> Unit,
    onProductsClick: () -> Unit,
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
    viewModel: StockOpnameViewModel = viewModel(
        factory = StockOpnameViewModel.factory(
            inventoryRepository = inventoryRepository,
            initialProductId = productId,
            autoSelectFirst = true
        )
    )
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    OwnerSesuaikanStokFormRoute(
        uiState = uiState,
        onSelectProduct = viewModel::selectProduct,
        onActualQtyChanged = viewModel::onActualQtyChanged,
        onNotesChanged = viewModel::onNotesChanged,
        onOpeningDateChanged = viewModel::onOpeningDateChanged,
        onAdjustmentTypeChanged = viewModel::onAdjustmentTypeChanged,
        onSubmit = viewModel::submitOpname,
        onDismissMessage = viewModel::clearMessage,
        onBack = onStockOpnameClick,
        onStockClick = onProductsClick,
        onDashboardClick = onDashboardClick,
        onUnitCostChanged = viewModel::onUnitCostChanged,
    )
}
