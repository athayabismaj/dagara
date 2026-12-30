package id.dagara.app.data.repository.v1

import id.dagara.app.data.model.CashSession
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.remote.safeApiCall
import id.dagara.app.data.remote.v1.AgingBucketsV1Dto
import id.dagara.app.data.remote.v1.AgingPartyV1Dto
import id.dagara.app.data.remote.v1.AgingReportV1Dto
import id.dagara.app.data.remote.v1.CashSessionDto
import id.dagara.app.data.remote.v1.CashSessionGroupSummaryV1Dto
import id.dagara.app.data.remote.v1.CashSessionReportSummaryV1Dto
import id.dagara.app.data.remote.v1.CashSessionReportV1Dto
import id.dagara.app.data.remote.v1.DashboardDebtSummaryV1Dto
import id.dagara.app.data.remote.v1.DashboardReportV1Dto
import id.dagara.app.data.remote.v1.MembersV1Api
import id.dagara.app.data.remote.v1.OutletV1Api
import id.dagara.app.data.remote.v1.ReportsV1Api
import id.dagara.app.data.remote.v1.SalesPeriodMetricsV1Dto
import id.dagara.app.data.remote.v1.SalesReportV1Dto
import id.dagara.app.data.remote.v1.StockValuationReportV1Dto
import id.dagara.app.data.remote.v1.TerminalV1Api
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.toRepositoryResult
import java.math.BigDecimal
import java.time.LocalDate
import java.time.temporal.ChronoUnit

interface ReportsRepository {
    suspend fun getDashboardReport(outletId: String? = null): RepositoryResult<DashboardReport>

    suspend fun getSalesReport(filter: SalesReportFilter): RepositoryResult<SalesReport>

    suspend fun getCashSessionsReport(filter: CashSessionReportFilter): RepositoryResult<CashSessionReport>

    suspend fun getStockValuationReport(
        outletId: String? = null,
        categoryId: String? = null,
        search: String? = null,
        includeZero: Boolean = false,
    ): RepositoryResult<StockValuationReport>

    suspend fun getReceivablesAgingReport(
        asOfDate: String? = null,
        customerId: String? = null,
    ): RepositoryResult<AgingReport>

    suspend fun getPayablesAgingReport(
        asOfDate: String? = null,
        supplierId: String? = null,
    ): RepositoryResult<AgingReport>

    suspend fun listOutlets(): RepositoryResult<List<ReportFilterOption>> =
        RepositoryResult.Success(emptyList())

    suspend fun listCashiers(): RepositoryResult<List<ReportFilterOption>> =
        RepositoryResult.Success(emptyList())

    suspend fun listTerminals(): RepositoryResult<List<ReportFilterOption>> =
        RepositoryResult.Success(emptyList())
}

