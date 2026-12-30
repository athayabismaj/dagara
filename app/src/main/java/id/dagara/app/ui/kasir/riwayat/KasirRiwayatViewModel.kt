package id.dagara.app.ui.kasir.riwayat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.cash.CashierShift
import id.dagara.app.data.local.database.OfflineHistoryFilter
import id.dagara.app.data.local.database.OfflineHistorySortOrder
import id.dagara.app.data.local.database.decorateOfflineHistoryLabelForRange
import id.dagara.app.data.model.CashTransaction
import id.dagara.app.data.remote.ServerUnavailabilityClassifier
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.transactions.PhoneSale
import id.dagara.app.data.transactions.PhoneSaleState
import id.dagara.app.data.transactions.PhoneSalesReader
import id.dagara.app.data.transactions.ServerSales
import id.dagara.app.data.transactions.ServerSalesPager
import id.dagara.app.data.transactions.ServerSalesResult
import id.dagara.app.data.transactions.UncertainReversal
import id.dagara.app.data.transactions.mergeSales
import id.dagara.app.ui.keuangan.shared.KeuanganPeriodPreset
import id.dagara.app.ui.keuangan.shared.resolvePeriodRange
import id.dagara.app.ui.transaksi.SalesHistoryFilterDraft
import id.dagara.app.ui.transaksi.SalesHistorySort
import id.dagara.app.ui.transaksi.components.FilterPreviewState
import id.dagara.app.ui.transaksi.riwayat.RiwayatPenjualanUiState
import java.time.LocalDate
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Yang dipakai Riwayat penjualan kasir dari lapisan data. */
internal class KasirRiwayatSources(
    val repository: CashReconciliationRepository,
    val phone: PhoneSalesReader?,
    val readShift: suspend () -> CashierShift,
    val isOffline: suspend () -> Boolean,
    val uncertainReversals: suspend () -> List<UncertainReversal>,
    /** Tanggal hari ini di zona waktu usaha. */
    val today: () -> LocalDate,
    val clockMillis: () -> Long = System::currentTimeMillis,
)

/** Riwayat penjualan kasir: daftar server ditambah nota yang masih di HP, satu baris per nota. */
internal class KasirRiwayatViewModel(private val sources: KasirRiwayatSources, startWithThisShift: Boolean = false) : ViewModel() {
    private val _uiState = MutableStateFlow(
        KasirRiwayatUiState(
            sources.today().let { today ->
                RiwayatPenjualanUiState(
                    today = today,
                    customStart = today,
                    customEnd = today,
                    // Shift bisa dibuka kemarin, jadi seluruh shiftnya ditampilkan.
                    period = if (startWithThisShift) KeuanganPeriodPreset.SEMUA else KeuanganPeriodPreset.HARI_INI,
                    filter = SalesHistoryFilterDraft(isThisShiftOnly = startWithThisShift),
                )
            },
        ),
    )
    val uiState: StateFlow<KasirRiwayatUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null
    private var loadGeneration = 0L
    private var searchJob: Job? = null
    private var previewJob: Job? = null

    private var pager: ServerSalesPager? = null
    private var server: ServerSales? = null
    private var unsent: List<PhoneSale> = emptyList()
    private val justSent = mutableMapOf<Long, PhoneSale>()
    private var shift: CashierShift = CashierShift.Unknown

    init {
        observeUnsent()
        reload()
    }

    private fun observeUnsent() {
        val phone = sources.phone ?: return
        viewModelScope.launch {
            phone.observeUnsent().collect { sales ->
                val gone = unsent.map { it.localId } - sales.map { it.localId }.toSet()
                // Tetap tampil sampai daftar server yang baru memuatnya.
                val sent = gone.mapNotNull { phone.find(it) }.filter { it.state == PhoneSaleState.JUST_SENT }
                unsent = sales
                sent.forEach { justSent[it.localId] = it }
                publish()
                if (sent.isNotEmpty()) reload(isQuiet = true)
            }
        }
    }

    fun onResume() {
        reload(isQuiet = true)
    }

