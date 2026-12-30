package id.dagara.app.ui.keuangan

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.getAllSessions
import id.dagara.app.data.repository.v1.ReportsRepository
import java.math.BigDecimal
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * ViewModel halaman hub Keuangan.
 *
 * Perbaikan bug angka dari ANALISA-KEUANGAN.md:
 * - Kas di laci: menjumlahkan `expectedCash` (`systemCash`) dari SEMUA shift berstatus OPEN
 *   lewat `GET sales/cash-sessions?status=OPEN&limit=100` (tanpa filter tanggal agar shift lintas hari tetap ikut).
 *   Bila semua shift tutup, mengambil `closedAt` terbaru dari halaman pertama CLOSED.
 * - Piutang & Hutang: langsung dari `GET reports/dashboard` (bukan jumlah 50 nota pertama).
 */
class KeuanganViewModel(
    private val reportsRepository: ReportsRepository,
    private val cashReconciliationRepository: CashReconciliationRepository,
    private val capabilities: KeuanganCapabilities = KeuanganCapabilities(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        KeuanganUiState(loading = true, capabilities = capabilities)
    )
    val uiState: StateFlow<KeuanganUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null
    private var loadGeneration = 0L

    init {
        load()
    }

    fun refresh() = load()

    fun dismissError() {
        _uiState.update { it.copy(error = null) }
    }

    fun load() {
        loadJob?.cancel()
        val gen = ++loadGeneration
        loadJob = viewModelScope.launch {
            _uiState.update { it.copy(loading = true, error = null) }
            try {
                coroutineScope {
                    val dashboardDeferred = if (capabilities.canViewReports || capabilities.canViewReceivables || capabilities.canViewPayables) {
                        async { reportsRepository.getDashboardReport() }
                    } else null

                    val openSessionsDeferred = if (capabilities.canViewCashSessions) {
                        async { cashReconciliationRepository.getAllSessions(status = "OPEN") }
                    } else null

                    val dashboardRes = dashboardDeferred?.await()
                    val openSessionsRes = openSessionsDeferred?.await()
                    if (gen != loadGeneration) return@coroutineScope

                    var openShiftCount = 0
                    var openCashTotal = 0L
                    var hasAnyClosedShift = false
                    var lastClosedDeposit: Long? = null
                    var hasLoadedCash = !capabilities.canViewCashSessions

                    val errors = mutableListOf<String>()

                    if (openSessionsRes != null) {
                        when (openSessionsRes) {
                            is RepositoryResult.Success -> {
                                hasLoadedCash = true
                                val openSessions = openSessionsRes.data.rows
                                    .filter { it.status.equals("OPEN", ignoreCase = true) }
                                openShiftCount = openSessions.size
                                openCashTotal = openSessions.fold(BigDecimal.ZERO) { acc, session ->
                                    acc.add(session.systemCash ?: session.openingCash)
                                }.toLong()

                                if (openShiftCount == 0) {
                                    val closedRes = cashReconciliationRepository.getSessions(
                                        page = 1,
                                        limit = 100,
                                        status = "CLOSED",
                                    )
                                    if (gen != loadGeneration) return@coroutineScope
                                    when (closedRes) {
                                        is RepositoryResult.Success -> {
                                            val latestClosed = closedRes.data.data
                                                .filter { it.status.equals("CLOSED", ignoreCase = true) }
                                                .maxByOrNull { parseEpochMillis(it.closedAt ?: it.openedAt) }
                                            if (latestClosed != null) {
                                                hasAnyClosedShift = true
                                                lastClosedDeposit = (
                                                    latestClosed.closingCash
                                                        ?: latestClosed.systemCash
                                                        ?: latestClosed.openingCash
                                                    ).toLong()
                                            }
                                        }
                                        is RepositoryResult.Error -> errors.add(closedRes.message)
                                        is RepositoryResult.Exception -> errors.add("Gagal memuat setoran terakhir.")
                                    }
                                }
                            }
                            is RepositoryResult.Error -> errors.add(openSessionsRes.message)
                            is RepositoryResult.Exception -> errors.add("Gagal memuat data shift kasir.")
                        }
                    }

                    var hasLoadedDashboard = dashboardDeferred == null
                    var receivablesOutstanding = _uiState.value.receivablesOutstanding
                    var receivablesOverdueCount = _uiState.value.receivablesOverdueCount
                    var payablesOutstanding = _uiState.value.payablesOutstanding
                    var payablesOverdueCount = _uiState.value.payablesOverdueCount

                    if (dashboardRes != null) {
                        when (dashboardRes) {
                            is RepositoryResult.Success -> {
                                hasLoadedDashboard = true
                                val report = dashboardRes.data
                                receivablesOutstanding = report.receivables.outstandingAmount
                                receivablesOverdueCount = report.receivables.overdueCount
                                payablesOutstanding = report.payables.outstandingAmount
                                payablesOverdueCount = report.payables.overdueCount
                            }
                            is RepositoryResult.Error -> errors.add(dashboardRes.message)
                            is RepositoryResult.Exception -> errors.add("Gagal memuat ringkasan piutang dan hutang.")
                        }
                    }

                    if (gen != loadGeneration) return@coroutineScope
                    _uiState.update { current ->
                        current.copy(
                            openShiftCount = if (hasLoadedCash) openShiftCount else current.openShiftCount,
                            openCashTotal = if (hasLoadedCash) openCashTotal else current.openCashTotal,
                            hasAnyClosedShift = if (hasLoadedCash) hasAnyClosedShift else current.hasAnyClosedShift,
                            lastClosedDeposit = if (hasLoadedCash) lastClosedDeposit else current.lastClosedDeposit,
                            receivablesOutstanding = receivablesOutstanding,
                            receivablesOverdueCount = receivablesOverdueCount,
                            payablesOutstanding = payablesOutstanding,
                            payablesOverdueCount = payablesOverdueCount,
                            hasLoadedCash = current.hasLoadedCash || hasLoadedCash,
                            hasLoadedDashboard = current.hasLoadedDashboard || hasLoadedDashboard,
                            loading = false,
                            error = errors.firstOrNull(),
                        )
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            }
        }
    }

    private fun parseEpochMillis(iso: String): Long =
        runCatching { Instant.parse(iso).toEpochMilli() }
            .getOrElse {
                runCatching { java.time.OffsetDateTime.parse(iso).toInstant().toEpochMilli() }
                    .getOrDefault(0L)
            }

    companion object {
        fun factory(
            reportsRepository: ReportsRepository,
            cashReconciliationRepository: CashReconciliationRepository,
            capabilities: KeuanganCapabilities,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                KeuanganViewModel(
                    reportsRepository = reportsRepository,
                    cashReconciliationRepository = cashReconciliationRepository,
                    capabilities = capabilities,
                ) as T
        }
    }
}