class V1ReportsRepository(
    private val reportsApiProvider: () -> ReportsV1Api,
    private val outletApiProvider: (() -> OutletV1Api)? = null,
    private val membersApiProvider: (() -> MembersV1Api)? = null,
    private val terminalApiProvider: (() -> TerminalV1Api)? = null,
) : ReportsRepository {

    override suspend fun getDashboardReport(outletId: String?): RepositoryResult<DashboardReport> {
        return safeApiCall {
            reportsApiProvider().getDashboardReport(outletId = outletId?.takeIf(String::isNotBlank))
        }.toRepositoryResult { envelope ->
            val dto = envelope.data
                ?: return@toRepositoryResult RepositoryResult.Error(ApiErrorCodes.EMPTY_BODY, "Data dashboard kosong.")
            RepositoryResult.Success(dto.toDomain())
        }
    }

    override suspend fun getSalesReport(filter: SalesReportFilter): RepositoryResult<SalesReport> {
        validateMaxReportRange(filter.startDate, filter.endDate)?.let { return it }
        return safeApiCall {
            reportsApiProvider().getSalesReport(
                startDate = filter.startDate?.takeIf(String::isNotBlank),
                endDate = filter.endDate?.takeIf(String::isNotBlank),
                outletId = filter.outletId?.takeIf(String::isNotBlank),
                cashierId = filter.cashierId?.takeIf(String::isNotBlank),
                customerId = filter.customerId?.takeIf(String::isNotBlank),
                productId = filter.productId?.takeIf(String::isNotBlank),
                categoryId = filter.categoryId?.takeIf(String::isNotBlank),
                paymentMethod = filter.paymentMethod?.trim()?.uppercase()?.takeIf(String::isNotBlank),
                topProductsLimit = filter.topProductsLimit.coerceIn(1, 100),
            )
        }.toRepositoryResult { envelope ->
            val dto = envelope.data
                ?: return@toRepositoryResult RepositoryResult.Error(ApiErrorCodes.EMPTY_BODY, "Laporan penjualan kosong.")
            RepositoryResult.Success(dto.toDomain())
        }
    }

    override suspend fun getCashSessionsReport(filter: CashSessionReportFilter): RepositoryResult<CashSessionReport> {
        validateMaxReportRange(filter.startDate, filter.endDate)?.let { return it }
        return safeApiCall {
            reportsApiProvider().getCashSessionsReport(
                startDate = filter.startDate?.takeIf(String::isNotBlank),
                endDate = filter.endDate?.takeIf(String::isNotBlank),
                outletId = filter.outletId?.takeIf(String::isNotBlank),
                cashierId = filter.cashierId?.takeIf(String::isNotBlank),
                terminalId = filter.terminalId?.takeIf(String::isNotBlank),
                status = filter.status?.trim()?.uppercase()?.takeIf { it == "OPEN" || it == "CLOSED" },
            )
        }.toRepositoryResult { envelope ->
            val dto = envelope.data
                ?: return@toRepositoryResult RepositoryResult.Error(ApiErrorCodes.EMPTY_BODY, "Laporan shift masih kosong.")
            RepositoryResult.Success(dto.toDomain())
        }
    }

    override suspend fun getStockValuationReport(
        outletId: String?,
        categoryId: String?,
        search: String?,
        includeZero: Boolean,
    ): RepositoryResult<StockValuationReport> {
        return safeApiCall {
            reportsApiProvider().getStockValuationReport(
                outletId = outletId?.takeIf(String::isNotBlank),
                categoryId = categoryId?.takeIf(String::isNotBlank),
                search = search?.trim()?.takeIf(String::isNotBlank),
                includeZero = if (includeZero) true else null,
            )
        }.toRepositoryResult { envelope ->
            val dto = envelope.data
                ?: return@toRepositoryResult RepositoryResult.Error(ApiErrorCodes.EMPTY_BODY, "Laporan valuasi stok kosong.")
            RepositoryResult.Success(dto.toDomain())
        }
    }

    override suspend fun getReceivablesAgingReport(
        asOfDate: String?,
        customerId: String?,
    ): RepositoryResult<AgingReport> {
        return safeApiCall {
            reportsApiProvider().getReceivablesAgingReport(
                asOfDate = asOfDate?.takeIf(String::isNotBlank),
                customerId = customerId?.takeIf(String::isNotBlank),
            )
        }.toRepositoryResult { envelope ->
            val dto = envelope.data
                ?: return@toRepositoryResult RepositoryResult.Error(ApiErrorCodes.EMPTY_BODY, "Laporan aging piutang kosong.")
            RepositoryResult.Success(dto.toDomain())
        }
    }

    override suspend fun getPayablesAgingReport(
        asOfDate: String?,
        supplierId: String?,
    ): RepositoryResult<AgingReport> {
        return safeApiCall {
            reportsApiProvider().getPayablesAgingReport(
                asOfDate = asOfDate?.takeIf(String::isNotBlank),
                supplierId = supplierId?.takeIf(String::isNotBlank),
            )
        }.toRepositoryResult { envelope ->
            val dto = envelope.data
                ?: return@toRepositoryResult RepositoryResult.Error(ApiErrorCodes.EMPTY_BODY, "Laporan aging hutang kosong.")
            RepositoryResult.Success(dto.toDomain())
        }
    }

    override suspend fun listOutlets(): RepositoryResult<List<ReportFilterOption>> {
        val provider = outletApiProvider ?: return RepositoryResult.Success(emptyList())
        return safeApiCall { provider().listOutlets() }.toRepositoryResult { envelope ->
            val list = envelope.data.orEmpty()
                .filter { it.isActive }
                .map { ReportFilterOption(id = it.id, label = it.name, subtitle = it.code) }
            RepositoryResult.Success(list)
        }
    }

    override suspend fun listCashiers(): RepositoryResult<List<ReportFilterOption>> {
        val provider = membersApiProvider ?: return RepositoryResult.Success(emptyList())
        val options = mutableListOf<ReportFilterOption>()
        var currentPage = 1
        var totalPages = 1
        while (currentPage <= totalPages && currentPage <= 50) {
            val res = safeApiCall { provider().listMembersTyped(page = currentPage, limit = 100) }.toRepositoryResult { envelope ->
                val items = envelope.data.orEmpty()
                val pages = envelope.paginationMeta()?.totalPages?.coerceAtLeast(1) ?: 1
                RepositoryResult.Success(items to pages)
            }
            when (res) {
                is RepositoryResult.Success -> {
                    val (items, pages) = res.data
                    totalPages = pages
                    options.addAll(
                        items
                            .filter { it.role.equals("KASIR", ignoreCase = true) || it.role.equals("OWNER", ignoreCase = true) }
                            .map { member ->
                                ReportFilterOption(
                                    id = member.userId,
                                    label = member.name,
                                    subtitle = member.username ?: member.email,
                                )
                            }
                    )
                    if (items.isEmpty()) break
                    currentPage++
                }
                is RepositoryResult.Error -> return if (options.isEmpty()) res else RepositoryResult.Success(options.distinctBy { it.id })
                is RepositoryResult.Exception -> return if (options.isEmpty()) res else RepositoryResult.Success(options.distinctBy { it.id })
            }
        }
        return RepositoryResult.Success(options.distinctBy { it.id })
    }

    override suspend fun listTerminals(): RepositoryResult<List<ReportFilterOption>> {
        val provider = terminalApiProvider ?: return RepositoryResult.Success(emptyList())
        return safeApiCall { provider().listTerminals() }.toRepositoryResult { envelope ->
            val list = envelope.data.orEmpty()
                .map { terminal ->
                    ReportFilterOption(
                        id = terminal.id,
                        label = "Terminal ${terminal.terminalCode}" +
                            if (terminal.label.isNotBlank()) " · ${terminal.label}" else "",
                        subtitle = terminal.terminalCode,
                    )
                }
            RepositoryResult.Success(list)
        }
    }

    companion object {
        const val MAX_REPORT_DAYS = 366L

        fun validateMaxReportRange(startDate: String?, endDate: String?): RepositoryResult.Error? {
            if (startDate.isNullOrBlank() || endDate.isNullOrBlank()) return null
            val start = runCatching { LocalDate.parse(startDate.trim().take(10)) }.getOrNull() ?: return null
            val end = runCatching { LocalDate.parse(endDate.trim().take(10)) }.getOrNull() ?: return null
            if (end.isBefore(start)) {
                return RepositoryResult.Error(
                    ApiErrorCodes.VALIDATION_ERROR,
                    "Tanggal akhir tidak boleh sebelum tanggal mulai."
                )
            }
            val spanDays = ChronoUnit.DAYS.between(start, end) + 1L
            if (spanDays > MAX_REPORT_DAYS) {
                return RepositoryResult.Error(
                    ApiErrorCodes.REPORT_DATE_RANGE_EXCEEDED,
                    "Rentang tanggal laporan maksimal $MAX_REPORT_DAYS hari."
                )
            }
            return null
        }
    }
}

