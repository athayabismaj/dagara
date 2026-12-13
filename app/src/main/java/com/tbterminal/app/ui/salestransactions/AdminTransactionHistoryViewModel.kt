package com.tbterminal.app.ui.salestransactions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.tbterminal.app.data.local.dao.TransactionDao
import com.tbterminal.app.data.local.database.OfflineHistoryFilter
import com.tbterminal.app.data.local.database.OfflineHistoryListResult
import com.tbterminal.app.data.local.database.OfflineHistorySortOrder
import com.tbterminal.app.data.local.database.OfflineTransactionHistoryLoader
import com.tbterminal.app.data.local.database.decorateOfflineHistoryLabelForRange
import com.tbterminal.app.data.local.model.AppDataMode
import com.tbterminal.app.data.local.model.SyncEntityType
import com.tbterminal.app.data.local.model.SyncStatus
import com.tbterminal.app.data.model.CashTransaction
import com.tbterminal.app.data.remote.ServerUnavailabilityClassifier
import com.tbterminal.app.data.repository.RepositoryResult
import com.tbterminal.app.data.repository.CashReconciliationRepository
import com.tbterminal.app.data.sync.BackendStatus
import com.tbterminal.app.data.sync.v1.OfflineItemSyncResult
import com.tbterminal.app.data.sync.v1.OfflineSyncActions
import com.tbterminal.app.data.sync.OfflineStatusRepository
import com.tbterminal.app.data.sync.runSuspendCatching
import com.tbterminal.app.ui.offline.LocalPendingTransactionUi
import com.tbterminal.app.ui.offline.toLocalPendingTransactionUi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

private val WIB_ZONE = ZoneId.of("Asia/Jakarta")

enum class SalesSortOrder(val label: String) {
    Newest("Waktu Terbaru"),
    HighestAmount("Nominal Terbesar"),
    ReceiptAsc("No. Struk / Nota (A–Z)")
}

data class AdminTransactionHistoryUiState(
    val transactions: List<CashTransaction> = emptyList(),
    val localPendingTransactions: List<LocalPendingTransactionUi> = emptyList(),
    val isLoading: Boolean = true,
    val error: String? = null,
    val query: String = "",
    val statusFilter: String = "Semua", // Semua, Lunas, DP, Hutang
    val paymentMethodFilter: String = "Semua",
    val sortOrder: SalesSortOrder = SalesSortOrder.Newest,
    val selectedDate: String? = LocalDate.now(WIB_ZONE).toString(),
    val startDate: String? = LocalDate.now(WIB_ZONE).toString(),
    val endDate: String? = LocalDate.now(WIB_ZONE).toString(),
    val selectedPreset: String? = "Hari ini",
    val currentStart: Int = 0,
    val currentEnd: Int = 0,
    val total: Long = 0,
    val page: Int = 1,
    val totalPages: Int = 1,
    val hasMorePages: Boolean = false,
    val selectedFlags: List<String> = emptyList(),
    val cashierIdFilter: String? = null,
    val customerIdFilter: String? = null,
    val localSyncMessage: String? = null,
    val isBulkSyncing: Boolean = false,
    val bulkSyncProgressMessage: String? = null,
    val isOfflineData: Boolean = false,
    val offlineDataLabel: String? = null,
)

