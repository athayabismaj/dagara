package id.dagara.app.ui.piutang

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.cash.CashierShift
import id.dagara.app.data.local.database.PendingSubmissionStore
import id.dagara.app.data.model.toPaidNotes
import id.dagara.app.data.printer.PaymentProofPrinter
import id.dagara.app.data.repository.CustomerRepository
import id.dagara.app.data.repository.ReceivableRepository
import id.dagara.app.data.session.SessionUser
import id.dagara.app.data.sync.OfflineStatusRepository
import id.dagara.app.ui.kasir.shell.KasirMenu
import id.dagara.app.ui.kasir.shell.KasirShell
import id.dagara.app.ui.dashboard.isOwnerPersona
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.piutang.bukti.BuktiBayarHost
import id.dagara.app.ui.piutang.bukti.RecordedPayment
import id.dagara.app.ui.piutang.bukti.buktiBayarViewModel
import id.dagara.app.ui.piutang.components.ShiftChoiceActions
import id.dagara.app.ui.produk.shared.OnScreenResumed
import id.dagara.app.ui.statussinkron.OnSyncSucceeded
import java.time.LocalDate

@Composable
internal fun PiutangBayarRoute(
    sessionUser: SessionUser,
    customerId: String,
    initialReceivableId: String?,
    receivableRepository: ReceivableRepository,
    customerRepository: CustomerRepository?,
    offlineStatusRepository: OfflineStatusRepository?,
    pendingSubmissionStore: PendingSubmissionStore?,
    today: () -> LocalDate,
    onBack: () -> Unit,
    onPaymentSuccess: (String) -> Unit,
    onCashReceived: () -> Unit,
    readShift: suspend () -> CashierShift = { CashierShift.Unknown },
    onOpenShift: () -> Unit = {},
    /** Riwayat pembayaran pelanggan ini. */
    onOpenHistory: () -> Unit = {},
    /** Hanya kasir; pemilik mencetak bukti A5 dari riwayat pembayaran. */
    proofPrinter: PaymentProofPrinter? = null,
    onDashboardClick: () -> Unit = {},
    onReceivablesClick: () -> Unit = {},
    onLogout: () -> Unit = {},
) {
    val isCashier = !isOwnerPersona(sessionUser.role)
    val viewModel: PiutangBayarViewModel = viewModel(
        key = "piutang-bayar-$customerId-${initialReceivableId.orEmpty()}",
        factory = PiutangBayarViewModel.factory(
            customerId = customerId,
            initialReceivableId = initialReceivableId,
            receivableRepository = receivableRepository,
            customerRepository = customerRepository,
            offlineStatusRepository = offlineStatusRepository,
            pendingSubmissionStore = pendingSubmissionStore,
            today = today,
            // Tunai yang diterima pemilik dicatat server di luar laci kasir.
            readShift = readShift.takeIf { isCashier },
            onCashReceived = { if (sessionUser.role.equals("KASIR", ignoreCase = true)) onCashReceived() },
        ),
    )
    val state by viewModel.uiState.collectAsState()

    OnScreenResumed(viewModel::refreshShift)
    OnSyncSucceeded { viewModel.refreshShift() }

    val content: @Composable () -> Unit = {
        PiutangBayarScreen(
            state = state,
            onBack = onBack,
            onAmountChanged = viewModel::onAmountChanged,
            onSelectPresetOverdue = viewModel::selectPresetOverdue,
            onSelectPresetFull = viewModel::selectPresetFull,
            onMethodChanged = viewModel::onMethodChanged,
            onReferenceChanged = viewModel::onReferenceChanged,
            onNotesChanged = viewModel::onNotesChanged,
            onToggleInvoice = viewModel::toggleInvoice,
            onToggleSelectAll = viewModel::toggleSelectAll,
            onSubmit = {
                viewModel.submit { receipt -> if (!isCashier) onPaymentSuccess(recordedText(receipt.amount.toLong())) }
            },
            onRetryLoad = viewModel::loadInvoices,
            onOpenShift = onOpenShift,
            onOpenHistory = onOpenHistory,
            onCheckShift = viewModel::refreshShift,
            shiftChoice = ShiftChoiceActions(
                onRecordInOpenShift = viewModel::recordInOpenShift,
                onAskNotToRecord = viewModel::askNotToRecord,
                onKeepChoosing = viewModel::keepChoosing,
                onDoNotRecord = viewModel::doNotRecord,
            ),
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
        if (proofPrinter != null) {
            val bukti = buktiBayarViewModel(receivableRepository, proofPrinter)
            var hasLeft by remember { mutableStateOf(false) }
            LaunchedEffect(state.recordedPaymentId) { state.recordedPaymentId?.let(bukti::show) }
            BuktiBayarHost(
                viewModel = bukti,
                recorded = state.lastReceipt?.let { RecordedPayment(it.customerName, it.amount.toLong(), it.method, it.allocations.toPaidNotes()) },
                isJustRecorded = true,
                onDone = {
                    if (!hasLeft) {
                        hasLeft = true
                        val amount = state.lastReceipt?.amount ?: bukti.uiState.value.proof?.payment?.amount
                        onPaymentSuccess(recordedText(amount?.toLong()))
                    }
                },
            )
        }
    } else {
        content()
    }
}

private fun recordedText(amount: Long?): String = if (amount == null) "Pembayaran dicatat." else "Pembayaran ${formatRupiahFull(amount)} dicatat."