private fun SalesPeriodMetricsV1Dto.toDomain() = SalesPeriodMetrics(
    transactionCount = transactionCount,
    grossSales = grossSales,
    discounts = discounts,
    netSales = netSales,
    tax = tax,
    rounding = rounding,
    totalBilled = totalBilled,
    cogs = cogs,
    grossProfit = grossProfit,
    refunds = refunds,
    refundCount = refundCount,
    refundTaxableBase = refundTaxableBase,
    refundCogsReturned = refundCogsReturned,
    netSalesAfterRefunds = netSalesAfterRefunds,
    grossProfitAfterRefunds = grossProfitAfterRefunds,
)

private fun DashboardDebtSummaryV1Dto.toDomain() = DashboardDebtSummary(
    outstandingAmount = outstandingAmount,
    outstandingCount = outstandingCount,
    overdueAmount = overdueAmount,
    overdueCount = overdueCount,
)

private fun DashboardReportV1Dto.toDomain() = DashboardReport(
    businessDate = businessDate,
    timezone = timezone,
    today = today.toDomain(),
    thisMonth = thisMonth.toDomain(),
    receivables = receivables.toDomain(),
    payables = payables.toDomain(),
    lowStockProductCount = lowStockProductCount,
    openCashSessionCount = openCashSessionCount,
    pendingSyncReviewCount = pendingSyncReviewCount,
)

