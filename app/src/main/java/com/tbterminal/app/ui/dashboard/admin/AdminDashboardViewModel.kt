package com.tbterminal.app.ui.dashboard.admin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.tbterminal.app.data.local.database.LocalAppSettingsDataSource
import com.tbterminal.app.data.model.CashSession
import com.tbterminal.app.data.model.CashTransaction
import com.tbterminal.app.data.remote.CashierSalesSummaryDto
import com.tbterminal.app.data.remote.DailySalesSummaryDto
import com.tbterminal.app.data.remote.DashboardMetricsDto
import com.tbterminal.app.data.remote.PaymentMethodSummaryDto
import com.tbterminal.app.data.remote.SalesReceivableSummaryDto
import com.tbterminal.app.data.remote.SalesReportRangeDto
import com.tbterminal.app.data.remote.SalesReportResponseDto
import com.tbterminal.app.data.remote.SalesReportTotalsDto
import com.tbterminal.app.data.remote.TopProductSalesDto
import com.tbterminal.app.data.repository.CashReconciliationRepository
import com.tbterminal.app.data.repository.RepositoryResult
import com.tbterminal.app.data.repository.v1.DashboardReport
import com.tbterminal.app.data.repository.v1.OnboardingRepository
import com.tbterminal.app.data.repository.v1.OnboardingStatus
import com.tbterminal.app.data.repository.v1.OwnerSyncReviewRepository
import com.tbterminal.app.data.repository.v1.ReportsRepository
import com.tbterminal.app.data.repository.v1.SalesPeriodMetrics
import com.tbterminal.app.data.repository.v1.SalesReport
import com.tbterminal.app.data.repository.v1.SalesReportFilter
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AdminDashboardUiState(
    val isLoading: Boolean = true,
    val v1Dashboard: DashboardReport? = null,
    val v1SalesReport: SalesReport? = null,
    val metrics: DashboardMetricsDto? = null,
    val financialTotals: SalesReportTotalsDto? = null,
    val fullSalesReport: SalesReportResponseDto? = null,
    val dailySalesTrend: List<DailySalesSummaryDto> = emptyList(),
    val recentTransactions: List<CashTransaction> = emptyList(),
    val activeCashierSession: CashSession? = null,
    val pendingSyncReviewCount: Int = 0,
    val onboardingStatus: OnboardingStatus? = null,
    val shouldAutoLaunchOnboarding: Boolean = false,
    val selectedPeriodDays: Int = 1, // 1 = Hari Ini, 7 = 7 Hari, 30 = Bulan Ini, 0 = Kustom
    val customStartDateMillis: Long? = null,
    val customEndDateMillis: Long? = null,
    val previousPeriodNetRevenue: Double? = null,
    val financialError: String? = null,
    val error: String? = null,
)

