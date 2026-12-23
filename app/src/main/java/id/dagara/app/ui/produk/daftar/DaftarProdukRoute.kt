package id.dagara.app.ui.produk.daftar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.printer.ThermalPrinterManager
import id.dagara.app.data.repository.ProductCatalogRepository
import id.dagara.app.ui.dashboard.owner.OwnerBatchPriceTagModal
import id.dagara.app.ui.produk.shared.OnScreenResumed
import id.dagara.app.ui.produk.shared.ProdukSidebarHost
import id.dagara.app.ui.statussinkron.OnSyncSucceeded
import id.dagara.app.ui.theme.rememberDagaraColors

/** Route Daftar produk. [restockOnly] = dibuka dari kotak, lonceng, atau notifikasi Perlu restok. */
@Composable
internal fun DaftarProdukRoute(
    catalogRepository: ProductCatalogRepository,
    thermalPrinterManager: ThermalPrinterManager?,
    name: String,
    role: String,
    restockOnly: Boolean,
    onBack: () -> Unit,
    onProductClick: (String) -> Unit,
    onAddProductClick: () -> Unit,
    onImportClick: () -> Unit,
    onProfileClick: () -> Unit,
    onLogout: () -> Unit,
) {
    val viewModel: DaftarProdukViewModel = viewModel(
        factory = DaftarProdukViewModel.factory(
            repository = catalogRepository,
            initialFilter = if (restockOnly) ProdukFilter.RESTOCK else ProdukFilter(),
        ),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val searchState = rememberProdukSearchState(
        initialText = state.appliedSearch,
        onTextChanged = viewModel::onSearchChanged,
        onSubmit = viewModel::submitSearch,
    )
    val colors = rememberDagaraColors()

    OnScreenResumed(viewModel::onScreenResumed)
    OnSyncSucceeded(viewModel::onSyncSucceeded)

    val actions = remember(viewModel, onBack, onProductClick, onAddProductClick, onImportClick) {
        DaftarProdukActions(
            onBack = onBack,
            onProductClick = onProductClick,
            onAdd = onAddProductClick,
            onImport = onImportClick,
            onLabelMassal = viewModel::openLabelMassal,
            onCloseLabelMassal = viewModel::closeLabelMassal,
            onApplyFilter = viewModel::applyFilter,
            onFilterDraftChanged = viewModel::previewFilter,
            onFilterSheetClosed = viewModel::cancelPreview,
            onShowRestock = viewModel::showRestock,
            onClearFilter = viewModel::clearFilter,
            onLoadNextPage = viewModel::loadNextPage,
            onRefresh = viewModel::refresh,
            onRetry = viewModel::retry,
            onDismissError = viewModel::dismissError,
        )
    }

    ProdukSidebarHost(
        name = name,
        role = role,
        onBack = onBack,
        onProfileClick = onProfileClick,
        onLogout = onLogout,
        colors = colors,
    ) { sidebar ->
        DaftarProdukScreen(
            state = state,
            actions = actions,
            searchState = searchState,
            sidebar = sidebar,
            colors = colors,
        )
    }

    val label = state.labelMassal
    if (label is LabelMassalState.Ready) {
        OwnerBatchPriceTagModal(
            products = label.products,
            thermalPrinterManager = thermalPrinterManager,
            onDismissRequest = viewModel::closeLabelMassal,
        )
    }
}
