package id.dagara.app.ui.cashdetail

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.ui.dashboard.owner.OwnerCocokkanKasRoute

@Composable
fun AdminCashReconciliationDetailScreen(
    name: String,
    role: String,
    sessionId: String,
    cashRepository: CashReconciliationRepository,
    onDashboardClick: () -> Unit,
    onProductsClick: () -> Unit,
    onStockOpnameClick: () -> Unit,
    onIncomingGoodsClick: () -> Unit,
    onSupplierDebtsClick: () -> Unit,
    onReceivablesClick: () -> Unit,
    onCustomersClick: () -> Unit,
    onReportsClick: () -> Unit,
    onOperationalAuditClick: () -> Unit,
    onOpenHistory: () -> Unit,
    onLogout: () -> Unit,
    viewModel: CashReconciliationDetailViewModel = viewModel(
        key = "cash-detail-$sessionId",
        factory = CashReconciliationDetailViewModel.factory(sessionId, cashRepository)
    )
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    OwnerCocokkanKasRoute(
        uiState = uiState,
        onOpenHistory = onOpenHistory,
        onRetry = { viewModel.loadDetail(1) },
        onLoadMore = viewModel::loadNextPage,
        onRetryLoadMore = viewModel::retryLoadMore,
        onOpenCloseDialog = viewModel::openCloseDialog,
        onDismissCloseDialog = viewModel::dismissCloseDialog,
        onConfirmForceClose = viewModel::forceCloseSession,
        onDismissMessage = viewModel::clearCloseMessage,
        onBack = null,
        onDashboardClick = onDashboardClick,
        onFinanceClick = onReceivablesClick
    )
}

