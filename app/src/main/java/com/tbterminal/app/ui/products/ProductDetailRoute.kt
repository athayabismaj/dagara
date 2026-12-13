package com.tbterminal.app.ui.products

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tbterminal.app.data.repository.InventoryRepository
import com.tbterminal.app.ui.dashboard.owner.OwnerDetailProdukRoute

@Composable
fun AdminProductDetailScreen(
    name: String,
    role: String,
    inventoryRepository: InventoryRepository,
    productId: String,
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
    onBackToProducts: () -> Unit,
    onEditProductClick: (String) -> Unit,
    onPriceHistoryClick: (String) -> Unit = {},
    onSupplierDebtsClick: () -> Unit = {},
    onReceivablesClick: () -> Unit = {},
    onCustomersClick: () -> Unit = {},
    onOperationalAuditClick: () -> Unit = {},
    onProfileClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
    onLogout: () -> Unit,
    thermalPrinterManager: com.tbterminal.app.data.printer.ThermalPrinterManager? = null,
    viewModel: ProductDetailViewModel = viewModel(
        factory = ProductDetailViewModel.factory(
            inventoryRepository = inventoryRepository,
            productId = productId
        )
    )
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var wasDisplayed by rememberSaveable(productId) { mutableStateOf(false) }

    LaunchedEffect(viewModel, productId) {
        if (wasDisplayed) {
            viewModel.loadDetail()
        }
        wasDisplayed = true
    }

    OwnerDetailProdukRoute(
        uiState = uiState,
        thermalPrinterManager = thermalPrinterManager,
        onBack = onBackToProducts,
        onRetry = viewModel::loadDetail,
        onEditProductClick = onEditProductClick,
        onStockClick = onDashboardClick,
        onDashboardClick = onDashboardClick,
        onPriceHistoryClick = { onPriceHistoryClick(productId) },
        onToggleActiveClick = viewModel::toggleActiveStatus,
        onDismissMessage = viewModel::clearActionMessage
    )
}
