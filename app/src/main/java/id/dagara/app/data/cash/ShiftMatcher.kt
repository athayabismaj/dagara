package id.dagara.app.data.cash

import id.dagara.app.data.local.database.CashSessionLocalDataSource
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.sync.runSuspendCatching
import id.dagara.app.data.sync.v1.QueuedItemSender
import id.dagara.app.data.sync.v1.V1SyncEngine
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Memastikan data HP yang jawabannya pernah hilang, supaya kas shift tidak menghitungnya dua kali. Datanya dikirim ulang dengan
 * identitas yang sama atau ditanyakan nasib tinjauannya, lalu angka shift diambil lagi.
 */
class ShiftMatcher(
    private val database: TbTerminalDatabase,
    private val repository: CashReconciliationRepository,
    private val sessions: CashSessionLocalDataSource,
    private val engine: V1SyncEngine,
    private val ownerUserIdProvider: () -> String?,
    clockMillis: () -> Long = { System.currentTimeMillis() },
    timeout: Duration = 10.seconds,
) {
    private val reader = ShiftCashReader(database)
    private val sender = QueuedItemSender(engine, ownerUserIdProvider, clockMillis, timeout)

    /** `true` bila semua data HP sudah pasti termasuk atau belum termasuk angka server. */
    suspend fun settle(shiftLocalId: Long): Boolean {
        repeat(MAX_ROUNDS) {
            val unsure = reader.unsure(shiftLocalId).ifEmpty { return true }
            for (item in unsure.filter { it.status != SyncStatus.SYNCED && it.status != SyncStatus.IN_REVIEW }) {
                val find = suspend { database.syncQueueDao().getById(item.id) }
                sender.send(find) { find()?.status == SyncStatus.SYNCED }
            }
            if (unsure.any { it.status == SyncStatus.IN_REVIEW }) ownerUserIdProvider()?.let { engine.refreshReviews(it) }
            if (reader.unsure(shiftLocalId).isEmpty()) return true
            if (!refreshCopy(shiftLocalId)) return false
        }
        return reader.unsure(shiftLocalId).isEmpty()
    }

    private suspend fun refreshCopy(shiftLocalId: Long): Boolean {
        val serverId = database.cashSessionDao().getByLocalId(shiftLocalId)?.serverId ?: return false
        val askedAt = sessions.now()
        val shift = (repository.getSessionById(serverId) as? RepositoryResult.Success)?.data ?: return false
        return runSuspendCatching { sessions.mirrorRemoteSession(shift, askedAt) }.isSuccess
    }

    private companion object {
        const val MAX_ROUNDS = 2
    }
}
