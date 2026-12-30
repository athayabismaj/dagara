package id.dagara.app.ui.transaksi.barangmasuk

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import id.dagara.app.data.local.database.PendingSubmissionScopes
import id.dagara.app.data.session.SessionUser
import id.dagara.app.ui.common.resolveBusinessZoneId
import id.dagara.app.ui.components.notifications.LocalNotifCenter
import id.dagara.app.ui.produk.shared.OnScreenResumed
import id.dagara.app.ui.produk.shared.ProdukSidebarHost
import id.dagara.app.ui.suppliers.CreatedSupplierBridge
import id.dagara.app.ui.theme.rememberDagaraColors
import kotlinx.coroutines.flow.Flow

internal class BarangMasukDependencies(
    val sources: BarangMasukSources,
    val online: Flow<Boolean>,
    val now: suspend () -> Long,
    /** Kasir memuat ulang stok dan harga beli. */
    val onStockChanged: () -> Unit,
)

internal class BarangMasukNavigation(
    val onBack: () -> Unit,
    val onSaved: (SavedPurchase) -> Unit,
    val onOpenHistory: () -> Unit,
    /** `null` bila pengguna tidak berhak menambahnya. */
    val onAddProduct: (() -> Unit)?,
    val onAddSupplier: (() -> Unit)?,
    val onProfile: () -> Unit,
    val onLogout: () -> Unit,
)

/** [createdProductId] = produk yang baru dibuat lewat form ini. */
@Composable
internal fun BarangMasukRoute(
    entry: BarangMasukEntry,
    user: SessionUser,
    dependencies: BarangMasukDependencies,
    navigation: BarangMasukNavigation,
    createdProductId: String?,
    onCreatedProductTaken: () -> Unit,
) {
    val viewModel: BarangMasukViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                BarangMasukViewModel(
                    entry = entry,
                    pendingScope = PendingSubmissionScopes.purchaseCreate(user.tenantId),
                    sources = dependencies.sources,
                    savedState = createSavedStateHandle(),
                    online = dependencies.online,
                    zone = resolveBusinessZoneId(user.tenantTimezone),
                    defaultOutletId = user.outletId,
                    now = dependencies.now,
                    onSaved = dependencies.onStockChanged,
                )
            }
        },
    )
    val pickerViewModel: PurchasePickerViewModel = viewModel(
        factory = viewModelFactory {
            initializer { PurchasePickerViewModel(dependencies.sources.catalog, dependencies.sources.purchasing) }
        },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val picker by pickerViewModel.state.collectAsStateWithLifecycle()
    val colors = rememberDagaraColors()
    // Supplier yang dibuat dari layar lain tidak ikut masuk ke nota ini.
    var awaitsSupplier by rememberSaveable { mutableStateOf(false) }

    val notifCenter = LocalNotifCenter.current
    LaunchedEffect(state.saved) {
        state.saved?.let {
            notifCenter?.show(it.notif)
            navigation.onSaved(it)
        }
    }
    LaunchedEffect(picker.scanned) {
        picker.scanned?.let { product ->
            viewModel.addScanned(product)
            pickerViewModel.scannedAdded()
        }
    }
    LaunchedEffect(createdProductId) {
        if (createdProductId != null) {
            onCreatedProductTaken()
            viewModel.addNewProduct(createdProductId)
        }
    }
    OnScreenResumed {
        if (awaitsSupplier) {
            awaitsSupplier = false
            CreatedSupplierBridge.consumePendingCreated()?.let(viewModel::addNewSupplier)
        }
    }

    ProdukSidebarHost(
        name = user.name,
        role = user.role,
        onBack = navigation.onBack,
        onProfileClick = navigation.onProfile,
        onLogout = navigation.onLogout,
        colors = colors,
    ) { sidebar ->
        BarangMasukScreen(
            state = state,
            picker = picker,
            actions = BarangMasukActions(
                onBack = navigation.onBack,
                onRetryLoad = viewModel::load,
                onRetryOutlets = viewModel::loadOutlets,
                onEdit = viewModel::edit,
                onEditItem = viewModel::editItem,
                onRemoveItem = viewModel::removeItem,
                onSave = viewModel::save,
                onAnswerUnchanged = viewModel::answerUnchanged,
                onCheckAgain = viewModel::checkAgain,
                onOpenHistory = navigation.onOpenHistory,
                onPopupShown = viewModel::popupShown,
                picker = PurchasePickerActions(
                    onOpen = pickerViewModel::open,
                    onClose = pickerViewModel::close,
                    onQuery = pickerViewModel::editQuery,
                    onSubmit = pickerViewModel::submit,
                    onRetry = pickerViewModel::retry,
                    onLoadMore = pickerViewModel::loadMore,
                    onPickProduct = { product ->
                        pickerViewModel.close()
                        viewModel.addProduct(product)
                    },
                    onPickSupplier = { supplier ->
                        pickerViewModel.close()
                        viewModel.selectSupplier(supplier)
                    },
                    onAddProduct = navigation.onAddProduct?.let { open ->
                        {
                            pickerViewModel.close()
                            open()
                        }
                    },
                    onAddSupplier = navigation.onAddSupplier?.let { open ->
                        {
                            pickerViewModel.close()
                            // Sisa dari layar lain dibuang supaya yang kembali pasti supplier baru ini.
                            CreatedSupplierBridge.consumePendingCreated()
                            awaitsSupplier = true
                            open()
                        }
                    },
                ),
            ),
            sidebar = sidebar,
            colors = colors,
        )
    }
}
