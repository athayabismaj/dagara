package id.dagara.app.ui.transaksi.detail

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.cash.CashierShift
import id.dagara.app.data.local.database.LocalTransactionRouteId
import id.dagara.app.data.local.database.OfflineReceiptDetailResult
import id.dagara.app.data.local.database.OfflineTransactionHistoryLoader
import id.dagara.app.data.local.database.PendingSubmissionStore
import id.dagara.app.data.local.database.TransactionHistoryCacheStore
import id.dagara.app.data.local.model.AppDataMode
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.TransactionRefundResult
import id.dagara.app.data.remote.ServerUnavailabilityClassifier
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.sync.BackendStatus
import id.dagara.app.data.sync.OfflineStatusRepository
import id.dagara.app.data.sync.v1.OfflineItemSyncResult
import id.dagara.app.data.sync.v1.OfflineSyncActions
import id.dagara.app.data.transactions.PhoneSaleState
import id.dagara.app.data.transactions.PhoneSalesReader
import id.dagara.app.data.transactions.TransactionReversalSubmitter
import id.dagara.app.ui.components.notifications.Notif
import id.dagara.app.ui.components.notifications.NotifKind
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

@Immutable
internal data class DetailStrukUiState(
    val transaction: CashTransactionDetail? = null,
    /** Hasil refund yang tersimpan bersama salinan di HP. */
    val refundResult: TransactionRefundResult? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    /** Yang tampil salinan di HP, bukan jawaban server. */
    val isOfflineData: Boolean = false,
    val offlineDataLabel: String? = null,
    val offlineDataCachedAtMillis: Long? = null,
    val isNetworkOffline: Boolean = false,
    /** Notanya belum ada di server. */
    val isLocalUnsyncedReceipt: Boolean = false,
    val phoneState: PhoneSaleState? = null,
    val isSyncing: Boolean = false,
    /** Pop up notif yang belum dikirim. */
    val notice: Notif? = null,
    /** Kegagalan mengirim nota ini; menetap sampai ditutup. */
    val failure: String? = null,
) {
    val isServerActionsDisabled: Boolean get() = isNetworkOffline || isOfflineData || isLocalUnsyncedReceipt

    val serverActionsDisabledMessage: String?
        get() = when {
            isLocalUnsyncedReceipt -> "Transaksi ini belum terkirim. Bayar piutang, batalkan, dan refund belum bisa dipakai."
            isServerActionsDisabled -> "Bayar piutang, batalkan, dan refund butuh internet."
            else -> null
        }
}

