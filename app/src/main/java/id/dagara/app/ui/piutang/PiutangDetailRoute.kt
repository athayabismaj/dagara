package id.dagara.app.ui.piutang

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.local.database.PendingSubmissionStore
import id.dagara.app.data.printer.PaymentProofPrinter
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.CustomerRepository
import id.dagara.app.data.repository.ReceivableRepository
import id.dagara.app.data.session.SessionUser
import id.dagara.app.data.sync.OfflineStatusRepository
import id.dagara.app.ui.common.LocalBusinessZone
import id.dagara.app.ui.dashboard.isOwnerPersona
import id.dagara.app.ui.kasir.shell.KasirMenu
import id.dagara.app.ui.kasir.shell.KasirShell
import id.dagara.app.ui.keuangan.shared.paymentRecordedNotif
import id.dagara.app.ui.piutang.bukti.BuktiBayarHost
import id.dagara.app.ui.piutang.bukti.buktiBayarViewModel
import id.dagara.app.ui.statussinkron.OnSyncSucceeded
import java.time.LocalDate

@Composable
internal fun PiutangDetailRoute(
    sessionUser: SessionUser,
    customerId: String,
    /** Dibuka dari "Lihat pembayaran". */
    startsAtPayments: Boolean = false,
    receivableRepository: ReceivableRepository,
    customerRepository: CustomerRepository?,
    offlineStatusRepository: OfflineStatusRepository?,
    today: () -> LocalDate,
    /** Hanya dipakai kasir; pemilik mencetak bukti A5. */
    proofPrinter: PaymentProofPrinter? = null,
    pendingSubmissionStore: PendingSubmissionStore? = null,
    cashReconciliationRepository: CashReconciliationRepository? = null,
    pendingFeedback: String? = null,
    onConsumeFeedback: () -> Unit = {},
    onBack: () -> Unit,
    onPayAllClick: (String) -> Unit,
    onPaySingleNoteClick: (String, String) -> Unit,
    onDashboardClick: () -> Unit = {},
    onReceivablesClick: () -> Unit = {},
    onLogout: () -> Unit = {},
) {
    val context = LocalContext.current
    val zone = LocalBusinessZone.current
    val capabilities = PiutangCapabilities.fromUser(sessionUser)
    val isCashier = !isOwnerPersona(sessionUser.role)

    val viewModel: PiutangDetailViewModel = viewModel(
        key = "piutang-detail-$customerId",
        factory = PiutangDetailViewModel.factory(
            customerId = customerId,
            startsAtPayments = startsAtPayments,
            receivableRepository = receivableRepository,
            customerRepository = customerRepository,
            offlineStatusRepository = offlineStatusRepository,
            capabilities = capabilities,
            pendingSubmissionStore = pendingSubmissionStore,
            cashReconciliationRepository = cashReconciliationRepository.takeIf { capabilities.canManageReceivables },
            today = today,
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

    val bukti = proofPrinter?.takeIf { isCashier }?.let { buktiBayarViewModel(receivableRepository, it) }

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
            onChooseCashSource = viewModel::chooseCashSource,
            onReloadCashSources = viewModel::reloadCashSources,
            onCheckCancelAgain = viewModel::checkCancelAgain,
            onPrintPaymentReceipt = { payment ->
                if (bukti != null) {
                    viewModel.closePaymentDetail()
                    bukti.show(payment.id, printsNow = true)
                } else {
                    printPiutangPaymentReceipt(context, payment, zone)
                }
            },
            onDismissFeedback = viewModel::dismissFeedback,
            onCloseCashNote = viewModel::dismissCashNote,
            onCloseStaleData = viewModel::dismissStaleData,
            onRetry = viewModel::load,
        )
    }

    if (isCashier) {
        KasirShell(
            userName = sessionUser.name,
            role = sessionUser.role,
            activeMenu = KasirMenu.LAPORAN,
            onLogout = onLogout,
        ) {
            content()
        }
        if (bukti != null) BuktiBayarHost(bukti, recorded = null, isJustRecorded = false, onDone = bukti::close)
    } else {
        content()
    }
}
