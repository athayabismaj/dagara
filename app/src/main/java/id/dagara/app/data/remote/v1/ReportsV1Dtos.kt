package id.dagara.app.data.remote.v1

import java.math.BigDecimal
import kotlinx.serialization.Serializable

@Serializable
data class SalesPeriodMetricsV1Dto(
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

@Serializable
data class DashboardDebtSummaryV1Dto(
    val outstandingAmount: Long = 0L,
    val outstandingCount: Long = 0L,
    val overdueAmount: Long = 0L,
    val overdueCount: Long = 0L,
)

@Serializable
data class DashboardReportV1Dto(
    val businessDate: String = "",
    val timezone: String = "",
    val today: SalesPeriodMetricsV1Dto = SalesPeriodMetricsV1Dto(),
    val thisMonth: SalesPeriodMetricsV1Dto = SalesPeriodMetricsV1Dto(),
    val receivables: DashboardDebtSummaryV1Dto = DashboardDebtSummaryV1Dto(),
    val payables: DashboardDebtSummaryV1Dto = DashboardDebtSummaryV1Dto(),
    val lowStockProductCount: Long = 0L,
    val openCashSessionCount: Long = 0L,
    val pendingSyncReviewCount: Long = 0L,
)

@Serializable
data class DailySalesMetricsV1Dto(
    val date: String = "",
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

@Serializable
data class PaymentMethodReportItemV1Dto(
    val method: String = "",
    val transactionCount: Long = 0L,
    val amount: Long = 0L,
)

@Serializable
data class CashierReportItemV1Dto(
    val cashierUserId: String = "",
    val cashierName: String = "",
    val transactionCount: Long = 0L,
    val grossSales: Long = 0L,
    val discounts: Long = 0L,
    val netSales: Long = 0L,
    val tax: Long = 0L,
    val totalBilled: Long = 0L,
    val cogs: Long = 0L,
    val grossProfit: Long = 0L,
)

@Serializable
data class TopProductReportItemV1Dto(
    val productId: String = "",
    val sku: String = "",
    val productName: String = "",
    val categoryName: String = "",
    val baseUnitSymbol: String = "",
    @Serializable(with = FlexibleDecimalSerializer::class) val quantitySold: BigDecimal = BigDecimal.ZERO,
    val sales: Long = 0L,
    val cogs: Long = 0L,
    val grossProfit: Long = 0L,
)

@Serializable
data class CategoryReportItemV1Dto(
    val categoryId: String = "",
    val categoryName: String = "",
    @Serializable(with = FlexibleDecimalSerializer::class) val quantitySold: BigDecimal = BigDecimal.ZERO,
    val sales: Long = 0L,
    val cogs: Long = 0L,
    val grossProfit: Long = 0L,
)

@Serializable
data class SalesReportV1Dto(
    val startDate: String = "",
    val endDate: String = "",
    val timezone: String = "",
    val summary: SalesPeriodMetricsV1Dto = SalesPeriodMetricsV1Dto(),
    val daily: List<DailySalesMetricsV1Dto> = emptyList(),
    val byPaymentMethod: List<PaymentMethodReportItemV1Dto> = emptyList(),
    val byCashier: List<CashierReportItemV1Dto> = emptyList(),
    val topProducts: List<TopProductReportItemV1Dto> = emptyList(),
    val byCategory: List<CategoryReportItemV1Dto> = emptyList(),
    val totalProductsSold: Long? = null,
)

@Serializable
data class CashSessionReportSummaryV1Dto(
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

@Serializable
data class CashSessionGroupSummaryV1Dto(
    val cashierUserId: String = "",
    val cashierName: String = "",
    val terminalId: String = "",
    val terminalCode: String = "",
    val sessionCount: Long = 0L,
    val totalExpectedCash: Long = 0L,
    val totalClosingCash: Long = 0L,
    val totalDifference: Long = 0L,
)

@Serializable
data class CashSessionReportV1Dto(
    val startDate: String = "",
    val endDate: String = "",
    val timezone: String = "",
    val summary: CashSessionReportSummaryV1Dto = CashSessionReportSummaryV1Dto(),
    val byCashierTerminal: List<CashSessionGroupSummaryV1Dto> = emptyList(),
    val sessions: List<CashSessionDto> = emptyList(),
)

@Serializable
data class StockValuationItemV1Dto(
    val productId: String = "",
    val sku: String = "",
    val productName: String = "",
    val categoryId: String = "",
    val categoryName: String = "",
    val baseUnitSymbol: String = "",
    @Serializable(with = FlexibleDecimalSerializer::class) val quantity: BigDecimal = BigDecimal.ZERO,
    val avgCost: Long = 0L,
    val valuation: Long = 0L,
)

@Serializable
data class StockValuationReportV1Dto(
    val outletId: String = "",
    val outletName: String = "",
    val totalSkuCount: Long = 0L,
    @Serializable(with = FlexibleDecimalSerializer::class) val totalQuantity: BigDecimal = BigDecimal.ZERO,
    val totalValuation: Long = 0L,
    val items: List<StockValuationItemV1Dto> = emptyList(),
    val zeroStockCount: Long? = null,
)

@Serializable
data class AgingBucketsV1Dto(
    val current: Long = 0L,
    val days1To30: Long = 0L,
    val days31To60: Long = 0L,
    val days61To90: Long = 0L,
    val over90: Long = 0L,
    val totalOutstanding: Long = 0L,
    val documentCount: Long = 0L,
)

@Serializable
data class AgingPartyV1Dto(
    val partyId: String = "",
    val partyCode: String = "",
    val partyName: String = "",
    val current: Long = 0L,
    val days1To30: Long = 0L,
    val days31To60: Long = 0L,
    val days61To90: Long = 0L,
    val over90: Long = 0L,
    val totalOutstanding: Long = 0L,
    val documentCount: Long = 0L,
    val earliestDueDate: String? = null,
    val maxDaysOverdue: Int? = null,
)

@Serializable
data class AgingReportV1Dto(
    val asOfDate: String = "",
    val timezone: String = "",
    val totals: AgingBucketsV1Dto = AgingBucketsV1Dto(),
    val parties: List<AgingPartyV1Dto> = emptyList(),
)
