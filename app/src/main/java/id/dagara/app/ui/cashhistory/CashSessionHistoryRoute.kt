package id.dagara.app.ui.cashhistory

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.ui.dashboard.admin.AdminDestination
import id.dagara.app.ui.dashboard.owner.OwnerKasHarianRoute

@Composable
fun AdminCashSessionHistoryScreen(
    name: String,
    role: String,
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
    onShowDetail: (String) -> Unit,
    onBack: () -> Unit = {},
    onLogout: () -> Unit,
    activeDestination: AdminDestination = AdminDestination.CashSessionHistory,
    title: String = "Riwayat Kas Harian",
    viewModel: CashSessionHistoryViewModel = viewModel(
        factory = CashSessionHistoryViewModel.factory(cashRepository)
    )
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    var isSearchExpanded by rememberSaveable { mutableStateOf(false) }
    var showFilterPopup by remember { mutableStateOf(false) }
    var showSummaryPopup by rememberSaveable { mutableStateOf(false) }

    OwnerKasHarianRoute(
        uiState = uiState,
        isSearchExpanded = isSearchExpanded,
        showFilterPopup = showFilterPopup,
        onOpenSearch = { isSearchExpanded = true },
        onCloseSearch = {
            isSearchExpanded = false
            if (uiState.searchQuery.isNotEmpty()) {
                viewModel.setSearchQuery("")
            }
        },
        onSearchChanged = viewModel::setSearchQuery,
        onOpenFilter = { showFilterPopup = true },
        onDismissFilter = { showFilterPopup = false },
        onApplyFilter = { status, start, end, preset ->
            viewModel.applyFilter(status, start, end, preset)
        },
        onRefresh = viewModel::refresh,
        onLoadNextPage = viewModel::loadNextPage,
        onRetryLoadMore = viewModel::retryLoadMore,
        onShowDetail = onShowDetail,
        onBack = null,
        onDashboardClick = onDashboardClick,
        onFinanceClick = onReceivablesClick,
        onDismissError = viewModel::clearError
    )
}