class AdminDashboardViewModel(
    private val reportsRepository: ReportsRepository,
    private val cashReconciliationRepository: CashReconciliationRepository? = null,
    private val includeFinancialSummary: Boolean = false,
    private val ownerSyncReviewRepository: OwnerSyncReviewRepository? = null,
    private val onboardingRepository: OnboardingRepository? = null,
    private val localAppSettingsDataSource: LocalAppSettingsDataSource? = null,
    private val tenantIdProvider: () -> String? = { null },
) : ViewModel() {

    private val _uiState = MutableStateFlow(AdminDashboardUiState())
    val uiState: StateFlow<AdminDashboardUiState> = _uiState.asStateFlow()
    private var onboardingCheckedAutoLaunch = false

    init {
        if (ownerSyncReviewRepository != null) {
            viewModelScope.launch {
                ownerSyncReviewRepository.pendingCountFlow
                    .filterNotNull()
                    .collect { count ->
                        _uiState.update { it.copy(pendingSyncReviewCount = count) }
                    }
            }
        }
        loadMetrics()
    }

    fun refreshOnboardingStatus(checkAutoLaunch: Boolean = false) {
        val repo = onboardingRepository ?: return
        viewModelScope.launch {
            runCatching {
                val res = repo.getStatus()
                if (res is RepositoryResult.Success) {
                    val status = res.data
                    var triggerFullScreen = false
                    if (checkAutoLaunch && !onboardingCheckedAutoLaunch && !status.ready) {
                        onboardingCheckedAutoLaunch = true
                        val tenantId = tenantIdProvider()?.trim().orEmpty()
                        val alreadySeen = if (tenantId.isNotEmpty() && localAppSettingsDataSource != null) {
                            localAppSettingsDataSource.hasSeenOnboardingFullScreen(tenantId)
                        } else {
                            true
                        }
                        if (!alreadySeen) {
                            localAppSettingsDataSource?.markOnboardingFullScreenSeen(tenantId)
                            triggerFullScreen = true
                        }
                    } else if (checkAutoLaunch) {
                        onboardingCheckedAutoLaunch = true
                    }
                    _uiState.update {
                        it.copy(
                            onboardingStatus = status,
                            shouldAutoLaunchOnboarding = it.shouldAutoLaunchOnboarding || triggerFullScreen,
                        )
                    }
                }
            }
        }
    }

    fun consumeAutoLaunchOnboarding() {
        _uiState.update { it.copy(shouldAutoLaunchOnboarding = false) }
    }

    fun refreshPendingSyncReviewCount() {
        val repo = ownerSyncReviewRepository ?: return
        viewModelScope.launch {
            runCatching {
                when (val revRes = repo.getPendingCount()) {
                    is RepositoryResult.Success -> _uiState.update {
                        it.copy(pendingSyncReviewCount = revRes.data)
                    }
                    else -> {}
                }
            }
        }
    }

    fun setPeriod(days: Int) {
        if (_uiState.value.selectedPeriodDays == days && _uiState.value.customStartDateMillis == null) return
        _uiState.update {
            it.copy(
                selectedPeriodDays = days,
                customStartDateMillis = null,
                customEndDateMillis = null,
            )
        }
        loadMetrics(periodDays = days)
    }

    fun setCustomRange(startDateMillis: Long, endDateMillis: Long) {
        val normalizedStart = minOf(startDateMillis, endDateMillis)
        val normalizedEnd = maxOf(startDateMillis, endDateMillis)
        _uiState.update {
            it.copy(
                selectedPeriodDays = 0,
                customStartDateMillis = normalizedStart,
                customEndDateMillis = normalizedEnd,
            )
        }
        loadMetrics(
            periodDays = 0,
            customStartMillis = normalizedStart,
            customEndMillis = normalizedEnd,
        )
    }

    fun loadMetrics(
        periodDays: Int = _uiState.value.selectedPeriodDays,
        customStartMillis: Long? = _uiState.value.customStartDateMillis,
        customEndMillis: Long? = _uiState.value.customEndDateMillis,
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            if (onboardingRepository != null) {
                refreshOnboardingStatus(checkAutoLaunch = !onboardingCheckedAutoLaunch)
            }
            if (ownerSyncReviewRepository != null) {
                runCatching {
                    when (val revRes = ownerSyncReviewRepository.getPendingCount()) {
                        is RepositoryResult.Success -> _uiState.update {
                            it.copy(pendingSyncReviewCount = revRes.data)
                        }
                        else -> {}
                    }
                }
            }

            val dashboardResult = reportsRepository.getDashboardReport()
            if (dashboardResult !is RepositoryResult.Success) {
                val message = when (dashboardResult) {
                    is RepositoryResult.Error -> dashboardResult.message
                    is RepositoryResult.Exception -> dashboardResult.throwable.message
                        ?: "Gagal terhubung ke server."
                    is RepositoryResult.Success -> null
                }
                _uiState.update {
                    it.copy(isLoading = false, error = message ?: "Terjadi kesalahan yang tidak diketahui")
                }
                return@launch
            }

            val dashboard = dashboardResult.data
            val today = runCatching { LocalDate.parse(dashboard.businessDate.take(10)) }
                .getOrElse { LocalDate.now() }

            val (startLocal, endLocal) = if (periodDays == 0 && customStartMillis != null && customEndMillis != null) {
                val s = Instant.ofEpochMilli(customStartMillis).atZone(ZoneOffset.UTC).toLocalDate()
                val e = Instant.ofEpochMilli(customEndMillis).atZone(ZoneOffset.UTC).toLocalDate()
                s to e
            } else if (periodDays == 1) {
                today to today
            } else if (periodDays == 7) {
                today.minusDays(6) to today
            } else {
                today.withDayOfMonth(1) to today
            }

            var v1Report: SalesReport? = null
            var financialError: String? = null
            var previousPeriodNetRevenue: Double? = null

            if (includeFinancialSummary) {
                // Untuk Hari Ini, ambil seri 7 hari sekaligus untuk chart & perbandingan kemarin,
                // sementara metrik utama Hari Ini memakai dashboard.today langsung (identik dengan /reports/sales hari ini).
                val reportStart = if (periodDays == 1) today.minusDays(6) else startLocal
                when (
                    val reportRes = reportsRepository.getSalesReport(
                        SalesReportFilter(
                            startDate = reportStart.toString(),
                            endDate = endLocal.toString(),
                            topProductsLimit = 10,
                        )
                    )
                ) {
                    is RepositoryResult.Success -> {
                        v1Report = reportRes.data
                        previousPeriodNetRevenue = if (periodDays == 1) {
                            reportRes.data.daily
                                .firstOrNull { it.date == today.minusDays(1).toString() }
                                ?.metrics
                                ?.netSales
                                ?.toDouble()
                        } else {
                            val spanDays = ChronoUnit.DAYS.between(startLocal, endLocal).coerceAtLeast(0L) + 1L
                            val prevEnd = startLocal.minusDays(1)
                            val prevStart = prevEnd.minusDays(spanDays - 1L)
                            when (
                                val prevRes = reportsRepository.getSalesReport(
                                    SalesReportFilter(
                                        startDate = prevStart.toString(),
                                        endDate = prevEnd.toString(),
                                        topProductsLimit = 1,
                                    )
                                )
                            ) {
                                is RepositoryResult.Success -> prevRes.data.summary.netSales.toDouble()
                                else -> null
                            }
                        }
                    }
                    is RepositoryResult.Error -> financialError = reportRes.message
                    is RepositoryResult.Exception -> financialError = reportRes.throwable.message
                }
            }

            var recentTrx: List<CashTransaction> = emptyList()
            var activeSession: CashSession? = null
            if (cashReconciliationRepository != null) {
                runCatching {
                    when (val sessionRes = cashReconciliationRepository.getActiveSession()) {
                        is RepositoryResult.Success -> activeSession = sessionRes.data
                        else -> {}
                    }
                }
                runCatching {
                    when (val trxRes = cashReconciliationRepository.getTransactions(page = 1, limit = 5, sessionId = null)) {
                        is RepositoryResult.Success -> recentTrx = trxRes.data.data
                        else -> {}
                    }
                }
            }

            val periodMetrics: SalesPeriodMetrics = when (periodDays) {
                1 -> dashboard.today
                30 -> dashboard.thisMonth
                else -> v1Report?.summary ?: dashboard.today
            }
            val legacyMetricsDto = dashboard.toLegacyMetricsDto()
            val legacySalesDto = if (includeFinancialSummary) {
                v1Report?.toLegacySalesReportDto(
                    summaryOverride = if (periodDays == 1 || periodDays == 30) periodMetrics else null,
                    receivableOutstanding = dashboard.receivables.outstandingAmount,
                    receivableCount = dashboard.receivables.outstandingCount,
                ) ?: periodMetrics.toLegacySalesReportDto(
                    startDate = startLocal.toString(),
                    endDate = endLocal.toString(),
                    receivableOutstanding = dashboard.receivables.outstandingAmount,
                    receivableCount = dashboard.receivables.outstandingCount,
                )
            } else {
                null
            }
            val trendList = v1Report?.daily.orEmpty().map { day ->
                DailySalesSummaryDto(
                    date = day.date,
                    transactionCount = day.metrics.transactionCount,
                    totalRevenue = BigDecimal.valueOf(day.metrics.netSales),
                    totalDp = BigDecimal.ZERO,
                )
            }

            _uiState.update { current ->
                current.copy(
                    isLoading = false,
                    v1Dashboard = dashboard,
                    v1SalesReport = v1Report,
                    metrics = legacyMetricsDto,
                    fullSalesReport = legacySalesDto,
                    financialTotals = legacySalesDto?.totals,
                    dailySalesTrend = trendList,
                    recentTransactions = recentTrx,
                    activeCashierSession = activeSession,
                    pendingSyncReviewCount = if (ownerSyncReviewRepository == null) {
                        dashboard.pendingSyncReviewCount.toInt().coerceAtLeast(0)
                    } else {
                        current.pendingSyncReviewCount
                    },
                    previousPeriodNetRevenue = previousPeriodNetRevenue,
                    financialError = financialError,
                )
            }
        }
    }

    fun refresh() = loadMetrics()

    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }

    companion object {
        fun factory(
            reportsRepository: ReportsRepository,
            cashReconciliationRepository: CashReconciliationRepository? = null,
            includeFinancialSummary: Boolean = false,
            ownerSyncReviewRepository: OwnerSyncReviewRepository? = null,
            onboardingRepository: OnboardingRepository? = null,
            localAppSettingsDataSource: LocalAppSettingsDataSource? = null,
            tenantIdProvider: () -> String? = { null },
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return AdminDashboardViewModel(
                        reportsRepository = reportsRepository,
                        cashReconciliationRepository = cashReconciliationRepository,
                        includeFinancialSummary = includeFinancialSummary,
                        ownerSyncReviewRepository = ownerSyncReviewRepository,
                        onboardingRepository = onboardingRepository,
                        localAppSettingsDataSource = localAppSettingsDataSource,
                        tenantIdProvider = tenantIdProvider,
                    ) as T
                }
            }
    }
}

