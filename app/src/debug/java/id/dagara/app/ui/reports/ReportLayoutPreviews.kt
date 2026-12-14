package id.dagara.app.ui.reports

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import id.dagara.app.ui.theme.TbterminalappTheme
import id.dagara.app.data.remote.DashboardMetricsDto
import id.dagara.app.data.remote.PaymentMethodSummaryDto
import id.dagara.app.data.remote.SalesReceivableSummaryDto
import id.dagara.app.data.remote.SalesReportRangeDto
import id.dagara.app.data.remote.SalesReportResponseDto
import id.dagara.app.data.remote.SalesReportTotalsDto
import id.dagara.app.data.remote.TransactionStatusSummaryDto
import java.math.BigDecimal

@Preview(name = "Penjualan & Keuangan - Phone", widthDp = 412, heightDp = 915, showBackground = true)
@Preview(name = "Penjualan & Keuangan - Tablet", widthDp = 1280, heightDp = 800, showBackground = true)
@Composable
fun ReportSalesLayoutPreview() {
    TbterminalappTheme {
        AdminReportsContent(
            uiState = businessReportPreviewState(),
            onDateRangeChanged = { _, _ -> },
            onRetry = {},
            onSalesReportRetry = {},
            onTransactionsRetry = {},
            onPreviousTransactionPage = {},
            onNextTransactionPage = {},
            onExportCsv = {}
        )
    }
}

private fun businessReportPreviewState() = AdminReportsUiState(
    dashboardMetrics = DashboardMetricsDto(
        totalRevenueToday = BigDecimal("2450000"),
        totalRevenueThisMonth = BigDecimal("31800000"),
        totalActiveReceivables = BigDecimal("4250000"),
        activeReceivableCount = 8,
        lowStockCount = 3,
        lowStockItems = emptyList(),
    ),
    salesReport = SalesReportResponseDto(
        range = SalesReportRangeDto("2026-09-02", "2026-09-08"),
        totals = SalesReportTotalsDto(
            transactionCount = 42,
            grossRevenue = BigDecimal("12450000"),
            paidAmount = BigDecimal("10900000"),
            outstandingAmount = BigDecimal("1550000"),
            grossProfit = BigDecimal("3210000"),
        ),
        paymentMethods = listOf(
            PaymentMethodSummaryDto("CASH", 30, BigDecimal("7200000")),
            PaymentMethodSummaryDto("QRIS", 12, BigDecimal("3700000")),
        ),
        transactionStatuses = listOf(
            TransactionStatusSummaryDto("PAID", 36, BigDecimal("10100000"), BigDecimal("10100000")),
            TransactionStatusSummaryDto("DEBT", 6, BigDecimal("2350000"), BigDecimal("800000")),
        ),
        receivables = SalesReceivableSummaryDto(
            createdReceivableAmount = BigDecimal("2350000"),
            paidAmount = BigDecimal("800000"),
            remainingAmount = BigDecimal("1550000"),
            receivableCount = 6,
        ),
    ),
    isLoading = false,
)
