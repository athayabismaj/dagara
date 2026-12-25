package id.dagara.app.data.repository

import id.dagara.app.data.local.dao.CashExpenseDao
import id.dagara.app.data.local.dao.CashSessionDao
import id.dagara.app.data.local.dao.SyncQueueDao
import id.dagara.app.data.local.dao.TransactionDao
import id.dagara.app.data.local.entity.LocalCashSessionEntity
import id.dagara.app.data.local.entity.SyncQueueEntity
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.sync.OfflineSessionAgeAlert
import id.dagara.app.data.sync.OfflineSessionAgePolicy
import id.dagara.app.data.sync.partitionSyncQueueByUser
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf

class SyncMonitoringRepository(
    private val syncQueueDao: SyncQueueDao,
    private val cashSessionDao: CashSessionDao? = null,
    private val transactionDao: TransactionDao? = null,
    private val cashExpenseDao: CashExpenseDao? = null,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val activeUserIdFlow: Flow<String?>? = null,
    private val activeUserIdProvider: (() -> String?)? = null,
) {
    private val applyIsolationFilter: Boolean
        get() = activeUserIdFlow != null || activeUserIdProvider != null

    fun observeSnapshot(): Flow<SyncMonitoringSnapshot> {
        val sessionsFlow = cashSessionDao?.observeSessions() ?: flowOf(emptyList())
        val userIdFlow = activeUserIdFlow ?: flowOf(activeUserIdProvider?.invoke())
        return combine(syncQueueDao.observeQueue(), sessionsFlow, userIdFlow) { queue, sessions, activeUserId ->
            buildSnapshot(
                queue = queue,
                sessions = sessions,
                activeUserId = activeUserId ?: activeUserIdProvider?.invoke(),
            )
        }
    }

    private suspend fun buildSnapshot(
        queue: List<SyncQueueEntity>,
        sessions: List<LocalCashSessionEntity>,
        activeUserId: String?,
    ): SyncMonitoringSnapshot {
        val startOfToday = LocalDate.now()
            .atStartOfDay(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        val partitioned = partitionSyncQueueByUser(
            queue = queue,
            activeUserId = activeUserId,
            sessions = sessions,
            cashSessionDao = cashSessionDao,
            transactionDao = transactionDao,
            cashExpenseDao = cashExpenseDao,
            applyIsolationFilter = applyIsolationFilter,
        )
        val ownQueue = partitioned.ownItems
        val normalizedActiveId = activeUserId?.trim()?.takeIf(String::isNotBlank)
        val ownUnsyncedSessions = sessions.filter { session ->
            val unsyncedOffline = session.deletedAt == null &&
                session.serverId.isNullOrBlank() &&
                session.syncStatus.isUnsent
            if (!unsyncedOffline) return@filter false
            if (!applyIsolationFilter) return@filter true
            normalizedActiveId != null && session.cashierUserId?.trim() == normalizedActiveId
        }
        val ageAlert = if (ownUnsyncedSessions.isEmpty()) {
            null
        } else {
            OfflineSessionAgePolicy.evaluateUnsyncedSessions(
                sessions = ownUnsyncedSessions,
                nowMillis = clockMillis()
            )
        }
        return SyncMonitoringSnapshot(
            totalPending = ownQueue.count { it.status == SyncStatus.PENDING },
            totalSyncing = ownQueue.count { it.status == SyncStatus.SYNCING },
            totalFailed = ownQueue.count { it.status == SyncStatus.FAILED },
            totalConflict = ownQueue.count { it.status == SyncStatus.CONFLICT },
            totalSyncedToday = ownQueue.count { it.status == SyncStatus.SYNCED && it.updatedAt >= startOfToday },
            queueItems = ownQueue.map { it.toUiModel() },
            offlineSessionAgeAlert = ageAlert,
            otherUsersPendingSyncCount = partitioned.otherUsersPendingSyncCount,
        )
    }

    private fun SyncQueueEntity.toUiModel() = SyncQueueUiModel(
        localId = id,
        entityType = entityType,
        syncStatus = status,
        retryCount = retryCount,
        updatedAt = updatedAt,
    )
}

data class SyncMonitoringSnapshot(
    val totalPending: Int = 0,
    val totalSyncing: Int = 0,
    val totalFailed: Int = 0,
    val totalConflict: Int = 0,
    val totalSyncedToday: Int = 0,
    val queueItems: List<SyncQueueUiModel> = emptyList(),
    val offlineSessionAgeAlert: OfflineSessionAgeAlert? = null,
    val otherUsersPendingSyncCount: Int = 0,
)

data class SyncQueueUiModel(
    val localId: Long,
    val entityType: SyncEntityType,
    val syncStatus: SyncStatus,
    val retryCount: Int,
    val updatedAt: Long,
)
