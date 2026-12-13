package com.tbterminal.app.ui.reports

import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tbterminal.app.data.repository.CashReconciliationRepository
import com.tbterminal.app.data.repository.CustomerRepository
import com.tbterminal.app.data.repository.InventoryRepository
import com.tbterminal.app.data.repository.v1.ReportsRepository

@Composable
fun AdminReportsRoute(
    name: String,
    role: String,
    reportsRepository: ReportsRepository,
    cashReconciliationRepository: CashReconciliationRepository,
    inventoryRepository: InventoryRepository? = null,
    customerRepository: CustomerRepository? = null,
    onDashboardClick: () -> Unit,
    onProductsClick: () -> Unit,
    onAddProductClick: () -> Unit,
    onProductCategoriesClick: () -> Unit,
    onProductUnitsClick: () -> Unit,
    onCashReconciliationClick: () -> Unit,
    onSalesTransactionsClick: () -> Unit,
    onReportsClick: () -> Unit,
    onPriceManagementClick: () -> Unit,
    onStockOpnameClick: () -> Unit,
    onStockOpnameFormClick: () -> Unit,
    onIncomingGoodsClick: () -> Unit,
    onIncomingGoodsFormClick: () -> Unit,
    onSupplierDebtsClick: () -> Unit,
    onReceivablesClick: () -> Unit,
    onCustomersClick: () -> Unit,
    onOperationalAuditClick: () -> Unit,
    onUserManagementClick: () -> Unit,
    onSecurityLogClick: () -> Unit,
    onProfileClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onBackToPrevious: (() -> Unit)? = null,
    onLogout: () -> Unit,
    onTransactionClick: ((String) -> Unit)? = null,
    onCashSessionClick: ((String) -> Unit)? = null,
) {
    val viewModel: AdminReportsViewModel = viewModel(
        factory = AdminReportsViewModel.factory(
            reportsRepository = reportsRepository,
            cashReconciliationRepository = cashReconciliationRepository,
            inventoryRepository = inventoryRepository,
            customerRepository = customerRepository,
        )
    )
    val uiState = viewModel.uiState.collectAsStateWithLifecycle().value

    AdminReportsScreen(
        name = name,
        role = role,
        uiState = uiState,
        onDateRangeChanged = viewModel::setDateRange,
        onRefresh = viewModel::loadReports,
        onRetry = viewModel::loadReports,
        onSalesReportRetry = viewModel::loadSalesReport,
        onTransactionsRetry = { viewModel.loadTransactions(uiState.transactionPage) },
        onPreviousTransactionPage = viewModel::previousTransactionPage,
        onNextTransactionPage = viewModel::nextTransactionPage,
        onExportCsv = {},
        onLoadCashSessionsReport = viewModel::loadCashSessionsReport,
        onLoadStockValuationReport = viewModel::loadStockValuationReport,
        onLoadAgingReports = viewModel::loadAgingReports,
        onApplySalesFilter = viewModel::applySalesFilter,
        onApplyCashSessionFilter = viewModel::applyCashSessionFilter,
        onSelectValuationOutlet = viewModel::selectValuationOutlet,
        onValuationSearchChanged = viewModel::setValuationSearch,
        onValuationIncludeZeroChanged = viewModel::setValuationIncludeZero,
        onCashSessionClick = onCashSessionClick,
        onDashboardClick = onDashboardClick,
        onProductsClick = onProductsClick,
        onAddProductClick = onAddProductClick,
        onProductCategoriesClick = onProductCategoriesClick,
        onProductUnitsClick = onProductUnitsClick,
        onCashReconciliationClick = onCashReconciliationClick,
        onSalesTransactionsClick = onSalesTransactionsClick,
        onReportsClick = onReportsClick,
        onPriceManagementClick = onPriceManagementClick,
        onStockOpnameClick = onStockOpnameClick,
        onStockOpnameFormClick = onStockOpnameFormClick,
        onIncomingGoodsClick = onIncomingGoodsClick,
        onIncomingGoodsFormClick = onIncomingGoodsFormClick,
        onSupplierDebtsClick = onSupplierDebtsClick,
        onReceivablesClick = onReceivablesClick,
        onCustomersClick = onCustomersClick,
        onOperationalAuditClick = onOperationalAuditClick,
        onUserManagementClick = onUserManagementClick,
        onSecurityLogClick = onSecurityLogClick,
        onProfileClick = onProfileClick,
        onSettingsClick = onSettingsClick,
        onBackToPrevious = onBackToPrevious,
        onLogout = onLogout,
        onDismissFeedback = viewModel::clearErrors,
        onTransactionClick = onTransactionClick,
    )
}
