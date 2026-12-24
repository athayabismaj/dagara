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
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.repository.PurchasingRepository
import id.dagara.app.data.session.SessionUser
import id.dagara.app.navigation.AppAccessPolicy
import id.dagara.app.navigation.AppCapability
import id.dagara.app.ui.produk.shared.OnScreenResumed
import kotlinx.coroutines.delay

@Composable
internal fun DetailNotaPembelianRoute(
    sessionUser: SessionUser,
    purchaseId: String,
    purchasingRepository: PurchasingRepository,
    onBack: () -> Unit,
    onSupplierDebtDetailClick: (String) -> Unit,
    onSupplierProfileClick: (String) -> Unit,
    onPayDebtClick: (supplierId: String, payableId: String?) -> Unit,
) {
    val context = LocalContext.current
    val canManagePayables = remember(sessionUser) {
        AppAccessPolicy.can(sessionUser, AppCapability.PAYABLES)
    }
    val viewModel: DetailNotaPembelianViewModel = viewModel(
        key = "detail-nota-$purchaseId",
        factory = DetailNotaPembelianViewModel.factory(
            purchasingRepository = purchasingRepository,
            purchaseId = purchaseId,
        )
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    OnScreenResumed(viewModel::refreshOnResume)
    var toastMessage by remember { mutableStateOf<String?>(null) }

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
    )
}
