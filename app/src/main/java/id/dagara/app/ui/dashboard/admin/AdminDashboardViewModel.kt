package id.dagara.app.ui.dashboard.admin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.CashTransaction
import id.dagara.app.data.remote.CashierSalesSummaryDto
import id.dagara.app.data.remote.DailySalesSummaryDto
import id.dagara.app.data.remote.DashboardMetricsDto
import id.dagara.app.data.remote.PaymentMethodSummaryDto
import id.dagara.app.data.remote.SalesReceivableSummaryDto
import id.dagara.app.data.remote.SalesReportRangeDto
import id.dagara.app.data.remote.SalesReportResponseDto
import id.dagara.app.data.remote.SalesReportTotalsDto
import id.dagara.app.data.remote.TopProductSalesDto
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.v1.DashboardReport
import id.dagara.app.data.repository.v1.OnboardingRepository
import id.dagara.app.data.repository.v1.OnboardingStatus
import id.dagara.app.data.repository.v1.OwnerSyncReviewRepository
import id.dagara.app.data.repository.v1.ReportsRepository
import id.dagara.app.data.repository.v1.SalesPeriodMetrics
import id.dagara.app.data.repository.v1.SalesReport
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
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
    /** Panggilan pembanding gagal: perbandingan tampil "—", bukan angka yang salah. */
    val previousPeriodUnavailable: Boolean = false,
    val openCashSessionsCashIn: Long? = null,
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
    private val clock: Clock = Clock.systemDefaultZone(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(AdminDashboardUiState())
    val uiState: StateFlow<AdminDashboardUiState> = _uiState.asStateFlow()
    private var onboardingCheckedAutoLaunch = false
    private val periodLoader = DashboardPeriodLoader(reportsRepository)
    private var loadJob: Job? = null
    private var loadGeneration = 0L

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
            ).withoutPeriodFigures()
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
            ).withoutPeriodFigures()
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
        // Pemuatan periode sebelumnya dibatalkan; respons basi diabaikan lewat nomor generasi.
        loadJob?.cancel()
        val generation = ++loadGeneration
        loadJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            if (onboardingRepository != null) {
                refreshOnboardingStatus(checkAutoLaunch = !onboardingCheckedAutoLaunch)
            }
            if (ownerSyncReviewRepository != null) {
                try {
                    when (val revRes = ownerSyncReviewRepository.getPendingCount()) {
                        is RepositoryResult.Success -> _uiState.update {
                            it.copy(pendingSyncReviewCount = revRes.data)
                        }
                        else -> {}
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                }
            }

            val dashboardResult = reportsRepository.getDashboardReport()
            if (!isCurrentLoad(generation)) return@launch
            if (dashboardResult !is RepositoryResult.Success) {
                val message = when (dashboardResult) {
                    is RepositoryResult.Error -> dashboardResult.message
                    is RepositoryResult.Exception -> "Belum berhasil dimuat. Coba lagi."
                        ?: "Belum berhasil dimuat. Coba lagi."
                    is RepositoryResult.Success -> null
                }
                _uiState.update {
                    it.copy(isLoading = false, error = message ?: "Terjadi kesalahan yang tidak diketahui")
                }
                return@launch
            }

            val dashboard = dashboardResult.data
            val today = DashboardPeriodRules.resolveBusinessToday(
                businessDate = dashboard.businessDate,
                timezone = dashboard.timezone,
                clock = clock,
            )
            val kind = DashboardPeriodKind.from(
                periodDays = periodDays,
                hasCustomRange = customStartMillis != null && customEndMillis != null,
            )
            // Tanggal dari date picker berupa tengah malam UTC; dibaca sebagai tanggal kalender, bukan dikonversi zona.
            val plan = DashboardPeriodRules.fetchPlan(
                kind = kind,
                today = today,
                customStart = customStartMillis?.toPickerDate(),
                customEnd = customEndMillis?.toPickerDate(),
            )

            val periodLoad = if (includeFinancialSummary) periodLoader.load(plan, dashboard) else null
            if (!isCurrentLoad(generation)) return@launch

            var recentTrx: List<CashTransaction> = emptyList()
            var activeSession: CashSession? = null
            if (cashReconciliationRepository != null) {
                try {
                    when (val sessionRes = cashReconciliationRepository.getActiveSession()) {
                        is RepositoryResult.Success -> activeSession = sessionRes.data
                        else -> {}
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                }
                try {
                    when (val trxRes = cashReconciliationRepository.getTransactions(page = 1, limit = 5, sessionId = null)) {
                        is RepositoryResult.Success -> recentTrx = trxRes.data.data
                        else -> {}
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                }
            }
            if (!isCurrentLoad(generation)) return@launch

            val legacyMetricsDto = dashboard.toLegacyMetricsDto()
            val summary = periodLoad?.summary
            val report = periodLoad?.report
            val legacySalesDto = when {
                summary == null -> null
                report != null -> report.toLegacySalesReportDto(
                    summaryOverride = summary,
                    receivableOutstanding = dashboard.receivables.outstandingAmount,
                    receivableCount = dashboard.receivables.outstandingCount,
                )
                else -> summary.toLegacySalesReportDto(
                    startDate = plan.ranges.current.start.toString(),
                    endDate = plan.ranges.current.end.toString(),
                    receivableOutstanding = dashboard.receivables.outstandingAmount,
                    receivableCount = dashboard.receivables.outstandingCount,
                )
            }
            val trendList = periodLoad?.trend.orEmpty().map { day ->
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
                    v1SalesReport = report,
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
                    previousPeriodNetRevenue = periodLoad?.previousNetSales,
                    previousPeriodUnavailable = periodLoad?.previousUnavailable ?: false,
                    openCashSessionsCashIn = periodLoad?.openCashSessionsCashIn
                        ?: if (dashboard.openCashSessionCount == 0L) 0L else null,
                    financialError = periodLoad?.errorMessage,
                )
            }
        }
    }

    private fun CoroutineScope.isCurrentLoad(generation: Long): Boolean =
        isActive && generation == loadGeneration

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

/** Angka kartu periode lama dibuang saat periode diganti agar tidak tampil di bawah label periode baru. */
private fun AdminDashboardUiState.withoutPeriodFigures(): AdminDashboardUiState = copy(
    v1SalesReport = null,
    fullSalesReport = null,
    financialTotals = null,
    previousPeriodNetRevenue = null,
    previousPeriodUnavailable = false,
    financialError = null,
)

private fun Long.toPickerDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()
