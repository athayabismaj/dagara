package id.dagara.app.ui.incominggoods


import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.numbering.DocumentNumberGenerator
import id.dagara.app.data.repository.InventoryRepository
import id.dagara.app.data.repository.PurchasingRepository
import id.dagara.app.ui.dashboard.owner.OwnerBarangMasukRoute


@Composable
fun AdminIncomingGoodsFormScreen(
    name: String,
    role: String,
    inventoryRepository: InventoryRepository,
    purchasingRepository: PurchasingRepository,
    documentNumberGenerator: DocumentNumberGenerator,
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
    onAddSupplierClick: () -> Unit = {},
    onBack: () -> Unit = onIncomingGoodsClick,
    onLogout: () -> Unit,
    viewModel: IncomingGoodsViewModel = viewModel(
        factory = IncomingGoodsViewModel.factory(
            inventoryRepository = inventoryRepository,
            purchasingRepository = purchasingRepository,
            documentNumberGenerator = documentNumberGenerator,
            initialProductId = productId,
            autoSelectFirst = true
        )
    )
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    OwnerBarangMasukRoute(
        uiState = uiState,
        viewModel = viewModel,
        onAddSupplierClick = onAddSupplierClick,
        onBack = onBack,
        onDashboardClick = onDashboardClick,
        onProductsClick = onProductsClick,
        onReceivablesClick = onReceivablesClick,
        onSalesTransactionsClick = onSalesTransactionsClick,
        onSettingsClick = onSettingsClick
    )
}
