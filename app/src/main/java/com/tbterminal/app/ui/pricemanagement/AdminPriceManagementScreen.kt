package com.tbterminal.app.ui.pricemanagement


import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tbterminal.app.data.repository.InventoryRepository
import com.tbterminal.app.ui.dashboard.owner.OwnerEditHargaRoute
import com.tbterminal.app.ui.dashboard.owner.OwnerHargaProdukRoute
import com.tbterminal.app.ui.dashboard.owner.rememberOwnerHargaProdukSessionState

@Composable
fun AdminPriceManagementScreen(
    name: String,
    role: String,
    inventoryRepository: InventoryRepository,
    onDashboardClick: () -> Unit,
    onProductsClick: () -> Unit,
    onAddProductClick: () -> Unit,
    onProductCategoriesClick: () -> Unit,
    onProductUnitsClick: () -> Unit,
    onCashReconciliationClick: () -> Unit,
    onSalesTransactionsClick: () -> Unit,
    onReportsClick: () -> Unit,
    onPriceManagementClick: () -> Unit,
    onStockOpnameClick: () -> Unit,
    onStockOpnameFormClick: () -> Unit,
    onIncomingGoodsClick: () -> Unit,
    onIncomingGoodsFormClick: () -> Unit,
    onSupplierDebtsClick: () -> Unit,
    onReceivablesClick: () -> Unit,
    onCustomersClick: () -> Unit,
    onOperationalAuditClick: () -> Unit,
    onProfileClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onLogout: () -> Unit,
    onBack: (() -> Unit)? = null,
    onPriceHistoryClick: (String) -> Unit = {},
    viewModel: PriceManagementViewModel = viewModel(
        factory = PriceManagementViewModel.factory(inventoryRepository)
    )
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var isSearchExpanded by rememberSaveable { mutableStateOf(false) }
    var showFilterPopup by remember { mutableStateOf(false) }
    var showSummaryPopup by rememberSaveable { mutableStateOf(false) }
    val isFiltered = uiState.selectedCategory != ALL_PRICE_CATEGORIES

    val ownerPriceSessionState = rememberOwnerHargaProdukSessionState(uiState)
    if (uiState.selectedProductStock != null) {
        val selectedProductId = uiState.selectedProductStock?.productId
        OwnerEditHargaRoute(
            uiState = uiState,
            onSave = viewModel::updatePrice,
            onBack = viewModel::closePriceDialog,
            onStockClick = onDashboardClick,
            onDashboardClick = onDashboardClick,
            onClearError = viewModel::clearError,
            onPriceHistoryClick = selectedProductId?.let { id -> { onPriceHistoryClick(id) } }
        )
    } else {
        OwnerHargaProdukRoute(
            uiState = uiState,
            sessionState = ownerPriceSessionState,
            isSearchExpanded = isSearchExpanded,
            showFilterPopup = showFilterPopup,
            onOpenSearch = { isSearchExpanded = true },
            onCloseSearch = {
                isSearchExpanded = false
                if (uiState.searchQuery.isNotEmpty()) {
                    viewModel.onSearchQueryChanged("")
                }
            },
            onSearchChanged = viewModel::onSearchQueryChanged,
            onOpenFilter = { showFilterPopup = true },
            onDismissFilter = { showFilterPopup = false },
            onCategorySelected = viewModel::onCategorySelected,
            onProductClick = viewModel::openPriceDialog,
            onRefresh = { viewModel.loadProducts(page = 1) },
            onLoadNextPage = viewModel::nextPage,
            onRetryLoadMore = viewModel::loadProducts,
            onBack = onBack,
            onStockClick = onDashboardClick,
            onDashboardClick = onDashboardClick,
            onDismissMessage = {
                viewModel.clearActionMessage()
                viewModel.clearError()
            }
        )
    }
}
