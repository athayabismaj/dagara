package id.dagara.app.ui.hutang

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.local.database.PendingSubmissionStore
import id.dagara.app.data.repository.PurchasingRepository
import id.dagara.app.data.session.SessionUser
import id.dagara.app.ui.common.LocalBusinessZone
import id.dagara.app.ui.common.today
import id.dagara.app.ui.keuangan.shared.paymentRecordedNotif
import id.dagara.app.ui.keuangan.shared.printTagihanPaymentReceipt
import id.dagara.app.ui.produk.shared.OnScreenResumed
import id.dagara.app.ui.statussinkron.OnSyncSucceeded

@Composable
internal fun HutangDetailRoute(
    sessionUser: SessionUser,
    supplierId: String,
    /** Dibuka dari "Lihat pembayaran". */
    startsAtPayments: Boolean = false,
    purchasingRepository: PurchasingRepository,
    pendingSubmissionStore: PendingSubmissionStore? = null,
    pendingFeedback: String? = null,
    onConsumeFeedback: () -> Unit = {},
    onBack: () -> Unit,
    onPayAllClick: (String) -> Unit,
    onPaySingleNoteClick: (String, String) -> Unit,
) {
    val context = LocalContext.current
    val zone = LocalBusinessZone.current
    val capabilities = HutangCapabilities.fromUser(sessionUser)

    val viewModel: HutangDetailViewModel = viewModel(
        key = "hutang-detail-$supplierId",
        factory = HutangDetailViewModel.factory(
            supplierId = supplierId,
            startsAtPayments = startsAtPayments,
            purchasingRepository = purchasingRepository,
            capabilities = capabilities,
            today = zone::today,
            pendingSubmissionStore = pendingSubmissionStore,
        ),
    )
    val state by viewModel.uiState.collectAsState()

    LaunchedEffect(pendingFeedback) {
        if (!pendingFeedback.isNullOrBlank()) {
            viewModel.notify(paymentRecordedNotif(pendingFeedback))
            viewModel.load()
            onConsumeFeedback()
        }
    }

    OnSyncSucceeded { viewModel.load() }
    OnScreenResumed(viewModel::refreshOnResume)

    HutangDetailScreen(
        state = state,
        onBack = onBack,
        onSelectSegment = viewModel::selectSegment,
        onPayAllClick = { onPayAllClick(supplierId) },
        onPaySingleNoteClick = { note -> onPaySingleNoteClick(supplierId, note.id) },
        onNoteClick = viewModel::openNoteDetail,
        onCloseNoteDetail = viewModel::closeNoteDetail,
        onPaymentClick = viewModel::openPaymentDetail,
        onClosePaymentDetail = viewModel::closePaymentDetail,
        onRequestCancelPayment = viewModel::openCancelDialog,
        onDismissCancelDialog = viewModel::dismissCancelDialog,
        onConfirmCancelPayment = viewModel::confirmCancelPayment,
        onPrintPaymentReceipt = { payment ->
            printTagihanPaymentReceipt(context, payment.toPrintableReceipt(zone))
        },
        onDismissFeedback = viewModel::dismissFeedback,
        onCloseStaleData = viewModel::dismissStaleData,
        onRetry = viewModel::load,
        onCheckCancelAgain = viewModel::checkCancelAgain,
    )
}