private fun SalesReportV1Dto.toDomain() = SalesReport(
    startDate = startDate,
    endDate = endDate,
    timezone = timezone,
    summary = summary.toDomain(),
    daily = daily.map { row ->
        DailySalesMetrics(
            date = row.date,
            metrics = SalesPeriodMetrics(
                transactionCount = row.transactionCount,
                grossSales = row.grossSales,
                discounts = row.discounts,
                netSales = row.netSales,
                tax = row.tax,
                rounding = row.rounding,
                totalBilled = row.totalBilled,
                cogs = row.cogs,
                grossProfit = row.grossProfit,
                refunds = row.refunds,
                refundCount = row.refundCount,
                refundTaxableBase = row.refundTaxableBase,
                refundCogsReturned = row.refundCogsReturned,
                netSalesAfterRefunds = row.netSalesAfterRefunds,
                grossProfitAfterRefunds = row.grossProfitAfterRefunds,
            ),
        )
    },
    byPaymentMethod = byPaymentMethod.map {
        PaymentMethodReportItem(
            method = it.method,
            transactionCount = it.transactionCount,
            amount = it.amount,
        )
    },
    byCashier = byCashier.map {
        CashierReportItem(
            cashierUserId = it.cashierUserId,
            cashierName = it.cashierName,
            transactionCount = it.transactionCount,
            grossSales = it.grossSales,
            discounts = it.discounts,
            netSales = it.netSales,
            tax = it.tax,
            totalBilled = it.totalBilled,
            cogs = it.cogs,
            grossProfit = it.grossProfit,
        )
    },
    topProducts = topProducts.map {
        TopProductReportItem(
            productId = it.productId,
            sku = it.sku,
            productName = it.productName,
            categoryName = it.categoryName,
            baseUnitSymbol = it.baseUnitSymbol,
            quantitySold = it.quantitySold,
            sales = it.sales,
            cogs = it.cogs,
            grossProfit = it.grossProfit,
        )
    },
    byCategory = byCategory.map {
        CategoryReportItem(
            categoryId = it.categoryId,
            categoryName = it.categoryName,
            quantitySold = it.quantitySold,
            sales = it.sales,
            cogs = it.cogs,
            grossProfit = it.grossProfit,
        )
    },
    totalProductsSold = totalProductsSold,
)

private fun CashSessionReportSummaryV1Dto.toDomain() = CashSessionReportSummary(
    sessionCount = sessionCount,
    openCount = openCount,
    closedCount = closedCount,
    totalOpeningCash = totalOpeningCash,
    totalCashSales = totalCashSales,
    totalCashInReceivable = totalCashInReceivable,
    totalManualCashIn = totalManualCashIn,
    totalExpenses = totalExpenses,
    totalCashOutReversal = totalCashOutReversal,
    totalExpectedCash = totalExpectedCash,
    totalClosingCash = totalClosingCash,
    totalDifference = totalDifference,
)