/** Satu nota untuk pemilik dan kasir: dari server, atau dari HP bila server tidak terjangkau atau notanya belum terkirim. */
internal class DetailStrukViewModel(
    private val repository: CashReconciliationRepository,
    private val actorRole: String,
    private val offlineLoader: OfflineTransactionHistoryLoader? = null,
    private val cacheStore: TransactionHistoryCacheStore? = null,
    private val phone: PhoneSalesReader? = null,
    private val syncActions: OfflineSyncActions? = null,
    private val offlineStatusRepository: OfflineStatusRepository? = null,
    pendingSubmissionStore: PendingSubmissionStore? = null,
    readShift: suspend () -> CashierShift = { CashierShift.Unknown },
    /** Uang tunai dikembalikan ke pelanggan dari laci. */
    onCashReturned: () -> Unit = {},
    idempotencyKeyGenerator: () -> String = { UUID.randomUUID().toString() },
    private val clockMillis: () -> Long = System::currentTimeMillis,
) : ViewModel() {
    private val _uiState = MutableStateFlow(DetailStrukUiState(isNetworkOffline = offlineStatusRepository?.isKnownOfflineOrUnreachable() == true))
    val uiState: StateFlow<DetailStrukUiState> = _uiState.asStateFlow()

    private val reversalController = ReversalController(
        scope = viewModelScope,
        submitter = TransactionReversalSubmitter(repository, pendingSubmissionStore, idempotencyKeyGenerator, clockMillis),
        actorRole = actorRole,
        blockedMessage = { _uiState.value.serverActionsDisabledMessage },
        readShift = readShift,
        onCashReturned = onCashReturned,
        onFinal = { transactionId, type ->
            phone?.copyStatus(transactionId, type.finalStatus, clockMillis())
            cacheStore?.updateStatus(transactionId, type.finalStatus)
            _uiState.update { it.copy(transaction = it.transaction?.takeIf { note -> note.id == transactionId }?.copy(status = type.finalStatus) ?: it.transaction) }
            load(transactionId)
        },
        onOutdated = ::reload,
    )
    val reversal: StateFlow<ReversalUiState> = reversalController.state
    val reversalActions: ReversalActions = reversalController

    private var transactionId: String? = null
    private var loadJob: Job? = null

    init {
        observeConnection()
        observePhoneSale()
    }

    private fun observeConnection() {
        val status = offlineStatusRepository?.status ?: return
        viewModelScope.launch {
            status.collect {
                val isOffline = !it.isOnline || it.backendStatus == BackendStatus.UNREACHABLE || it.appDataMode == AppDataMode.OFFLINE_ONLY
                val isBack = _uiState.value.isNetworkOffline && !isOffline
                _uiState.update { state -> state.copy(isNetworkOffline = isOffline) }
                if (isBack && _uiState.value.isOfflineData) reload()
            }
        }
    }

    /** Nota yang masih di HP: begitu diterima server, halaman ini berpindah ke nota servernya. */
    private fun observePhoneSale() {
        val phone = phone ?: return
        viewModelScope.launch {
            phone.observeUnsent().collect { unsent ->
                val localId = transactionId?.let(LocalTransactionRouteId::parseLocalIdOrNull) ?: return@collect
                val waiting = unsent.firstOrNull { it.localId == localId }
                _uiState.update { it.copy(phoneState = waiting?.state) }
                if (waiting == null) phone.find(localId)?.takeIf { it.state == PhoneSaleState.JUST_SENT }?.let { load(it.sale.id) }
            }
        }
    }

    fun load(id: String) {
        loadJob?.cancel()
        if (id != transactionId) _uiState.update { it.copy(phoneState = null) }
        transactionId = id
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        loadJob = viewModelScope.launch {
            val loader = offlineLoader
            val localId = LocalTransactionRouteId.parseLocalIdOrNull(id)
            if (localId != null) {
                val sale = phone?.find(localId)
                if (sale?.state == PhoneSaleState.JUST_SENT) return@launch load(sale.sale.id)
                _uiState.update { it.copy(phoneState = sale?.state) }
            }
            if (loader != null && (localId != null || isOffline())) return@launch showFromPhone(loader, id)
            when (val result = repository.getTransactionById(id)) {
                is RepositoryResult.Success -> showFromServer(result.data)
                else -> if (loader != null && ServerUnavailabilityClassifier.isServerUnavailable(result)) showFromPhone(loader, id) else showError(result)
            }
        }
    }

    fun reload() {
        transactionId?.let(::load)
    }

    /** Mengirim nota ini sekarang tanpa menunggu giliran antreannya. */
    fun sendNow() {
        val localId = transactionId?.let(LocalTransactionRouteId::parseLocalIdOrNull) ?: return
        val actions = syncActions ?: return
        if (_uiState.value.isSyncing) return
        _uiState.update { it.copy(isSyncing = true, failure = null) }
        viewModelScope.launch {
            val result = actions.syncEntity(SyncEntityType.TRANSACTION, localId)
            _uiState.update {
                when (result) {
                    OfflineItemSyncResult.Synced -> it.copy(isSyncing = false, notice = Notif(NotifKind.BERHASIL, "Transaksi terkirim"))
                    OfflineItemSyncResult.InReview ->
                        it.copy(isSyncing = false, notice = Notif(NotifKind.INFO, "Menunggu keputusan pemilik"))
                    is OfflineItemSyncResult.Pending -> it.copy(isSyncing = false, failure = result.message)
                    is OfflineItemSyncResult.Failed -> it.copy(isSyncing = false, failure = result.message)
                }
            }
        }
    }

    fun clearNotice() = _uiState.update { it.copy(notice = null) }

    fun dismissFailure() = _uiState.update { it.copy(failure = null) }

    private suspend fun isOffline() = _uiState.value.isNetworkOffline || offlineStatusRepository?.isEffectivelyOffline() == true

    private suspend fun showFromServer(note: CashTransactionDetail) {
        phone?.copyStatus(note.id, note.status, clockMillis())
        _uiState.update {
            it.copy(
                transaction = note, isLoading = false, isOfflineData = false, offlineDataLabel = null, offlineDataCachedAtMillis = null,
                isLocalUnsyncedReceipt = false, phoneState = null,
            )
        }
        reversalController.onNoteLoaded(note)
    }

    private suspend fun showFromPhone(loader: OfflineTransactionHistoryLoader, id: String) {
        val isLocal = LocalTransactionRouteId.isLocalUnsyncedId(id)
        when (val stored = loader.loadDetail(id)) {
            is OfflineReceiptDetailResult.Found -> {
                _uiState.update {
                    it.copy(
                        transaction = stored.detail, refundResult = stored.refundResult ?: it.refundResult, isLoading = false,
                        isOfflineData = !stored.isLocalUnsynced, offlineDataLabel = stored.offlineDataLabel,
                        offlineDataCachedAtMillis = stored.dataCachedAtMillis, isLocalUnsyncedReceipt = stored.isLocalUnsynced,
                    )
                }
                if (!stored.isLocalUnsynced) reversalController.onNoteLoaded(stored.detail, isFromServer = false)
            }
            is OfflineReceiptDetailResult.DetailNotCached -> showMissing(stored.message, stored.offlineDataLabel, isLocal)
            is OfflineReceiptDetailResult.NotFound -> showMissing(stored.message, label = null, isLocal)
        }
    }

    private fun showMissing(message: String, label: String?, isLocal: Boolean) = _uiState.update {
        it.copy(
            transaction = null, isLoading = false, isOfflineData = true, offlineDataLabel = label, offlineDataCachedAtMillis = null,
            isLocalUnsyncedReceipt = isLocal, errorMessage = message,
        )
    }

    private fun showError(result: RepositoryResult<*>) {
        val error = result as? RepositoryResult.Error
        val message = when {
            error == null -> "Struk belum bisa dimuat. Periksa internet, lalu coba lagi."
            // Server hanya memberi kasir detail transaksinya sendiri.
            error.code == "FORBIDDEN" && actorRole.trim().equals("KASIR", ignoreCase = true) -> OTHER_CASHIER_NOTE
            else -> error.message
        }
        _uiState.update { it.copy(isLoading = false, isOfflineData = false, offlineDataLabel = null, errorMessage = message) }
    }
}

internal const val OTHER_CASHIER_NOTE = "Transaksi ini dicatat kasir lain. Minta pemilik untuk membatalkan atau merefundnya."
