package id.dagara.app.ui.stockreport

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.repository.InventoryRepository
import id.dagara.app.data.repository.ProductCatalogRepository
import id.dagara.app.ui.dashboard.admin.AdminDestination
import id.dagara.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import id.dagara.app.ui.dashboard.owner.DashboardNavDestination
import id.dagara.app.ui.dashboard.owner.OwnerKartuStokDetailScreen
import id.dagara.app.ui.produk.shared.ProdukLoadGate

/** Mutasi stok satu produk dengan tampilan lama (didesain ulang di P3); kembali ke Detail produk. */
@Composable
internal fun ProductStockCardRoute(
    productId: String,
    catalogRepository: ProductCatalogRepository,
    inventoryRepository: InventoryRepository,
    onBack: () -> Unit,
) {
    val viewModel: ProductStockCardViewModel = viewModel(
        factory = ProductStockCardViewModel.factory(productId, catalogRepository, inventoryRepository),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val navigator = LocalAdminDestinationNavigator.current
    val product = state.product
    if (product == null) {
        ProdukLoadGate(title = "Mutasi stok", error = state.productError, onBack = onBack, onRetry = viewModel::load)
        return
    }
    BackHandler(onBack = onBack)
    OwnerKartuStokDetailScreen(
        stock = product,
        movementPeriod = state.period,
        customMovementDate = state.customDate,
        movements = state.movements,
        isLoading = state.isLoading,
        errorMessage = state.error,
        reconciled = state.reconciled,
        onBack = onBack,
        onRetry = viewModel::load,
        onMovementPeriodSelected = viewModel::selectPeriod,
        onMovementDateSelected = viewModel::selectDate,
        onNavSelect = { destination ->
            val target = when (destination) {
                DashboardNavDestination.BERANDA -> AdminDestination.Dashboard
                DashboardNavDestination.TRANSAKSI -> AdminDestination.TransactionsHub
                DashboardNavDestination.KEUANGAN -> AdminDestination.FinanceHub
                DashboardNavDestination.STOK -> AdminDestination.StockHub
                DashboardNavDestination.MENU -> AdminDestination.Settings
            }
            navigator?.invoke(target)
        },
        cardCurrentStock = state.currentStock,
        cardLedgerBalance = state.ledgerBalance,
        cardAvgCost = state.avgCost,
    )
}
