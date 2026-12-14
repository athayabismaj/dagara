package id.dagara.app.ui.payables

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.repository.PurchasingRepository
import id.dagara.app.ui.dashboard.owner.OwnerHutangSupplierRoute

@Composable
fun AdminSupplierDebtScreen(
    name: String,
    role: String,
    purchasingRepository: PurchasingRepository,
    onDashboardClick: () -> Unit,
    onProductsClick: () -> Unit,
    onAddProductClick: () -> Unit,
    onProductCategoriesClick: () -> Unit,
    onProductUnitsClick: () -> Unit,
    onCashReconciliationClick: () -> Unit = {},
    onSalesTransactionsClick: () -> Unit = {},
    onReportsClick: () -> Unit = {},
    onPriceManagementClick: () -> Unit = {},
    onStockOpnameClick: () -> Unit,
    onStockOpnameFormClick: () -> Unit,
    onIncomingGoodsClick: () -> Unit,
    onIncomingGoodsFormClick: () -> Unit,
    onSupplierDebtsClick: () -> Unit,
    onReceivablesClick: () -> Unit = {},
    onCustomersClick: () -> Unit = {},
    onOperationalAuditClick: () -> Unit = {},
    onProfileClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
    onSupplierDetailClick: (String) -> Unit = {},
    onAddOpeningBalanceClick: () -> Unit = {},
    onAddAdjustmentClick: () -> Unit = {},
    onBack: () -> Unit = {},
    onLogout: () -> Unit,
    viewModel: SupplierDebtViewModel = viewModel(
        factory = SupplierDebtViewModel.factory(purchasingRepository)
    )
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var wasDisplayed by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (wasDisplayed) {
            viewModel.refresh()
        }
        wasDisplayed = true
    }
    var isSearchExpanded by rememberSaveable { mutableStateOf(false) }
    var showFilterPopup by remember { mutableStateOf(false) }
    var showSummaryPopup by rememberSaveable { mutableStateOf(false) }

    OwnerHutangSupplierRoute(
        uiState = uiState,
        canAdjust = true,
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
        onApplyFilter = viewModel::applyFilters,
        onRefresh = viewModel::refresh,
        onLoadNextPage = viewModel::loadNextPage,
        onRetryLoadMore = viewModel::retryLoadMore,
        onAddOpeningBalance = onAddOpeningBalanceClick,
        onAddAdjustment = onAddAdjustmentClick,
        onSupplierDetailClick = onSupplierDetailClick,
        onBack = null,
        onDashboardClick = onDashboardClick,
        onDismissMessage = viewModel::clearMessage
    )

    uiState.selectedPayable?.let { payable ->
        SupplierPaymentDialog(
            payable = payable,
            uiState = uiState,
            onAmountChanged = viewModel::onPaymentAmountChanged,
            onMethodChanged = viewModel::onPaymentMethodChanged,
            onReferenceChanged = viewModel::onReferenceChanged,
            onNotesChanged = viewModel::onNotesChanged,
            onDismiss = viewModel::closePayment,
            onSubmit = viewModel::submitPayment
        )
    }
}
