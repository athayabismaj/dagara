package id.dagara.app.ui.products.pricehistory

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.repository.InventoryRepository
import id.dagara.app.ui.dashboard.owner.DashboardNavDestination
import id.dagara.app.ui.dashboard.owner.OwnerRiwayatHargaScreen

@Composable
fun AdminProductPriceHistoryScreen(
    inventoryRepository: InventoryRepository,
    productId: String,
    onBack: () -> Unit,
    onDashboardClick: () -> Unit,
    onTransactionsClick: () -> Unit,
    onFinanceClick: () -> Unit,
    onStockClick: () -> Unit,
    onMenuClick: () -> Unit,
    viewModel: ProductPriceHistoryViewModel = viewModel(
        factory = ProductPriceHistoryViewModel.factory(
            inventoryRepository = inventoryRepository,
            productId = productId,
        )
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    OwnerRiwayatHargaScreen(
        uiState = uiState,
        onSelectFilter = viewModel::selectFilter,
        onRefresh = viewModel::refresh,
        onLoadMore = viewModel::loadNextPage,
        onBack = onBack,
        onNavSelect = { destination ->
            when (destination) {
                DashboardNavDestination.BERANDA -> onDashboardClick()
                DashboardNavDestination.TRANSAKSI -> onTransactionsClick()
                DashboardNavDestination.KEUANGAN -> onFinanceClick()
                DashboardNavDestination.STOK -> onStockClick()
                DashboardNavDestination.MENU -> onMenuClick()
            }
        },
    )
}
