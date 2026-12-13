package com.tbterminal.app.ui.reports

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.tbterminal.app.data.repository.ReportCsvType
import com.tbterminal.app.ui.dashboard.owner.OwnerLaporanBisnisScreen
import java.time.LocalDate

@Suppress("UNUSED_PARAMETER")
@Composable
fun AdminReportsScreen(
    name: String,
    role: String,
    uiState: AdminReportsUiState,
    onDateRangeChanged: (LocalDate, LocalDate) -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onSalesReportRetry: () -> Unit,
    onTransactionsRetry: () -> Unit,
    onPreviousTransactionPage: () -> Unit,
    onNextTransactionPage: () -> Unit,
    onExportCsv: (ReportCsvType) -> Unit,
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
    onDismissFeedback: () -> Unit = {},
    onTransactionClick: ((String) -> Unit)? = null,
    onLoadCashSessionsReport: () -> Unit = {},
    onLoadStockValuationReport: () -> Unit = {},
    onLoadAgingReports: () -> Unit = {},
    onApplySalesFilter: (String?, String?, String?, String?, String?, String?) -> Unit = { _, _, _, _, _, _ -> },
    onApplyCashSessionFilter: (String?, String?, String?, String?) -> Unit = { _, _, _, _ -> },
    onSelectValuationOutlet: (String?) -> Unit = {},
    onValuationSearchChanged: (String) -> Unit = {},
    onValuationIncludeZeroChanged: (Boolean) -> Unit = {},
    onCashSessionClick: ((String) -> Unit)? = null,
) {
    OwnerLaporanBisnisScreen(
        uiState = uiState,
        onDateRangeChanged = onDateRangeChanged,
        onRefresh = onRefresh,
        onRetry = onRetry,
        onSalesReportRetry = onSalesReportRetry,
        onTransactionsRetry = onTransactionsRetry,
        onPreviousTransactionPage = onPreviousTransactionPage,
        onNextTransactionPage = onNextTransactionPage,
        onExportCsv = onExportCsv,
        onDashboardClick = onDashboardClick,
        onSalesTransactionsClick = onSalesTransactionsClick,
        onBackToPrevious = onBackToPrevious,
        onTransactionClick = onTransactionClick,
        onDismissFeedback = onDismissFeedback,
        onLoadCashSessionsReport = onLoadCashSessionsReport,
        onLoadStockValuationReport = onLoadStockValuationReport,
        onLoadAgingReports = onLoadAgingReports,
        onApplySalesFilter = onApplySalesFilter,
        onApplyCashSessionFilter = onApplyCashSessionFilter,
        onSelectValuationOutlet = onSelectValuationOutlet,
        onValuationSearchChanged = onValuationSearchChanged,
        onValuationIncludeZeroChanged = onValuationIncludeZeroChanged,
        onCashSessionClick = onCashSessionClick,
    )
}

@Suppress("UNUSED_PARAMETER")
@Composable
fun AdminReportsContent(
    uiState: AdminReportsUiState,
    showFilterPopup: Boolean = false,
    onDismissFilter: () -> Unit = {},
    showSummaryPopup: Boolean = false,
    onDismissSummary: () -> Unit = {},
    onDateRangeChanged: (LocalDate, LocalDate) -> Unit,
    onRetry: () -> Unit,
    onSalesReportRetry: () -> Unit,
    onTransactionsRetry: () -> Unit,
    onPreviousTransactionPage: () -> Unit,
    onNextTransactionPage: () -> Unit,
    onExportCsv: (ReportCsvType) -> Unit,
    modifier: Modifier = Modifier,
) {
    OwnerLaporanBisnisScreen(
        uiState = uiState,
        onDateRangeChanged = onDateRangeChanged,
        onRefresh = onRetry,
        onRetry = onRetry,
        onSalesReportRetry = onSalesReportRetry,
        onTransactionsRetry = onTransactionsRetry,
        onPreviousTransactionPage = onPreviousTransactionPage,
        onNextTransactionPage = onNextTransactionPage,
        onExportCsv = onExportCsv,
        onDashboardClick = {},
        onSalesTransactionsClick = {},
        modifier = modifier,
    )
}