    fun refresh() = reload(isQuiet = true, isPulled = true)

    fun updateSearchQuery(query: String) {
        val isChanged = query.trim() != _uiState.value.list.query.trim()
        updateList { copy(query = query) }
        if (!isChanged) return
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(SEARCH_DELAY)
            reload()
        }
    }

    fun applyPeriod(period: KeuanganPeriodPreset, start: LocalDate, end: LocalDate) {
        updateList { copy(period = period, customStart = start, customEnd = end) }
        reload()
    }

    fun seeAllDates() {
        updateList { copy(period = KeuanganPeriodPreset.SEMUA) }
        reload()
    }

    fun applyFilter(filter: SalesHistoryFilterDraft) {
        cancelFilterPreview()
        updateList { copy(filter = filter) }
        reload()
    }

    fun removeFilterChip(key: String) = applyFilter(_uiState.value.list.filter.removeChip(key))

    fun resetFilters() {
        updateList { copy(query = "") }
        applyFilter(SalesHistoryFilterDraft())
    }

    fun dismissError() = updateList { copy(error = null) }

    fun loadNextPage() {
        val list = _uiState.value.list
        val pager = pager ?: return
        if (loadJob?.isActive == true || !list.hasMore || list.isOfflineData) return
        val gen = loadGeneration
        updateList { copy(isLoadingMore = true, loadMoreError = null) }
        loadJob = viewModelScope.launch {
            val result = pager.next()
            if (gen != loadGeneration) return@launch
            when (result) {
                is ServerSalesResult.Loaded -> show(result.sales)
                is ServerSalesResult.Failed -> updateList { copy(isLoadingMore = false, loadMoreError = messageOf(result.failure)) }
                ServerSalesResult.KeepsChanging -> updateList { copy(isLoadingMore = false, loadMoreError = KEEPS_CHANGING) }
            }
        }
    }

    fun previewFilterCount(draft: SalesHistoryFilterDraft) {
        previewJob?.cancel()
        previewJob = viewModelScope.launch {
            updateList { copy(previewState = FilterPreviewState.Loading) }
            delay(SEARCH_DELAY)
            val list = _uiState.value.list.copy(filter = draft)
            val count = when {
                sources.isOffline() -> null
                draft.isThisShiftOnly && shiftServerId(readShift()) == null -> 0L
                else -> (fetch(list, page = 1, limit = 1, includeSummary = false) as? RepositoryResult.Success)?.data?.total
            }
            val onPhone = matching(unsent, list).size
            updateList { copy(previewState = if (count == null) FilterPreviewState.Unavailable else FilterPreviewState.Count(count + onPhone)) }
        }
    }

    fun cancelFilterPreview() {
        previewJob?.cancel()
        updateList { copy(previewState = FilterPreviewState.Idle) }
    }

    /** [isQuiet]: daftar yang sudah tampil tetap di layar, sebanyak yang sudah dimuat. */
    private fun reload(isQuiet: Boolean = false, isPulled: Boolean = false) {
        loadJob?.cancel()
        val gen = ++loadGeneration
        val settled = justSent.keys.toSet()
        val current = pager.takeIf { isQuiet }
        if (!isQuiet) {
            pager = null
            server = null
        }
        val isListKept = isQuiet && server != null
        updateList {
            copy(today = sources.today(), isLoading = !isListKept, isRefreshing = isPulled, isLoadingMore = false, error = null, loadMoreError = null)
        }
        loadJob = viewModelScope.launch {
            val reversals = sources.uncertainReversals()
            if (gen != loadGeneration) return@launch
            _uiState.update { it.copy(uncertainReversals = reversals) }
            val list = _uiState.value.list
            if (list.filter.isThisShiftOnly) {
                readShift()
                if (gen != loadGeneration) return@launch
            }
            val offline = sources.isOffline()
            if (gen != loadGeneration) return@launch
            if (offline) return@launch showPhoneOnly(list)
            if (list.filter.isThisShiftOnly && shiftServerId(shift) == null) return@launch showWithoutServer()
            val pager = current ?: ServerSalesPager { page, limit -> fetch(list, page, limit, includeSummary = true) }
            val result = if (current == null) pager.first() else pager.refresh()
            if (gen != loadGeneration) return@launch
            when (result) {
                is ServerSalesResult.Loaded -> {
                    this@KasirRiwayatViewModel.pager = pager
                    settled.forEach(justSent::remove)
                    show(result.sales)
                }
                is ServerSalesResult.Failed ->
                    if (ServerUnavailabilityClassifier.isServerUnavailable(result.failure) && sources.phone != null) showPhoneOnly(list)
                    else showError(messageOf(result.failure))
                ServerSalesResult.KeepsChanging -> showError(KEEPS_CHANGING)
            }
        }
    }

    private suspend fun readShift(): CashierShift = sources.readShift().also { shift = it }

    private fun shiftServerId(shift: CashierShift): String? = (shift as? CashierShift.Open)?.serverId

    private suspend fun fetch(list: RiwayatPenjualanUiState, page: Int, limit: Int, includeSummary: Boolean) = list.dateRange().let { (start, end) ->
        sources.repository.getTransactions(
            page = page,
            limit = limit,
            sessionId = if (list.filter.isThisShiftOnly) shiftServerId(shift) else null,
            search = list.query.trim().takeIf(String::isNotEmpty),
            paymentMethod = list.filter.paymentMethod.apiValue,
            status = list.filter.status.apiValue,
            startDate = start?.toString(),
            endDate = end?.toString(),
            flags = null,
            sort = list.filter.sort.apiValue,
            includeSummary = includeSummary,
        )
    }

    private suspend fun show(loaded: ServerSales) {
        server = loaded
        updateList {
            copy(
                summary = loaded.summary, dailyTotals = loaded.dailyTotals, totalCount = loaded.total, hasMore = loaded.hasMore,
                isLoading = false, isRefreshing = false, isLoadingMore = false, isOfflineData = false, offlineDataLabel = null, error = null, loadMoreError = null,
            )
        }
        publish()
        sources.phone?.copyStatuses(loaded.sales, sources.clockMillis())
    }

    /** Shiftnya belum dikenal server, jadi tidak ada yang bisa diminta. */
    private fun showWithoutServer() {
        pager = null
        server = ServerSales(emptyList(), total = 0, summary = null, dailyTotals = emptyMap())
        updateList { cleared(totalCount = null).copy(isOfflineData = false, offlineDataLabel = null) }
        publish()
    }

    private suspend fun showPhoneOnly(list: RiwayatPenjualanUiState) {
        val phone = sources.phone ?: return showError("Butuh internet untuk memuat riwayat.")
        // Dibaca sebelum daftarnya, supaya nota yang baru terkirim tidak tampil dua kali.
        unsent = phone.observeUnsent().first()
        val stored = phone.load(list.offlineFilter())
        val unsentIds = unsent.mapTo(HashSet()) { it.sale.id }
        val sales = stored.page.data.filter { it.id !in unsentIds && (!list.filter.isThisShiftOnly || isOfThisShift(it)) }
        pager = null
        server = ServerSales(sales, sales.size.toLong(), summary = null, dailyTotals = emptyMap())
        val label = decorateOfflineHistoryLabelForRange(
            baseLabel = stored.offlineDataLabel,
            selectedPreset = if (list.dateRange().first == null) ALL else list.period.label,
            startDate = list.dateRange().first?.toString(),
        )
        updateList { cleared(totalCount = null).copy(isOfflineData = true, offlineDataLabel = label) }
        publish()
    }

    private fun RiwayatPenjualanUiState.cleared(totalCount: Long?) = copy(
        summary = null, dailyTotals = emptyMap(), totalCount = totalCount, hasMore = false,
        isLoading = false, isRefreshing = false, isLoadingMore = false, error = null, loadMoreError = null,
    )

    private fun showError(message: String) {
        updateList { copy(isLoading = false, isRefreshing = false, error = message) }
        publish()
    }

    /** Menggabungkan daftar server dengan nota di HP untuk saringan yang sedang dipakai. */
    private fun publish() {
        val list = _uiState.value.list
        val loaded = server
        val sort = list.filter.sort
        val phone = matching(justSent.values + unsent, list).filter { mine -> loaded?.sales.orEmpty().none(mine::isSameAs) }
        val ordered = sort.sort(phone.map { it.sale }).map { sale -> phone.first { it.sale === sale } }
        val rows = mergeSales(loaded?.sales.orEmpty(), ordered, sort::isBefore)
        val waiting = phone.filter { it.state != PhoneSaleState.JUST_SENT }
        _uiState.update {
            it.copy(
                list = it.list.copy(items = rows, totalCount = if (it.list.isOfflineData) rows.size.toLong() else it.list.totalCount),
                phoneRows = waiting.associate { mine -> mine.sale.id to mine.state },
                unsentCount = waiting.size,
                unsentTotal = waiting.sumOf { mine -> mine.sale.total },
                shiftNote = shiftNote(list),
            )
        }
    }

    private fun matching(sales: List<PhoneSale>, list: RiwayatPenjualanUiState): List<PhoneSale> {
        val phone = sources.phone ?: return emptyList()
        val filter = list.offlineFilter()
        return sales.filter { phone.matches(it, filter) && (!list.filter.isThisShiftOnly || isOfThisShift(it)) }
    }

    private fun isOfThisShift(mine: PhoneSale): Boolean = (shift as? CashierShift.Open)?.let { open ->
        (mine.shiftLocalId != null && mine.shiftLocalId == open.localId) || (mine.shiftServerId != null && mine.shiftServerId == open.serverId)
    } == true

    private fun isOfThisShift(stored: CashTransaction): Boolean = (shift as? CashierShift.Open)?.let { open ->
        stored.sessionId == open.serverId || stored.sessionId == "local-session:${open.localId}"
    } == true

    private fun shiftNote(list: RiwayatPenjualanUiState): String? {
        if (!list.filter.isThisShiftOnly) return null
        return when (val shift = shift) {
            CashierShift.None -> "Belum ada shift yang terbuka."
            CashierShift.Unknown -> "Shift yang terbuka belum bisa diketahui. Coba lagi."
            is CashierShift.Open -> "Shift ini belum terkirim, jadi yang tampil hanya transaksi di HP ini.".takeIf { shift.serverId == null }
        }
    }

    private fun updateList(change: RiwayatPenjualanUiState.() -> RiwayatPenjualanUiState) = _uiState.update { it.copy(list = it.list.change()) }

    private fun messageOf(failure: RepositoryResult<*>): String =
        (failure as? RepositoryResult.Error)?.message?.takeIf(String::isNotBlank) ?: "Periksa internet, lalu coba lagi."

    private companion object {
        const val SEARCH_DELAY = 300L
        const val ALL = "Semua"
        const val KEEPS_CHANGING = "Daftarnya terus berubah. Coba lagi."
    }
}

/** Kata cari mencakup semua tanggal, supaya nota lama ketemu tanpa mengganti periode. */
private fun RiwayatPenjualanUiState.dateRange(): Pair<LocalDate?, LocalDate?> =
    if (query.isNotBlank()) null to null else resolvePeriodRange(period, customStart, customEnd, today)

private fun RiwayatPenjualanUiState.offlineFilter(): OfflineHistoryFilter {
    val (start, end) = dateRange()
    return OfflineHistoryFilter(
        query = query.trim(),
        statusFilter = filter.status.label,
        paymentMethodFilter = filter.paymentMethod.label,
        startDate = start?.toString(),
        endDate = end?.toString(),
        selectedPreset = if (start == null) "Semua" else period.label,
        sortOrder = when (filter.sort) {
            SalesHistorySort.TERBARU -> OfflineHistorySortOrder.NEWEST
            SalesHistorySort.NOMINAL_TERBESAR -> OfflineHistorySortOrder.HIGHEST_AMOUNT
            SalesHistorySort.NO_STRUK -> OfflineHistorySortOrder.RECEIPT_ASC
        },
        limit = Int.MAX_VALUE,
    )
}
