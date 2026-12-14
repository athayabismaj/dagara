package id.dagara.app.ui.purchasehistory

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.repository.PurchasingRepository
import id.dagara.app.ui.dashboard.owner.OwnerRiwayatPembelianRoute
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable


@Composable
fun AdminPurchaseHistoryScreen(
    name: String,
    role: String,
    purchasingRepository: PurchasingRepository,
    onDashboardClick: () -> Unit,
    onTransactionsClick: () -> Unit,
    onProductsClick: () -> Unit,
    onAddProductClick: () -> Unit,
    onProductCategoriesClick: () -> Unit,
    onProductUnitsClick: () -> Unit,
    onStockOpnameClick: () -> Unit,
    onStockOpnameFormClick: () -> Unit,
    onIncomingGoodsClick: () -> Unit,
    onIncomingGoodsFormClick: () -> Unit,
    onSuppliersClick: () -> Unit,
    onPurchaseHistoryClick: () -> Unit,
    onStockReportClick: () -> Unit,
    onSupplierDebtsClick: () -> Unit,
    onReceivablesClick: () -> Unit,
    onCustomersClick: () -> Unit,
    onReportsClick: () -> Unit,
    onOperationalAuditClick: () -> Unit,
    onLogout: () -> Unit,
    onPurchaseDetailClick: ((String) -> Unit)? = null,
    onSupplierDetailClick: ((String) -> Unit)? = null,
    viewModel: PurchaseHistoryViewModel = viewModel(factory = PurchaseHistoryViewModel.factory(purchasingRepository))
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var isSearchExpanded by rememberSaveable { mutableStateOf(false) }
    var showFilterPopup by remember { mutableStateOf(false) }
    var showSummaryPopup by rememberSaveable { mutableStateOf(false) }

    OwnerRiwayatPembelianRoute(
        uiState = uiState,
        isSearchExpanded = isSearchExpanded,
        showFilterPopup = showFilterPopup,
        onOpenSearch = { isSearchExpanded = true },
        onCloseSearch = {
            isSearchExpanded = false
            if (uiState.searchQuery.isNotEmpty()) {
                viewModel.onSearchChanged("")
            }
        },
        onSearchChanged = viewModel::onSearchChanged,
        onOpenFilter = { showFilterPopup = true },
        onDismissFilter = { showFilterPopup = false },
        onApplyFilter = { supplierId, startDate, endDate, periodType, sortOrder ->
            viewModel.onFilterApplied(supplierId, startDate, endDate, periodType, sortOrder)
            showFilterPopup = false
        },
        onRefresh = viewModel::refresh,
        onShowDetail = { purchaseId ->
            if (onPurchaseDetailClick != null) {
                onPurchaseDetailClick(purchaseId)
            } else {
                viewModel.showDetail(purchaseId)
            }
        },
        onDismissDetail = viewModel::dismissDetail,
        onLoadNextPage = viewModel::nextPage,
        onRetryLoadMore = { page -> viewModel.loadPurchases(page) },
        onBack = onTransactionsClick,
        onDashboardClick = onDashboardClick,
        onProductsClick = onProductsClick,
        onReceivablesClick = onSupplierDebtsClick,
        onSettingsClick = onOperationalAuditClick,
        onDismissError = viewModel::clearError,
        onSupplierClick = onSupplierDetailClick
    )
}
