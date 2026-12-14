package id.dagara.app.ui.cashier.sync

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import androidx.work.WorkManager
import id.dagara.app.data.repository.CashierClockWarning
import id.dagara.app.data.repository.CashierSyncItemUi
import id.dagara.app.data.repository.CashierSyncRepository
import id.dagara.app.data.repository.CashierSyncSnapshot
import id.dagara.app.data.sync.BackendHealthMonitor
import id.dagara.app.data.sync.BackendStatus
import id.dagara.app.data.sync.OfflineSessionAgeAlert
import id.dagara.app.data.sync.OfflineSyncCoordinator
import id.dagara.app.data.sync.OfflineSyncScheduler
import id.dagara.app.data.sync.SyncManager
import id.dagara.app.data.sync.SyncNowScheduleResult
import id.dagara.app.data.sync.SyncRunOutcome
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.sync.SyncRunSummary
import id.dagara.app.data.sync.SyncWorker
import id.dagara.app.data.sync.v1.V1SyncEngine
import id.dagara.app.ui.common.viewModelFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

interface CashierSyncRunner {
    val isAnySyncRunning: Flow<Boolean>
    val lastRunSummary: Flow<SyncRunSummary?>
    suspend fun triggerManualSyncNow(): SyncNowScheduleResult
    suspend fun refreshServerStatus(): BackendStatus

    /** `GET /sync/reviews` untuk item IN_REVIEW (tanpa efek bila tidak ada). */
    suspend fun refreshReviews() {}

    /** Hapus satu item antrean atas aksi eksplisit kasir. */
    suspend fun deleteQueueItem(queueId: Long): Boolean = false
}

class WorkManagerCashierSyncRunner(
    appContext: Context,
    private val offlineSyncScheduler: OfflineSyncScheduler,
    private val syncManager: SyncManager,
    private val backendHealthMonitor: BackendHealthMonitor,
    private val syncEngine: V1SyncEngine? = null,
    private val ownerUserIdProvider: () -> String? = { null },
) : CashierSyncRunner {
    private val workManager = WorkManager.getInstance(appContext.applicationContext)

    override val isAnySyncRunning: Flow<Boolean> = combine(
        workManager.getWorkInfosForUniqueWorkFlow(SyncWorker.SYNC_NOW_WORK_NAME),
        workManager.getWorkInfosForUniqueWorkFlow(SyncWorker.WORK_NAME),
        workManager.getWorkInfosForUniqueWorkFlow(SyncWorker.DELAYED_WORK_NAME),
        OfflineSyncCoordinator.isSyncing,
    ) { syncNowInfos, periodicInfos, delayedInfos, lockHeld ->
        val syncNowActive = syncNowInfos.any {
            it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.ENQUEUED
        }
        val otherRunning = periodicInfos.any { it.state == WorkInfo.State.RUNNING } ||
            delayedInfos.any { it.state == WorkInfo.State.RUNNING }
        lockHeld || syncNowActive || otherRunning
    }.distinctUntilChanged()

    override val lastRunSummary: Flow<SyncRunSummary?> = syncManager.lastRunSummary

    override suspend fun triggerManualSyncNow(): SyncNowScheduleResult {
        return offlineSyncScheduler.scheduleSyncNowIfConnected(includeFailed = true)
    }

    override suspend fun refreshServerStatus(): BackendStatus {
        return backendHealthMonitor.refresh(force = true)
    }

    override suspend fun refreshReviews() {
        val owner = ownerUserIdProvider()?.takeIf(String::isNotBlank) ?: return
        if (backendHealthMonitor.status.value != BackendStatus.CONNECTED) return
        syncEngine?.refreshReviews(owner)
    }

    override suspend fun deleteQueueItem(queueId: Long): Boolean = syncEngine?.deleteItem(queueId) == true
}

