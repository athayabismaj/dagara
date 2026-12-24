package id.dagara.app.ui.produk.harga

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.local.database.PendingSubmissionScopes
import id.dagara.app.data.local.database.PendingSubmissionStore
import id.dagara.app.data.repository.ProductCatalogRepository
import id.dagara.app.data.repository.ProductPricingRepository
import id.dagara.app.data.session.SessionUser
import id.dagara.app.ui.common.LocalProductTaxSettings
import id.dagara.app.ui.produk.detail.RiwayatHargaActions
import id.dagara.app.ui.produk.detail.RiwayatHargaViewModel
import id.dagara.app.ui.produk.shared.ProdukSidebarHost
import id.dagara.app.ui.theme.rememberDagaraColors
import kotlinx.coroutines.flow.Flow

/** Edit harga satu produk. [onSaved] menerima pesan untuk ditampilkan di layar yang membukanya. */
@Composable
internal fun EditHargaRoute(
    productId: String,
    user: SessionUser,
    catalogRepository: ProductCatalogRepository,
    pricingRepository: ProductPricingRepository,
    pendingSubmissionStore: PendingSubmissionStore,
    online: Flow<Boolean>,
    onBack: () -> Unit,
    onSaved: (String) -> Unit,
    onProfileClick: () -> Unit,
    onLogout: () -> Unit,
) {
    val viewModel: EditHargaViewModel = viewModel(
        factory = EditHargaViewModel.factory(
            productId = productId,
            pendingScope = PendingSubmissionScopes.productPricing(user.tenantId, productId),
            catalogRepository = catalogRepository,
            pricingRepository = pricingRepository,
            pendingStore = pendingSubmissionStore,
            online = online,
        ),
    )
    val historyViewModel: RiwayatHargaViewModel = viewModel(
        factory = RiwayatHargaViewModel.factory(productId, catalogRepository),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val history by historyViewModel.state.collectAsStateWithLifecycle()
    val colors = rememberDagaraColors()

    LaunchedEffect(state.savedMessage) { state.savedMessage?.let(onSaved) }

    ProdukSidebarHost(
        name = user.name,
        role = user.role,
        onBack = onBack,
        onProfileClick = onProfileClick,
        onLogout = onLogout,
        colors = colors,
    ) { sidebar ->
        EditHargaScreen(
            state = state,
            actions = EditHargaActions(
                onBack = onBack,
                onRetryLoad = viewModel::load,
                onEdit = viewModel::edit,
                onSave = viewModel::save,
                onCheckAgain = viewModel::checkAgain,
                onReloadLatest = viewModel::reloadLatest,
                onPriceHistory = historyViewModel::open,
            ),
            tax = LocalProductTaxSettings.current,
            history = history,
            historyActions = RiwayatHargaActions(
                onDismiss = historyViewModel::close,
                onFilter = historyViewModel::selectFilter,
                onLoadNextPage = historyViewModel::loadNextPage,
                onRetry = historyViewModel::retry,
            ),
            sidebar = sidebar,
            colors = colors,
        )
    }
}
