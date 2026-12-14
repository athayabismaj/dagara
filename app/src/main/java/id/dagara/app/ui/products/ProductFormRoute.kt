package id.dagara.app.ui.products

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.media.AndroidProductImageCompressor
import id.dagara.app.data.repository.InventoryRepository
import id.dagara.app.data.sync.NetworkConnectivity
import id.dagara.app.ui.dashboard.owner.OwnerTambahProdukRoute

@Composable
fun AdminProductFormScreen(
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
    onBackToProducts: () -> Unit,
    onSupplierDebtsClick: () -> Unit = {},
    onReceivablesClick: () -> Unit = {},
    onCustomersClick: () -> Unit = {},
    onOperationalAuditClick: () -> Unit = {},
    onProfileClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
    onLogout: () -> Unit,
    networkConnectivity: NetworkConnectivity? = null,
    imageCompressor: id.dagara.app.data.media.ImageCompressor? = null,
    viewModel: ProductFormViewModel? = null
) {
    val context = LocalContext.current
    val resolvedCompressor = remember(context, imageCompressor) {
        imageCompressor ?: AndroidProductImageCompressor(context.applicationContext.contentResolver)
    }
    val activeViewModel = viewModel ?: viewModel(
        factory = ProductFormViewModel.factory(
            inventoryRepository = inventoryRepository,
            productId = productId,
            imageCompressor = resolvedCompressor,
            networkConnectivity = networkConnectivity
        )
    )
    val uiState by activeViewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(uiState.isSaved) {
        if (uiState.isSaved) {
            activeViewModel.resetSavedState()
            onBackToProducts()
        }
    }

    OwnerTambahProdukRoute(
        uiState = uiState,
        onInputChanged = activeViewModel::onInputChanged,
        onPhotoPicked = activeViewModel::onPhotoPicked,
        onPhotoSelectionError = activeViewModel::onPhotoSelectionError,
        onRemovePhoto = activeViewModel::onRemovePhoto,
        onRetryPhotoUpload = activeViewModel::retryPhotoUpload,
        onSave = activeViewModel::save,
        onBack = onBackToProducts,
        onStockClick = onDashboardClick,
        onDashboardClick = onDashboardClick
    )
}
