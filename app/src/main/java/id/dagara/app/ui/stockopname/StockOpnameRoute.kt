package id.dagara.app.ui.stockopname

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.repository.InventoryRepository
import id.dagara.app.data.repository.ProductCatalogRepository
import id.dagara.app.ui.dashboard.owner.OwnerSesuaikanStokFormRoute

/** Form Sesuaikan stok; [productId] dan [outletId] langsung terpilih. Tanpa [productId], pengguna memilih sendiri. */
@Composable
fun AdminStockOpnameFormScreen(
    inventoryRepository: InventoryRepository,
    catalogRepository: ProductCatalogRepository,
    productId: String?,
    outletId: String?,
    /** Kasir memuat ulang stok dan harga beli. */
    onStockChanged: () -> Unit,
    onBack: () -> Unit,
    onProductsClick: () -> Unit,
    onDashboardClick: () -> Unit,
) {
    val viewModel: StockOpnameViewModel = viewModel(
        factory = StockOpnameViewModel.factory(
            inventoryRepository = inventoryRepository,
            catalogRepository = catalogRepository,
            initialProductId = productId,
            initialOutletId = outletId,
            onStockChanged = onStockChanged,
        ),
    )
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
        onBack = onBack,
        onStockClick = onProductsClick,
        onDashboardClick = onDashboardClick,
        onUnitCostChanged = viewModel::onUnitCostChanged,
        onOpenProductPicker = viewModel::loadAllProducts,
    )
}