internal fun DashboardReport.toLegacyMetricsDto(): DashboardMetricsDto = DashboardMetricsDto(
    totalRevenueToday = BigDecimal.valueOf(today.netSales),
    totalRevenueThisMonth = BigDecimal.valueOf(thisMonth.netSales),
    totalActiveReceivables = BigDecimal.valueOf(receivables.outstandingAmount),
    activeReceivableCount = receivables.outstandingCount,
    lowStockCount = lowStockProductCount,
    lowStockItems = emptyList(),
)

internal fun SalesPeriodMetrics.toLegacySalesReportDto(
    startDate: String,
    endDate: String,
    receivableOutstanding: Long = 0L,
    receivableCount: Long = 0L,
): SalesReportResponseDto = SalesReportResponseDto(
    range = SalesReportRangeDto(startDate = startDate, endDate = endDate),
    totals = SalesReportTotalsDto(
        transactionCount = transactionCount,
        grossRevenue = BigDecimal.valueOf(grossSales),
        discountAmount = BigDecimal.valueOf(discounts),
        paidAmount = BigDecimal.valueOf(totalBilled),
        outstandingAmount = BigDecimal.valueOf(receivableOutstanding),
        grossProfit = BigDecimal.valueOf(grossProfit),
        refundAmount = BigDecimal.valueOf(refunds),
        netRevenue = BigDecimal.valueOf(netSales),
    ),
    receivables = SalesReceivableSummaryDto(
        createdReceivableAmount = BigDecimal.valueOf(receivableOutstanding),
        paidAmount = BigDecimal.ZERO,
        remainingAmount = BigDecimal.valueOf(receivableOutstanding),
        receivableCount = receivableCount,
    ),
)

