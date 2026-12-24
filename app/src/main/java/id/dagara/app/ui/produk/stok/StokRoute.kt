package id.dagara.app.ui.produk.stok

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import id.dagara.app.data.repository.InventoryRepository
import id.dagara.app.data.repository.StockCatalogRepository
import id.dagara.app.data.session.SessionUser
import id.dagara.app.ui.cashier.transactions.resolveBusinessZoneId
import id.dagara.app.ui.produk.sesuaikan.PendingAdjustments
import id.dagara.app.ui.produk.sesuaikan.PendingAdjustmentsViewModel
import id.dagara.app.ui.produk.shared.OnScreenResumed
import id.dagara.app.ui.produk.shared.OutletChoiceViewModel
import id.dagara.app.ui.produk.shared.ProdukSidebarHost
import id.dagara.app.ui.produk.shared.rememberProdukSearchState
import id.dagara.app.ui.produk.shared.rememberSavedToast
import id.dagara.app.ui.statussinkron.OnSyncSucceeded
import id.dagara.app.ui.theme.rememberDagaraColors
import java.time.LocalDate

/** Halaman tujuan membawa outlet yang sedang tampil supaya angkanya tidak berpindah ke outlet bawaan. */
internal class StokNavigation(
    val onBack: () -> Unit,
    val onOpenMutations: (productId: String, outletId: String?) -> Unit,
    /** `productId` kosong = produknya dipilih di form. */
    val onAdjustStock: (productId: String?, outletId: String?) -> Unit,
    val onProfile: () -> Unit,
    val onLogout: () -> Unit,
)

internal fun SessionUser.canSeeStockValue(): Boolean = role.trim().equals("OWNER", ignoreCase = true)

/** [restockOnly] = dibuka dari notifikasi atau kotak stok menipis; [startTab] = tab pertama yang tampil. */
@Composable
internal fun StokRoute(
    user: SessionUser,
    stockRepository: StockCatalogRepository,
    inventoryRepository: InventoryRepository,
    pendingAdjustments: PendingAdjustments,
    startTab: StokTab,
    restockOnly: Boolean,
    navigation: StokNavigation,
    savedMessage: String?,
    onSavedMessageShown: () -> Unit,
) {
    val canSeeValue = user.canSeeStockValue()
    val stock: StokViewModel = viewModel(
        key = "stok-kartu",
        factory = StokViewModel.factory(
            repository = stockRepository,
            tab = StokTab.KARTU,
            canSeeValue = canSeeValue,
            initialFilter = if (restockOnly) StokFilter().toRestock() else StokFilter(),
        ),
    )
    val opname: StokViewModel = viewModel(
        key = "stok-opname",
        factory = StokViewModel.factory(stockRepository, StokTab.OPNAME, canSeeValue),
    )
    val outletChoice: OutletChoiceViewModel = viewModel(factory = OutletChoiceViewModel.factory(inventoryRepository))
    val pendingViewModel: PendingAdjustmentsViewModel = viewModel(
        factory = viewModelFactory { initializer { PendingAdjustmentsViewModel(pendingAdjustments) } },
    )
    val pending by pendingViewModel.items.collectAsStateWithLifecycle()
    val stockState by stock.state.collectAsStateWithLifecycle()
    val opnameState by opname.state.collectAsStateWithLifecycle()
    val outlets by outletChoice.outlets.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(startTab) }
    val viewModel = if (tab == StokTab.OPNAME) opname else stock
    val state = if (tab == StokTab.OPNAME) opnameState else stockState
    val stockList = rememberLazyListState()
    val opnameList = rememberLazyListState()
    val searchState = rememberProdukSearchState(
        initialText = state.appliedSearch,
        onTextChanged = { viewModel.onSearchChanged(it) },
        onSubmit = { if (tab == StokTab.OPNAME) opname.submitCode(it) else stock.submitSearch(it) },
    )
    val colors = rememberDagaraColors()

    OnScreenResumed {
        viewModel.onScreenResumed()
        outletChoice.load()
        pendingViewModel.refresh()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { opname.cancelCode() }
    LaunchedEffect(opnameState.scanned) {
        opnameState.scanned?.let { item ->
            opname.cancelCode()
            // Kata carinya dikosongkan supaya daftar tidak tersaring ke barang tadi saat kembali.
            searchState.close()
            navigation.onAdjustStock(item.productId, item.outletId)
        }
    }
    OnSyncSucceeded { viewModel.onSyncSucceeded() }

    val actions = StokActions(
        onBack = navigation.onBack,
        onSelectTab = { selected ->
            if (selected != tab) {
                tab = selected
                val target = if (selected == StokTab.OPNAME) opname else stock
                // Outlet dan kata cari berlaku untuk kedua tab; isinya disegarkan karena stok bisa baru diubah.
                target.selectOutlet(state.outletId)
                target.submitSearch(searchState.value.text)
                target.onScreenResumed()
            }
        },
        onItemClick = { item ->
            when (tab) {
                StokTab.KARTU -> navigation.onOpenMutations(item.productId, item.outletId)
                StokTab.OPNAME -> navigation.onAdjustStock(item.productId, item.outletId)
            }
        },
        onAdjust = { navigation.onAdjustStock(null, state.effectiveOutletId) },
        onSelectOutlet = viewModel::selectOutlet,
        onApplyFilter = viewModel::applyFilter,
        onFilterDraftChanged = viewModel::previewFilter,
        onFilterSheetClosed = viewModel::cancelPreview,
        onShortcut = viewModel::showShortcut,
        onClearFilter = viewModel::clearFilter,
        onLoadNextPage = viewModel::loadNextPage,
        onRefresh = viewModel::refresh,
        onRetry = viewModel::retry,
        onDismissError = viewModel::dismissError,
        onOpenPending = { navigation.onAdjustStock(it.productId, it.outletId) },
    )

    ProdukSidebarHost(user.name, user.role, navigation.onBack, navigation.onProfile, navigation.onLogout, colors) { sidebar ->
        StokScreen(
            state = state,
            actions = actions,
            searchState = searchState,
            today = LocalDate.now(resolveBusinessZoneId(user.tenantTimezone)),
            outlets = outlets,
            sidebar = sidebar,
            pending = pending,
            toast = rememberSavedToast(savedMessage),
            onConsumeToast = onSavedMessageShown,
            listState = if (tab == StokTab.OPNAME) opnameList else stockList,
            colors = colors,
        )
    }
}
