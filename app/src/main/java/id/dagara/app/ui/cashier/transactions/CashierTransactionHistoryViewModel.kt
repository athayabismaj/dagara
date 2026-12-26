package id.dagara.app.ui.cashier.transactions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.local.dao.TransactionDao
import id.dagara.app.data.local.database.LocalTransactionRouteId
import id.dagara.app.data.local.database.OfflineHistoryFilter
import id.dagara.app.data.local.database.OfflineHistoryListResult
import id.dagara.app.data.local.database.OfflineHistorySortOrder
import id.dagara.app.data.local.database.OfflineReceiptDetailResult
import id.dagara.app.data.local.database.OfflineTransactionHistoryLoader
import id.dagara.app.data.local.database.PendingSubmissionRecord
import id.dagara.app.data.local.database.PendingSubmissionScopes
import id.dagara.app.data.local.database.PendingSubmissionStatus
import id.dagara.app.data.local.database.PendingSubmissionStore
import id.dagara.app.data.local.database.TransactionHistoryCacheStore
import id.dagara.app.data.local.database.decorateOfflineHistoryLabelForRange
import id.dagara.app.data.local.model.AppDataMode
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.model.CashTransaction
import id.dagara.app.data.model.HistoryDailyTotal
import id.dagara.app.data.model.HistoryListSummary
import id.dagara.app.data.model.remainingAmount
import id.dagara.app.data.model.ManagerApprovalAction
import id.dagara.app.data.model.ManagerApprovalGrant
import id.dagara.app.data.model.RefundDisposition
import id.dagara.app.data.model.matchesReceiptNumber
import id.dagara.app.data.remote.ServerUnavailabilityClassifier
import id.dagara.app.data.remote.UserFacingErrorMapper
import id.dagara.app.data.printer.hasCashReceived
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.sync.BackendStatus
import id.dagara.app.data.sync.v1.OfflineItemSyncResult
import id.dagara.app.data.sync.v1.OfflineSyncActions
import id.dagara.app.data.sync.OfflineStatusRepository
import id.dagara.app.data.sync.runSuspendCatching
import id.dagara.app.ui.common.parseWholeRupiahOrExactRemainingInput
import id.dagara.app.ui.common.sanitizeWholeRupiahInput
import id.dagara.app.ui.common.toWholeRupiahInputText
import id.dagara.app.ui.common.viewModelFactory
import id.dagara.app.ui.offline.toLocalPendingTransactionUi
import id.dagara.app.ui.salestransactions.SalesSortOrder
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.UUID

private val CashierPayDebtPersistenceJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = false
}

@Serializable
private data class PersistedCashierPayDebtPending(
    val transactionId: String,
    val amountInput: String,
    val method: String,
    val fingerprint: String
)

@Serializable
private data class PersistedCashierVoidPending(
    val transactionId: String,
    val reason: String,
    val managerApprovalId: String? = null
)

@Serializable
private data class PersistedCashierRefundPending(
    val transactionId: String,
    val reason: String,
    val dispositionName: String,
    val managerApprovalId: String? = null
)

