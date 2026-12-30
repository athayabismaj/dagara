package id.dagara.app.ui.transaksi.detail

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import id.dagara.app.data.local.database.PendingSubmissionScopes
import id.dagara.app.data.local.database.PendingSubmissionStore
import id.dagara.app.data.local.database.PurchaseVoidReminders
import id.dagara.app.data.repository.ProductCatalogRepository
import id.dagara.app.data.repository.PurchasingRepository
import id.dagara.app.data.session.SessionUser
import id.dagara.app.navigation.AppAccessPolicy
import id.dagara.app.navigation.AppCapability
import id.dagara.app.ui.produk.shared.OnScreenResumed
import id.dagara.app.ui.produk.shared.OnScreenReturned
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow

internal class DetailNotaPembelianDependencies(
    val purchasing: PurchasingRepository,
    val catalog: ProductCatalogRepository,
    val pendingSubmissions: PendingSubmissionStore,
    val voidReminders: PurchaseVoidReminders,
    val online: Flow<Boolean>,
    /** Dipanggil setelah stok dan harga beli berubah di server. */
    val onStockChanged: () -> Unit,
)

internal class DetailNotaCorrectionNavigation(
    val onRecordAgain: () -> Unit,
    val onRecordCorrect: () -> Unit,
    /** Outlet nota ikut dibawa supaya yang dihitung stok di outlet itu. */
    val onAdjustStock: (productId: String, outletId: String?) -> Unit,
    val onOpenHistory: () -> Unit,
)

@Composable
internal fun DetailNotaPembelianRoute(
    sessionUser: SessionUser,
    purchaseId: String,
    dependencies: DetailNotaPembelianDependencies,
    onBack: () -> Unit,
    onSupplierDebtDetailClick: (String) -> Unit,
    onSupplierProfileClick: (String) -> Unit,
    onPayDebtClick: (supplierId: String, payableId: String?) -> Unit,
    correction: DetailNotaCorrectionNavigation,
    /** Mis. "Barang masuk tersimpan (PO-…)" dari form yang baru ditutup. */
    savedMessage: String? = null,
    onSavedMessageShown: () -> Unit = {},
) {
    val context = LocalContext.current
    val canManagePayables = remember(sessionUser) {
        AppAccessPolicy.can(sessionUser, AppCapability.PAYABLES)
    }
    val sessionKey = "${sessionUser.tenantId.orEmpty()}-${sessionUser.userId.orEmpty()}"
    val vmKey = "detail-nota-$sessionKey-$purchaseId"
    val viewModel: DetailNotaPembelianViewModel = viewModel(
        key = vmKey,
        factory = DetailNotaPembelianViewModel.factory(
            purchasingRepository = dependencies.purchasing,
            purchaseId = purchaseId,
        )
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val canVoid = remember(sessionUser) { AppAccessPolicy.can(sessionUser, AppCapability.PURCHASES) }
    val voidViewModel: VoidPurchaseViewModel = viewModel(
        key = "void-nota-$sessionKey-$purchaseId",
        factory = viewModelFactory {
            initializer {
                VoidPurchaseViewModel(
                    purchaseId = purchaseId,
                    pendingScope = PendingSubmissionScopes.purchaseVoid(sessionUser.tenantId, purchaseId),
                    purchasingRepository = dependencies.purchasing,
                    catalogRepository = dependencies.catalog,
                    pendingStore = dependencies.pendingSubmissions,
                    reminders = dependencies.voidReminders,
                    savedState = createSavedStateHandle(),
                    online = dependencies.online,
                    onVoided = dependencies.onStockChanged,
                )
            }
        },
    )
    val void by voidViewModel.state.collectAsStateWithLifecycle()

    OnScreenResumed {
        voidViewModel.refreshReminder()
    }
    OnScreenReturned(key = vmKey, onReturned = viewModel::refreshOnResume)
    LaunchedEffect(void.result) { void.result?.let(viewModel::showVoided) }
    LaunchedEffect(void.reloadCount) { if (void.reloadCount > 0) viewModel.loadDetail() }
    LaunchedEffect(state.purchase) { state.purchase?.let(voidViewModel::onPurchaseLoaded) }
    var toastMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(void.message) {
        void.message?.let {
            toastMessage = it
            voidViewModel.messageShown()
        }
    }

    LaunchedEffect(savedMessage) {
        savedMessage?.let {
            toastMessage = it
            onSavedMessageShown()
        }
    }

    LaunchedEffect(toastMessage) {
        if (toastMessage != null) {
            delay(2400L)
            toastMessage = null
        }
    }

    DetailNotaPembelianScreen(
        state = state,
        canManagePayables = canManagePayables,
        toastMessage = toastMessage,
        onBack = onBack,
        onRetry = viewModel::loadDetail,
        onCopyInvoice = { no ->
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("Nomor nota", no))
            toastMessage = "Nomor nota disalin"
        },
        onSupplierClick = { supplierId, isUnpaid ->
            if (isUnpaid && canManagePayables) {
                onSupplierDebtDetailClick(supplierId)
            } else {
                onSupplierProfileClick(supplierId)
            }
        },
        onPayDebtClick = onPayDebtClick,
        canVoid = canVoid,
        void = void,
        voidActions = VoidPurchaseActions(
            onOpen = voidViewModel::open,
            onClose = voidViewModel::close,
            onReasonChange = voidViewModel::editReason,
            onSubmit = voidViewModel::submit,
            onCheckAgain = voidViewModel::checkAgain,
            onDismissReminder = voidViewModel::dismissReminder,
            onRecordAgain = correction.onRecordAgain,
            onRecordCorrect = {
                voidViewModel.close()
                correction.onRecordCorrect()
            },
            onOpenDebt = { state.purchase?.let { onSupplierDebtDetailClick(it.supplierId) } },
            onAdjustStock = { productId -> correction.onAdjustStock(productId, state.purchase?.outletId) },
            onOpenHistory = correction.onOpenHistory,
            onOpenNote = voidViewModel::openNote,
        ),
    )
}
