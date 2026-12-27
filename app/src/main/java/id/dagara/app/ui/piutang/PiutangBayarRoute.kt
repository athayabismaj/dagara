package id.dagara.app.ui.piutang

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.cash.CashierShift
import id.dagara.app.data.local.database.PendingSubmissionStore
import id.dagara.app.data.repository.CustomerRepository
import id.dagara.app.data.repository.ReceivableRepository
import id.dagara.app.data.session.SessionUser
import id.dagara.app.data.sync.OfflineStatusRepository
import id.dagara.app.ui.dashboard.cashier.CashierDestination
import id.dagara.app.ui.dashboard.cashier.CashierOwnerScreenHost
import id.dagara.app.ui.dashboard.isOwnerPersona
import id.dagara.app.ui.keuangan.formatRupiahFull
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
    onDashboardClick: () -> Unit = {},
    onReceivablesClick: () -> Unit = {},
    onCustomersClick: () -> Unit = {},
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
                viewModel.submit { receipt ->
                    onPaymentSuccess("Pembayaran ${formatRupiahFull(receipt.amount.toLong())} dicatat.")
                }
            },
            onRetryLoad = viewModel::loadInvoices,
            onOpenShift = onOpenShift,
            onCheckShift = viewModel::refreshShift,
        )
    }

    if (isCashier) {
        CashierOwnerScreenHost(
            userName = sessionUser.name,
            role = sessionUser.role,
            activeDestination = CashierDestination.Receivables,
            onBack = onBack,
            onLogout = onLogout,
            onCustomersClick = onCustomersClick,
        ) {
            content()
        }
    } else {
        content()
    }
}
