package id.dagara.app.data.sync

import androidx.work.WorkInfo
import androidx.work.WorkManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * `true` selama ada pengiriman antrean yang berjalan atau "kirim sekarang" yang sudah diantrekan:
 * kunci [OfflineSyncCoordinator] dipegang, work "kirim sekarang" RUNNING/ENQUEUED, atau work
 * berkala/tertunda RUNNING. Hanya membaca status; tidak memicu apa pun.
 */
fun observeAnySyncRunning(workManager: WorkManager): Flow<Boolean> = combine(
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