class AdminTransactionHistoryViewModel(
    private val repository: CashReconciliationRepository,
    private val transactionDao: TransactionDao? = null,
    private val offlineSyncActions: OfflineSyncActions? = null,
    private val offlineHistoryLoader: OfflineTransactionHistoryLoader? = null,
    private val offlineStatusRepository: OfflineStatusRepository? = null,
    private val ownerUserIdProvider: (() -> String?)? = null,
    private val includeActiveSessionMerge: Boolean = true,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AdminTransactionHistoryUiState())
    val uiState: StateFlow<AdminTransactionHistoryUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null
    @Volatile
    private var isNetworkOffline: Boolean = offlineStatusRepository?.isKnownOfflineOrUnreachable() == true

    init {
        observeOfflineStatus()
        observeLocalPendingTransactions()
        loadTransactions()
    }

    private fun observeOfflineStatus() {
        val statusRepo = offlineStatusRepository ?: return
        viewModelScope.launch {
            statusRepo.status.collect { status ->
                isNetworkOffline = !status.isOnline ||
                    status.backendStatus == BackendStatus.UNREACHABLE ||
                    status.appDataMode == AppDataMode.OFFLINE_ONLY
            }
        }
    }

    private suspend fun isKnownOffline(): Boolean {
        return offlineStatusRepository?.isEffectivelyOffline() == true || isNetworkOffline
    }

    private fun observeLocalPendingTransactions() {
        val dao = transactionDao ?: return
        viewModelScope.launch {
            val ownerUserId = ownerUserIdProvider?.invoke()?.trim()?.takeIf(String::isNotBlank)
            val flow = if (ownerUserId != null) {
                dao.observeUnsyncedTransactionsWithErrorForUser(
                    pending = SyncStatus.PENDING,
                    syncing = SyncStatus.SYNCING,
                    failed = SyncStatus.FAILED,
                    conflict = SyncStatus.CONFLICT,
                    entityType = SyncEntityType.TRANSACTION,
                    cashierUserId = ownerUserId,
                    limit = 10,
                )
            } else {
                dao.observeUnsyncedTransactionsWithError(
                    pending = SyncStatus.PENDING,
                    syncing = SyncStatus.SYNCING,
                    failed = SyncStatus.FAILED,
                    conflict = SyncStatus.CONFLICT,
                    entityType = SyncEntityType.TRANSACTION,
                    limit = 10,
                )
            }
            flow.collect { localTransactions ->
                _uiState.update { state ->
                    state.copy(
                        localPendingTransactions = localTransactions.map { it.toLocalPendingTransactionUi() }
                    )
                }
            }
        }
    }

    private fun sortTransactions(list: List<CashTransaction>, order: SalesSortOrder): List<CashTransaction> {
        return when (order) {
            SalesSortOrder.Newest -> list.sortedByDescending { it.createdAt }
            SalesSortOrder.HighestAmount -> list.sortedByDescending { it.total }
            SalesSortOrder.ReceiptAsc -> list.sortedBy { it.receiptNumber().lowercase() }
        }
    }

    fun loadTransactions(page: Int = 1) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }

            val loader = offlineHistoryLoader
            if (isKnownOffline() && loader != null) {
                loadTransactionsFromOfflineCache(loader, page)
                return@launch
            }
            
            val statusParam = when (_uiState.value.statusFilter.lowercase()) {
                "semua" -> null
                "belum lunas" -> "hutang"
                "dibatalkan" -> "voided"
                "dikembalikan", "refund", "refunded" -> "refunded"
                else -> _uiState.value.statusFilter
            }
            val searchParam = _uiState.value.query.takeIf { it.isNotBlank() }

            val isAllPreset = _uiState.value.selectedPreset == "Semua"
            val startOfDay = if (isAllPreset) null else (_uiState.value.startDate ?: _uiState.value.selectedDate)
            val endOfDay = if (isAllPreset) null else (_uiState.value.endDate ?: _uiState.value.selectedDate)
            val paymentParam = when (_uiState.value.paymentMethodFilter.lowercase()) {
                "semua" -> null
                "cash" -> "tunai"
                else -> _uiState.value.paymentMethodFilter
            }
            val selectedFlagsParam = _uiState.value.selectedFlags.takeIf { it.isNotEmpty() }

            when (
                val result = repository.getTransactions(
                    page = page,
                    limit = 50,
                    sessionId = null,
                    search = searchParam,
                    cashierId = _uiState.value.cashierIdFilter,
                    customerId = _uiState.value.customerIdFilter,
                    paymentMethod = paymentParam,
                    status = statusParam,
                    startDate = startOfDay,
                    endDate = endOfDay,
                    flags = selectedFlagsParam,
                )
            ) {
                is RepositoryResult.Success -> {
                    val data = result.data.data
                    val mergedData = if (page == 1 && includeActiveSessionMerge) {
                        mergeActiveSessionTransactions(data)
                    } else {
                        data
                    }
                    val sortedData = sortTransactions(mergedData, _uiState.value.sortOrder)
                    syncLocalTransactionStatuses(sortedData)
                    _uiState.update {
                        val currentStart = if (sortedData.isEmpty()) 0 else (result.data.page - 1) * 50 + 1
                        val currentEnd = currentStart + sortedData.size - 1
                        it.copy(
                            transactions = sortedData,
                            page = result.data.page,
                            totalPages = result.data.totalPages,
                            total = maxOf(result.data.total, sortedData.size.toLong()),
                            currentStart = currentStart,
                            currentEnd = currentEnd,
                            hasMorePages = result.data.page < result.data.totalPages,
                            isOfflineData = false,
                            offlineDataLabel = null,
                            error = null,
                            isLoading = false
                        )
                    }
                }
                is RepositoryResult.Error -> {
                    if (ServerUnavailabilityClassifier.isServerUnavailable(result) && loader != null) {
                        loadTransactionsFromOfflineCache(loader, page)
                    } else {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                isOfflineData = false,
                                offlineDataLabel = null,
                                error = result.message,
                            )
                        }
                    }
                }
                is RepositoryResult.Exception -> {
                    if (ServerUnavailabilityClassifier.isServerUnavailable(result) && loader != null) {
                        loadTransactionsFromOfflineCache(loader, page)
                    } else {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                isOfflineData = false,
                                offlineDataLabel = null,
                                error = "Koneksi ke server gagal",
                            )
                        }
                    }
                }
            }
        }
    }

    private suspend fun loadTransactionsFromOfflineCache(
        loader: OfflineTransactionHistoryLoader,
        page: Int,
    ) {
        val state = _uiState.value
        val offlineResult = loader.loadList(
            OfflineHistoryFilter(
                query = state.query,
                statusFilter = state.statusFilter,
                paymentMethodFilter = state.paymentMethodFilter,
                startDate = state.startDate ?: state.selectedDate,
                endDate = state.endDate ?: state.selectedDate,
                selectedPreset = state.selectedPreset,
                sortOrder = state.sortOrder.toOfflineSortOrder(),
                page = page,
                limit = 50,
            )
        )
        applyOfflineListResult(offlineResult)
    }

    private fun applyOfflineListResult(offlineResult: OfflineHistoryListResult) {
        if (!offlineResult.hasAnyLocalOrCachedData) {
            _uiState.update {
                it.copy(
                    transactions = emptyList(),
                    page = 1,
                    totalPages = 1,
                    total = 0L,
                    currentStart = 0,
                    currentEnd = 0,
                    hasMorePages = false,
                    isOfflineData = true,
                    offlineDataLabel = null,
                    error = "Tidak ada koneksi dan belum ada data riwayat offline tersimpan.",
                    isLoading = false,
                )
            }
            return
        }

        val list = offlineResult.page.data
        val currentStart = if (list.isEmpty()) 0 else (offlineResult.page.page - 1) * 50 + 1
        val currentEnd = currentStart + list.size - 1
        _uiState.update { state ->
            state.copy(
                transactions = list,
                page = offlineResult.page.page,
                totalPages = offlineResult.page.totalPages,
                total = offlineResult.page.total,
                currentStart = currentStart,
                currentEnd = currentEnd,
                hasMorePages = offlineResult.page.page < offlineResult.page.totalPages,
                isOfflineData = true,
                offlineDataLabel = decorateOfflineHistoryLabelForRange(
                    baseLabel = offlineResult.offlineDataLabel,
                    selectedPreset = state.selectedPreset,
                    startDate = state.startDate ?: state.selectedDate,
                ),
                error = null,
                isLoading = false,
            )
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(query = query) }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(500)
            loadTransactions(page = 1)
        }
    }

    fun updateStatusFilter(status: String) {
        _uiState.update { it.copy(statusFilter = status, page = 1) }
        loadTransactions(page = 1)
    }

    fun refresh() = loadTransactions(_uiState.value.page)

    fun applyFilters(
        status: String,
        paymentMethod: String,
        startDateStr: String?,
        endDateStr: String?,
        preset: String?,
        sortOrder: SalesSortOrder = _uiState.value.sortOrder
    ) {
        applyFilters(
            status = status,
            paymentMethod = paymentMethod,
            startDateStr = startDateStr,
            endDateStr = endDateStr,
            preset = preset,
            sortOrder = sortOrder,
            selectedFlags = _uiState.value.selectedFlags,
        )
    }

    fun applyFilters(
        status: String,
        paymentMethod: String,
        startDateStr: String?,
        endDateStr: String?,
        preset: String?,
        sortOrder: SalesSortOrder,
        selectedFlags: List<String>,
    ) {
        val start = startDateStr?.take(10)
        val end = endDateStr?.take(10)
        _uiState.update {
            it.copy(
                statusFilter = status,
                paymentMethodFilter = paymentMethod,
                startDate = start,
                endDate = end,
                selectedDate = end ?: it.selectedDate,
                selectedPreset = preset,
                sortOrder = sortOrder,
                selectedFlags = selectedFlags.distinct(),
                page = 1
            )
        }
        loadTransactions(page = 1)
    }

    fun updateSortOrder(order: SalesSortOrder) {
        _uiState.update { state ->
            val sorted = sortTransactions(state.transactions, order)
            state.copy(sortOrder = order, transactions = sorted)
        }
    }

    fun updatePaymentMethodFilter(method: String) {
        _uiState.update { it.copy(paymentMethodFilter = method, page = 1) }
        loadTransactions(page = 1)
    }

    fun syncLocalTransaction(localId: Long) {
        if (_uiState.value.isBulkSyncing) return
        val service = offlineSyncActions ?: run {
            _uiState.update { it.copy(localSyncMessage = "Service sinkronisasi belum tersedia") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(localSyncMessage = null) }
            when (val result = service.syncEntity(SyncEntityType.TRANSACTION, localId)) {
                is OfflineItemSyncResult.Synced -> {
                    _uiState.update { it.copy(localSyncMessage = "Transaksi lokal berhasil disinkronkan") }
                    loadTransactions(page = 1)
                }
                is OfflineItemSyncResult.InReview,
                is OfflineItemSyncResult.Pending,
                is OfflineItemSyncResult.Failed -> {
                    val message = when (result) {
                        is OfflineItemSyncResult.InReview -> "Transaksi menunggu tinjauan pemilik."
                        is OfflineItemSyncResult.Pending -> result.message
                        is OfflineItemSyncResult.Failed -> result.message
                        is OfflineItemSyncResult.Synced -> null
                    }
                    _uiState.update { it.copy(localSyncMessage = message) }
                }
            }
        }
    }

    private suspend fun mergeActiveSessionTransactions(
        remoteTransactions: List<CashTransaction>
    ): List<CashTransaction> {
        val activeSession = when (val sessionResult = repository.getActiveSession()) {
            is RepositoryResult.Success -> sessionResult.data
            else -> null
        } ?: return remoteTransactions

        val activeTransactions = when (
            val sessionTransactions = repository.getTransactions(
                page = 1,
                limit = 100,
                sessionId = activeSession.id,
                search = null,
                status = null,
                startDate = null,
                endDate = null
            )
        ) {
            is RepositoryResult.Success -> sessionTransactions.data.data
            else -> emptyList()
        }

        if (activeTransactions.isEmpty()) return remoteTransactions

        val state = _uiState.value
        val merged = (activeTransactions.filter { it.matchesCurrentFilter(state) } + remoteTransactions)
            .distinctBy { it.id }
        return sortTransactions(merged, state.sortOrder).take(50)
    }

    private fun CashTransaction.matchesCurrentFilter(state: AdminTransactionHistoryUiState): Boolean {
        val query = state.query.trim()
        if (query.isNotBlank()) {
            val matchesQuery = receiptId.contains(query, ignoreCase = true) ||
                id.contains(query, ignoreCase = true) ||
                (customerName?.contains(query, ignoreCase = true) == true)
            if (!matchesQuery) return false
        }

        if (state.statusFilter != "Semua") {
            val targetStatus = state.statusFilter.lowercase()
            val normalizedStatus = status.lowercase()
            val matchesStatus = normalizedStatus == targetStatus ||
                (targetStatus == "lunas" && normalizedStatus in listOf("lunas", "paid", "success", "completed")) ||
                (targetStatus == "dp" && normalizedStatus in listOf("dp", "partial")) ||
                (targetStatus in listOf("hutang", "tempo", "belum lunas") && normalizedStatus in listOf("hutang", "tempo", "unpaid", "belum lunas")) ||
                (targetStatus in listOf("voided", "void", "dibatalkan", "cancelled") && normalizedStatus in listOf("voided", "void", "dibatalkan", "cancelled")) ||
                (targetStatus in listOf("refunded", "refund", "dikembalikan") && normalizedStatus in listOf("refunded", "refund", "dikembalikan"))
            if (!matchesStatus) return false
        }
        if (state.paymentMethodFilter != "Semua") {
            val targetMethod = state.paymentMethodFilter.lowercase()
            val matchesMethod = paymentMethods.any { method ->
                val m = method.lowercase()
                when (targetMethod) {
                    "tunai", "cash" -> m in listOf("tunai", "cash")
                    "transfer" -> m in listOf("transfer", "bank", "transfer bank", "bank_transfer")
                    "qris" -> m == "qris"
                    "hutang" -> m in listOf("hutang", "tempo", "credit")
                    "dp" -> m in listOf("dp", "down_payment")
                    else -> m == targetMethod
                }
            }
            if (!matchesMethod) return false
        }

        if (state.selectedPreset != "Semua") {
            val start = (state.startDate ?: state.selectedDate)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            val end = (state.endDate ?: state.selectedDate)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            if (start != null || end != null) {
                val transactionDate = createdAt.toTransactionLocalDate() ?: return false
                if (start != null && transactionDate.isBefore(start)) return false
                if (end != null && transactionDate.isAfter(end)) return false
            }
        }
        if (state.selectedFlags.isNotEmpty() && state.selectedFlags.none { flag -> flag in flags }) {
            return false
        }

        return true
    }

    fun syncAllLocalTransactions() {
        if (_uiState.value.isBulkSyncing) return
        val service = offlineSyncActions ?: run {
            _uiState.update { it.copy(localSyncMessage = "Service sinkronisasi belum tersedia") }
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBulkSyncing = true,
                    localSyncMessage = null,
                    bulkSyncProgressMessage = "Menyiapkan sinkronisasi..."
                )
            }
            val result = service.syncAll()
            val message = when {
                result.total == 0 -> "Tidak ada transaksi offline yang perlu disinkronkan."
                result.successCount == result.total -> "Semua transaksi berhasil disinkronkan."
                result.successCount == 0 -> "Sinkronisasi gagal. Periksa koneksi atau data transaksi."
                else -> "Sebagian transaksi gagal disinkronkan. Periksa detail error."
            }
            _uiState.update {
                it.copy(
                    isBulkSyncing = false,
                    bulkSyncProgressMessage = null,
                    localSyncMessage = message
                )
            }
            loadTransactions(page = 1)
        }
    }

    fun setDate(date: String?) {
        val resolvedDate = date ?: LocalDate.now().toString()
        _uiState.update {
            it.copy(
                selectedDate = resolvedDate,
                startDate = resolvedDate,
                endDate = resolvedDate,
                selectedPreset = if (date == null) "Hari ini" else null,
                page = 1
            )
        }
        loadTransactions(page = 1)
    }

    fun setDatePreset(preset: String) {
        val today = LocalDate.now(WIB_ZONE)
        val startDate = when (preset) {
            "Minggu ini", "7 hari" -> today.with(DayOfWeek.MONDAY)
            "Bulan ini", "30 hari" -> today.withDayOfMonth(1)
            else -> today
        }
        val selectedPreset = when (preset) {
            "7 hari" -> "Minggu ini"
            "30 hari" -> "Bulan ini"
            else -> preset
        }
        setDateRange(startDate, today, selectedPreset)
    }

    fun nextDate() {
        val state = _uiState.value
        val (startDate, endDate) = currentDateRange()
        val today = LocalDate.now(WIB_ZONE)
        if (endDate >= today) return

        when (state.selectedPreset) {
            "Minggu ini", "7 hari" -> {
                val nextStart = startDate.plusWeeks(1).with(DayOfWeek.MONDAY)
                if (nextStart > today) return
                setDateRange(nextStart, minOf(nextStart.plusDays(6), today), "Minggu ini")
            }
            "Bulan ini", "30 hari" -> {
                val nextStart = startDate.plusMonths(1).withDayOfMonth(1)
                if (nextStart > today) return
                setDateRange(nextStart, minOf(nextStart.endOfMonth(), today), "Bulan ini")
            }
            else -> shiftRange(daysDirection = 1)
        }
    }

    fun previousDate() {
        val state = _uiState.value
        val (startDate, endDate) = currentDateRange()

        when (state.selectedPreset) {
            "Minggu ini", "7 hari" -> {
                val previousStart = startDate.minusWeeks(1).with(DayOfWeek.MONDAY)
                setDateRange(previousStart, previousStart.plusDays(6), "Minggu ini")
            }
            "Bulan ini", "30 hari" -> {
                val previousStart = startDate.minusMonths(1).withDayOfMonth(1)
                setDateRange(previousStart, previousStart.endOfMonth(), "Bulan ini")
            }
            else -> shiftRange(daysDirection = -1)
        }
    }

    fun nextPage() {
        if (_uiState.value.hasMorePages) {
            loadTransactions(_uiState.value.page + 1)
        }
    }

    fun previousPage() {
        if (_uiState.value.page > 1) {
            loadTransactions(_uiState.value.page - 1)
        }
    }

    fun setDateRange(startDate: LocalDate, endDate: LocalDate, preset: String?) {
        _uiState.update {
            it.copy(
                selectedDate = endDate.toString(),
                startDate = startDate.toString(),
                endDate = endDate.toString(),
                selectedPreset = preset,
                page = 1
            )
        }
        loadTransactions(page = 1)
    }

    fun setDateRange(startDateStr: String, endDateStr: String, preset: String?) {
        val start = runCatching { LocalDate.parse(startDateStr) }.getOrDefault(LocalDate.now(WIB_ZONE))
        val end = runCatching { LocalDate.parse(endDateStr) }.getOrDefault(LocalDate.now(WIB_ZONE))
        setDateRange(start, end, preset)
    }

    private fun currentDateRange(): Pair<LocalDate, LocalDate> {
        val state = _uiState.value
        val endDate = (state.endDate ?: state.selectedDate)?.let(LocalDate::parse) ?: LocalDate.now(WIB_ZONE)
        val startDate = (state.startDate ?: state.selectedDate)?.let(LocalDate::parse) ?: endDate
        return startDate to endDate
    }

    private fun shiftRange(daysDirection: Int) {
        val (startDate, endDate) = currentDateRange()
        val today = LocalDate.now(WIB_ZONE)
        val rangeLength = ChronoUnit.DAYS.between(startDate, endDate).coerceAtLeast(0) + 1
        val shiftedStart = startDate.plusDays(rangeLength * daysDirection)
        val shiftedEnd = endDate.plusDays(rangeLength * daysDirection)
        if (daysDirection > 0 && shiftedEnd > today) {
            setDateRange(today.minusDays(rangeLength - 1), today, null)
        } else {
            setDateRange(shiftedStart, shiftedEnd, null)
        }
    }

    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }

    private suspend fun syncLocalTransactionStatuses(transactions: List<CashTransaction>) {
        val dao = transactionDao ?: return
        val now = System.currentTimeMillis()
        for (tx in transactions) {
            runSuspendCatching {
                dao.updateStatusByServerId(
                    serverId = tx.id,
                    status = tx.status.trim().uppercase(),
                    updatedAt = now,
                )
            }
        }
    }

    private fun SalesSortOrder.toOfflineSortOrder(): OfflineHistorySortOrder = when (this) {
        SalesSortOrder.Newest -> OfflineHistorySortOrder.NEWEST
        SalesSortOrder.HighestAmount -> OfflineHistorySortOrder.HIGHEST_AMOUNT
        SalesSortOrder.ReceiptAsc -> OfflineHistorySortOrder.RECEIPT_ASC
    }

    private fun LocalDate.endOfMonth(): LocalDate = withDayOfMonth(lengthOfMonth())

    companion object {
        fun factory(
            repository: CashReconciliationRepository,
            transactionDao: TransactionDao? = null,
            offlineSyncActions: OfflineSyncActions? = null,
            offlineHistoryLoader: OfflineTransactionHistoryLoader? = null,
            offlineStatusRepository: OfflineStatusRepository? = null,
            ownerUserIdProvider: (() -> String?)? = null,
            includeActiveSessionMerge: Boolean = true,
        ): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return AdminTransactionHistoryViewModel(
                        repository = repository,
                        transactionDao = transactionDao,
                        offlineSyncActions = offlineSyncActions,
                        offlineHistoryLoader = offlineHistoryLoader,
                        offlineStatusRepository = offlineStatusRepository,
                        ownerUserIdProvider = ownerUserIdProvider,
                        includeActiveSessionMerge = includeActiveSessionMerge,
                    ) as T
                }
            }
        }
    }
}

private fun String.toTransactionLocalDate(): LocalDate? {
    val trimmed = trim()
    return runCatching {
        OffsetDateTime.parse(trimmed)
            .atZoneSameInstant(WIB_ZONE)
            .toLocalDate()
    }.getOrNull()
        ?: runCatching { java.time.Instant.parse(trimmed).atZone(WIB_ZONE).toLocalDate() }.getOrNull()
        ?: runCatching { LocalDateTime.parse(trimmed).atZone(WIB_ZONE).toLocalDate() }.getOrNull()
        ?: runCatching { LocalDate.parse(trimmed.take(10)) }.getOrNull()
}
