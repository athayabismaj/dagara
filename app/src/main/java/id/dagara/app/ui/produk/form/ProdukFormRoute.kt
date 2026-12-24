package id.dagara.app.ui.produk.form

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import id.dagara.app.data.local.database.PendingSubmissionScopes
import id.dagara.app.data.local.database.PendingSubmissionStore
import id.dagara.app.data.repository.InventoryRepository
import id.dagara.app.data.repository.ProductCatalogRepository
import id.dagara.app.data.repository.ProductPricingRepository
import id.dagara.app.data.repository.ProductWriteRepository
import id.dagara.app.data.session.SessionUser
import id.dagara.app.ui.cashier.transactions.resolveBusinessZoneId
import id.dagara.app.ui.common.LocalProductTaxSettings
import id.dagara.app.ui.produk.shared.OnScreenResumed
import id.dagara.app.ui.produk.shared.ProdukSidebarHost
import id.dagara.app.ui.theme.rememberDagaraColors
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

internal class ProdukFormRepositories(
    val catalog: ProductCatalogRepository,
    val write: ProductWriteRepository,
    val pricing: ProductPricingRepository,
    val inventory: InventoryRepository,
    val pendingSubmissions: PendingSubmissionStore,
)

internal class ProdukFormNavigation(
    val onBack: () -> Unit,
    /** Menerima id produk dan pesan untuk ditampilkan di layar tujuannya. */
    val onSaved: (productId: String, message: String) -> Unit,
    val onOpenProduct: (productId: String) -> Unit,
    val onEditPrice: (productId: String) -> Unit,
    val onAdjustStock: (productId: String) -> Unit,
    val onProfile: () -> Unit,
    val onLogout: () -> Unit,
)

/** Tambah produk bila [productId] `null`, selain itu Edit produk. */
@Composable
internal fun ProdukFormRoute(
    productId: String?,
    user: SessionUser,
    repositories: ProdukFormRepositories,
    online: Flow<Boolean>,
    navigation: ProdukFormNavigation,
    /** `false` dari Barang masuk: stoknya datang dari nota yang sedang dicatat. */
    asksOpeningStock: Boolean = true,
) {
    val context = LocalContext.current.applicationContext
    val viewModel: ProdukFormViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val photoFiles = CachedProductPhotoFiles(context)
                ProdukFormViewModel(
                    productId = productId,
                    pendingScope = if (productId == null) PendingSubmissionScopes.productCreate(user.tenantId)
                    else PendingSubmissionScopes.productEdit(user.tenantId, productId),
                    catalogRepository = repositories.catalog,
                    steps = ProdukSaveSteps(
                        writeRepository = repositories.write,
                        pricingRepository = repositories.pricing,
                        catalogRepository = repositories.catalog,
                        inventoryRepository = repositories.inventory,
                        photoFiles = photoFiles,
                        userId = user.userId,
                    ),
                    photoFiles = photoFiles,
                    pendingStore = repositories.pendingSubmissions,
                    savedState = createSavedStateHandle(),
                    online = online,
                    today = { LocalDate.now(resolveBusinessZoneId(user.tenantTimezone)).toString() },
                )
            }
        },
    )
    val optionsViewModel: ProdukFormOptionsViewModel = viewModel(
        factory = viewModelFactory { initializer { ProdukFormOptionsViewModel(repositories.inventory) } },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val options by optionsViewModel.state.collectAsStateWithLifecycle()
    val photo = rememberPhotoLaunchers(onPicked = viewModel::pickPhoto, onError = viewModel::showPhotoError)
    val colors = rememberDagaraColors()

    LaunchedEffect(state.finished) { state.finished?.let { navigation.onSaved(it.productId, it.message) } }
    LaunchedEffect(options.created) {
        options.created?.let { (kind, option) ->
            viewModel.edit { it.with(kind, option) }
            optionsViewModel.consumeCreated()
        }
    }
    OnScreenResumed(viewModel::refreshIfExpected)

    ProdukSidebarHost(
        name = user.name,
        role = user.role,
        onBack = navigation.onBack,
        onProfileClick = navigation.onProfile,
        onLogout = navigation.onLogout,
        colors = colors,
    ) { sidebar ->
        ProdukFormScreen(
            state = state,
            options = options,
            actions = ProdukFormActions(
                onBack = navigation.onBack,
                onRetryLoad = viewModel::load,
                onEdit = viewModel::edit,
                onSave = viewModel::save,
                onAnswerCostQuestion = viewModel::answerCostQuestion,
                onCheckAgain = viewModel::checkAgain,
                onContinueRemaining = viewModel::continueRemaining,
                onSkipRemaining = viewModel::skipRemaining,
                onReloadLatest = viewModel::reloadLatest,
                onEditPrice = {
                    if (productId != null) {
                        viewModel.expectChanges()
                        navigation.onEditPrice(productId)
                    }
                },
                onAdjustStock = navigation.onAdjustStock,
                onOpenProduct = navigation.onOpenProduct,
                onGallery = photo.gallery,
                onCamera = photo.camera,
                onRemovePhoto = viewModel::removePhoto,
                onPick = optionsViewModel::openPicker,
                onClosePicker = optionsViewModel::closePicker,
                onAddOption = optionsViewModel::openAdd,
                onReloadOptions = optionsViewModel::load,
                onAddName = optionsViewModel::editAddName,
                onAddSymbol = optionsViewModel::editAddSymbol,
                onSubmitAdd = optionsViewModel::submitAdd,
                onCloseAdd = optionsViewModel::closeAdd,
            ),
            tax = LocalProductTaxSettings.current,
            sidebar = sidebar,
            asksOpeningStock = asksOpeningStock,
            colors = colors,
        )
    }
}
