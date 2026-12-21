package id.dagara.app.ui.piutang

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.repository.CustomerRepository
import id.dagara.app.data.repository.ReceivableRepository
import id.dagara.app.data.session.SessionUser
import id.dagara.app.data.sync.OfflineStatusRepository
import id.dagara.app.ui.dashboard.cashier.CashierDestination
import id.dagara.app.ui.dashboard.cashier.CashierOwnerScreenHost
import id.dagara.app.ui.dashboard.isOwnerPersona
import id.dagara.app.ui.statussinkron.OnSyncSucceeded

@Composable
internal fun PiutangDetailRoute(
    sessionUser: SessionUser,
    customerId: String,
    receivableRepository: ReceivableRepository,
    customerRepository: CustomerRepository?,
    offlineStatusRepository: OfflineStatusRepository?,
    pendingFeedback: String? = null,
    onConsumeFeedback: () -> Unit = {},
    onBack: () -> Unit,
    onPayAllClick: (String) -> Unit,
    onPaySingleNoteClick: (String, String) -> Unit,
    onDashboardClick: () -> Unit = {},
    onReceivablesClick: () -> Unit = {},
    onCustomersClick: () -> Unit = {},
    onLogout: () -> Unit = {},
) {
    val context = LocalContext.current
    val capabilities = PiutangCapabilities.fromUser(sessionUser)
    val isCashier = !isOwnerPersona(sessionUser.role)

    val viewModel: PiutangDetailViewModel = viewModel(
        key = "piutang-detail-$customerId",
        factory = PiutangDetailViewModel.factory(
            customerId = customerId,
            receivableRepository = receivableRepository,
            customerRepository = customerRepository,
            offlineStatusRepository = offlineStatusRepository,
            capabilities = capabilities,
        ),
    )
    val state by viewModel.uiState.collectAsState()

    LaunchedEffect(pendingFeedback) {
        if (!pendingFeedback.isNullOrBlank()) {
            viewModel.showFeedback(pendingFeedback)
            viewModel.load()
            onConsumeFeedback()
        }
    }

    OnSyncSucceeded { viewModel.load() }

    val content: @Composable () -> Unit = {
        PiutangDetailScreen(
            state = state,
            onBack = onBack,
            onSelectSegment = viewModel::selectSegment,
            onPayAllClick = { onPayAllClick(customerId) },
            onPaySingleNoteClick = { note -> onPaySingleNoteClick(customerId, note.id) },
            onOpenWhatsApp = viewModel::openWhatsApp,
            onCloseWhatsApp = viewModel::closeWhatsApp,
            onNoteClick = viewModel::openNoteDetail,
            onCloseNoteDetail = viewModel::closeNoteDetail,
            onPaymentClick = viewModel::openPaymentDetail,
            onClosePaymentDetail = viewModel::closePaymentDetail,
            onRequestCancelPayment = viewModel::openCancelDialog,
            onDismissCancelDialog = viewModel::dismissCancelDialog,
            onConfirmCancelPayment = viewModel::confirmCancelPayment,
            onPrintPaymentReceipt = { payment ->
                printPiutangPaymentReceipt(context, payment)
                viewModel.showFeedback("Mencetak bukti ${payment.paymentNumber}.")
            },
            onShowFeedback = viewModel::showFeedback,
            onDismissFeedback = viewModel::dismissFeedback,
            onRetry = viewModel::load,
        )
    }

    if (isCashier) {
        CashierOwnerScreenHost(
            userName = sessionUser.name,
            role = sessionUser.role,
            activeDestination = CashierDestination.Receivables,
            showPhoneBottomBar = false,
            onBack = onBack,
            onLogout = onLogout,
            onDashboardClick = onDashboardClick,
            onReceivablesClick = onReceivablesClick,
            onCustomersClick = onCustomersClick,
        ) {
            content()
        }
    } else {
        content()
    }
}
