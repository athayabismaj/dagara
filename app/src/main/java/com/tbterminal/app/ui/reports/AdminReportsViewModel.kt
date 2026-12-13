package com.tbterminal.app.ui.reports

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.tbterminal.app.data.model.CashTransaction
import com.tbterminal.app.data.model.CsvDelimiterOption
import com.tbterminal.app.data.model.ExportCsvType
import com.tbterminal.app.data.remote.DailySalesSummaryDto
import com.tbterminal.app.data.remote.DashboardMetricsDto
import com.tbterminal.app.data.remote.SalesReportResponseDto
import com.tbterminal.app.data.repository.CashReconciliationRepository
import com.tbterminal.app.data.repository.CustomerRepository
import com.tbterminal.app.data.repository.InventoryRepository
import com.tbterminal.app.data.repository.RepositoryResult
import com.tbterminal.app.data.repository.v1.AgingReport
import com.tbterminal.app.data.repository.v1.CashSessionReport
import com.tbterminal.app.data.repository.v1.CashSessionReportFilter
import com.tbterminal.app.data.repository.v1.CsvExportFilter
import com.tbterminal.app.data.repository.v1.DashboardReport
import com.tbterminal.app.data.repository.v1.ExportRepository
import com.tbterminal.app.data.repository.v1.ReportFilterOption
import com.tbterminal.app.data.repository.v1.ReportsRepository
import com.tbterminal.app.data.repository.v1.SalesReport
import com.tbterminal.app.data.repository.v1.SalesReportFilter
import com.tbterminal.app.data.repository.v1.StockValuationReport
import com.tbterminal.app.ui.dashboard.admin.toLegacyMetricsDto
import com.tbterminal.app.ui.dashboard.admin.toLegacySalesReportDto
import java.io.OutputStream
import java.math.BigDecimal
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AdminReportsUiState(
    val isV1Enabled: Boolean = false,
    val isLoading: Boolean = false,
    val v1Dashboard: DashboardReport? = null,
    val v1SalesReport: SalesReport? = null,
    val dashboardMetrics: DashboardMetricsDto? = null,
    val dailySales: List<DailySalesSummaryDto> = emptyList(),
    val error: String? = null,
    val startDate: String = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE),
    val endDate: String = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE),
    val transactions: List<CashTransaction> = emptyList(),
    val isTransactionsLoading: Boolean = false,
    val transactionsError: String? = null,
    val transactionPage: Int = 1,
    val transactionLimit: Int = 10,
    val transactionTotal: Long = 0,
    val transactionTotalPages: Int = 1,
    val transactionCurrentStart: Int = 0,
    val transactionCurrentEnd: Int = 0,
    val salesReport: SalesReportResponseDto? = null,
    val isLoadingSalesReport: Boolean = false,
    val salesReportError: String? = null,
    val cashSessionsReport: CashSessionReport? = null,
    val isLoadingCashSessions: Boolean = false,
    val cashSessionsError: String? = null,
    val stockValuationReport: StockValuationReport? = null,
    val isLoadingStockValuation: Boolean = false,
    val stockValuationError: String? = null,
    val receivablesAging: AgingReport? = null,
    val payablesAging: AgingReport? = null,
    val isLoadingAging: Boolean = false,
    val agingError: String? = null,
    val salesOutletId: String? = null,
    val salesCashierId: String? = null,
    val salesCustomerId: String? = null,
    val salesProductId: String? = null,
    val salesCategoryId: String? = null,
    val salesPaymentMethod: String? = null,
    val sessionOutletId: String? = null,
    val sessionCashierId: String? = null,
    val sessionTerminalId: String? = null,
    val sessionStatus: String? = null,
    val valuationOutletId: String? = null,
    val valuationSearch: String = "",
    val valuationIncludeZero: Boolean = false,
    val agingAsOfDate: String = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE),
    val outletOptions: List<ReportFilterOption> = emptyList(),
    val cashierOptions: List<ReportFilterOption> = emptyList(),
    val terminalOptions: List<ReportFilterOption> = emptyList(),
    val categoryOptions: List<ReportFilterOption> = emptyList(),
    val customerOptions: List<ReportFilterOption> = emptyList(),
    val productOptions: List<ReportFilterOption> = emptyList(),
    val isExporting: Boolean = false,
    val exportMessage: String? = null,
    val cachedDataTimestampMillis: Long? = null,
)