internal fun SalesReport.toLegacySalesReportDto(
    summaryOverride: SalesPeriodMetrics? = null,
    receivableOutstanding: Long = 0L,
    receivableCount: Long = 0L,
): SalesReportResponseDto {
    val active = summaryOverride ?: summary
    return SalesReportResponseDto(
        range = SalesReportRangeDto(startDate = startDate, endDate = endDate),
        totals = SalesReportTotalsDto(
            transactionCount = active.transactionCount,
            grossRevenue = BigDecimal.valueOf(active.grossSales),
            discountAmount = BigDecimal.valueOf(active.discounts),
            paidAmount = BigDecimal.valueOf(active.totalBilled),
            outstandingAmount = BigDecimal.valueOf(receivableOutstanding),
            grossProfit = BigDecimal.valueOf(active.grossProfit),
            refundAmount = BigDecimal.valueOf(active.refunds),
            netRevenue = BigDecimal.valueOf(active.netSales),
        ),
        paymentMethods = byPaymentMethod.map {
            PaymentMethodSummaryDto(
                method = it.method,
                paymentCount = it.transactionCount,
                amount = BigDecimal.valueOf(it.amount),
            )
        },
        topProducts = topProducts.map {
            TopProductSalesDto(
                productId = it.productId,
                productName = it.productName,
                qtySold = it.quantitySold,
                revenue = BigDecimal.valueOf(it.sales),
                grossProfit = BigDecimal.valueOf(it.grossProfit),
            )
        },
        cashiers = byCashier.map {
            CashierSalesSummaryDto(
                userId = it.cashierUserId,
                cashierName = it.cashierName,
                transactionCount = it.transactionCount,
                revenue = BigDecimal.valueOf(it.netSales),
                grossProfit = BigDecimal.valueOf(it.grossProfit),
            )
        },
        receivables = SalesReceivableSummaryDto(
            createdReceivableAmount = BigDecimal.valueOf(receivableOutstanding),
            paidAmount = BigDecimal.ZERO,
            remainingAmount = BigDecimal.valueOf(receivableOutstanding),
            receivableCount = receivableCount,
        ),
    )
}
