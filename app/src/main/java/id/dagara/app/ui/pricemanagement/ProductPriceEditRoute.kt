package id.dagara.app.ui.pricemanagement

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.repository.InventoryRepository
import id.dagara.app.ui.components.notifications.LocalAppNotifier
import id.dagara.app.ui.dashboard.owner.OwnerEditHargaRoute
import id.dagara.app.ui.produk.shared.ProdukLoadGate

/** Edit harga satu produk (tampilan lama sampai P2), dibuka dari Detail produk dan kembali ke sana. */
@Composable
internal fun ProductPriceEditRoute(
    productId: String,
    inventoryRepository: InventoryRepository,
    onBack: () -> Unit,
    onStockClick: () -> Unit,
    onDashboardClick: () -> Unit,
    onPriceHistoryClick: () -> Unit,
) {
    val viewModel: PriceManagementViewModel = viewModel(
        factory = PriceManagementViewModel.factory(inventoryRepository, editProductId = productId),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val notifier = LocalAppNotifier.current

    LaunchedEffect(state.lastUpdatedProduct) {
        if (state.lastUpdatedProduct != null) {
            notifier?.success("Harga disimpan")
            onBack()
        }
    }

    if (state.selectedProductStock == null) {
        ProdukLoadGate(
            title = "Edit harga",
            error = state.error,
            onBack = onBack,
            onRetry = { viewModel.openProduct(productId) },
        )
    } else {
        OwnerEditHargaRoute(
            uiState = state,
            onSave = viewModel::updatePrice,
            onBack = onBack,
            onStockClick = onStockClick,
            onDashboardClick = onDashboardClick,
            onClearError = viewModel::clearError,
            onPriceHistoryClick = onPriceHistoryClick,
        )
    }
}