class AdminReportsViewModel(
    private val reportsRepository: ReportsRepository,
    private val cashReconciliationRepository: CashReconciliationRepository,
    private val inventoryRepository: InventoryRepository? = null,
    private val customerRepository: CustomerRepository? = null,
    private val exportRepository: ExportRepository? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AdminReportsUiState(isV1Enabled = true))
    val uiState: StateFlow<AdminReportsUiState> = _uiState.asStateFlow()

    init {
        loadFilterOptions()
        loadReports()
    }

    private fun loadFilterOptions() {
        viewModelScope.launch {
            val outletsJob = async { reportsRepository.listOutlets() }
            val cashiersJob = async { reportsRepository.listCashiers() }
            val terminalsJob = async { reportsRepository.listTerminals() }
            val categoriesJob = async { inventoryRepository?.getCategoryPage(page = 1, limit = 100) }
            val productsJob = async { inventoryRepository?.getProductsPage(page = 1, limit = 100) }
            val customersJob = async { customerRepository?.getCustomers(page = 1, limit = 100) }

            val outlets = (outletsJob.await() as? RepositoryResult.Success)?.data.orEmpty()
            val cashiers = (cashiersJob.await() as? RepositoryResult.Success)?.data.orEmpty()
            val terminals = (terminalsJob.await() as? RepositoryResult.Success)?.data.orEmpty()
            val categories = (categoriesJob.await() as? RepositoryResult.Success)?.data?.data.orEmpty()
                .map { ReportFilterOption(id = it.id, label = it.name) }
            val products = (productsJob.await() as? RepositoryResult.Success)?.data?.data.orEmpty()
                .map { ReportFilterOption(id = it.id, label = it.name, subtitle = it.sku) }
            val customers = (customersJob.await() as? RepositoryResult.Success)?.data?.data.orEmpty()
                .map { ReportFilterOption(id = it.id, label = it.name, subtitle = it.code?.takeIf(String::isNotBlank) ?: it.phone?.takeIf(String::isNotBlank)) }

            _uiState.update { state ->
                state.copy(
                    outletOptions = outlets,
                    cashierOptions = cashiers,
                    terminalOptions = terminals,
                    categoryOptions = categories,
                    productOptions = products,
                    customerOptions = customers,
                    valuationOutletId = state.valuationOutletId ?: outlets.firstOrNull()?.id,
                )
            }
        }
    }

    fun loadReports() {
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            when (val res = reportsRepository.getDashboardReport(outletId = _uiState.value.salesOutletId)) {
                is RepositoryResult.Success -> {
                    val dashboard = res.data
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            v1Dashboard = dashboard,
                            dashboardMetrics = dashboard.toLegacyMetricsDto(),
                        )
                    }
                }
                is RepositoryResult.Error -> _uiState.update {
                    it.copy(isLoading = false, error = res.message)
                }
                is RepositoryResult.Exception -> _uiState.update {
                    it.copy(
                        isLoading = false,
                        error = res.throwable.message ?: "Terjadi kesalahan saat memuat laporan",
                    )
                }
            }
        }
        loadTransactions(page = _uiState.value.transactionPage)
        loadSalesReport()
    }

    fun loadSalesReport() {
        val state = _uiState.value
        _uiState.update { it.copy(isLoadingSalesReport = true, salesReportError = null) }
        viewModelScope.launch {
            when (
                val res = reportsRepository.getSalesReport(
                    SalesReportFilter(
                        startDate = state.startDate,
                        endDate = state.endDate,
                        outletId = state.salesOutletId,
                        cashierId = state.salesCashierId,
                        customerId = state.salesCustomerId,
                        productId = state.salesProductId,
                        categoryId = state.salesCategoryId,
                        paymentMethod = state.salesPaymentMethod,
                        topProductsLimit = 10,
                    )
                )
            ) {
                is RepositoryResult.Success -> {
                    val report = res.data
                    val dailyDto = report.daily.map { day ->
                        DailySalesSummaryDto(
                            date = day.date,
                            transactionCount = day.metrics.transactionCount,
                            totalRevenue = BigDecimal.valueOf(day.metrics.netSales),
                            totalDp = BigDecimal.ZERO,
                        )
                    }
                    val dashboard = _uiState.value.v1Dashboard
                    _uiState.update { current ->
                        current.copy(
                            v1SalesReport = report,
                            dailySales = dailyDto,
                            salesReport = report.toLegacySalesReportDto(
                                receivableOutstanding = dashboard?.receivables?.outstandingAmount ?: 0L,
                                receivableCount = dashboard?.receivables?.outstandingCount ?: 0L,
                            ),
                            isLoadingSalesReport = false,
                            salesReportError = null,
                        )
                    }
                }
                is RepositoryResult.Error -> _uiState.update {
                    it.copy(isLoadingSalesReport = false, salesReportError = res.message)
                }
                is RepositoryResult.Exception -> _uiState.update {
                    it.copy(
                        isLoadingSalesReport = false,
                        salesReportError = res.throwable.message ?: "Laporan penjualan agregat gagal dimuat",
                    )
                }
            }
        }
    }

    fun loadCashSessionsReport() {
        val state = _uiState.value
        _uiState.update { it.copy(isLoadingCashSessions = true, cashSessionsError = null) }
        viewModelScope.launch {
            when (
                val res = reportsRepository.getCashSessionsReport(
                    CashSessionReportFilter(
                        startDate = state.startDate,
                        endDate = state.endDate,
                        outletId = state.sessionOutletId,
                        cashierId = state.sessionCashierId,
                        terminalId = state.sessionTerminalId,
                        status = state.sessionStatus,
                    )
                )
            ) {
                is RepositoryResult.Success -> _uiState.update {
                    it.copy(
                        cashSessionsReport = res.data,
                        isLoadingCashSessions = false,
                        cashSessionsError = null,
                    )
                }
                is RepositoryResult.Error -> _uiState.update {
                    it.copy(isLoadingCashSessions = false, cashSessionsError = res.message)
                }
                is RepositoryResult.Exception -> _uiState.update {
                    it.copy(
                        isLoadingCashSessions = false,
                        cashSessionsError = res.throwable.message ?: "Laporan sesi kas gagal dimuat",
                    )
                }
            }
        }
    }

    fun loadStockValuationReport() {
        val state = _uiState.value
        _uiState.update { it.copy(isLoadingStockValuation = true, stockValuationError = null) }
        viewModelScope.launch {
            when (
                val res = reportsRepository.getStockValuationReport(
                    outletId = state.valuationOutletId,
                    categoryId = null,
                    search = state.valuationSearch.takeIf(String::isNotBlank),
                    includeZero = state.valuationIncludeZero,
                )
            ) {
                is RepositoryResult.Success -> _uiState.update {
                    it.copy(
                        stockValuationReport = res.data,
                        isLoadingStockValuation = false,
                        stockValuationError = null,
                    )
                }
                is RepositoryResult.Error -> _uiState.update {
                    it.copy(isLoadingStockValuation = false, stockValuationError = res.message)
                }
                is RepositoryResult.Exception -> _uiState.update {
                    it.copy(
                        isLoadingStockValuation = false,
                        stockValuationError = res.throwable.message ?: "Laporan valuasi stok gagal dimuat",
                    )
                }
            }
        }
    }

    fun loadAgingReports() {
        val asOf = _uiState.value.agingAsOfDate
        _uiState.update { it.copy(isLoadingAging = true, agingError = null) }
        viewModelScope.launch {
            val recJob = async { reportsRepository.getReceivablesAgingReport(asOfDate = asOf) }
            val payJob = async { reportsRepository.getPayablesAgingReport(asOfDate = asOf) }
            val recRes = recJob.await()
            val payRes = payJob.await()
            val firstError = listOf(recRes, payRes)
                .filterIsInstance<RepositoryResult.Error>()
                .firstOrNull()
                ?.message
                ?: listOf(recRes, payRes)
                    .filterIsInstance<RepositoryResult.Exception>()
                    .firstOrNull()
                    ?.let { "Laporan aging gagal dimuat" }

            _uiState.update { current ->
                current.copy(
                    receivablesAging = (recRes as? RepositoryResult.Success)?.data ?: current.receivablesAging,
                    payablesAging = (payRes as? RepositoryResult.Success)?.data ?: current.payablesAging,
                    isLoadingAging = false,
                    agingError = firstError,
                )
            }
        }
    }

    fun applySalesFilter(
        outletId: String?,
        cashierId: String?,
        customerId: String?,
        productId: String?,
        categoryId: String?,
        paymentMethod: String?,
    ) {
        _uiState.update {
            it.copy(
                salesOutletId = outletId,
                salesCashierId = cashierId,
                salesCustomerId = customerId,
                salesProductId = productId,
                salesCategoryId = categoryId,
                salesPaymentMethod = paymentMethod,
                transactionPage = 1,
            )
        }
        loadReports()
    }

    fun applyCashSessionFilter(
        outletId: String?,
        cashierId: String?,
        terminalId: String?,
        status: String?,
    ) {
        _uiState.update {
            it.copy(
                sessionOutletId = outletId,
                sessionCashierId = cashierId,
                sessionTerminalId = terminalId,
                sessionStatus = status,
            )
        }
        loadCashSessionsReport()
    }

    fun selectValuationOutlet(outletId: String?) {
        _uiState.update { it.copy(valuationOutletId = outletId) }
        loadStockValuationReport()
    }

    fun setValuationSearch(query: String) {
        _uiState.update { it.copy(valuationSearch = query) }
        loadStockValuationReport()
    }

    fun setValuationIncludeZero(includeZero: Boolean) {
        _uiState.update { it.copy(valuationIncludeZero = includeZero) }
        loadStockValuationReport()
    }

    fun loadTransactions(page: Int = 1) {
        val state = _uiState.value
        _uiState.update { it.copy(isTransactionsLoading = true, transactionsError = null) }
        viewModelScope.launch {
            when (
                val result = cashReconciliationRepository.getTransactions(
                    page = page,
                    limit = state.transactionLimit,
                    sessionId = null,
                    startDate = state.startDate,
                    endDate = state.endDate,
                    cashierId = state.salesCashierId,
                    customerId = state.salesCustomerId,
                    paymentMethod = state.salesPaymentMethod,
                )
            ) {
                is RepositoryResult.Success -> {
                    val data = result.data.data
                    val currentStart = if (data.isEmpty()) 0 else (result.data.page - 1) * result.data.limit + 1
                    val currentEnd = if (data.isEmpty()) 0 else currentStart + data.size - 1
                    _uiState.update {
                        it.copy(
                            transactions = data,
                            isTransactionsLoading = false,
                            transactionPage = result.data.page,
                            transactionLimit = result.data.limit,
                            transactionTotal = result.data.total,
                            transactionTotalPages = result.data.totalPages.coerceAtLeast(1),
                            transactionCurrentStart = currentStart,
                            transactionCurrentEnd = currentEnd,
                        )
                    }
                }
                is RepositoryResult.Error -> _uiState.update {
                    it.copy(isTransactionsLoading = false, transactionsError = result.message)
                }
                is RepositoryResult.Exception -> _uiState.update {
                    it.copy(isTransactionsLoading = false, transactionsError = "Koneksi ke server gagal")
                }
            }
        }
    }

    fun nextTransactionPage() {
        val state = _uiState.value
        if (state.transactionPage < state.transactionTotalPages) {
            loadTransactions(page = state.transactionPage + 1)
        }
    }

    fun previousTransactionPage() {
        val state = _uiState.value
        if (state.transactionPage > 1) {
            loadTransactions(page = state.transactionPage - 1)
        }
    }

    fun setDateRange(start: LocalDate, end: LocalDate) {
        val (s, e) = if (end.isBefore(start)) end to start else start to end
        _uiState.update {
            it.copy(
                startDate = s.format(DateTimeFormatter.ISO_LOCAL_DATE),
                endDate = e.format(DateTimeFormatter.ISO_LOCAL_DATE),
                transactionPage = 1,
            )
        }
        loadReports()
        if (_uiState.value.cashSessionsReport != null) {
            loadCashSessionsReport()
        }
    }

    fun exportCsv(type: ExportCsvType, output: OutputStream) {
        val repo = exportRepository
        if (repo == null) {
            runCatching { output.close() }
            _uiState.update { it.copy(exportMessage = "Layanan ekspor tidak tersedia") }
            return
        }
        val state = _uiState.value
        if (state.isExporting) {
            runCatching { output.close() }
            return
        }
        _uiState.update { it.copy(isExporting = true, exportMessage = null) }
        viewModelScope.launch {
            val res = repo.exportCsv(
                type = type,
                filter = CsvExportFilter(
                    startDate = state.startDate,
                    endDate = state.endDate,
                    outletId = state.salesOutletId,
                    cashierId = state.salesCashierId,
                    customerId = state.salesCustomerId,
                    productId = state.salesProductId,
                    categoryId = state.salesCategoryId,
                    paymentMethod = state.salesPaymentMethod,
                ),
                delimiter = CsvDelimiterOption.SEMICOLON,
                output = output,
            )
            when (res) {
                is RepositoryResult.Success -> _uiState.update {
                    it.copy(isExporting = false, exportMessage = "Ekspor ${type.label} berhasil disimpan")
                }
                is RepositoryResult.Error -> _uiState.update {
                    it.copy(isExporting = false, exportMessage = res.message)
                }
                is RepositoryResult.Exception -> _uiState.update {
                    it.copy(isExporting = false, exportMessage = res.throwable.message ?: "Ekspor gagal")
                }
            }
        }
    }

    fun notifyExportOpenFailed() {
        _uiState.update { it.copy(exportMessage = "Lokasi penyimpanan berkas tidak bisa dibuka") }
    }

    fun clearErrors() {
        _uiState.update { it.copy(error = null, exportMessage = null) }
    }

    companion object {
        fun factory(
            reportsRepository: ReportsRepository,
            cashReconciliationRepository: CashReconciliationRepository,
            inventoryRepository: InventoryRepository? = null,
            customerRepository: CustomerRepository? = null,
            exportRepository: ExportRepository? = null,
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return AdminReportsViewModel(
                        reportsRepository = reportsRepository,
                        cashReconciliationRepository = cashReconciliationRepository,
                        inventoryRepository = inventoryRepository,
                        customerRepository = customerRepository,
                        exportRepository = exportRepository,
                    ) as T
                }
            }
    }
}
