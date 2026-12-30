package id.dagara.app.ui.transaksi

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.model.CashTransaction
import id.dagara.app.data.model.HistoryListSummary
import id.dagara.app.data.model.PurchaseSummary
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.PurchasingRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.sync.OfflineStatusRepository
import id.dagara.app.ui.common.viewModelFactory
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
internal data class TransaksiUiState(
    val userName: String = "Pemilik",
    val role: String = "OWNER",
    val storeName: String = "",
    val isPrinterConfigured: Boolean = false,
    val selectedTab: TransaksiTab = TransaksiTab.PENJUALAN,
    val canViewPurchases: Boolean = true,
    val hideAmounts: Boolean = false,
    val isOffline: Boolean = false,
    val today: LocalDate = LocalDate.now(ZoneId.of("Asia/Jakarta")),
    val salesSummary: HistoryListSummary? = null,
    val salesCountFallback: Long? = null,
    val recentSales: List<CashTransaction> = emptyList(),
    val salesLoaded: Boolean = false,
    val salesLoading: Boolean = true,
    val salesError: String? = null,
    val purchasesSummary: HistoryListSummary? = null,
    val recentPurchases: List<PurchaseSummary> = emptyList(),
    val purchasesLoaded: Boolean = false,
    val purchasesLoading: Boolean = false,
    val purchasesError: String? = null,
)

