package id.dagara.app.ui.produk.detail

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.repository.InventoryRepository
import id.dagara.app.data.repository.ProductCatalogRepository
import id.dagara.app.ui.produk.label.CetakLabelHost
import id.dagara.app.ui.produk.label.LabelDependencies
import id.dagara.app.ui.produk.shared.OnScreenResumed
import id.dagara.app.ui.produk.shared.ProdukSidebarHost
import id.dagara.app.ui.produk.shared.rememberSavedToast
import id.dagara.app.ui.statussinkron.OnSyncSucceeded
import id.dagara.app.ui.theme.rememberDagaraColors

/** Tujuan yang dibuka dari Detail produk; semuanya kembali ke Detail. */
internal data class DetailProdukNavigation(
    val onBack: () -> Unit,
    val onEdit: () -> Unit,
    val onStockCard: () -> Unit,
    val onRecordPurchase: () -> Unit,
    val onAdjustStock: () -> Unit,
    val onEditPrice: () -> Unit,
    val onOpenPrinterSettings: () -> Unit,
    val onProfile: () -> Unit,
    val onLogout: () -> Unit,
)

@Composable
internal fun DetailProdukRoute(
    productId: String,
    name: String,
    role: String,
    access: DetailProdukAccess,
    catalogRepository: ProductCatalogRepository,
    inventoryRepository: InventoryRepository,
    label: LabelDependencies,
    navigation: DetailProdukNavigation,
    savedMessage: String? = null,
    onSavedMessageShown: () -> Unit = {},
) {
    val viewModel: DetailProdukViewModel = viewModel(
        factory = DetailProdukViewModel.factory(productId, access, catalogRepository, inventoryRepository),
    )
    val historyViewModel: RiwayatHargaViewModel = viewModel(
        factory = RiwayatHargaViewModel.factory(productId, catalogRepository),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val history by historyViewModel.state.collectAsStateWithLifecycle()
    val savedToast = rememberSavedToast(savedMessage)
    val colors = rememberDagaraColors()
    var showLabel by rememberSaveable { mutableStateOf(false) }

    OnScreenResumed(viewModel::onScreenResumed)
    OnSyncSucceeded(viewModel::onSyncSucceeded)

    ProdukSidebarHost(
        name = name,
        role = role,
        onBack = navigation.onBack,
        onProfileClick = navigation.onProfile,
        onLogout = navigation.onLogout,
        colors = colors,
    ) { sidebar ->
        DetailProdukScreen(
            state = if (savedToast != null) state.copy(toast = savedToast) else state,
            actions = DetailProdukActions(
                onBack = navigation.onBack,
                onEdit = navigation.onEdit,
                onPrintLabel = { showLabel = true },
                onStockCard = navigation.onStockCard,
                onRecordPurchase = navigation.onRecordPurchase,
                onAdjustStock = navigation.onAdjustStock,
                onEditPrice = navigation.onEditPrice,
                onPriceHistory = historyViewModel::open,
                onActiveChange = viewModel::setActive,
                onRefresh = viewModel::refresh,
                onRetry = viewModel::retry,
                onDismissError = viewModel::dismissError,
                onConsumeToast = if (savedToast != null) onSavedMessageShown else viewModel::consumeToast,
            ),
            history = history,
            historyActions = RiwayatHargaActions(
                onDismiss = historyViewModel::close,
                onFilter = historyViewModel::selectFilter,
                onLoadNextPage = historyViewModel::loadNextPage,
                onRetry = historyViewModel::retry,
            ),
            sidebar = sidebar,
            colors = colors,
            sheet = { isTablet ->
                if (showLabel) {
                    CetakLabelHost(
                        productId = productId,
                        dependencies = label,
                        isTablet = isTablet,
                        colors = colors,
                        onOpenPrinterSettings = navigation.onOpenPrinterSettings,
                        onClosed = { showLabel = false },
                    )
                }
            },
        )
    }
}