class CashierTransactionHistoryViewModel(
    private val repository: CashReconciliationRepository,
    private val transactionDao: TransactionDao? = null,
    private val offlineSyncActions: OfflineSyncActions? = null,
    private val actorRole: String = "KASIR",
    private val idempotencyKeyGenerator: () -> String = { UUID.randomUUID().toString() },
    private val pendingSubmissionStore: PendingSubmissionStore? = null,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val offlineHistoryLoader: OfflineTransactionHistoryLoader? = null,
    private val transactionHistoryCacheStore: TransactionHistoryCacheStore? = null,
    private val offlineStatusRepository: OfflineStatusRepository? = null,
    private val ownerUserIdProvider: (() -> String?)? = null,
    private val businessZoneProvider: () -> ZoneId = { DEFAULT_BUSINESS_ZONE },
    /** Uang tunai dikembalikan ke pelanggan dari laci. */
    private val onCashReturned: () -> Unit = {},
) : ViewModel() {
    private val _uiState = MutableStateFlow(
        businessToday().format(DateTimeFormatter.ISO_LOCAL_DATE).let { initialToday ->
            CashierTransactionHistoryUiState(
                isLoading = true,
                selectedDate = initialToday,
                startDate = initialToday,
                endDate = initialToday,
                selectedPreset = "Hari ini",
                isNetworkOffline = offlineStatusRepository?.isKnownOfflineOrUnreachable() == true,
            )
        }
    )
    val uiState: StateFlow<CashierTransactionHistoryUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null
    private var loadJob: Job? = null
    private var activeLoadSequence: Long = 0L

    private fun businessZone(): ZoneId = businessZoneProvider()

    private fun businessToday(): LocalDate =
        Instant.ofEpochMilli(clockMillis()).atZone(businessZone()).toLocalDate()
    private var lastSubmittedPayDebtFingerprint: String? = null
    private var restoredPayDebt: PersistedCashierPayDebtPending? = null
    private var restoredPayDebtKey: String? = null
    private var restoredPayDebtCreatedAt: Long? = null
    private var activePayDebtCreatedAt: Long? = null
    private var restoredVoid: PersistedCashierVoidPending? = null
    private var restoredVoidKey: String? = null
    private var restoredVoidCreatedAt: Long? = null
    private var activeVoidCreatedAt: Long? = null
    private var restoredRefund: PersistedCashierRefundPending? = null
    private var restoredRefundKey: String? = null
    private var restoredRefundCreatedAt: Long? = null
    private var activeRefundCreatedAt: Long? = null
    private val pendingActionsRestoreJob: Job

    init {
        pendingActionsRestoreJob = viewModelScope.launch {
            restorePendingPayDebt()
            restorePendingVoid()
            restorePendingRefund()
        }
        observeOfflineStatus()
        observeLocalPendingTransactions()
        loadTransactions()
    }

    private fun observeOfflineStatus() {
        val statusRepo = offlineStatusRepository ?: return
        viewModelScope.launch {
            statusRepo.status.collect { status ->
                val offline = !status.isOnline ||
                    status.backendStatus == BackendStatus.UNREACHABLE ||
                    status.appDataMode == AppDataMode.OFFLINE_ONLY
                _uiState.update { it.copy(isNetworkOffline = offline) }
            }
        }
    }

    private suspend fun isKnownOffline(): Boolean {
        return offlineStatusRepository?.isEffectivelyOffline() == true ||
            _uiState.value.isNetworkOffline
    }

    private suspend fun restorePendingPayDebt() {
        val store = pendingSubmissionStore ?: return
        val record = store.load(PendingSubmissionScopes.CASHIER_PAY_DEBT) ?: return
        val dto = runSuspendCatching {
            CashierPayDebtPersistenceJson.decodeFromString<PersistedCashierPayDebtPending>(record.intentJson)
        }.getOrElse {
            store.clear(PendingSubmissionScopes.CASHIER_PAY_DEBT)
            return
        }
        if (dto.transactionId.isBlank() || dto.fingerprint.isBlank() || record.idempotencyKey.isBlank()) {
            store.clear(PendingSubmissionScopes.CASHIER_PAY_DEBT)
            return
        }
        restoredPayDebt = dto
        restoredPayDebtKey = record.idempotencyKey
        restoredPayDebtCreatedAt = record.createdAt

        val selected = _uiState.value.selectedTransaction
        if (selected != null && selected.id == dto.transactionId && !_uiState.value.isSubmittingDebt) {
            lastSubmittedPayDebtFingerprint = dto.fingerprint
            activePayDebtCreatedAt = record.createdAt
            _uiState.update { state ->
                state.copy(
                    payDebtAmountInput = dto.amountInput,
                    payDebtMethodInput = dto.method,
                    payDebtIdempotencyKey = record.idempotencyKey,
                    isPayDebtOutcomeAmbiguous = true,
                )
            }
        }
    }

    private suspend fun restorePendingVoid() {
        val store = pendingSubmissionStore ?: return
        val record = store.load(PendingSubmissionScopes.CASHIER_VOID) ?: return
        val dto = runSuspendCatching {
            CashierPayDebtPersistenceJson.decodeFromString<PersistedCashierVoidPending>(record.intentJson)
        }.getOrElse {
            store.clear(PendingSubmissionScopes.CASHIER_VOID)
            return
        }
        if (dto.transactionId.isBlank() || dto.reason.isBlank() || record.idempotencyKey.isBlank()) {
            store.clear(PendingSubmissionScopes.CASHIER_VOID)
            return
        }
        restoredVoid = dto
        restoredVoidKey = record.idempotencyKey
        restoredVoidCreatedAt = record.createdAt

        val selected = _uiState.value.selectedTransaction
        if (selected != null && selected.id == dto.transactionId && !_uiState.value.isSubmittingVoid) {
            activeVoidCreatedAt = record.createdAt
            _uiState.update { state ->
                state.copy(
                    voidReasonInput = dto.reason,
                    voidIdempotencyKey = record.idempotencyKey,
                    voidManagerApprovalId = dto.managerApprovalId,
                    isVoidOutcomeAmbiguous = true,
                )
            }
        }
    }

    private suspend fun restorePendingRefund() {
        val store = pendingSubmissionStore ?: return
        val record = store.load(PendingSubmissionScopes.CASHIER_REFUND) ?: return
        val dto = runSuspendCatching {
            CashierPayDebtPersistenceJson.decodeFromString<PersistedCashierRefundPending>(record.intentJson)
        }.getOrElse {
            store.clear(PendingSubmissionScopes.CASHIER_REFUND)
            return
        }
        val disposition = RefundDisposition.entries.firstOrNull {
            it.name.equals(dto.dispositionName.trim(), ignoreCase = true)
        }
        if (dto.transactionId.isBlank() || dto.reason.isBlank() || disposition == null || record.idempotencyKey.isBlank()) {
            store.clear(PendingSubmissionScopes.CASHIER_REFUND)
            return
        }
        restoredRefund = dto
        restoredRefundKey = record.idempotencyKey
        restoredRefundCreatedAt = record.createdAt

        val selected = _uiState.value.selectedTransaction
        if (selected != null && selected.id == dto.transactionId && !_uiState.value.isSubmittingRefund) {
            activeRefundCreatedAt = record.createdAt
            _uiState.update { state ->
                state.copy(
                    refundReasonInput = dto.reason,
                    refundDisposition = disposition,
                    refundIdempotencyKey = record.idempotencyKey,
                    refundManagerApprovalId = dto.managerApprovalId,
                    isRefundOutcomeAmbiguous = true,
                )
            }
        }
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

    private fun sortTransactions(
        list: List<CashTransaction>,
        order: SalesSortOrder
    ): List<CashTransaction> {
        return when (order) {
            SalesSortOrder.Newest -> list.sortedByDescending { it.createdAt }
            SalesSortOrder.HighestAmount -> list.sortedByDescending { it.total }
            SalesSortOrder.ReceiptAsc -> list.sortedBy { it.receiptNumber().lowercase() }
        }
    }

    fun loadTransactions(page: Int = _uiState.value.page) {
        val targetPage = page.coerceAtLeast(1)
        loadJob?.cancel()
        val requestSeq = ++activeLoadSequence
        val requestState = _uiState.value
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }

        loadJob = viewModelScope.launch {
            val loader = offlineHistoryLoader
            if (isKnownOffline() && loader != null) {
                loadTransactionsFromOfflineCache(loader, targetPage, requestState, requestSeq)
                return@launch
            }

            val query = buildCashierTransactionServerQuery(
                state = requestState,
                page = targetPage,
                today = businessToday(),
            )

            when (
                val result = repository.getTransactions(
                    page = query.page,
                    limit = query.limit,
                    sessionId = null,
                    search = query.search,
                    paymentMethod = query.paymentMethod,
                    status = query.status,
                    startDate = query.startDate,
                    endDate = query.endDate,
                    flags = null,
                    sort = query.sort,
                    includeSummary = true,
                )
            ) {
                is RepositoryResult.Success -> {
                    if (requestSeq != activeLoadSequence) return@launch
                    val data = result.data.data
                    val mergedData = if (targetPage == 1) {
                        mergeActiveSessionTransactions(data, requestState)
                    } else {
                        data
                    }
                    syncLocalTransactionStatuses(mergedData)
                    if (requestSeq != activeLoadSequence) return@launch
                    applyLoadedTransactions(
                        sortedData = mergedData,
                        page = result.data.page.coerceAtLeast(1),
                        totalPages = result.data.totalPages.coerceAtLeast(1),
                        total = maxOf(result.data.total, mergedData.size.toLong()),
                        isOfflineData = false,
                        offlineDataLabel = null,
                        serverSummary = result.data.summary,
                        serverDailyTotals = result.data.dailyTotals.orEmpty().associateBy { it.date },
                    )
                }
                is RepositoryResult.Error -> {
                    if (requestSeq != activeLoadSequence) return@launch
                    if (ServerUnavailabilityClassifier.isServerUnavailable(result) && loader != null) {
                        loadTransactionsFromOfflineCache(loader, targetPage, requestState, requestSeq)
                    } else {
                        val message = result.message.trim().ifBlank {
                            "Gagal memuat riwayat transaksi (${result.code})."
                        }
                        applyLoadFailure(targetPage, message)
                    }
                }
                is RepositoryResult.Exception -> {
                    if (requestSeq != activeLoadSequence) return@launch
                    if (ServerUnavailabilityClassifier.isServerUnavailable(result) && loader != null) {
                        loadTransactionsFromOfflineCache(loader, targetPage, requestState, requestSeq)
                    } else {
                        val message = result.throwable.message?.trim()?.takeIf(String::isNotBlank)
                            ?: "Koneksi ke server gagal"
                        applyLoadFailure(targetPage, message)
                    }
                }
            }
        }
    }

    private fun applyLoadFailure(targetPage: Int, message: String) {
        _uiState.update { state ->
            if (targetPage <= 1) {
                state.copy(
                    transactions = emptyList(),
                    page = 1,
                    totalPages = 1,
                    total = 0L,
                    summaryTotalSales = java.math.BigDecimal.ZERO,
                    summaryTotalPaid = java.math.BigDecimal.ZERO,
                    summaryTotalRemaining = java.math.BigDecimal.ZERO,
                    summaryTransactionCount = 0,
                    summaryPaidCount = 0,
                    summaryDebtCount = 0,
                    serverSummary = null,
                    serverDailyTotals = emptyMap(),
                    isLoading = false,
                    isOfflineData = false,
                    offlineDataLabel = null,
                    errorMessage = message,
                )
            } else {
                state.copy(
                    isLoading = false,
                    isOfflineData = false,
                    offlineDataLabel = null,
                    errorMessage = message,
                )
            }
        }
    }

    private suspend fun loadTransactionsFromOfflineCache(
        loader: OfflineTransactionHistoryLoader,
        page: Int,
        requestState: CashierTransactionHistoryUiState = _uiState.value,
        requestSeq: Long = activeLoadSequence,
    ) {
        val offlineResult = loader.loadList(
            OfflineHistoryFilter(
                query = requestState.query,
                statusFilter = requestState.statusFilter,
                paymentMethodFilter = requestState.paymentMethodFilter,
                startDate = requestState.startDate ?: requestState.selectedDate,
                endDate = requestState.endDate ?: requestState.selectedDate,
                selectedPreset = requestState.selectedPreset,
                sortOrder = requestState.sortOrder.toOfflineSortOrder(),
                page = page,
                limit = CASHIER_TRANSACTION_PAGE_SIZE,
            )
        )
        if (requestSeq != activeLoadSequence) return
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
                    summaryTotalSales = java.math.BigDecimal.ZERO,
                    summaryTotalPaid = java.math.BigDecimal.ZERO,
                    summaryTotalRemaining = java.math.BigDecimal.ZERO,
                    summaryTransactionCount = 0,
                    summaryPaidCount = 0,
                    summaryDebtCount = 0,
                    serverSummary = null,
                    serverDailyTotals = emptyMap(),
                    isOfflineData = true,
                    offlineDataLabel = null,
                    isLoading = false,
                    errorMessage = "Tidak ada koneksi dan belum ada data riwayat offline tersimpan.",
                )
            }
            return
        }

        val state = _uiState.value
        applyLoadedTransactions(
            sortedData = offlineResult.page.data,
            page = offlineResult.page.page,
            totalPages = offlineResult.page.totalPages,
            total = offlineResult.page.total,
            isOfflineData = true,
            offlineDataLabel = decorateOfflineHistoryLabelForRange(
                baseLabel = offlineResult.offlineDataLabel,
                selectedPreset = state.selectedPreset,
                startDate = state.startDate ?: state.selectedDate,
                nowMillis = clockMillis(),
            ),
        )
    }

    private fun applyLoadedTransactions(
        sortedData: List<CashTransaction>,
        page: Int,
        totalPages: Int,
        total: Long,
        isOfflineData: Boolean,
        offlineDataLabel: String?,
        serverSummary: HistoryListSummary? = null,
        serverDailyTotals: Map<String, HistoryDailyTotal> = emptyMap(),
    ) {
        _uiState.update {
            val totalSales = sortedData.fold(java.math.BigDecimal.ZERO) { acc, tx -> acc + tx.total }
            val totalPaid = sortedData.fold(java.math.BigDecimal.ZERO) { acc, tx -> acc + tx.paidAmount }
            val totalRemaining = sortedData.fold(java.math.BigDecimal.ZERO) { acc, tx ->
                val rem = tx.remainingAmount ?: (tx.total.subtract(tx.paidAmount)).max(java.math.BigDecimal.ZERO)
                acc + rem
            }
            val paidCount = sortedData.count { tx -> tx.status.lowercase() in listOf("lunas", "paid", "success", "completed") }
            val debtCount = sortedData.count { tx -> tx.status.lowercase() in listOf("hutang", "tempo", "unpaid", "dp", "partial") }

            it.copy(
                transactions = sortedData,
                page = page,
                totalPages = totalPages,
                total = total,
                summaryTotalSales = totalSales,
                summaryTotalPaid = totalPaid,
                summaryTotalRemaining = totalRemaining,
                summaryTransactionCount = sortedData.size,
                summaryPaidCount = paidCount,
                summaryDebtCount = debtCount,
                serverSummary = if (isOfflineData) null else serverSummary,
                serverDailyTotals = if (isOfflineData) emptyMap() else serverDailyTotals,
                isOfflineData = isOfflineData,
                offlineDataLabel = offlineDataLabel,
                errorMessage = null,
                isLoading = false,
            )
        }
    }

    private suspend fun mergeActiveSessionTransactions(
        remoteTransactions: List<CashTransaction>,
        requestState: CashierTransactionHistoryUiState = _uiState.value,
    ): List<CashTransaction> {
        val activeSession = when (val sessionResult = repository.getActiveSession()) {
            is RepositoryResult.Success -> sessionResult.data
            else -> null
        }
        if (activeSession != null) {
            _uiState.update { it.copy(activeSession = activeSession) }
        } else {
            return remoteTransactions
        }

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

        val remoteIds = remoteTransactions.map { it.id }.toSet()
        val missingActive = activeTransactions.filter {
            it.id !in remoteIds && it.matchesCurrentFilter(requestState)
        }
        if (missingActive.isEmpty()) return remoteTransactions
        return (missingActive + remoteTransactions)
            .distinctBy { it.id }
            .take(CASHIER_TRANSACTION_PAGE_SIZE)
    }

    private fun CashTransaction.matchesCurrentFilter(state: CashierTransactionHistoryUiState): Boolean {
        val query = state.query.trim()
        if (query.isNotBlank()) {
            val matchesQuery = matchesReceiptNumber(query) ||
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
                (targetStatus in listOf("voided", "void", "dibatalkan", "cancelled", "batal") && normalizedStatus in listOf("voided", "void", "dibatalkan", "cancelled", "batal")) ||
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
                    "qris" -> m in listOf("qris", "qr")
                    "hutang", "bon" -> m in listOf("hutang", "tempo", "credit", "bon")
                    "dp" -> m in listOf("dp", "down_payment")
                    else -> m == targetMethod
                }
            } || (targetMethod in listOf("hutang", "bon", "tempo") && (status.lowercase() in listOf("hutang", "tempo", "unpaid") || remainingAmount?.let { it > java.math.BigDecimal.ZERO } == true))
            if (!matchesMethod) return false
        }

        if (state.selectedPreset != "Semua") {
            val start = (state.startDate ?: state.selectedDate)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            val end = (state.endDate ?: state.selectedDate)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            if (start != null || end != null) {
                val transactionDate = createdAt.toLocalDateOrNull(businessZone()) ?: return false
                if (start != null && transactionDate.isBefore(start)) return false
                if (end != null && transactionDate.isAfter(end)) return false
            }
        }

        return true
    }

    fun refresh() = loadTransactions(page = 1)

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
                    _uiState.update {
                        it.copy(localSyncMessage = "Transaksi lokal berhasil disinkronkan")
                    }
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
                    _uiState.update {
                        it.copy(localSyncMessage = message)
                    }
                }
            }
        }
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

    fun previousPage() {
        val state = _uiState.value
        if (state.isLoading) return
        val previous = (state.page - 1).coerceAtLeast(1)
        if (previous != state.page) {
            loadTransactions(page = previous)
        }
    }

    fun nextPage() {
        val state = _uiState.value
        if (state.isLoading || state.page >= state.totalPages) return
        val next = (state.page + 1).coerceAtMost(state.totalPages.coerceAtLeast(1))
        if (next != state.page) {
            loadTransactions(page = next)
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(query = query, page = 1) }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(500)
            loadTransactions(page = 1)
        }
    }

    fun updateStatusFilter(status: String) {
        searchJob?.cancel()
        _uiState.update {
            it.copy(
                statusFilter = status,
                transactions = emptyList(),
                page = 1,
                total = 0L,
                totalPages = 1,
                isLoading = true,
                errorMessage = null,
            )
        }
        loadTransactions(page = 1)
    }

    fun updatePaymentMethodFilter(method: String) {
        searchJob?.cancel()
        _uiState.update {
            it.copy(
                paymentMethodFilter = method,
                transactions = emptyList(),
                page = 1,
                total = 0L,
                totalPages = 1,
                isLoading = true,
                errorMessage = null,
            )
        }
        loadTransactions(page = 1)
    }

    fun updateSortOrder(order: SalesSortOrder) {
        if (_uiState.value.isOfflineData) {
            _uiState.update { state ->
                val sorted = sortTransactions(state.transactions, order)
                state.copy(
                    sortOrder = order,
                    transactions = sorted,
                    serverSummary = null,
                    serverDailyTotals = emptyMap(),
                )
            }
            return
        }
        searchJob?.cancel()
        _uiState.update {
            it.copy(
                sortOrder = order,
                page = 1,
                isLoading = true,
                errorMessage = null,
            )
        }
        loadTransactions(page = 1)
    }

    fun applyFilters(
        status: String,
        paymentMethod: String,
        startDateStr: String?,
        endDateStr: String?,
        preset: String?,
        sortOrder: SalesSortOrder = _uiState.value.sortOrder
    ) {
        searchJob?.cancel()
        val today = businessToday()
        val isAllPreset = preset?.trim().equals("Semua", ignoreCase = true)
        val (start, end) = when {
            isAllPreset -> null to null
            !startDateStr.isNullOrBlank() || !endDateStr.isNullOrBlank() ->
                normalizeIsoDateRange(startDateStr ?: endDateStr, endDateStr ?: startDateStr)
            !preset.isNullOrBlank() -> {
                val (presetStart, presetEnd) = resolveCashierDatePresetRange(preset, today)
                presetStart?.format(DateTimeFormatter.ISO_LOCAL_DATE) to
                    presetEnd?.format(DateTimeFormatter.ISO_LOCAL_DATE)
            }
            else -> null to null
        }
        _uiState.update {
            it.copy(
                statusFilter = status,
                paymentMethodFilter = paymentMethod,
                startDate = start,
                endDate = end,
                selectedDate = end ?: if (isAllPreset) null else it.selectedDate,
                selectedPreset = preset,
                sortOrder = sortOrder,
                transactions = emptyList(),
                page = 1,
                total = 0L,
                totalPages = 1,
                isLoading = true,
                errorMessage = null,
            )
        }
        loadTransactions(page = 1)
    }

    fun setDate(date: String?) {
        searchJob?.cancel()
        val resolvedDate = date?.trim()?.take(10)?.takeIf { it.isNotEmpty() }
            ?: businessToday().format(DateTimeFormatter.ISO_LOCAL_DATE)
        _uiState.update {
            it.copy(
                selectedDate = resolvedDate,
                startDate = resolvedDate,
                endDate = resolvedDate,
                selectedPreset = if (date == null) "Hari ini" else null,
                transactions = emptyList(),
                page = 1,
                total = 0L,
                totalPages = 1,
                isLoading = true,
                errorMessage = null,
            )
        }
        loadTransactions(page = 1)
    }

    fun setDatePreset(preset: String) {
        searchJob?.cancel()
        val (startDate, endDate) = resolveCashierDatePresetRange(preset, businessToday())
        val startStr = startDate?.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val endStr = endDate?.format(DateTimeFormatter.ISO_LOCAL_DATE)
        _uiState.update {
            it.copy(
                selectedPreset = preset,
                startDate = startStr,
                endDate = endStr,
                selectedDate = endStr ?: if (preset.trim().equals("Semua", ignoreCase = true)) null else it.selectedDate,
                transactions = emptyList(),
                page = 1,
                total = 0L,
                totalPages = 1,
                isLoading = true,
                errorMessage = null,
            )
        }
        loadTransactions(page = 1)
    }

    fun setDateRange(startDateStr: String, endDateStr: String, preset: String?) {
        searchJob?.cancel()
        val (start, end) = normalizeIsoDateRange(startDateStr, endDateStr)
        _uiState.update {
            it.copy(
                startDate = start,
                endDate = end,
                selectedDate = end,
                selectedPreset = preset,
                transactions = emptyList(),
                page = 1,
                total = 0L,
                totalPages = 1,
                isLoading = true,
                errorMessage = null,
            )
        }
        loadTransactions(page = 1)
    }

    fun previousDate() {
        shiftRange(daysDirection = -1)
    }

    fun nextDate() {
        val (startDate, endDate) = currentDateRange()
        val today = businessToday()
        if (endDate >= today) return

        val rangeLength = ChronoUnit.DAYS.between(startDate, endDate).coerceAtLeast(0) + 1
        val nextStart = startDate.plusDays(rangeLength)
        val nextEnd = endDate.plusDays(rangeLength)
        if (nextEnd > today) {
            setDateRange(today.minusDays(rangeLength - 1).toString(), today.toString(), null)
        } else {
            setDateRange(nextStart.toString(), nextEnd.toString(), null)
        }
    }

    fun resetFilters() {
        searchJob?.cancel()
        val today = businessToday().format(DateTimeFormatter.ISO_LOCAL_DATE)
        _uiState.update {
            it.copy(
                query = "",
                statusFilter = "Semua",
                paymentMethodFilter = "Semua",
                sortOrder = SalesSortOrder.Newest,
                selectedPreset = "Hari ini",
                selectedDate = today,
                startDate = today,
                endDate = today,
                transactions = emptyList(),
                page = 1,
                total = 0L,
                totalPages = 1,
                isLoading = true,
                errorMessage = null,
            )
        }
        loadTransactions(page = 1)
    }

    fun loadReceipt(transactionId: String, preserveMessage: Boolean = false) {
        viewModelScope.launch {
            _uiState.update { state ->
                val switchingReceipt = state.selectedTransaction?.id != null && state.selectedTransaction.id != transactionId
                if (switchingReceipt) {
                    lastSubmittedPayDebtFingerprint = null
                }
                state.copy(
                    isReceiptLoading = true,
                    errorMessage = null,
                    receiptMessage = if (preserveMessage) state.receiptMessage else null,
                    isPayDebtDialogOpen = if (switchingReceipt) false else state.isPayDebtDialogOpen,
                    payDebtIdempotencyKey = if (switchingReceipt) null else state.payDebtIdempotencyKey,
                    isPayDebtOutcomeAmbiguous = if (switchingReceipt) false else state.isPayDebtOutcomeAmbiguous,
                    payDebtError = if (switchingReceipt) null else state.payDebtError,
                    isVoidDialogOpen = if (switchingReceipt) false else state.isVoidDialogOpen,
                    voidReasonInput = if (switchingReceipt) "" else state.voidReasonInput,
                    voidIdempotencyKey = if (switchingReceipt) null else state.voidIdempotencyKey,
                    voidManagerApprovalId = if (switchingReceipt) null else state.voidManagerApprovalId,
                    isVoidOutcomeAmbiguous = if (switchingReceipt) false else state.isVoidOutcomeAmbiguous,
                    voidErrorMessage = if (switchingReceipt) null else state.voidErrorMessage,
                    isRefundDialogOpen = if (switchingReceipt) false else state.isRefundDialogOpen,
                    refundReasonInput = if (switchingReceipt) "" else state.refundReasonInput,
                    refundIdempotencyKey = if (switchingReceipt) null else state.refundIdempotencyKey,
                    refundManagerApprovalId = if (switchingReceipt) null else state.refundManagerApprovalId,
                    isRefundOutcomeAmbiguous = if (switchingReceipt) false else state.isRefundOutcomeAmbiguous,
                    refundErrorMessage = if (switchingReceipt) null else state.refundErrorMessage,
                )
            }

            val isLocalUnsynced = LocalTransactionRouteId.isLocalUnsyncedId(transactionId)
            val loader = offlineHistoryLoader
            if ((isLocalUnsynced || isKnownOffline()) && loader != null) {
                loadReceiptFromOfflineCache(loader, transactionId, preserveMessage)
                return@launch
            }

            when (val result = repository.getTransactionById(transactionId)) {
                is RepositoryResult.Success -> {
                    pendingActionsRestoreJob.join()
                    syncLocalTransactionStatus(result.data.id, result.data.status)
                    val isTerminalVoided = result.data.status.equals("VOIDED", ignoreCase = true)
                    val isTerminalRefunded = result.data.status.equals("REFUNDED", ignoreCase = true)
                    if (isTerminalVoided && restoredVoid?.transactionId == result.data.id) {
                        clearPersistedVoidState()
                    }
                    if (isTerminalRefunded && restoredRefund?.transactionId == result.data.id) {
                        clearPersistedRefundState()
                    }
                    val pendingForReceipt = restoredPayDebt?.takeIf { it.transactionId == result.data.id }
                    val pendingKey = restoredPayDebtKey?.takeIf { pendingForReceipt != null && it.isNotBlank() }
                    if (pendingForReceipt != null && pendingKey != null) {
                        lastSubmittedPayDebtFingerprint = pendingForReceipt.fingerprint
                        activePayDebtCreatedAt = restoredPayDebtCreatedAt
                    }
                    val pendingVoid = restoredVoid?.takeIf { it.transactionId == result.data.id }
                    val pendingVoidKey = restoredVoidKey?.takeIf { pendingVoid != null && it.isNotBlank() }
                    if (pendingVoid != null && pendingVoidKey != null) {
                        activeVoidCreatedAt = restoredVoidCreatedAt
                    }
                    val pendingRefund = restoredRefund?.takeIf { it.transactionId == result.data.id }
                    val pendingRefundKey = restoredRefundKey?.takeIf { pendingRefund != null && it.isNotBlank() }
                    val pendingRefundDisposition = pendingRefund?.let { dto ->
                        RefundDisposition.entries.firstOrNull {
                            it.name.equals(dto.dispositionName.trim(), ignoreCase = true)
                        }
                    }
                    if (pendingRefund != null && pendingRefundKey != null && pendingRefundDisposition != null) {
                        activeRefundCreatedAt = restoredRefundCreatedAt
                    }
                    _uiState.update { state ->
                        state.copy(
                            selectedTransaction = result.data,
                            isReceiptLoading = false,
                            isOfflineData = false,
                            offlineDataLabel = null,
                            offlineDataCachedAtMillis = null,
                            isLocalUnsyncedReceipt = false,
                            receiptMessage = if (preserveMessage) state.receiptMessage else null,
                            payDebtAmountInput = pendingForReceipt?.amountInput ?: state.payDebtAmountInput,
                            payDebtMethodInput = pendingForReceipt?.method ?: state.payDebtMethodInput,
                            payDebtIdempotencyKey = pendingKey ?: state.payDebtIdempotencyKey,
                            isPayDebtOutcomeAmbiguous = if (pendingKey != null) true else state.isPayDebtOutcomeAmbiguous,
                            isVoidDialogOpen = if (isTerminalVoided) false else state.isVoidDialogOpen,
                            voidReasonInput = pendingVoid?.takeIf { pendingVoidKey != null }?.reason ?: state.voidReasonInput,
                            voidIdempotencyKey = if (isTerminalVoided) null else pendingVoidKey ?: state.voidIdempotencyKey,
                            voidManagerApprovalId = if (isTerminalVoided) null else pendingVoid?.takeIf { pendingVoidKey != null }?.managerApprovalId ?: state.voidManagerApprovalId,
                            isVoidOutcomeAmbiguous = if (isTerminalVoided) false else if (pendingVoidKey != null) true else state.isVoidOutcomeAmbiguous,
                            isRefundDialogOpen = if (isTerminalRefunded) false else state.isRefundDialogOpen,
                            refundReasonInput = pendingRefund?.takeIf { pendingRefundKey != null && pendingRefundDisposition != null }?.reason ?: state.refundReasonInput,
                            refundDisposition = pendingRefundDisposition?.takeIf { pendingRefundKey != null } ?: state.refundDisposition,
                            refundIdempotencyKey = if (isTerminalRefunded) null else pendingRefundKey?.takeIf { pendingRefundDisposition != null } ?: state.refundIdempotencyKey,
                            refundManagerApprovalId = if (isTerminalRefunded) null else pendingRefund?.takeIf { pendingRefundKey != null && pendingRefundDisposition != null }?.managerApprovalId ?: state.refundManagerApprovalId,
                            isRefundOutcomeAmbiguous = if (isTerminalRefunded) false else if (pendingRefundKey != null && pendingRefundDisposition != null) true else state.isRefundOutcomeAmbiguous,
                        )
                    }
                }
                is RepositoryResult.Error -> {
                    if (ServerUnavailabilityClassifier.isServerUnavailable(result) && loader != null) {
                        loadReceiptFromOfflineCache(loader, transactionId, preserveMessage)
                    } else {
                        setReceiptError(result.message)
                    }
                }
                is RepositoryResult.Exception -> {
                    if (ServerUnavailabilityClassifier.isServerUnavailable(result) && loader != null) {
                        loadReceiptFromOfflineCache(loader, transactionId, preserveMessage)
                    } else {
                        setReceiptError("Koneksi bermasalah. Struk gagal dimuat.")
                    }
                }
            }
        }
    }

    private suspend fun loadReceiptFromOfflineCache(
        loader: OfflineTransactionHistoryLoader,
        transactionId: String,
        preserveMessage: Boolean,
    ) {
        when (val offlineDetail = loader.loadDetail(transactionId)) {
            is OfflineReceiptDetailResult.Found -> {
                pendingActionsRestoreJob.join()
                _uiState.update { state ->
                    state.copy(
                        selectedTransaction = offlineDetail.detail,
                        refundResult = offlineDetail.refundResult ?: state.refundResult,
                        isReceiptLoading = false,
                        isOfflineData = !offlineDetail.isLocalUnsynced,
                        offlineDataLabel = offlineDetail.offlineDataLabel,
                        offlineDataCachedAtMillis = offlineDetail.dataCachedAtMillis,
                        isLocalUnsyncedReceipt = offlineDetail.isLocalUnsynced,
                        errorMessage = null,
                        receiptMessage = if (preserveMessage) state.receiptMessage else null,
                    )
                }
            }
            is OfflineReceiptDetailResult.DetailNotCached -> {
                _uiState.update {
                    it.copy(
                        selectedTransaction = null,
                        isReceiptLoading = false,
                        isOfflineData = true,
                        offlineDataLabel = offlineDetail.offlineDataLabel,
                        offlineDataCachedAtMillis = null,
                        isLocalUnsyncedReceipt = false,
                        errorMessage = offlineDetail.message,
                    )
                }
            }
            is OfflineReceiptDetailResult.NotFound -> {
                _uiState.update {
                    it.copy(
                        selectedTransaction = null,
                        isReceiptLoading = false,
                        isOfflineData = true,
                        offlineDataLabel = null,
                        offlineDataCachedAtMillis = null,
                        isLocalUnsyncedReceipt = LocalTransactionRouteId.isLocalUnsyncedId(transactionId),
                        errorMessage = offlineDetail.message,
                    )
                }
            }
        }
    }

    fun showVoidDialog() {
        val currentState = _uiState.value
        if (currentState.isServerActionsDisabled) {
            _uiState.update { it.copy(errorMessage = it.serverActionsDisabledMessage) }
            return
        }
        val transaction = currentState.selectedTransaction ?: return
        if (!transactionActionAccess(actorRole, transaction.status, transaction.type).canVoid) return
        _uiState.update {
            val pendingForSelected = restoredVoid?.takeIf { dto ->
                dto.transactionId == transaction.id && !restoredVoidKey.isNullOrBlank()
            }
            when {
                it.isVoidOutcomeAmbiguous && !it.voidIdempotencyKey.isNullOrBlank() -> it.copy(
                    isVoidDialogOpen = true,
                    voidErrorMessage = null,
                )
                pendingForSelected != null -> {
                    activeVoidCreatedAt = restoredVoidCreatedAt
                    it.copy(
                        isVoidDialogOpen = true,
                        voidReasonInput = pendingForSelected.reason,
                        voidIdempotencyKey = restoredVoidKey,
                        voidManagerApprovalId = pendingForSelected.managerApprovalId,
                        isVoidOutcomeAmbiguous = true,
                        voidErrorMessage = null,
                    )
                }
                else -> it.copy(
                    isVoidDialogOpen = true,
                    voidReasonInput = "",
                    voidIdempotencyKey = if (pendingActionsRestoreJob.isCompleted) {
                        "void-mobile-${idempotencyKeyGenerator()}"
                    } else {
                        null
                    },
                    voidErrorMessage = null,
                )
            }
        }
    }

    fun hideVoidDialog() {
        if (_uiState.value.isSubmittingVoid) return
        _uiState.update {
            it.copy(
                isVoidDialogOpen = false,
                voidReasonInput = if (it.isVoidOutcomeAmbiguous) it.voidReasonInput else "",
                voidIdempotencyKey = if (it.isVoidOutcomeAmbiguous) it.voidIdempotencyKey else null,
                voidErrorMessage = null,
            )
        }
    }

    fun onVoidReasonChanged(value: String) {
        if (_uiState.value.isVoidOutcomeAmbiguous) return
        if (value.length <= 1000) {
            val selectedId = _uiState.value.selectedTransaction?.id
            val pendingSameTransaction = selectedId != null &&
                restoredVoid?.transactionId == selectedId &&
                !restoredVoidKey.isNullOrBlank()
            if (pendingActionsRestoreJob.isCompleted && (restoredVoid != null || restoredVoidKey != null) && !pendingSameTransaction) {
                viewModelScope.launch { clearPersistedVoidState() }
            }
            _uiState.update {
                it.copy(
                    voidReasonInput = value,
                    voidIdempotencyKey = when {
                        pendingSameTransaction -> restoredVoidKey
                        pendingActionsRestoreJob.isCompleted -> "void-mobile-${idempotencyKeyGenerator()}"
                        else -> null
                    },
                    voidErrorMessage = null,
                )
            }
        }
    }

    fun submitVoid() {
        val state = _uiState.value
        if (state.isSubmittingVoid) return
        if (state.isServerActionsDisabled) {
            _uiState.update {
                it.copy(
                    isVoidDialogOpen = false,
                    voidErrorMessage = it.serverActionsDisabledMessage,
                    errorMessage = it.serverActionsDisabledMessage,
                )
            }
            return
        }
        val transaction = state.selectedTransaction ?: return
        if (!transactionActionAccess(actorRole, transaction.status, transaction.type).canVoid) {
            _uiState.update { it.copy(voidErrorMessage = "Status transaksi ini tidak dapat dibatalkan.") }
            return
        }
        val reason = state.voidReasonInput.trim()
        val validationError = validateTransactionVoidReason(reason)
        if (validationError != null) {
            _uiState.update { it.copy(voidErrorMessage = validationError) }
            return
        }
        val access = transactionActionAccess(actorRole, transaction.status, transaction.type)
        if (access.requiresManagerApproval && state.voidManagerApprovalId == null) {
            _uiState.update {
                it.copy(
                    isVoidDialogOpen = false,
                    pendingManagerApprovalAction = ManagerApprovalAction.VOID_TRANSACTION,
                )
            }
            return
        }
        executeVoid(transaction.id, reason, state.voidIdempotencyKey, state.voidManagerApprovalId)
    }

    private fun executeVoid(
        transactionId: String,
        reason: String,
        requestedIdempotencyKey: String?,
        managerApprovalId: String?,
    ) {
        if (_uiState.value.isSubmittingVoid) return
        _uiState.update {
            it.copy(
                isSubmittingVoid = true,
                voidErrorMessage = null,
                pendingManagerApprovalAction = null,
            )
        }
        viewModelScope.launch {
            pendingActionsRestoreJob.join()
            // Satu transaksi hanya dapat di-void penuh satu kali. Selama hasil permintaan sebelumnya
            // untuk transactionId yang sama masih belum pasti, idempotencyKey lama wajib dipakai ulang
            // meskipun alasan atau managerApprovalId berubah (mis. setelah restart / perpanjangan approval).
            val pendingSameTransaction = restoredVoid?.let {
                it.transactionId == transactionId && !restoredVoidKey.isNullOrBlank()
            } == true
            val resolvedKey = if (pendingSameTransaction) {
                activeVoidCreatedAt = restoredVoidCreatedAt
                restoredVoidKey!!
            } else {
                val candidate = requestedIdempotencyKey ?: "void-mobile-${idempotencyKeyGenerator()}"
                if (candidate != restoredVoidKey) {
                    activeVoidCreatedAt = null
                }
                candidate
            }
            val resolvedApprovalId = managerApprovalId ?: restoredVoid?.takeIf { pendingSameTransaction }?.managerApprovalId
            val pendingDto = PersistedCashierVoidPending(
                transactionId = transactionId,
                reason = reason,
                managerApprovalId = resolvedApprovalId,
            )
            _uiState.update {
                it.copy(
                    voidIdempotencyKey = resolvedKey,
                    voidManagerApprovalId = resolvedApprovalId,
                )
            }
            val persistedInFlight = persistPendingVoid(pendingDto, resolvedKey, PendingSubmissionStatus.IN_FLIGHT)
            if (!persistedInFlight) {
                _uiState.update {
                    it.copy(
                        isSubmittingVoid = false,
                        isVoidDialogOpen = true,
                        voidErrorMessage = UserFacingErrorMapper.message(),
                    )
                }
                return@launch
            }

            when (
                val result = repository.voidTransaction(
                    transactionId,
                    reason,
                    resolvedKey,
                    resolvedApprovalId,
                )
            ) {
                is RepositoryResult.Success -> {
                    clearPersistedVoidState()
                    openDrawerToReturnCash(transactionId)
                    syncLocalTransactionStatus(transactionId, "VOIDED")
                    _uiState.update { state ->
                        val updated = state.withTerminalStatusLocally(transactionId, "VOIDED")
                        updated.copy(
                            isSubmittingVoid = false,
                            isVoidDialogOpen = false,
                            voidIdempotencyKey = null,
                            voidManagerApprovalId = null,
                            isVoidOutcomeAmbiguous = false,
                            receiptMessage = if (result.data.idempotentReplay) {
                                "Void sebelumnya sudah berhasil."
                            } else {
                                "Transaksi berhasil dibatalkan."
                            },
                        )
                    }
                    loadReceipt(transactionId, preserveMessage = true)
                    loadTransactions(_uiState.value.page)
                }
                is RepositoryResult.Error -> {
                    if (isTransactionAlreadyVoidedError(result.code, result.details)) {
                        clearPersistedVoidState()
                        syncLocalTransactionStatus(transactionId, "VOIDED")
                        transactionHistoryCacheStore?.updateStatus(transactionId, "VOIDED")
                        _uiState.update { state ->
                            val updated = state.withTerminalStatusLocally(transactionId, "VOIDED")
                            updated.copy(
                                isSubmittingVoid = false,
                                isVoidDialogOpen = false,
                                voidIdempotencyKey = null,
                                voidManagerApprovalId = null,
                                isVoidOutcomeAmbiguous = false,
                                voidErrorMessage = null,
                                receiptMessage = transactionActionErrorMessage(TRANSACTION_ALREADY_VOIDED, result.message),
                            )
                        }
                        loadReceipt(transactionId, preserveMessage = true)
                        loadTransactions(_uiState.value.page)
                        return@launch
                    }
                    if (isTransactionActionIdempotencyConflictError(result.code)) {
                        val latestResult = repository.getTransactionById(transactionId)
                        if (latestResult is RepositoryResult.Success &&
                            latestResult.data.status.equals("VOIDED", ignoreCase = true)
                        ) {
                            clearPersistedVoidState()
                            syncLocalTransactionStatus(transactionId, latestResult.data.status)
                            _uiState.update { state ->
                                val updated = state.withTerminalStatusLocally(transactionId, latestResult.data.status)
                                updated.copy(
                                    selectedTransaction = latestResult.data,
                                    isSubmittingVoid = false,
                                    isVoidDialogOpen = false,
                                    voidIdempotencyKey = null,
                                    voidManagerApprovalId = null,
                                    isVoidOutcomeAmbiguous = false,
                                    voidErrorMessage = null,
                                    receiptMessage = transactionActionErrorMessage(TRANSACTION_ALREADY_VOIDED, result.message),
                                )
                            }
                            loadTransactions(_uiState.value.page)
                            return@launch
                        }
                        clearPersistedVoidState()
                        _uiState.update {
                            it.copy(
                                isSubmittingVoid = false,
                                isVoidDialogOpen = true,
                                voidIdempotencyKey = null,
                                voidManagerApprovalId = null,
                                isVoidOutcomeAmbiguous = false,
                                voidErrorMessage = transactionActionErrorMessage(result.code, result.message),
                            )
                        }
                        return@launch
                    }
                    val approvalInvalid = requiresNewActionApproval(result.code)
                    val ambiguous = isAmbiguousTransactionActionError(result.code)
                    val keepPendingKey = ambiguous || approvalInvalid
                    if (keepPendingKey) {
                        val dtoToSave = pendingDto.copy(
                            managerApprovalId = if (approvalInvalid) null else resolvedApprovalId
                        )
                        persistPendingVoid(dtoToSave, resolvedKey, PendingSubmissionStatus.AMBIGUOUS)
                    } else {
                        clearPersistedVoidState()
                    }
                    _uiState.update {
                        it.copy(
                            isSubmittingVoid = false,
                            isVoidDialogOpen = true,
                            voidIdempotencyKey = if (keepPendingKey) resolvedKey else null,
                            voidManagerApprovalId = if (approvalInvalid) null else it.voidManagerApprovalId,
                            isVoidOutcomeAmbiguous = keepPendingKey,
                            voidErrorMessage = transactionActionErrorMessage(result.code, result.message),
                        )
                    }
                }
                is RepositoryResult.Exception -> {
                    persistPendingVoid(pendingDto, resolvedKey, PendingSubmissionStatus.AMBIGUOUS)
                    _uiState.update {
                        it.copy(
                            isSubmittingVoid = false,
                            isVoidDialogOpen = true,
                            isVoidOutcomeAmbiguous = true,
                            voidErrorMessage = "Status void belum dapat dipastikan. Tekan konfirmasi lagi untuk memeriksa request yang sama.",
                        )
                    }
                }
            }
        }
    }

    fun showRefundDialog() {
        val currentState = _uiState.value
        if (currentState.isServerActionsDisabled) {
            _uiState.update { it.copy(errorMessage = it.serverActionsDisabledMessage) }
            return
        }
        val transaction = currentState.selectedTransaction ?: return
        if (!transactionActionAccess(actorRole, transaction.status, transaction.type).canRefund) return
        _uiState.update {
            val pendingForSelected = restoredRefund?.takeIf { dto ->
                dto.transactionId == transaction.id && !restoredRefundKey.isNullOrBlank()
            }
            val restoredDisposition = pendingForSelected?.let { dto ->
                RefundDisposition.entries.firstOrNull { d ->
                    d.name.equals(dto.dispositionName.trim(), ignoreCase = true)
                }
            }
            when {
                it.isRefundOutcomeAmbiguous && !it.refundIdempotencyKey.isNullOrBlank() -> it.copy(
                    isRefundDialogOpen = true,
                    refundErrorMessage = null,
                )
                pendingForSelected != null && restoredDisposition != null -> {
                    activeRefundCreatedAt = restoredRefundCreatedAt
                    it.copy(
                        isRefundDialogOpen = true,
                        refundReasonInput = pendingForSelected.reason,
                        refundDisposition = restoredDisposition,
                        refundIdempotencyKey = restoredRefundKey,
                        refundManagerApprovalId = pendingForSelected.managerApprovalId,
                        isRefundOutcomeAmbiguous = true,
                        refundErrorMessage = null,
                    )
                }
                else -> it.copy(
                    isRefundDialogOpen = true,
                    refundReasonInput = "",
                    refundDisposition = RefundDisposition.RETURN_TO_STOCK,
                    refundIdempotencyKey = if (pendingActionsRestoreJob.isCompleted) {
                        "refund-mobile-${idempotencyKeyGenerator()}"
                    } else {
                        null
                    },
                    refundErrorMessage = null,
                )
            }
        }
    }

    fun hideRefundDialog() {
        if (_uiState.value.isSubmittingRefund) return
        _uiState.update {
            it.copy(
                isRefundDialogOpen = false,
                refundReasonInput = if (it.isRefundOutcomeAmbiguous) it.refundReasonInput else "",
                refundIdempotencyKey = if (it.isRefundOutcomeAmbiguous) it.refundIdempotencyKey else null,
                refundErrorMessage = null,
            )
        }
    }

    fun onRefundReasonChanged(value: String) {
        if (_uiState.value.isRefundOutcomeAmbiguous) return
        if (value.length <= 1000) {
            val selectedId = _uiState.value.selectedTransaction?.id
            val pendingSameTransaction = selectedId != null &&
                restoredRefund?.transactionId == selectedId &&
                !restoredRefundKey.isNullOrBlank()
            if (pendingActionsRestoreJob.isCompleted && (restoredRefund != null || restoredRefundKey != null) && !pendingSameTransaction) {
                viewModelScope.launch { clearPersistedRefundState() }
            }
            _uiState.update {
                it.copy(
                    refundReasonInput = value,
                    refundIdempotencyKey = when {
                        pendingSameTransaction -> restoredRefundKey
                        pendingActionsRestoreJob.isCompleted -> "refund-mobile-${idempotencyKeyGenerator()}"
                        else -> null
                    },
                    refundErrorMessage = null,
                )
            }
        }
    }

    fun onRefundDispositionChanged(disposition: RefundDisposition) {
        if (_uiState.value.isRefundOutcomeAmbiguous) return
        val selectedId = _uiState.value.selectedTransaction?.id
        val pendingSameTransaction = selectedId != null &&
            restoredRefund?.transactionId == selectedId &&
            !restoredRefundKey.isNullOrBlank()
        if (pendingActionsRestoreJob.isCompleted && (restoredRefund != null || restoredRefundKey != null) && !pendingSameTransaction) {
            viewModelScope.launch { clearPersistedRefundState() }
        }
        _uiState.update {
            it.copy(
                refundDisposition = disposition,
                refundIdempotencyKey = when {
                    pendingSameTransaction -> restoredRefundKey
                    pendingActionsRestoreJob.isCompleted -> "refund-mobile-${idempotencyKeyGenerator()}"
                    else -> null
                },
                refundErrorMessage = null,
            )
        }
    }

    fun submitRefund() {
        val state = _uiState.value
        if (state.isSubmittingRefund) return
        if (state.isServerActionsDisabled) {
            _uiState.update {
                it.copy(
                    isRefundDialogOpen = false,
                    refundErrorMessage = it.serverActionsDisabledMessage,
                    errorMessage = it.serverActionsDisabledMessage,
                )
            }
            return
        }
        val transaction = state.selectedTransaction ?: return
        if (!transactionActionAccess(actorRole, transaction.status, transaction.type).canRefund) {
            _uiState.update { it.copy(refundErrorMessage = "Status transaksi ini tidak dapat direfund.") }
            return
        }
        val reason = state.refundReasonInput.trim()
        val validationError = validateTransactionRefundReason(reason)
        if (validationError != null) {
            _uiState.update { it.copy(refundErrorMessage = validationError) }
            return
        }
        val access = transactionActionAccess(actorRole, transaction.status, transaction.type)
        if (access.requiresManagerApproval && state.refundManagerApprovalId == null) {
            _uiState.update {
                it.copy(
                    isRefundDialogOpen = false,
                    pendingManagerApprovalAction = ManagerApprovalAction.REFUND_TRANSACTION,
                )
            }
            return
        }
        executeRefund(
            transactionId = transaction.id,
            reason = reason,
            disposition = state.refundDisposition,
            requestedIdempotencyKey = state.refundIdempotencyKey,
            managerApprovalId = state.refundManagerApprovalId,
        )
    }

    /** Pembatalan dan refund oleh kasir mengembalikan uang dari laci shift-nya; yang dilakukan pemilik terjadi di luar laci kasir. */
    private fun openDrawerToReturnCash(transactionId: String) {
        val receipt = _uiState.value.selectedTransaction?.takeIf { it.id == transactionId } ?: return
        if (actorRole.equals("KASIR", ignoreCase = true) && receipt.hasCashReceived()) onCashReturned()
    }

    private fun executeRefund(
        transactionId: String,
        reason: String,
        disposition: RefundDisposition,
        requestedIdempotencyKey: String?,
        managerApprovalId: String?,
    ) {
        if (_uiState.value.isSubmittingRefund) return
        _uiState.update {
            it.copy(
                isSubmittingRefund = true,
                refundErrorMessage = null,
                pendingManagerApprovalAction = null,
            )
        }
        viewModelScope.launch {
            pendingActionsRestoreJob.join()
            // Satu transaksi hanya dapat direfund penuh satu kali (uq_transaction_refund_transaction).
            // Selama hasil permintaan sebelumnya untuk transactionId yang sama masih belum pasti,
            // idempotencyKey lama wajib dipakai ulang meskipun alasan, disposisi, atau managerApprovalId
            // berubah (mis. setelah tutup paksa/restart atau saat meminta manager approval baru).
            // CATATAN: Jika kelak fitur refund sebagian (partial refund) ditambahkan, aturan reuse per
            // transactionId ini wajib ditinjau ulang agar tidak mencampur dua refund berbeda.
            val pendingSameTransaction = restoredRefund?.let {
                it.transactionId == transactionId && !restoredRefundKey.isNullOrBlank()
            } == true
            val resolvedKey = if (pendingSameTransaction) {
                activeRefundCreatedAt = restoredRefundCreatedAt
                restoredRefundKey!!
            } else {
                val candidate = requestedIdempotencyKey ?: "refund-mobile-${idempotencyKeyGenerator()}"
                if (candidate != restoredRefundKey) {
                    activeRefundCreatedAt = null
                }
                candidate
            }
            val resolvedApprovalId = managerApprovalId ?: restoredRefund?.takeIf { pendingSameTransaction }?.managerApprovalId
            val pendingDto = PersistedCashierRefundPending(
                transactionId = transactionId,
                reason = reason,
                dispositionName = disposition.name,
                managerApprovalId = resolvedApprovalId,
            )
            _uiState.update {
                it.copy(
                    refundIdempotencyKey = resolvedKey,
                    refundManagerApprovalId = resolvedApprovalId,
                )
            }
            val persistedInFlight = persistPendingRefund(pendingDto, resolvedKey, PendingSubmissionStatus.IN_FLIGHT)
            if (!persistedInFlight) {
                _uiState.update {
                    it.copy(
                        isSubmittingRefund = false,
                        isRefundDialogOpen = true,
                        refundErrorMessage = UserFacingErrorMapper.message(),
                    )
                }
                return@launch
            }

            when (
                val result = repository.refundTransaction(
                    id = transactionId,
                    reason = reason,
                    disposition = disposition,
                    idempotencyKey = resolvedKey,
                    managerApprovalId = resolvedApprovalId,
                )
            ) {
                is RepositoryResult.Success -> {
                    clearPersistedRefundState()
                    openDrawerToReturnCash(transactionId)
                    syncLocalTransactionStatus(transactionId, "REFUNDED")
                    _uiState.update { state ->
                        val updated = state.withTerminalStatusLocally(transactionId, "REFUNDED")
                        updated.copy(
                            isSubmittingRefund = false,
                            isRefundDialogOpen = false,
                            refundIdempotencyKey = null,
                            refundManagerApprovalId = null,
                            isRefundOutcomeAmbiguous = false,
                            refundResult = result.data,
                            receiptMessage = if (result.data.idempotentReplay) {
                                "Refund sebelumnya sudah berhasil."
                            } else {
                                "Refund transaksi berhasil."
                            },
                        )
                    }
                    loadReceipt(transactionId, preserveMessage = true)
                    loadTransactions(_uiState.value.page)
                }
                is RepositoryResult.Error -> {
                    if (isTransactionAlreadyRefundedError(result.code, result.details)) {
                        clearPersistedRefundState()
                        syncLocalTransactionStatus(transactionId, "REFUNDED")
                        transactionHistoryCacheStore?.updateStatus(transactionId, "REFUNDED")
                        _uiState.update { state ->
                            val updated = state.withTerminalStatusLocally(transactionId, "REFUNDED")
                            updated.copy(
                                isSubmittingRefund = false,
                                isRefundDialogOpen = false,
                                refundIdempotencyKey = null,
                                refundManagerApprovalId = null,
                                isRefundOutcomeAmbiguous = false,
                                refundErrorMessage = null,
                                receiptMessage = transactionActionErrorMessage(TRANSACTION_ALREADY_REFUNDED, result.message),
                            )
                        }
                        loadReceipt(transactionId, preserveMessage = true)
                        loadTransactions(_uiState.value.page)
                        return@launch
                    }
                    if (isTransactionActionIdempotencyConflictError(result.code)) {
                        val latestResult = repository.getTransactionById(transactionId)
                        if (latestResult is RepositoryResult.Success &&
                            latestResult.data.status.equals("REFUNDED", ignoreCase = true)
                        ) {
                            clearPersistedRefundState()
                            syncLocalTransactionStatus(transactionId, latestResult.data.status)
                            _uiState.update { state ->
                                val updated = state.withTerminalStatusLocally(transactionId, latestResult.data.status)
                                updated.copy(
                                    selectedTransaction = latestResult.data,
                                    isSubmittingRefund = false,
                                    isRefundDialogOpen = false,
                                    refundIdempotencyKey = null,
                                    refundManagerApprovalId = null,
                                    isRefundOutcomeAmbiguous = false,
                                    refundErrorMessage = null,
                                    receiptMessage = transactionActionErrorMessage(TRANSACTION_ALREADY_REFUNDED, result.message),
                                )
                            }
                            loadTransactions(_uiState.value.page)
                            return@launch
                        }
                        clearPersistedRefundState()
                        _uiState.update {
                            it.copy(
                                isSubmittingRefund = false,
                                isRefundDialogOpen = true,
                                refundIdempotencyKey = null,
                                refundManagerApprovalId = null,
                                isRefundOutcomeAmbiguous = false,
                                refundErrorMessage = transactionActionErrorMessage(result.code, result.message),
                            )
                        }
                        return@launch
                    }
                    val approvalInvalid = requiresNewActionApproval(result.code)
                    val ambiguous = isAmbiguousTransactionActionError(result.code)
                    val keepPendingKey = ambiguous || approvalInvalid
                    if (keepPendingKey) {
                        val dtoToSave = pendingDto.copy(
                            managerApprovalId = if (approvalInvalid) null else resolvedApprovalId
                        )
                        persistPendingRefund(dtoToSave, resolvedKey, PendingSubmissionStatus.AMBIGUOUS)
                    } else {
                        clearPersistedRefundState()
                    }
                    _uiState.update {
                        it.copy(
                            isSubmittingRefund = false,
                            isRefundDialogOpen = true,
                            refundIdempotencyKey = if (keepPendingKey) resolvedKey else null,
                            refundManagerApprovalId = if (approvalInvalid) null else it.refundManagerApprovalId,
                            isRefundOutcomeAmbiguous = keepPendingKey,
                            refundErrorMessage = transactionActionErrorMessage(result.code, result.message),
                        )
                    }
                }
                is RepositoryResult.Exception -> {
                    persistPendingRefund(pendingDto, resolvedKey, PendingSubmissionStatus.AMBIGUOUS)
                    _uiState.update {
                        it.copy(
                            isSubmittingRefund = false,
                            isRefundDialogOpen = true,
                            isRefundOutcomeAmbiguous = true,
                            refundErrorMessage = "Status refund belum dapat dipastikan. Tekan konfirmasi lagi untuk memeriksa request yang sama.",
                        )
                    }
                }
            }
        }
    }

    private suspend fun persistPendingVoid(
        dto: PersistedCashierVoidPending,
        idempotencyKey: String,
        status: PendingSubmissionStatus
    ): Boolean {
        val store = pendingSubmissionStore ?: return true
        val now = clockMillis()
        val createdAt = if (restoredVoidKey == idempotencyKey || activeVoidCreatedAt != null) {
            activeVoidCreatedAt ?: now
        } else {
            now
        }
        val saved = store.save(
            PendingSubmissionRecord(
                scope = PendingSubmissionScopes.CASHIER_VOID,
                idempotencyKey = idempotencyKey,
                intentJson = CashierPayDebtPersistenceJson.encodeToString(dto),
                payloadJson = null,
                status = status,
                createdAt = createdAt,
                updatedAt = now
            )
        )
        if (saved) {
            activeVoidCreatedAt = createdAt
            restoredVoid = dto
            restoredVoidKey = idempotencyKey
            restoredVoidCreatedAt = createdAt
        }
        return saved
    }

    private suspend fun clearPersistedVoidState() {
        restoredVoid = null
        restoredVoidKey = null
        restoredVoidCreatedAt = null
        activeVoidCreatedAt = null
        pendingSubmissionStore?.clear(PendingSubmissionScopes.CASHIER_VOID)
    }

    private suspend fun persistPendingRefund(
        dto: PersistedCashierRefundPending,
        idempotencyKey: String,
        status: PendingSubmissionStatus
    ): Boolean {
        val store = pendingSubmissionStore ?: return true
        val now = clockMillis()
        val createdAt = if (restoredRefundKey == idempotencyKey || activeRefundCreatedAt != null) {
            activeRefundCreatedAt ?: now
        } else {
            now
        }
        val saved = store.save(
            PendingSubmissionRecord(
                scope = PendingSubmissionScopes.CASHIER_REFUND,
                idempotencyKey = idempotencyKey,
                intentJson = CashierPayDebtPersistenceJson.encodeToString(dto),
                payloadJson = null,
                status = status,
                createdAt = createdAt,
                updatedAt = now
            )
        )
        if (saved) {
            activeRefundCreatedAt = createdAt
            restoredRefund = dto
            restoredRefundKey = idempotencyKey
            restoredRefundCreatedAt = createdAt
        }
        return saved
    }

    private suspend fun clearPersistedRefundState() {
        restoredRefund = null
        restoredRefundKey = null
        restoredRefundCreatedAt = null
        activeRefundCreatedAt = null
        pendingSubmissionStore?.clear(PendingSubmissionScopes.CASHIER_REFUND)
    }

    fun onManagerApprovalGranted(grant: ManagerApprovalGrant) {
        val state = _uiState.value
        val transaction = state.selectedTransaction ?: return
        val expectedAction = state.pendingManagerApprovalAction ?: return
        val error = validateActionApproval(expectedAction, transaction, grant)
        if (error != null) {
            _uiState.update {
                it.copy(
                    pendingManagerApprovalAction = null,
                    isVoidDialogOpen = expectedAction == ManagerApprovalAction.VOID_TRANSACTION,
                    isRefundDialogOpen = expectedAction == ManagerApprovalAction.REFUND_TRANSACTION,
                    voidErrorMessage = error.takeIf { expectedAction == ManagerApprovalAction.VOID_TRANSACTION },
                    refundErrorMessage = error.takeIf { expectedAction == ManagerApprovalAction.REFUND_TRANSACTION },
                )
            }
            return
        }
        when (expectedAction) {
            ManagerApprovalAction.VOID_TRANSACTION -> {
                _uiState.update {
                    it.copy(voidManagerApprovalId = grant.approvalId, pendingManagerApprovalAction = null)
                }
                submitVoid()
            }
            ManagerApprovalAction.REFUND_TRANSACTION -> {
                _uiState.update {
                    it.copy(refundManagerApprovalId = grant.approvalId, pendingManagerApprovalAction = null)
                }
                submitRefund()
            }
            ManagerApprovalAction.DISCOUNT_OVERRIDE -> {
                _uiState.update {
                    it.copy(
                        pendingManagerApprovalAction = null,
                        errorMessage = "Persetujuan diskon tidak dapat digunakan untuk Void atau Refund.",
                    )
                }
            }
        }
    }

    fun cancelManagerApproval() {
        val action = _uiState.value.pendingManagerApprovalAction ?: return
        _uiState.update {
            it.copy(
                pendingManagerApprovalAction = null,
                isVoidDialogOpen = action == ManagerApprovalAction.VOID_TRANSACTION,
                isRefundDialogOpen = action == ManagerApprovalAction.REFUND_TRANSACTION,
            )
        }
    }

    private fun setListError(message: String) {
        _uiState.update { state ->
            state.copy(isLoading = false, errorMessage = message)
        }
    }

    private fun setReceiptError(message: String) {
        _uiState.update { state ->
            state.copy(
                isReceiptLoading = false,
                isOfflineData = false,
                offlineDataLabel = null,
                errorMessage = message,
            )
        }
    }

    private fun currentDateRange(): Pair<LocalDate, LocalDate> {
        val state = _uiState.value
        val endDate = (state.endDate ?: state.selectedDate)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: businessToday()
        val startDate = (state.startDate ?: state.selectedDate)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: endDate
        return startDate to endDate
    }

    private fun shiftRange(daysDirection: Int) {
        val (startDate, endDate) = currentDateRange()
        val rangeLength = ChronoUnit.DAYS.between(startDate, endDate).coerceAtLeast(0) + 1
        val shiftedStart = startDate.plusDays(rangeLength * daysDirection)
        val shiftedEnd = endDate.plusDays(rangeLength * daysDirection)
        setDateRange(shiftedStart.toString(), shiftedEnd.toString(), null)
    }

    fun showPayDebtDialog() {
        val currentState = _uiState.value
        if (currentState.isServerActionsDisabled) {
            _uiState.update { it.copy(errorMessage = it.serverActionsDisabledMessage) }
            return
        }
        _uiState.update { state ->
            val selectedId = state.selectedTransaction?.id
            val pendingForSelected = restoredPayDebt?.takeIf {
                selectedId != null && it.transactionId == selectedId && !restoredPayDebtKey.isNullOrBlank()
            }
            if (state.isPayDebtOutcomeAmbiguous && !state.payDebtIdempotencyKey.isNullOrBlank()) {
                state.copy(
                    isPayDebtDialogOpen = true,
                    payDebtError = null,
                )
            } else if (pendingForSelected != null) {
                lastSubmittedPayDebtFingerprint = pendingForSelected.fingerprint
                activePayDebtCreatedAt = restoredPayDebtCreatedAt
                state.copy(
                    isPayDebtDialogOpen = true,
                    payDebtAmountInput = pendingForSelected.amountInput,
                    payDebtMethodInput = pendingForSelected.method,
                    payDebtIdempotencyKey = restoredPayDebtKey,
                    isPayDebtOutcomeAmbiguous = true,
                    payDebtError = null,
                )
            } else {
                lastSubmittedPayDebtFingerprint = null
                val sisa = state.selectedTransaction?.remainingAmount()?.toWholeRupiahInputText() ?: ""
                state.copy(
                    isPayDebtDialogOpen = true,
                    payDebtAmountInput = sisa,
                    payDebtMethodInput = "TUNAI",
                    payDebtIdempotencyKey = idempotencyKeyGenerator(),
                    isPayDebtOutcomeAmbiguous = false,
                    payDebtError = null,
                )
            }
        }
    }

    fun hidePayDebtDialog() {
        if (_uiState.value.isSubmittingDebt) return
        _uiState.update {
            if (it.isPayDebtOutcomeAmbiguous) {
                it.copy(
                    isPayDebtDialogOpen = false,
                    payDebtError = null,
                )
            } else {
                lastSubmittedPayDebtFingerprint = null
                it.copy(
                    isPayDebtDialogOpen = false,
                    payDebtIdempotencyKey = null,
                    payDebtError = null,
                )
            }
        }
    }

    fun onPayDebtAmountChanged(value: String) {
        if (_uiState.value.isSubmittingDebt) return
        val filtered = sanitizeWholeRupiahInput(value)
        _uiState.update { state ->
            val rotated = rotatePayDebtKeyIfIntentChanged(
                state = state,
                nextAmountInput = filtered,
                nextMethod = state.payDebtMethodInput,
            )
            rotated.copy(payDebtAmountInput = filtered, payDebtError = null)
        }
    }

    fun onPayDebtMethodChanged(method: String) {
        if (_uiState.value.isSubmittingDebt) return
        _uiState.update { state ->
            val rotated = rotatePayDebtKeyIfIntentChanged(
                state = state,
                nextAmountInput = state.payDebtAmountInput,
                nextMethod = method,
            )
            rotated.copy(payDebtMethodInput = method, payDebtError = null)
        }
    }

    fun payDebt() {
        val state = _uiState.value
        if (state.isSubmittingDebt) return
        if (state.isServerActionsDisabled) {
            _uiState.update {
                it.copy(
                    isPayDebtDialogOpen = false,
                    payDebtError = it.serverActionsDisabledMessage,
                    errorMessage = it.serverActionsDisabledMessage,
                )
            }
            return
        }
        val selected = state.selectedTransaction ?: return
        val transactionId = selected.id
        val amount = parseWholeRupiahOrExactRemainingInput(
            state.payDebtAmountInput,
            selected.remainingAmount()
        )
        if (amount == null || amount <= java.math.BigDecimal.ZERO) {
            _uiState.update { it.copy(payDebtError = "Nominal bayar tidak valid") }
            return
        }
        val fingerprint = buildPayDebtFingerprint(transactionId, amount, state.payDebtMethodInput)

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSubmittingDebt = true,
                    payDebtError = null,
                    errorMessage = null,
                    receiptMessage = null,
                )
            }
            pendingActionsRestoreJob.join()
            val pendingMatches = restoredPayDebt?.let {
                it.transactionId == transactionId && it.fingerprint == fingerprint && !restoredPayDebtKey.isNullOrBlank()
            } == true
            val idempotencyKey = when {
                lastSubmittedPayDebtFingerprint != null && lastSubmittedPayDebtFingerprint != fingerprint -> {
                    activePayDebtCreatedAt = null
                    idempotencyKeyGenerator()
                }
                pendingMatches && (state.payDebtIdempotencyKey == null || lastSubmittedPayDebtFingerprint == null) -> {
                    activePayDebtCreatedAt = restoredPayDebtCreatedAt
                    restoredPayDebtKey!!
                }
                else -> state.payDebtIdempotencyKey ?: idempotencyKeyGenerator()
            }
            val prevLastFingerprint = lastSubmittedPayDebtFingerprint
            val prevActiveCreatedAt = activePayDebtCreatedAt
            lastSubmittedPayDebtFingerprint = fingerprint
            val pendingDto = PersistedCashierPayDebtPending(
                transactionId = transactionId,
                amountInput = state.payDebtAmountInput,
                method = state.payDebtMethodInput,
                fingerprint = fingerprint
            )
            _uiState.update { it.copy(payDebtIdempotencyKey = idempotencyKey) }
            val persistedInFlight = persistPendingPayDebt(pendingDto, idempotencyKey, PendingSubmissionStatus.IN_FLIGHT)
            if (!persistedInFlight) {
                lastSubmittedPayDebtFingerprint = prevLastFingerprint
                activePayDebtCreatedAt = prevActiveCreatedAt
                _uiState.update {
                    it.copy(
                        isSubmittingDebt = false,
                        payDebtError = UserFacingErrorMapper.message(),
                        errorMessage = UserFacingErrorMapper.message(),
                    )
                }
                return@launch
            }

            when (val result = repository.payTransactionDebt(transactionId, amount, state.payDebtMethodInput, idempotencyKey)) {
                is RepositoryResult.Success -> {
                    clearPersistedPayDebtState()
                    lastSubmittedPayDebtFingerprint = null
                    _uiState.update {
                        it.copy(
                            isSubmittingDebt = false,
                            isPayDebtDialogOpen = false,
                            payDebtIdempotencyKey = null,
                            isPayDebtOutcomeAmbiguous = false,
                            payDebtError = null,
                            selectedTransaction = result.data,
                            receiptMessage = "Pelunasan berhasil disimpan",
                        )
                    }
                    // Refresh history transactions silently
                    loadTransactions(_uiState.value.page)
                }
                is RepositoryResult.Error -> {
                    val ambiguous = isAmbiguousTransactionActionError(result.code)
                    if (ambiguous) {
                        persistPendingPayDebt(pendingDto, idempotencyKey, PendingSubmissionStatus.AMBIGUOUS)
                    } else {
                        clearPersistedPayDebtState()
                    }
                    _uiState.update {
                        it.copy(
                            isSubmittingDebt = false,
                            isPayDebtOutcomeAmbiguous = ambiguous,
                            payDebtError = result.message,
                            errorMessage = result.message,
                        )
                    }
                }
                is RepositoryResult.Exception -> {
                    persistPendingPayDebt(pendingDto, idempotencyKey, PendingSubmissionStatus.AMBIGUOUS)
                    val fallback = "Gagal memproses pelunasan"
                    _uiState.update {
                        it.copy(
                            isSubmittingDebt = false,
                            isPayDebtOutcomeAmbiguous = true,
                            payDebtError = fallback,
                            errorMessage = fallback,
                        )
                    }
                }
            }
        }
    }

    private suspend fun persistPendingPayDebt(
        dto: PersistedCashierPayDebtPending,
        idempotencyKey: String,
        status: PendingSubmissionStatus
    ): Boolean {
        val store = pendingSubmissionStore ?: return true
        val now = clockMillis()
        val createdAt = if (restoredPayDebtKey == idempotencyKey || activePayDebtCreatedAt != null) {
            activePayDebtCreatedAt ?: now
        } else {
            now
        }
        val saved = store.save(
            PendingSubmissionRecord(
                scope = PendingSubmissionScopes.CASHIER_PAY_DEBT,
                idempotencyKey = idempotencyKey,
                intentJson = CashierPayDebtPersistenceJson.encodeToString(dto),
                payloadJson = null,
                status = status,
                createdAt = createdAt,
                updatedAt = now
            )
        )
        if (saved) {
            activePayDebtCreatedAt = createdAt
            restoredPayDebt = dto
            restoredPayDebtKey = idempotencyKey
            restoredPayDebtCreatedAt = createdAt
        }
        return saved
    }

    private suspend fun clearPersistedPayDebtState() {
        restoredPayDebt = null
        restoredPayDebtKey = null
        restoredPayDebtCreatedAt = null
        activePayDebtCreatedAt = null
        pendingSubmissionStore?.clear(PendingSubmissionScopes.CASHIER_PAY_DEBT)
    }

    private fun rotatePayDebtKeyIfIntentChanged(
        state: CashierTransactionHistoryUiState,
        nextAmountInput: String,
        nextMethod: String,
    ): CashierTransactionHistoryUiState {
        val previousFingerprint = lastSubmittedPayDebtFingerprint ?: return state
        val selected = state.selectedTransaction ?: return state
        val parsedAmount = parseWholeRupiahOrExactRemainingInput(nextAmountInput, selected.remainingAmount())
        val nextFingerprint = if (parsedAmount != null) {
            buildPayDebtFingerprint(selected.id, parsedAmount, nextMethod)
        } else {
            "${selected.id}|RAW:${nextAmountInput.trim()}|${nextMethod.trim().uppercase()}"
        }
        return if (nextFingerprint != previousFingerprint) {
            lastSubmittedPayDebtFingerprint = null
            restoredPayDebt = null
            restoredPayDebtKey = null
            restoredPayDebtCreatedAt = null
            activePayDebtCreatedAt = null
            pendingSubmissionStore?.let { store ->
                viewModelScope.launch { store.clear(PendingSubmissionScopes.CASHIER_PAY_DEBT) }
            }
            state.copy(
                payDebtIdempotencyKey = idempotencyKeyGenerator(),
                isPayDebtOutcomeAmbiguous = false,
            )
        } else {
            state
        }
    }

    private fun buildPayDebtFingerprint(
        transactionId: String,
        amount: java.math.BigDecimal,
        method: String,
    ): String {
        return "$transactionId|${amount.stripTrailingZeros().toPlainString()}|${method.trim().uppercase()}"
    }

    fun clearFeedback() {
        _uiState.update { it.copy(errorMessage = null, receiptMessage = null) }
    }

    private suspend fun syncLocalTransactionStatus(serverId: String, status: String) {
        val dao = transactionDao ?: return
        val normalizedStatus = status.trim().uppercase()
        if (normalizedStatus.isBlank()) return
        runSuspendCatching {
            dao.updateStatusByServerId(
                serverId = serverId,
                status = normalizedStatus,
                updatedAt = clockMillis(),
            )
        }
    }

    private suspend fun syncLocalTransactionStatuses(transactions: List<CashTransaction>) {
        val dao = transactionDao ?: return
        val now = clockMillis()
        for (tx in transactions) {
            val normalizedStatus = tx.status.trim().uppercase()
            if (normalizedStatus.isBlank()) continue
            runSuspendCatching {
                dao.updateStatusByServerId(
                    serverId = tx.id,
                    status = normalizedStatus,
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

    private fun CashierTransactionHistoryUiState.withTerminalStatusLocally(
        transactionId: String,
        terminalStatus: String,
    ): CashierTransactionHistoryUiState {
        val updatedSelected = selectedTransaction?.takeIf { it.id == transactionId }
            ?.copy(status = terminalStatus)
            ?: selectedTransaction
        val updatedTransactions = if (transactions.any { it.id == transactionId }) {
            transactions.map { tx ->
                if (tx.id == transactionId) tx.copy(status = terminalStatus) else tx
            }
        } else {
            transactions
        }
        return copy(
            selectedTransaction = updatedSelected,
            transactions = updatedTransactions,
        )
    }

    companion object {
        fun factory(
            repository: CashReconciliationRepository,
            transactionDao: TransactionDao? = null,
            offlineSyncActions: OfflineSyncActions? = null,
            actorRole: String = "KASIR",
            pendingSubmissionStore: PendingSubmissionStore? = null,
            offlineHistoryLoader: OfflineTransactionHistoryLoader? = null,
            transactionHistoryCacheStore: TransactionHistoryCacheStore? = null,
            offlineStatusRepository: OfflineStatusRepository? = null,
            ownerUserIdProvider: (() -> String?)? = null,
            businessZoneProvider: () -> ZoneId = { DEFAULT_BUSINESS_ZONE },
            onCashReturned: () -> Unit = {},
        ): ViewModelProvider.Factory {
            return viewModelFactory {
                CashierTransactionHistoryViewModel(
                    repository = repository,
                    transactionDao = transactionDao,
                    offlineSyncActions = offlineSyncActions,
                    actorRole = actorRole,
                    pendingSubmissionStore = pendingSubmissionStore,
                    offlineHistoryLoader = offlineHistoryLoader,
                    transactionHistoryCacheStore = transactionHistoryCacheStore,
                    offlineStatusRepository = offlineStatusRepository,
                    ownerUserIdProvider = ownerUserIdProvider,
                    businessZoneProvider = businessZoneProvider,
                    onCashReturned = onCashReturned,
                )
            }
        }
    }
}

private fun CashTransaction.receiptNumber(): String = receiptId.ifBlank { id }

private fun String.toLocalDateOrNull(zone: ZoneId): LocalDate? {
    val value = trim()
    return runCatching {
        OffsetDateTime.parse(value).atZoneSameInstant(zone).toLocalDate()
    }.getOrNull()
        ?: runCatching {
            Instant.parse(value).atZone(zone).toLocalDate()
        }.getOrNull()
        ?: runCatching {
            LocalDateTime.parse(value).atZone(zone).toLocalDate()
        }.getOrNull()
        ?: runCatching {
            LocalDate.parse(value.take(10))
        }.getOrNull()
}
