package id.dagara.app.ui.produk.mutasi

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.repository.InventoryRepository
import id.dagara.app.data.repository.ProductCatalogRepository
import id.dagara.app.data.repository.StockCatalogRepository
import id.dagara.app.data.session.SessionUser
import id.dagara.app.ui.cashier.transactions.resolveBusinessZoneId
import id.dagara.app.ui.produk.shared.OnScreenResumed
import id.dagara.app.ui.produk.shared.OutletChoiceViewModel
import id.dagara.app.ui.produk.shared.ProdukSidebarHost
import id.dagara.app.ui.produk.shared.rememberSavedToast
import id.dagara.app.ui.produk.stok.canSeeStockValue
import id.dagara.app.ui.statussinkron.OnSyncSucceeded
import id.dagara.app.ui.theme.rememberDagaraColors

internal class MutasiStokNavigation(
    val onBack: () -> Unit,
    /** Outlet yang sedang tampil ikut dibawa ke form. */
    val onAdjustStock: (outletId: String?) -> Unit,
    val onProfile: () -> Unit,
    val onLogout: () -> Unit,
)

/** [outletId] kosong = outlet bawaan server. */
@Composable
internal fun MutasiStokRoute(
    productId: String,
    outletId: String?,
    user: SessionUser,
    stockRepository: StockCatalogRepository,
    catalogRepository: ProductCatalogRepository,
    inventoryRepository: InventoryRepository,
    navigation: MutasiStokNavigation,
    savedMessage: String?,
    onSavedMessageShown: () -> Unit,
) {
    val viewModel: MutasiStokViewModel = viewModel(
        factory = MutasiStokViewModel.factory(
            target = MutasiStokTarget(
                productId = productId,
                outletId = outletId,
                zone = resolveBusinessZoneId(user.tenantTimezone),
                canSeeValue = user.canSeeStockValue(),
            ),
            stockRepository = stockRepository,
            catalogRepository = catalogRepository,
        ),
    )
    val outletChoice: OutletChoiceViewModel = viewModel(factory = OutletChoiceViewModel.factory(inventoryRepository))
    val state by viewModel.state.collectAsStateWithLifecycle()
    val outlets by outletChoice.outlets.collectAsStateWithLifecycle()
    val colors = rememberDagaraColors()

    OnScreenResumed {
        viewModel.onScreenResumed()
        outletChoice.load()
    }
    OnSyncSucceeded { viewModel.onSyncSucceeded() }

    ProdukSidebarHost(user.name, user.role, navigation.onBack, navigation.onProfile, navigation.onLogout, colors) { sidebar ->
        MutasiStokScreen(
            state = state,
            actions = MutasiStokActions(
                onBack = navigation.onBack,
                onAdjustStock = { navigation.onAdjustStock(state.effectiveOutletId) },
                onSelectOutlet = viewModel::selectOutlet,
                onSelectPeriod = viewModel::selectPeriod,
                onShowAllPeriods = viewModel::showAllPeriods,
                onLoadNextPage = viewModel::loadNextPage,
                onRefresh = viewModel::refresh,
                onRetry = viewModel::retry,
                onDismissError = viewModel::dismissError,
            ),
            outlets = outlets,
            sidebar = sidebar,
            toast = rememberSavedToast(savedMessage),
            onConsumeToast = onSavedMessageShown,
            colors = colors,
        )
    }
}