private fun CashSessionGroupSummaryV1Dto.toDomain() = CashSessionGroupSummary(
    cashierUserId = cashierUserId,
    cashierName = cashierName,
    terminalId = terminalId,
    terminalCode = terminalCode,
    sessionCount = sessionCount,
    totalExpectedCash = totalExpectedCash,
    totalClosingCash = totalClosingCash,
    totalDifference = totalDifference,
)

private fun CashSessionReportV1Dto.toDomain() = CashSessionReport(
    startDate = startDate,
    endDate = endDate,
    timezone = timezone,
    summary = summary.toDomain(),
    byCashierTerminal = byCashierTerminal.map { it.toDomain() },
    sessions = sessions.map { it.toReportCashSession() },
)

internal fun CashSessionDto.toReportCashSession(): CashSession = CashSession(
    id = id,
    userId = cashierUserId,
    userName = cashierName,
    sessionNumber = sessionNumber,
    terminalCode = terminalCode,
    outletName = outletName,
    openingCash = BigDecimal.valueOf(openingCash),
    systemCash = BigDecimal.valueOf(expectedCash),
    closingCash = closingCash?.let(BigDecimal::valueOf),
    difference = difference?.let(BigDecimal::valueOf),
    totalCashSales = BigDecimal.valueOf(totalCashSales),
    totalReceivableCash = BigDecimal.valueOf(totalCashInReceivable),
    totalManualCashIn = BigDecimal.valueOf(totalManualCashIn),
    totalExpenses = BigDecimal.valueOf(totalExpenses),
    totalCashOutReversal = BigDecimal.valueOf(totalCashOutReversal),
    status = status,
    openedAt = openedAt,
    closedAt = closedAt,
    notes = closingNote ?: openingNote,
    closedByUserId = closedByUserId,
    closedByName = closedByName,
    closeMode = closeMode,
    hasPendingReviews = hasPendingReviews,
    isRecovered = recovered,
    isCashCounted = cashCounted ?: true,
)

private fun StockValuationReportV1Dto.toDomain() = StockValuationReport(
    outletId = outletId,
    outletName = outletName,
    totalSkuCount = totalSkuCount,
    totalQuantity = totalQuantity,
    totalValuation = totalValuation,
    items = items.map {
        StockValuationItem(
            productId = it.productId,
            sku = it.sku,
            productName = it.productName,
            categoryId = it.categoryId,
            categoryName = it.categoryName,
            baseUnitSymbol = it.baseUnitSymbol,
            quantity = it.quantity,
            avgCost = it.avgCost,
            valuation = it.valuation,
        )
    },
    zeroStockCount = zeroStockCount,
)

private fun AgingBucketsV1Dto.toDomain() = AgingBuckets(
    current = current,
    days1To30 = days1To30,
    days31To60 = days31To60,
    days61To90 = days61To90,
    over90 = over90,
    totalOutstanding = totalOutstanding,
    documentCount = documentCount,
)

private fun AgingPartyV1Dto.toDomain() = AgingParty(
    partyId = partyId,
    partyCode = partyCode,
    partyName = partyName,
    buckets = AgingBuckets(
        current = current,
        days1To30 = days1To30,
        days31To60 = days31To60,
        days61To90 = days61To90,
        over90 = over90,
        totalOutstanding = totalOutstanding,
        documentCount = documentCount,
    ),
    earliestDueDate = earliestDueDate,
    maxDaysOverdue = maxDaysOverdue,
)

private fun AgingReportV1Dto.toDomain() = AgingReport(
    asOfDate = asOfDate,
    timezone = timezone,
    totals = totals.toDomain(),
    parties = parties.map { it.toDomain() },
)
