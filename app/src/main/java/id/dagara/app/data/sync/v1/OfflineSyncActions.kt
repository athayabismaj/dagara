package id.dagara.app.data.sync.v1

import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.data.local.model.SyncStatus

/** Hasil aksi sinkron manual satu item antrean. */
sealed interface OfflineItemSyncResult {
    data object Synced : OfflineItemSyncResult
    data object InReview : OfflineItemSyncResult
    data class Pending(val message: String) : OfflineItemSyncResult
    data class Failed(val code: String?, val message: String) : OfflineItemSyncResult
}

data class OfflineBulkSyncResult(val total: Int, val successCount: Int)

/**
 * Aksi sinkron manual dari layar (riwayat transaksi, layar sinkron). Selalu lewat [V1SyncEngine]
 * sehingga payload & clientGeneratedId yang dikirim sama persis dengan antrean.
 */
class OfflineSyncActions(
    private val database: TbTerminalDatabase,
    private val engine: V1SyncEngine,
    private val ownerUserIdProvider: () -> String?,
    private val onSyncCompleted: (suspend () -> Unit)? = null,
) {
    /** Kirim antrean (dependensi lebih dulu), lalu kirim ulang item ini bila masih tertahan. */
    suspend fun syncEntity(entityType: SyncEntityType, entityLocalId: Long): OfflineItemSyncResult {
        val owner = ownerUserIdProvider()?.takeIf(String::isNotBlank)
            ?: return OfflineItemSyncResult.Failed(null, "Login ulang sebelum sinkronisasi.")
        val queue = database.syncQueueDao().getLatestForEntity(entityLocalId, entityType)
            ?: return OfflineItemSyncResult.Failed(null, "Data antrean sinkron tidak ditemukan.")
        val run = engine.runOnce(owner, includeFailed = false)
        globalStop(run)?.let { return it }
        val current = database.syncQueueDao().getById(queue.id) ?: queue
        if (current.status == SyncStatus.PENDING || current.status == SyncStatus.FAILED) {
            globalStop(engine.syncItem(owner, current.id))?.let { return it }
        }
        runCatching { onSyncCompleted?.invoke() }
        return toItemResult(database.syncQueueDao().getById(queue.id) ?: current)
    }

    suspend fun syncAll(): OfflineBulkSyncResult {
        val owner = ownerUserIdProvider()?.takeIf(String::isNotBlank) ?: return OfflineBulkSyncResult(0, 0)
        val run = engine.runOnce(owner, includeFailed = true)
        runCatching { onSyncCompleted?.invoke() }
        return OfflineBulkSyncResult(
            total = run.synced + run.inReview + run.failed + run.deferred + if (run.transient != null || run.paused != null) 1 else 0,
            successCount = run.synced,
        )
    }

    private fun globalStop(run: V1SyncRunResult): OfflineItemSyncResult? = when {
        run.authRequired -> OfflineItemSyncResult.Failed(null, "Sesi login habis. Login ulang sebelum sinkronisasi.")
        run.paused != null -> OfflineItemSyncResult.Pending("Sinkron dijeda (${run.paused.code}). Data tetap tersimpan.")
        run.transient != null -> OfflineItemSyncResult.Pending("Koneksi server belum stabil. Sinkronisasi akan dicoba lagi.")
        else -> null
    }

    private fun toItemResult(item: id.dagara.app.data.local.entity.SyncQueueEntity): OfflineItemSyncResult = when (item.status) {
        SyncStatus.SYNCED -> OfflineItemSyncResult.Synced
        SyncStatus.IN_REVIEW -> OfflineItemSyncResult.InReview
        SyncStatus.FAILED -> OfflineItemSyncResult.Failed(item.lastErrorCode, item.lastError ?: "Sinkronisasi gagal.")
        SyncStatus.DISMISSED -> OfflineItemSyncResult.Failed(
            item.lastErrorCode,
            "Pemilik memutuskan data ini tidak dicatat.",
        )
        else -> OfflineItemSyncResult.Pending(
            item.lastErrorCode?.let { "Menunggu data sebelumnya tersinkron ($it)." } ?: "Menunggu giliran sinkronisasi."
        )
    }
}