data class CashierSyncUiState(
    val isInitialLoading: Boolean = true,
    val isServerOnline: Boolean = false,
    val isInternetOnline: Boolean = true,
    val backendStatus: BackendStatus = BackendStatus.UNKNOWN,
    val lastSuccessfulSyncAtMillis: Long? = null,
    val pendingCount: Int = 0,
    val sendingCount: Int = 0,
    val failedCount: Int = 0,
    val needsCheckCount: Int = 0,
    val blockedCount: Int = 0,
    val deferredClockCount: Int = 0,
    val items: List<CashierSyncItemUi> = emptyList(),
    val offlineSessionAgeAlert: OfflineSessionAgeAlert? = null,
    val clockWarning: CashierClockWarning? = null,
    val debugClockInfo: String? = null,
    val otherUsersPendingSyncCount: Int = 0,
    val isSyncing: Boolean = false,
    val feedbackMessage: String? = null,
    val isFeedbackError: Boolean = false,
)

class CashierSyncViewModel(
    private val repository: CashierSyncRepository,
    private val runner: CashierSyncRunner,
) : ViewModel() {
    private val _uiState = MutableStateFlow(CashierSyncUiState())
    val uiState: StateFlow<CashierSyncUiState> = _uiState.asStateFlow()

    private var latestSnapshot: CashierSyncSnapshot = CashierSyncSnapshot()
    private var latestSummary: SyncRunSummary? = null
    private var latestRunnerRunning: Boolean = false
    private var awaitingRunCompletion: Boolean = false
    private var sawRunningDuringAwait: Boolean = false
    private var runIdAtButtonTap: Long = 0L

    init {
        viewModelScope.launch(Dispatchers.IO) {
            repository.refreshClockCheck()
            runner.refreshServerStatus()
        }
        viewModelScope.launch {
            combine(
                repository.observeSnapshot(),
                runner.isAnySyncRunning.onEach { running -> latestRunnerRunning = running },
                runner.lastRunSummary,
            ) { snapshot, runnerRunning, summary ->
                Triple(snapshot, runnerRunning, summary)
            }.collect { (snapshot, runnerRunning, summary) ->
                latestSnapshot = snapshot
                latestSummary = summary
                latestRunnerRunning = runnerRunning

                if (awaitingRunCompletion && runnerRunning) {
                    sawRunningDuringAwait = true
                }

                val hasNewSummary = summary != null && summary.runId > runIdAtButtonTap
                val shouldFinalize = awaitingRunCompletion &&
                    !runnerRunning &&
                    (hasNewSummary || sawRunningDuringAwait)

                var nextFeedback = _uiState.value.feedbackMessage
                var nextFeedbackError = _uiState.value.isFeedbackError

                if (shouldFinalize) {
                    awaitingRunCompletion = false
                    sawRunningDuringAwait = false
                    val (msg, isError) = formatCompletionFeedback(summary, hasNewSummary, snapshot)
                    nextFeedback = msg
                    nextFeedbackError = isError
                }

                _uiState.update { current ->
                    current.copy(
                        isInitialLoading = false,
                        isServerOnline = snapshot.isServerOnline,
                        isInternetOnline = snapshot.isInternetOnline,
                        backendStatus = snapshot.backendStatus,
                        lastSuccessfulSyncAtMillis = snapshot.lastSuccessfulSyncAtMillis,
                        pendingCount = snapshot.pendingCount,
                        sendingCount = snapshot.sendingCount,
                        failedCount = snapshot.failedCount,
                        needsCheckCount = snapshot.needsCheckCount,
                        blockedCount = snapshot.blockedCount,
                        deferredClockCount = snapshot.deferredClockCount,
                        items = snapshot.items,
                        offlineSessionAgeAlert = snapshot.offlineSessionAgeAlert,
                        clockWarning = snapshot.clockWarning,
                        debugClockInfo = snapshot.debugClockInfo,
                        otherUsersPendingSyncCount = snapshot.otherUsersPendingSyncCount,
                        isSyncing = runnerRunning || awaitingRunCompletion,
                        feedbackMessage = nextFeedback,
                        isFeedbackError = nextFeedbackError,
                    )
                }
            }
        }
    }

    fun onSyncNowClick() {
        if (latestRunnerRunning || awaitingRunCompletion) {
            if (!awaitingRunCompletion) {
                runIdAtButtonTap = latestSummary?.runId ?: 0L
                awaitingRunCompletion = true
                sawRunningDuringAwait = latestRunnerRunning
            }
            _uiState.update {
                it.copy(
                    isSyncing = true,
                    feedbackMessage = "Sedang sinkron…",
                    isFeedbackError = false,
                )
            }
            return
        }

        viewModelScope.launch {
            val serverReachable = if (latestSnapshot.isServerOnline) {
                true
            } else if (latestSnapshot.isInternetOnline && latestSnapshot.backendStatus == BackendStatus.UNKNOWN) {
                runner.refreshServerStatus() == BackendStatus.CONNECTED
            } else {
                false
            }

            if (!serverReachable) {
                _uiState.update {
                    it.copy(
                        feedbackMessage = "Server sedang offline. Data belum bisa dikirim sekarang.",
                        isFeedbackError = true,
                    )
                }
                return@launch
            }

            runIdAtButtonTap = latestSummary?.runId ?: 0L
            awaitingRunCompletion = true
            sawRunningDuringAwait = false
            _uiState.update {
                it.copy(
                    isSyncing = true,
                    feedbackMessage = null,
                    isFeedbackError = false,
                )
            }

            when (runner.triggerManualSyncNow()) {
                SyncNowScheduleResult.ENQUEUED -> Unit
                SyncNowScheduleResult.SKIPPED_OFFLINE_OR_DISCONNECTED -> {
                    awaitingRunCompletion = false
                    sawRunningDuringAwait = false
                    _uiState.update {
                        it.copy(
                            isSyncing = latestRunnerRunning,
                            feedbackMessage = "Server sedang offline. Data belum bisa dikirim sekarang.",
                            isFeedbackError = true,
                        )
                    }
                }
                SyncNowScheduleResult.SKIPPED_MODE_DISABLED -> {
                    awaitingRunCompletion = false
                    sawRunningDuringAwait = false
                    _uiState.update {
                        it.copy(
                            isSyncing = latestRunnerRunning,
                            feedbackMessage = "Mode sinkronisasi server belum aktif.",
                            isFeedbackError = true,
                        )
                    }
                }
            }
        }
    }

    fun refreshServerStatus() {
        repository.notifyClockCheck()
        viewModelScope.launch(Dispatchers.IO) {
            repository.refreshClockCheck()
            runner.refreshServerStatus()
        }
    }

    fun onScreenResumed() {
        repository.notifyClockCheck()
        viewModelScope.launch(Dispatchers.IO) {
            repository.refreshClockCheck()
            runner.refreshServerStatus()
            runCatching { runner.refreshReviews() }
        }
    }

    /** Dipanggil setelah kasir mengonfirmasi penghapusan (hanya item FAILED / IN_REVIEW). */
    fun deleteItem(item: CashierSyncItemUi) {
        val queueId = item.queueId ?: return
        if (!item.canDelete) return
        viewModelScope.launch {
            val deleted = runner.deleteQueueItem(queueId)
            _uiState.update {
                it.copy(
                    feedbackMessage = if (deleted) "Data dihapus dari antrean." else "Data tidak bisa dihapus saat sedang dikirim.",
                    isFeedbackError = !deleted,
                )
            }
        }
    }

    fun onClockTick() {
        repository.notifyClockCheck()
    }

    fun clearFeedback() {
        _uiState.update { it.copy(feedbackMessage = null, isFeedbackError = false) }
    }

    private fun formatCompletionFeedback(
        summary: SyncRunSummary?,
        hasNewSummary: Boolean,
        snapshot: CashierSyncSnapshot,
    ): Pair<String, Boolean> {
        val remainingFailedCount = snapshot.failedCount
        if (!hasNewSummary || summary == null) {
            return when {
                remainingFailedCount > 0 ->
                    "Sinkron selesai. Masih ada $remainingFailedCount data gagal. Tekan lagi untuk mencoba ulang data yang gagal." to true
                snapshot.items.isEmpty() ->
                    "Semua data sudah tersinkron." to false
                else ->
                    "Sinkron selesai." to false
            }
        }

        val retryFailedHint = if (remainingFailedCount > 0 && !summary.includedFailed) {
            " Tekan lagi untuk mencoba ulang data yang gagal."
        } else {
            ""
        }

        return when (summary.outcome) {
            SyncRunOutcome.SUCCESS -> {
                if (summary.syncedCount == 0 && summary.failedCount == 0) {
                    when {
                        snapshot.blockedCount > 0 -> {
                            val cause = when {
                                snapshot.needsCheckCount > 0 -> "${snapshot.needsCheckCount} data yang perlu dicek"
                                snapshot.deferredClockCount > 0 -> "${snapshot.deferredClockCount} data yang menunggu jam server"
                                snapshot.failedCount > 0 -> "${snapshot.failedCount} data yang gagal"
                                else -> "data sebelumnya yang belum selesai"
                            }
                            "Belum ada data yang terkirim. ${snapshot.blockedCount} data tertahan oleh $cause." to true
                        }
                        snapshot.needsCheckCount > 0 -> {
                            "Belum ada data yang terkirim. ${snapshot.needsCheckCount} data perlu dicek — hubungi owner." to true
                        }
                        snapshot.deferredClockCount > 0 -> {
                            "Belum ada data yang terkirim. ${snapshot.deferredClockCount} data menunggu jam server." to false
                        }
                        snapshot.items.isEmpty() -> "Semua data sudah tersinkron." to false
                        else -> "Sinkron selesai: berhasil 0, gagal 0.$retryFailedHint" to false
                    }
                } else {
                    val base = "Sinkron selesai: berhasil ${summary.syncedCount}, gagal ${summary.failedCount}."
                    "$base$retryFailedHint" to (summary.failedCount > 0)
                }
            }

            SyncRunOutcome.RETRY -> {
                val reason = summary.reason?.takeIf(String::isNotBlank) ?: "Koneksi server belum stabil."
                "Sinkron belum selesai: berhasil ${summary.syncedCount}, gagal ${summary.failedCount}. $reason$retryFailedHint" to true
            }

            SyncRunOutcome.AUTH_REQUIRED -> {
                "Sesi login habis. Silakan login ulang sebelum sinkronisasi." to true
            }

            SyncRunOutcome.SKIPPED -> {
                (summary.reason ?: "Sinkronisasi dilewati.") to false
            }

            SyncRunOutcome.PAUSED -> {
                // reason = error.code dari server; teks ditentukan dari kode, bukan dari pesan server.
                val cause = when (summary.reason) {
                    ApiErrorCodes.TENANT_SUSPENDED -> "akun usaha sedang ditangguhkan"
                    ApiErrorCodes.MEMBERSHIP_DISABLED -> "akses akun ini dinonaktifkan pemilik"
                    ApiErrorCodes.PASSWORD_CHANGE_REQUIRED -> "password wajib diganti terlebih dahulu"
                    ApiErrorCodes.APP_UPDATE_REQUIRED -> "aplikasi wajib diperbarui"
                    else -> "server menahan sinkronisasi"
                }
                "Sinkron dijeda karena $cause. Data tetap tersimpan dan akan dikirim otomatis setelah beres." to true
            }

            SyncRunOutcome.FAILED -> {
                val reason = summary.reason?.takeIf(String::isNotBlank) ?: "Silakan coba beberapa saat lagi."
                "Sinkron gagal: berhasil ${summary.syncedCount}, gagal ${summary.failedCount}. $reason$retryFailedHint" to true
            }
        }
    }

    companion object {
        fun factory(
            repository: CashierSyncRepository,
            runner: CashierSyncRunner,
        ): ViewModelProvider.Factory {
            return viewModelFactory {
                CashierSyncViewModel(repository = repository, runner = runner)
            }
        }
    }
}
