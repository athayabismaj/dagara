package id.dagara.app.ui.cashier.transactions

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.ManagerApprovalRepository
import id.dagara.app.data.session.SessionUser
import id.dagara.app.ui.dashboard.cashier.CashierDestination
import id.dagara.app.ui.dashboard.cashier.CashierOwnerScreenHost
import id.dagara.app.ui.transaksi.detail.DetailStrukRoute

@Suppress("UNUSED_PARAMETER")
@Composable
fun CashierReceiptDetailScreen(
    name: String,
    role: String,
    transactionId: String,
    cashReconciliationRepository: CashReconciliationRepository,
    managerApprovalRepository: ManagerApprovalRepository,
    onBackClick: () -> Unit,
    onDashboardClick: () -> Unit,
    onPosClick: () -> Unit,
    onCashSessionClick: () -> Unit = {},
    onTransactionHistoryClick: () -> Unit = {},
    onStockCheckClick: () -> Unit = {},
    onProfileClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
    onLogout: () -> Unit,
    onReorderClick: (CashTransactionDetail) -> Unit = {},
    onPayReceivableClick: ((customerId: String, receivableId: String?) -> Unit)? = null,
    sessionUser: SessionUser? = null,
    viewModel: CashierTransactionHistoryViewModel = viewModel(
        factory = CashierTransactionHistoryViewModel.factory(
            repository = cashReconciliationRepository,
            actorRole = role,
        )
    )
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val effectiveUser = remember(sessionUser, name, role) {
        sessionUser ?: SessionUser(name = name, role = role, isActive = true)
    }

    LaunchedEffect(transactionId) {
        viewModel.loadReceipt(transactionId)
    }

    CashierOwnerScreenHost(
        userName = name,
        role = role,
        activeDestination = CashierDestination.TransactionHistory,
        showPhoneBottomBar = false,
        onBack = onBackClick,
        onLogout = onLogout,
        onDashboardClick = onDashboardClick,
        onPosClick = onPosClick,
        onCashSessionClick = onCashSessionClick,
        onTransactionHistoryClick = onTransactionHistoryClick,
        onStockCheckClick = onStockCheckClick,
        onProfileClick = onProfileClick,
        onSettingsClick = onSettingsClick,
    ) {
        DetailStrukRoute(
            sessionUser = effectiveUser,
            uiState = uiState,
            managerApprovalRepository = managerApprovalRepository,
            onBack = onBackClick,
            onRetry = { viewModel.loadReceipt(transactionId) },
            onPayReceivableClick = onPayReceivableClick,
            onCustomerClick = null,
            onReorderClick = onReorderClick,
            onShowVoid = viewModel::showVoidDialog,
            onHideVoid = viewModel::hideVoidDialog,
            onVoidReasonChanged = viewModel::onVoidReasonChanged,
            onSubmitVoid = viewModel::submitVoid,
            onShowRefund = viewModel::showRefundDialog,
            onHideRefund = viewModel::hideRefundDialog,
            onRefundReasonChanged = viewModel::onRefundReasonChanged,
            onRefundDispositionChanged = viewModel::onRefundDispositionChanged,
            onSubmitRefund = viewModel::submitRefund,
            onApprovalGranted = viewModel::onManagerApprovalGranted,
            onApprovalDismissed = viewModel::cancelManagerApproval,
            onClearFeedback = viewModel::clearFeedback,
        )
    }
}
