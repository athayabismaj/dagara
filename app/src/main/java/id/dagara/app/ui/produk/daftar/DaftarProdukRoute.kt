package id.dagara.app.ui.produk.daftar

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.printer.ThermalPrinterManager
import id.dagara.app.data.repository.ProductCatalogRepository
import id.dagara.app.ui.dashboard.owner.OwnerBatchPriceTagModal
import id.dagara.app.ui.produk.shared.OnScreenResumed
import id.dagara.app.ui.produk.shared.ProdukSidebarHost
import id.dagara.app.ui.produk.shared.rememberProdukSearchState
import id.dagara.app.ui.produk.shared.rememberSavedToast
import id.dagara.app.ui.statussinkron.OnSyncSucceeded
import id.dagara.app.ui.theme.rememberDagaraColors

/**
 * Route Daftar produk. [restockOnly] = dibuka dari kotak, lonceng, atau notifikasi Perlu restok.
 * [canManagePrices] memakai penjaga yang sama dengan halaman Edit harga; tanpa itu tab harga tidak ada.
 */
@Composable
internal fun DaftarProdukRoute(
    catalogRepository: ProductCatalogRepository,
    thermalPrinterManager: ThermalPrinterManager?,
    name: String,
    role: String,
    restockOnly: Boolean,
    canManagePrices: Boolean,
    openPriceTab: Boolean,
    onBack: () -> Unit,
    onProductClick: (String) -> Unit,
    onEditPriceClick: (String) -> Unit,
    onAddProductClick: () -> Unit,
    onImportClick: () -> Unit,
    onProfileClick: () -> Unit,
    onLogout: () -> Unit,
    savedMessage: String? = null,
    onSavedMessageShown: () -> Unit = {},
) {
    val tabs = if (canManagePrices) DaftarProdukTab.entries else listOf(DaftarProdukTab.SEMUA)
    val products: DaftarProdukViewModel = viewModel(
        key = "daftar-produk-semua",
        factory = DaftarProdukViewModel.factory(
            repository = catalogRepository,
            tab = DaftarProdukTab.SEMUA,
            initialFilter = if (restockOnly) ProdukFilter.RESTOCK else ProdukFilter(),
        ),
    )
    val prices: DaftarProdukViewModel = viewModel(
        key = "daftar-produk-harga",
        factory = DaftarProdukViewModel.factory(catalogRepository, DaftarProdukTab.HARGA),
    )
    var openedTab by rememberSaveable {
        mutableStateOf(if (openPriceTab) DaftarProdukTab.HARGA else DaftarProdukTab.SEMUA)
    }
    val tab = openedTab.takeIf { it in tabs } ?: DaftarProdukTab.SEMUA
    val viewModel = if (tab == DaftarProdukTab.HARGA) prices else products
    val productsState by products.state.collectAsStateWithLifecycle()
    val pricesState by prices.state.collectAsStateWithLifecycle()
    val state = if (tab == DaftarProdukTab.HARGA) pricesState else productsState
    val productsList = rememberLazyListState()
    val pricesList = rememberLazyListState()
    val searchState = rememberProdukSearchState(
        initialText = state.appliedSearch,
        onTextChanged = { viewModel.onSearchChanged(it) },
        onSubmit = { viewModel.submitSearch(it) },
    )
    val colors = rememberDagaraColors()

    OnScreenResumed { viewModel.onScreenResumed() }
    OnSyncSucceeded { viewModel.onSyncSucceeded() }

    val selectTab: (DaftarProdukTab) -> Unit = { selected ->
        if (selected != tab) {
            openedTab = selected
            val target = if (selected == DaftarProdukTab.HARGA) prices else products
            // Kata cari berlaku untuk kedua tab; isinya disegarkan karena harga bisa baru saja diubah.
            target.submitSearch(searchState.value.text)
            target.onScreenResumed()
        }
    }

    val actions = remember(viewModel, tab, onBack, onProductClick, onEditPriceClick, onAddProductClick, onImportClick) {
        DaftarProdukActions(
            onBack = onBack,
            onProductClick = if (tab == DaftarProdukTab.HARGA) onEditPriceClick else onProductClick,
            onAdd = onAddProductClick,
            onImport = onImportClick,
            onLabelMassal = products::openLabelMassal,
            onCloseLabelMassal = products::closeLabelMassal,
            onApplyFilter = viewModel::applyFilter,
            onFilterDraftChanged = viewModel::previewFilter,
            onFilterSheetClosed = viewModel::cancelPreview,
            onShowRestock = viewModel::showRestock,
            onShowPriceCondition = viewModel::showPriceCondition,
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
            // Label massal dikerjakan satu ViewModel supaya tetap berjalan walau tab berganti.
            state = state.copy(labelMassal = productsState.labelMassal),
            actions = actions,
            searchState = searchState,
            sidebar = sidebar,
            tabs = tabs,
            onSelectTab = selectTab,
            toast = rememberSavedToast(savedMessage),
            onConsumeToast = onSavedMessageShown,
            listState = if (tab == DaftarProdukTab.HARGA) pricesList else productsList,
            colors = colors,
        )
    }

    val label = productsState.labelMassal
    if (label is LabelMassalState.Ready) {
        OwnerBatchPriceTagModal(
            products = label.products,
            thermalPrinterManager = thermalPrinterManager,
            onDismissRequest = products::closeLabelMassal,
        )
    }
}
