package com.tbterminal.app.ui.reports

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tbterminal.app.data.model.ExportCsvType
import com.tbterminal.app.data.repository.CashReconciliationRepository
import com.tbterminal.app.data.repository.CustomerRepository
import com.tbterminal.app.data.repository.InventoryRepository
import com.tbterminal.app.data.repository.v1.ExportRepository
import com.tbterminal.app.data.repository.v1.ReportsRepository

@Composable
fun AdminReportsRoute(
    name: String,
    role: String,
    reportsRepository: ReportsRepository,
    cashReconciliationRepository: CashReconciliationRepository,
    inventoryRepository: InventoryRepository? = null,
    customerRepository: CustomerRepository? = null,
    exportRepository: ExportRepository? = null,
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
            exportRepository = exportRepository,
        )
    )
    val uiState = viewModel.uiState.collectAsStateWithLifecycle().value
    val context = LocalContext.current
    var pendingCsvExport by remember { mutableStateOf<ExportCsvType?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri ->
        val type = pendingCsvExport
        pendingCsvExport = null
        if (uri != null && type != null) {
            val out = runCatching { context.contentResolver.openOutputStream(uri) }.getOrNull()
            if (out != null) {
                viewModel.exportCsv(type, out)
            } else {
                viewModel.notifyExportOpenFailed()
            }
        }
    }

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
        onExportCsv = { type ->
            if (!uiState.isExporting) {
                pendingCsvExport = type
                exportLauncher.launch("${type.slug}-${uiState.startDate}-${uiState.endDate}.csv")
            }
        },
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