internal class TransaksiViewModel(
    private val cashReconciliationRepository: CashReconciliationRepository,
    private val purchasingRepository: PurchasingRepository,
    private val canViewPurchases: Boolean,
    private val offlineStatusRepository: OfflineStatusRepository? = null,
    private val todayProvider: () -> LocalDate = { LocalDate.now(ZoneId.of("Asia/Jakarta")) },
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        TransaksiUiState(
            canViewPurchases = canViewPurchases,
            today = todayProvider(),
            isOffline = offlineStatusRepository?.isKnownOfflineOrUnreachable() == true,
        )
    )
    val uiState: StateFlow<TransaksiUiState> = _uiState.asStateFlow()

    private var salesJob: Job? = null
    private var purchasesJob: Job? = null
    private var salesGen = 0L
    private var purchasesGen = 0L
    private var salesLoadedSuccessfully = false
    private var purchasesLoadedSuccessfully = false

    init {
        observeOffline()
        loadSales()
    }

    private fun observeOffline() {
        val repo = offlineStatusRepository ?: return
        viewModelScope.launch {
            repo.status.collect { status ->
                val offline = !status.isOnline
                _uiState.update { it.copy(isOffline = offline) }
            }
        }
    }

    fun selectTab(tab: TransaksiTab) {
        if (tab == TransaksiTab.PEMBELIAN && !canViewPurchases) return
        _uiState.update { it.copy(selectedTab = tab) }
        when (tab) {
            TransaksiTab.PENJUALAN -> {
                if (!salesLoadedSuccessfully && salesJob?.isActive != true) {
                    loadSales()
                }
            }
            TransaksiTab.PEMBELIAN -> {
                if (canViewPurchases && !purchasesLoadedSuccessfully && purchasesJob?.isActive != true) {
                    loadPurchases()
                }
            }
        }
    }

    fun toggleHideAmounts() {
        _uiState.update { it.copy(hideAmounts = !it.hideAmounts) }
    }

    fun dismissError() {
        _uiState.update {
            when (it.selectedTab) {
                TransaksiTab.PENJUALAN -> it.copy(salesError = null)
                TransaksiTab.PEMBELIAN -> it.copy(purchasesError = null)
            }
        }
    }

    fun refresh() {
        when (_uiState.value.selectedTab) {
            TransaksiTab.PENJUALAN -> {
                invalidatePurchases()
                loadSales()
            }
            TransaksiTab.PEMBELIAN -> {
                invalidateSales()
                if (canViewPurchases) loadPurchases()
            }
        }
    }

    fun refreshOnResume() {
        refresh()
    }

    private fun invalidateSales() {
        salesJob?.cancel()
        ++salesGen
        salesLoadedSuccessfully = false
        _uiState.update { it.copy(salesLoading = false) }
    }

    private fun invalidatePurchases() {
        purchasesJob?.cancel()
        ++purchasesGen
        purchasesLoadedSuccessfully = false
        _uiState.update { it.copy(purchasesLoading = false) }
    }

    /** Kembali dari catat atau batal nota: daftar pembelian ikut segar tanpa mengosongkan layar. */
    fun refreshPurchasesOnResume() {
        if (canViewPurchases && purchasesLoadedSuccessfully && purchasesJob?.isActive != true) loadPurchases()
    }

    fun loadAll() {
        loadSales()
        if (canViewPurchases) {
            loadPurchases()
        }
    }

    private fun loadSales() {
        val today = todayProvider()
        val todayIso = today.toString()
        salesJob?.cancel()
        val gen = ++salesGen
        salesLoadedSuccessfully = false
        salesJob = viewModelScope.launch {
            val isOffline = offlineStatusRepository?.isEffectivelyOffline() == true
            if (gen != salesGen) return@launch
            _uiState.update { it.copy(salesLoading = true, salesError = null, today = today, isOffline = isOffline) }
            coroutineScope {
                val summaryDeferred = async {
                    cashReconciliationRepository.getTransactions(
                        page = 1,
                        limit = 1,
                        sessionId = null,
                        startDate = todayIso,
                        endDate = todayIso,
                        sort = SalesHistorySort.TERBARU.apiValue,
                        includeSummary = true,
                    )
                }
                val recentDeferred = async {
                    cashReconciliationRepository.getTransactions(
                        page = 1,
                        limit = RECENT_LIMIT,
                        sessionId = null,
                        sort = SalesHistorySort.TERBARU.apiValue,
                        includeSummary = false,
                    )
                }

                val summaryRes = summaryDeferred.await()
                val recentRes = recentDeferred.await()
                if (gen != salesGen) return@coroutineScope

                val summary = if (summaryRes is RepositoryResult.Success && !isOffline) {
                    summaryRes.data.summary
                } else {
                    null
                }
                val countFallback = if (summaryRes is RepositoryResult.Success) summaryRes.data.total else null
                val recent = if (recentRes is RepositoryResult.Success) recentRes.data.data.take(RECENT_LIMIT) else _uiState.value.recentSales
                val error = extractError(summaryRes, recentRes, "Data penjualan gagal dimuat. Coba lagi.")
                salesLoadedSuccessfully = error == null

                _uiState.update {
                    it.copy(
                        salesSummary = summary,
                        salesCountFallback = countFallback,
                        recentSales = recent,
                        salesLoaded = it.salesLoaded || error == null,
                        salesLoading = false,
                        salesError = error,
                    )
                }
            }
        }
    }

    private fun loadPurchases() {
        if (!canViewPurchases) return
        val today = todayProvider()
        val monthStartIso = today.withDayOfMonth(1).toString()
        val todayIso = today.toString()
        purchasesJob?.cancel()
        val gen = ++purchasesGen
        purchasesLoadedSuccessfully = false
        purchasesJob = viewModelScope.launch {
            val isOffline = offlineStatusRepository?.isEffectivelyOffline() == true
            if (gen != purchasesGen) return@launch
            _uiState.update { it.copy(purchasesLoading = true, purchasesError = null, today = today, isOffline = isOffline) }
            coroutineScope {
                val summaryDeferred = async {
                    purchasingRepository.getPurchases(
                        page = 1,
                        limit = 1,
                        startDate = monthStartIso,
                        endDate = todayIso,
                        sort = PurchaseHistorySort.TERBARU.apiValue,
                        includeSummary = true,
                        includeVoided = true,
                    )
                }
                val recentDeferred = async {
                    purchasingRepository.getPurchases(
                        page = 1,
                        limit = RECENT_LIMIT,
                        sort = PurchaseHistorySort.TERBARU.apiValue,
                        includeSummary = false,
                        includeVoided = true,
                    )
                }

                val summaryRes = summaryDeferred.await()
                val recentRes = recentDeferred.await()
                if (gen != purchasesGen) return@coroutineScope

                val summary = if (summaryRes is RepositoryResult.Success && !isOffline) {
                    summaryRes.data.summary
                } else {
                    null
                }
                val recent = if (recentRes is RepositoryResult.Success) recentRes.data.data.take(RECENT_LIMIT) else _uiState.value.recentPurchases
                val error = extractError(summaryRes, recentRes, "Data pembelian gagal dimuat. Coba lagi.")
                purchasesLoadedSuccessfully = error == null

                _uiState.update {
                    it.copy(
                        purchasesSummary = summary,
                        recentPurchases = recent,
                        purchasesLoaded = it.purchasesLoaded || error == null,
                        purchasesLoading = false,
                        purchasesError = error,
                    )
                }
            }
        }
    }

    private fun extractError(
        summaryRes: RepositoryResult<*>,
        recentRes: RepositoryResult<*>,
        fallback: String,
    ): String? {
        val candidates = listOf(recentRes, summaryRes)
        candidates.filterIsInstance<RepositoryResult.Error>().firstOrNull()?.let { return it.message }
        if (candidates.any { it is RepositoryResult.Exception }) return fallback
        return null
    }

    companion object {
        const val RECENT_LIMIT = 6

        fun factory(
            cashReconciliationRepository: CashReconciliationRepository,
            purchasingRepository: PurchasingRepository,
            canViewPurchases: Boolean,
            offlineStatusRepository: OfflineStatusRepository? = null,
            todayProvider: () -> LocalDate = { LocalDate.now(ZoneId.of("Asia/Jakarta")) },
        ): ViewModelProvider.Factory = viewModelFactory {
            TransaksiViewModel(
                cashReconciliationRepository = cashReconciliationRepository,
                purchasingRepository = purchasingRepository,
                canViewPurchases = canViewPurchases,
                offlineStatusRepository = offlineStatusRepository,
                todayProvider = todayProvider,
            )
        }
    }
}
