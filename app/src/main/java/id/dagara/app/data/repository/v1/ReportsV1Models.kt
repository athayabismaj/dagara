package id.dagara.app.data.repository.v1

import id.dagara.app.data.model.CashSession
import java.math.BigDecimal

data class SalesPeriodMetrics(
    val transactionCount: Long = 0L,
    val grossSales: Long = 0L,
    val discounts: Long = 0L,
    val netSales: Long = 0L,
    val tax: Long = 0L,
    val rounding: Long = 0L,
    val totalBilled: Long = 0L,
    val cogs: Long = 0L,
    val grossProfit: Long = 0L,
    val refunds: Long = 0L,
    val refundCount: Long = 0L,
    val refundTaxableBase: Long = 0L,
    val refundCogsReturned: Long = 0L,
    val netSalesAfterRefunds: Long = 0L,
    val grossProfitAfterRefunds: Long = 0L,
)

data class DashboardDebtSummary(
    val outstandingAmount: Long = 0L,
    val outstandingCount: Long = 0L,
    val overdueAmount: Long = 0L,
    val overdueCount: Long = 0L,
)

data class DashboardReport(
    val businessDate: String = "",
    val timezone: String = "",
    val today: SalesPeriodMetrics = SalesPeriodMetrics(),
    val thisMonth: SalesPeriodMetrics = SalesPeriodMetrics(),
    val receivables: DashboardDebtSummary = DashboardDebtSummary(),
    val payables: DashboardDebtSummary = DashboardDebtSummary(),
    val lowStockProductCount: Long = 0L,
    val openCashSessionCount: Long = 0L,
    val pendingSyncReviewCount: Long = 0L,
)

data class DailySalesMetrics(
    val date: String,
    val metrics: SalesPeriodMetrics,
)

data class PaymentMethodReportItem(
    val method: String,
    val transactionCount: Long,
    val amount: Long,
)

data class CashierReportItem(
    val cashierUserId: String,
    val cashierName: String,
    val transactionCount: Long,
    val grossSales: Long,
    val discounts: Long,
    val netSales: Long,
    val tax: Long,
    val totalBilled: Long,
    val cogs: Long,
    val grossProfit: Long,
)

data class TopProductReportItem(
    val productId: String,
    val sku: String,
    val productName: String,
    val categoryName: String,
    val baseUnitSymbol: String,
    val quantitySold: BigDecimal,
    val sales: Long,
    val cogs: Long,
    val grossProfit: Long,
)

data class CategoryReportItem(
    val categoryId: String,
    val categoryName: String,
    val quantitySold: BigDecimal,
    val sales: Long,
    val cogs: Long,
    val grossProfit: Long,
)

data class SalesReport(
    val startDate: String,
    val endDate: String,
    val timezone: String,
    val summary: SalesPeriodMetrics,
    val daily: List<DailySalesMetrics>,
    val byPaymentMethod: List<PaymentMethodReportItem>,
    val byCashier: List<CashierReportItem>,
    val topProducts: List<TopProductReportItem>,
    val byCategory: List<CategoryReportItem>,
    val totalProductsSold: Long? = null,
)

data class SalesReportFilter(
    val startDate: String? = null,
    val endDate: String? = null,
    val outletId: String? = null,
    val cashierId: String? = null,
    val customerId: String? = null,
    val productId: String? = null,
    val categoryId: String? = null,
    val paymentMethod: String? = null,
    val topProductsLimit: Int = 10,
)

data class CashSessionReportFilter(
    val startDate: String? = null,
    val endDate: String? = null,
    val outletId: String? = null,
    val cashierId: String? = null,
    val terminalId: String? = null,
    val status: String? = null,
)

data class CashSessionReportSummary(
    val sessionCount: Long = 0L,
    val openCount: Long = 0L,
    val closedCount: Long = 0L,
    val totalOpeningCash: Long = 0L,
    val totalCashSales: Long = 0L,
    val totalCashInReceivable: Long = 0L,
    val totalManualCashIn: Long = 0L,
    val totalExpenses: Long = 0L,
    val totalCashOutReversal: Long = 0L,
    val totalExpectedCash: Long = 0L,
    val totalClosingCash: Long = 0L,
    val totalDifference: Long = 0L,
)

data class CashSessionGroupSummary(
    val cashierUserId: String,
    val cashierName: String,
    val terminalId: String,
    val terminalCode: String,
    val sessionCount: Long,
    val totalExpectedCash: Long,
    val totalClosingCash: Long,
    val totalDifference: Long,
)

data class CashSessionReport(
    val startDate: String,
    val endDate: String,
    val timezone: String,
    val summary: CashSessionReportSummary,
    val byCashierTerminal: List<CashSessionGroupSummary>,
    val sessions: List<CashSession>,
)

data class StockValuationItem(
    val productId: String,
    val sku: String,
    val productName: String,
    val categoryId: String,
    val categoryName: String,
    val baseUnitSymbol: String,
    val quantity: BigDecimal,
    val avgCost: Long,
    val valuation: Long,
)

data class StockValuationReport(
    val outletId: String,
    val outletName: String,
    val totalSkuCount: Long,
    val totalQuantity: BigDecimal,
    val totalValuation: Long,
    val items: List<StockValuationItem>,
    val zeroStockCount: Long? = null,
)

data class AgingBuckets(
    val current: Long = 0L,
    val days1To30: Long = 0L,
    val days31To60: Long = 0L,
    val days61To90: Long = 0L,
    val over90: Long = 0L,
    val totalOutstanding: Long = 0L,
    val documentCount: Long = 0L,
)

data class AgingParty(
    val partyId: String,
    val partyCode: String,
    val partyName: String,
    val buckets: AgingBuckets,
    val earliestDueDate: String? = null,
    val maxDaysOverdue: Int? = null,
)

data class AgingReport(
    val asOfDate: String,
    val timezone: String,
    val totals: AgingBuckets,
    val parties: List<AgingParty>,
)

data class ReportFilterOption(
    val id: String,
    val label: String,
    val subtitle: String? = null,
)
