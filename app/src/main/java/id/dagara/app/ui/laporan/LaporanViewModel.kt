package id.dagara.app.ui.laporan

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.v1.CashSessionReportFilter
import id.dagara.app.data.repository.v1.ReportsRepository
import id.dagara.app.data.repository.v1.SalesReportFilter
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class LaporanViewModel(
    private val reportsRepository: ReportsRepository,
    private val initialCapabilities: LaporanCapabilities = LaporanCapabilities(),
    private val todayProvider: () -> LocalDate = { LocalDate.now() },
) : ViewModel() {

    private val isoDate = DateTimeFormatter.ISO_LOCAL_DATE

    private val _uiState = MutableStateFlow(
        todayProvider().let { today ->
            LaporanUiState(
                period = LaporanPeriodOption.BULAN_INI,
                customStart = today.withDayOfMonth(1),
                customEnd = today,
                today = today,
                capabilities = initialCapabilities,
            )
        }
    )
    val uiState: StateFlow<LaporanUiState> = _uiState.asStateFlow()

    private var salesRequestToken = 0
    private var shiftRequestToken = 0
    private var stockRequestToken = 0
    private var agingRequestToken = 0

    init {
        loadSales()
    }

    fun selectTab(tab: LaporanTab) {
        _uiState.update { it.copy(activeTab = tab) }
        val state = _uiState.value
        when (tab) {
            LaporanTab.PENJUALAN, LaporanTab.PRODUK -> {
                if (state.salesReport == null && !state.isLoadingSales) loadSales()
            }
            LaporanTab.SHIFT -> {
                if (state.cashSessionReport == null && !state.isLoadingShift) loadShift()
            }
            LaporanTab.STOK -> {
                if (state.stockReport == null && !state.isLoadingStock) loadStock()
            }
            LaporanTab.TAGIHAN -> {
                if (state.receivablesAging == null && state.payablesAging == null && !state.isLoadingAging) {
                    loadAging()
                }
            }
        }
    }

    fun applyPeriod(
        period: LaporanPeriodOption,
        customStart: LocalDate = _uiState.value.customStart,
        customEnd: LocalDate = _uiState.value.customEnd,
    ) {
        val today = todayProvider()
        val resolved = resolveLaporanDateRange(period, customStart, customEnd, today)
        _uiState.update {
            it.copy(
                period = period,
                customStart = if (period == LaporanPeriodOption.PILIH_TANGGAL) resolved.start else it.customStart,
                customEnd = if (period == LaporanPeriodOption.PILIH_TANGGAL) resolved.end else it.customEnd,
                today = today,
                salesReport = null,
                prevSalesReport = null,
                cashSessionReport = null,
                expandDaily = false,
                expandProducts = false,
            )
        }
        loadSales()
        if (_uiState.value.activeTab == LaporanTab.SHIFT) {
            loadShift()
        }
    }

    fun refreshActiveTab() {
        when (_uiState.value.activeTab) {
            LaporanTab.PENJUALAN, LaporanTab.PRODUK -> loadSales()
            LaporanTab.SHIFT -> loadShift()
            LaporanTab.STOK -> loadStock()
            LaporanTab.TAGIHAN -> loadAging()
        }
    }

    fun setTagihanKind(kind: LaporanTagihanKind) {
        _uiState.update { it.copy(tagihanKind = kind) }
    }

    fun setStockQuery(query: String) {
        _uiState.update { it.copy(stockQuery = query) }
    }

    fun toggleShowZeroStock() {
        _uiState.update { it.copy(showZeroStock = !it.showZeroStock) }
    }

    fun toggleExpandDaily() {
        _uiState.update { it.copy(expandDaily = !it.expandDaily) }
    }

    fun toggleExpandProducts() {
        _uiState.update { it.copy(expandProducts = !it.expandProducts) }
    }

    fun toggleExpandStock() {
        _uiState.update { it.copy(expandStock = !it.expandStock) }
    }

    fun loadSales() {
        val snapshot = _uiState.value
        val activeRange = snapshot.activeRange
        val prevRange = resolveLaporanPreviousRange(
            period = snapshot.period,
            customStart = snapshot.customStart,
            customEnd = snapshot.customEnd,
            today = snapshot.today,
        )
        val token = ++salesRequestToken
        _uiState.update { it.copy(isLoadingSales = true, salesError = null) }
        viewModelScope.launch {
            val activeDeferred = async {
                reportsRepository.getSalesReport(
                    SalesReportFilter(
                        startDate = activeRange.start.format(isoDate),
                        endDate = activeRange.end.format(isoDate),
                        topProductsLimit = LAPORAN_TOP_PRODUCTS_LIMIT,
                    )
                )
            }
            val prevDeferred = prevRange?.let { prev ->
                async {
                    reportsRepository.getSalesReport(
                        SalesReportFilter(
                            startDate = prev.start.format(isoDate),
                            endDate = prev.end.format(isoDate),
                            topProductsLimit = 1,
                        )
                    )
                }
            }
            val activeResult = activeDeferred.await()
            val prevResult = prevDeferred?.await()
            if (token != salesRequestToken) return@launch

            when (activeResult) {
                is RepositoryResult.Success -> _uiState.update {
                    it.copy(
                        salesReport = activeResult.data,
                        prevSalesReport = (prevResult as? RepositoryResult.Success)?.data,
                        isLoadingSales = false,
                        salesError = null,
                    )
                }
                is RepositoryResult.Error -> _uiState.update {
                    it.copy(isLoadingSales = false, salesError = activeResult.message)
                }
                is RepositoryResult.Exception -> _uiState.update {
                    it.copy(
                        isLoadingSales = false,
                        salesError = activeResult.throwable.message ?: "Laporan penjualan gagal dimuat.",
                    )
                }
            }
        }
    }

    fun loadShift() {
        val activeRange = _uiState.value.activeRange
        val token = ++shiftRequestToken
        _uiState.update { it.copy(isLoadingShift = true, shiftError = null) }
        viewModelScope.launch {
            val result = reportsRepository.getCashSessionsReport(
                CashSessionReportFilter(
                    startDate = activeRange.start.format(isoDate),
                    endDate = activeRange.end.format(isoDate),
                )
            )
            if (token != shiftRequestToken) return@launch
            when (result) {
                is RepositoryResult.Success -> _uiState.update {
                    it.copy(cashSessionReport = result.data, isLoadingShift = false, shiftError = null)
                }
                is RepositoryResult.Error -> _uiState.update {
                    it.copy(isLoadingShift = false, shiftError = result.message)
                }
                is RepositoryResult.Exception -> _uiState.update {
                    it.copy(
                        isLoadingShift = false,
                        shiftError = result.throwable.message ?: "Laporan shift gagal dimuat.",
                    )
                }
            }
        }
    }

    fun loadStock() {
        val token = ++stockRequestToken
        _uiState.update { it.copy(isLoadingStock = true, stockError = null) }
        viewModelScope.launch {
            val result = reportsRepository.getStockValuationReport(includeZero = true)
            if (token != stockRequestToken) return@launch
            when (result) {
                is RepositoryResult.Success -> _uiState.update {
                    it.copy(stockReport = result.data, isLoadingStock = false, stockError = null)
                }
                is RepositoryResult.Error -> _uiState.update {
                    it.copy(isLoadingStock = false, stockError = result.message)
                }
                is RepositoryResult.Exception -> _uiState.update {
                    it.copy(
                        isLoadingStock = false,
                        stockError = result.throwable.message ?: "Nilai stok gagal dimuat.",
                    )
                }
            }
        }
    }

    fun loadAging() {
        val asOf = _uiState.value.today.format(isoDate)
        val token = ++agingRequestToken
        _uiState.update { it.copy(isLoadingAging = true, agingError = null) }
        viewModelScope.launch {
            val recJob = async { reportsRepository.getReceivablesAgingReport(asOfDate = asOf) }
            val payJob = async { reportsRepository.getPayablesAgingReport(asOfDate = asOf) }
            val recRes = recJob.await()
            val payRes = payJob.await()
            if (token != agingRequestToken) return@launch

            val firstError = listOf(recRes, payRes)
                .filterIsInstance<RepositoryResult.Error>()
                .firstOrNull()?.message
                ?: listOf(recRes, payRes)
                    .filterIsInstance<RepositoryResult.Exception>()
                    .firstOrNull()
                    ?.let { "Laporan umur tagihan gagal dimuat." }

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

    companion object {
        fun factory(
            reportsRepository: ReportsRepository,
            capabilities: LaporanCapabilities = LaporanCapabilities(),
            todayProvider: () -> LocalDate = { LocalDate.now() },
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return LaporanViewModel(
                    reportsRepository = reportsRepository,
                    initialCapabilities = capabilities,
                    todayProvider = todayProvider,
                ) as T
            }
        }
    }
}
