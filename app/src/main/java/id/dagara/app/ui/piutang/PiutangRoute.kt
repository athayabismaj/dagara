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
import id.dagara.app.data.repository.ReceivableRepository
import id.dagara.app.data.repository.UserRepository
import id.dagara.app.data.repository.v1.ReportsRepository
import id.dagara.app.data.session.SessionUser
import id.dagara.app.ui.common.LocalBusinessZone
import id.dagara.app.ui.dashboard.cashier.CashierDestination
import id.dagara.app.ui.dashboard.cashier.CashierOwnerScreenHost
import id.dagara.app.ui.dashboard.isOwnerPersona
import id.dagara.app.ui.produk.shared.OnScreenResumed
import id.dagara.app.ui.piutang.bukti.BuktiBayarHost
import id.dagara.app.ui.piutang.bukti.buktiBayarViewModel
import id.dagara.app.ui.statussinkron.OnSyncSucceeded
import java.time.LocalDate

@Composable
internal fun PiutangRoute(
    sessionUser: SessionUser,
    receivableRepository: ReceivableRepository,
    reportsRepository: ReportsRepository?,
    userRepository: UserRepository?,
    initialTab: PiutangTab?,
    today: () -> LocalDate,
    /** Hanya dipakai kasir; pemilik mencetak bukti A5. */
    proofPrinter: PaymentProofPrinter? = null,
    pendingSubmissionStore: PendingSubmissionStore? = null,
    cashReconciliationRepository: CashReconciliationRepository? = null,
    pendingFeedback: String? = null,
    onConsumeFeedback: () -> Unit = {},
    onOpenPayment: (String) -> Unit = {},
    onBack: () -> Unit,
    onCustomerDetailClick: (String) -> Unit,
    onAddAdjustmentClick: () -> Unit,
    onAddOpeningBalanceClick: () -> Unit,
    onDashboardClick: () -> Unit = {},
    onCustomersClick: () -> Unit = {},
    onLogout: () -> Unit = {},
) {
    val context = LocalContext.current
    val zone = LocalBusinessZone.current
    val capabilities = PiutangCapabilities.fromUser(sessionUser)
    val isCashier = !isOwnerPersona(sessionUser.role)

    val viewModel: PiutangViewModel = viewModel(
        key = "piutang-${sessionUser.userId}",
        factory = PiutangViewModel.factory(
            receivableRepository = receivableRepository,
            reportsRepository = reportsRepository,
            userRepository = if (capabilities.canLoadMembers) userRepository else null,
            capabilities = capabilities,
            initialTab = initialTab,
            pendingSubmissionStore = pendingSubmissionStore,
            cashReconciliationRepository = cashReconciliationRepository.takeIf { capabilities.canManageReceivables },
            today = today,
        ),
    )
    val state by viewModel.uiState.collectAsState()

    LaunchedEffect(initialTab) {
        if (initialTab != null) {
            viewModel.selectTab(initialTab)
        }
    }

    LaunchedEffect(pendingFeedback) {
        if (!pendingFeedback.isNullOrBlank()) {
            viewModel.showFeedback(pendingFeedback)
            onConsumeFeedback()
        }
    }

    OnSyncSucceeded { viewModel.refresh() }
    OnScreenResumed(viewModel::refreshOnResume)

    val bukti = proofPrinter?.takeIf { isCashier }?.let { buktiBayarViewModel(receivableRepository, it) }

    val content: @Composable () -> Unit = {
        PiutangScreen(
            state = state,
            onBack = onBack,
            onSelectTab = viewModel::selectTab,
            onOpenSearch = viewModel::openSearch,
            onCloseSearch = viewModel::closeSearch,
            onQueryChange = viewModel::updateQuery,
            onApplyTagihanFilter = viewModel::applyTagihanFilter,
            onRemoveTagihanChip = viewModel::removeTagihanChip,
            onResetTagihanFilter = viewModel::resetTagihanFilter,
            onApplyPaymentFilter = viewModel::applyPaymentFilter,
            onRemovePaymentChip = viewModel::removePaymentChip,
            onResetPaymentFilter = viewModel::resetPaymentFilter,
            onShowAllPaymentDates = viewModel::showAllPaymentDates,
            onRetryAging = viewModel::retryAging,
            onCustomerClick = { summary -> onCustomerDetailClick(summary.customerId) },
            onPaymentClick = viewModel::openPaymentDetail,
            onClosePaymentDetail = viewModel::closePaymentDetail,
            onRequestCancelPayment = viewModel::openCancelDialog,
            onDismissCancelDialog = viewModel::dismissCancelDialog,
            onConfirmCancelPayment = viewModel::confirmCancelPayment,
            onChooseCashSource = viewModel::chooseCashSource,
            onReloadCashSources = viewModel::reloadCashSources,
            onCheckCancelAgain = viewModel::checkCancelAgain,
            onOpenUncertainCancellation = viewModel::openUncertainCancellation,
            onPrintPaymentReceipt = { payment ->
                if (bukti != null) {
                    viewModel.closePaymentDetail()
                    bukti.show(payment.id, printsNow = true)
                } else {
                    printPiutangPaymentReceipt(context, payment, zone)
                    viewModel.showFeedback("Mencetak bukti ${payment.paymentNumber}.")
                }
            },
            onOpenQuickBill = viewModel::openQuickBill,
            onCloseQuickBill = viewModel::closeQuickBill,
            onLoadQuickBillCustomer = viewModel::loadQuickBillInvoices,
            onAddAdjustment = onAddAdjustmentClick,
            onAddOpeningBalance = onAddOpeningBalanceClick,
            onShowFeedback = viewModel::showFeedback,
            onDismissFeedback = viewModel::dismissFeedback,
            onRefresh = viewModel::refresh,
            onOpenPayment = onOpenPayment,
        )
    }

    if (isCashier) {
        CashierOwnerScreenHost(
            userName = sessionUser.name,
            role = sessionUser.role,
            activeDestination = if (state.activeTab == PiutangTab.PEMBAYARAN) {
                CashierDestination.ReceivablePayments
            } else {
                CashierDestination.Receivables
            },
            onBack = onBack,
            onLogout = onLogout,
            onCustomersClick = onCustomersClick,
            onReceivablePaymentsClick = { viewModel.selectTab(PiutangTab.PEMBAYARAN) },
        ) {
            content()
        }
        if (bukti != null) BuktiBayarHost(bukti, recorded = null, isJustRecorded = false, onDone = bukti::close)
    } else {
        content()
    }
}
