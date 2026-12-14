package id.dagara.app.data.repository

import id.dagara.app.data.local.dao.CashExpenseDao
import id.dagara.app.data.local.dao.CashSessionDao
import id.dagara.app.data.local.dao.SyncQueueDao
import id.dagara.app.data.local.dao.TransactionDao
import id.dagara.app.data.local.entity.LocalCashSessionEntity
import id.dagara.app.data.local.entity.SyncQueueEntity
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.data.local.model.SyncOperation
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.sync.v1.OfflineItemSyncResult
import id.dagara.app.data.sync.v1.OfflineSyncActions
import id.dagara.app.data.sync.OfflineSessionAgeAlert
import id.dagara.app.data.sync.OfflineSessionAgePolicy
import id.dagara.app.data.sync.SyncErrorCategory
import id.dagara.app.data.sync.SyncErrorClassification
import id.dagara.app.data.sync.SyncErrorClassifier
import id.dagara.app.data.sync.partitionSyncQueueByUser
import id.dagara.app.data.sync.resolveSyncQueueOwnerUserId
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf

class SyncMonitoringRepository(
    private val syncQueueDao: SyncQueueDao,
    private val offlineSyncActions: OfflineSyncActions,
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

    suspend fun refresh(): SyncMonitoringSnapshot {
        val queue = syncQueueDao.getByStatus(SyncStatus.PENDING, MAX_QUEUE_READ) +
            syncQueueDao.getByStatus(SyncStatus.SYNCING, MAX_QUEUE_READ) +
            syncQueueDao.getByStatus(SyncStatus.FAILED, MAX_QUEUE_READ) +
            syncQueueDao.getByStatus(SyncStatus.CONFLICT, MAX_QUEUE_READ) +
            syncQueueDao.getByStatus(SyncStatus.SYNCED, MAX_QUEUE_READ)
        val sessions = cashSessionDao?.getUnsyncedOfflineSessions().orEmpty()
        return buildSnapshot(
            queue = queue.distinctBy { it.id }.sortedByDescending { it.updatedAt },
            sessions = sessions,
            activeUserId = activeUserIdProvider?.invoke(),
        )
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
                session.syncStatus != SyncStatus.SYNCED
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

    suspend fun retryItem(queueId: Long): SyncRetryResult {
        val item = syncQueueDao.getById(queueId)
            ?: return SyncRetryResult.Failed("Item sync tidak ditemukan.")
        if (applyIsolationFilter) {
            val activeUserId = activeUserIdProvider?.invoke()?.trim()?.takeIf(String::isNotBlank)
            val owner = resolveSyncQueueOwnerUserId(
                item = item,
                sessionsById = emptyMap(),
                cashSessionDao = cashSessionDao,
                transactionDao = transactionDao,
                cashExpenseDao = cashExpenseDao,
            )
            if (owner != null && owner != activeUserId) {
                return SyncRetryResult.Failed("Data milik akun lain menunggu login akun terkait.")
            }
        }
        return retryQueueItem(item)
    }

    suspend fun retryAllPending(): SyncBatchRetryResult {
        val items = filterItemsForActiveUser(syncQueueDao.getByStatus(SyncStatus.PENDING, MAX_QUEUE_READ))
        return retryQueueItemsInSafeOrder(items)
    }

    suspend fun retryAllFailed(): SyncBatchRetryResult {
        val items = filterItemsForActiveUser(syncQueueDao.getByStatus(SyncStatus.FAILED, MAX_QUEUE_READ))
        return retryQueueItemsInSafeOrder(items)
    }

    private suspend fun filterItemsForActiveUser(items: List<SyncQueueEntity>): List<SyncQueueEntity> {
        if (!applyIsolationFilter || items.isEmpty()) return items
        return partitionSyncQueueByUser(
            queue = items,
            activeUserId = activeUserIdProvider?.invoke(),
            sessions = emptyList(),
            cashSessionDao = cashSessionDao,
            transactionDao = transactionDao,
            cashExpenseDao = cashExpenseDao,
            applyIsolationFilter = true,
        ).ownItems
    }

    suspend fun markConflictReviewed(queueId: Long): SyncRetryResult {
        val item = syncQueueDao.getById(queueId)
            ?: return SyncRetryResult.Failed("Item sync tidak ditemukan.")
        if (item.status != SyncStatus.CONFLICT) {
            return SyncRetryResult.Failed("Hanya item conflict yang bisa ditandai sudah ditinjau.")
        }
        val currentError = item.lastError?.takeIf { it.isNotBlank() } ?: "Conflict sudah ditinjau."
        val reviewedError = if (currentError.startsWith(REVIEWED_PREFIX)) {
            currentError
        } else {
            "$REVIEWED_PREFIX $currentError"
        }
        syncQueueDao.updateStatus(
            id = item.id,
            status = SyncStatus.CONFLICT,
            lastError = reviewedError,
            lastErrorCode = item.lastErrorCode,
            retryIncrement = 0,
            updatedAt = System.currentTimeMillis()
        )
        return SyncRetryResult.Success("Conflict ditandai sudah ditinjau.")
    }

    private suspend fun retryQueueItemsInSafeOrder(items: List<SyncQueueEntity>): SyncBatchRetryResult {
        if (items.isEmpty()) return SyncBatchRetryResult(total = 0, successCount = 0, failedCount = 0)

        var successCount = 0
        var failedCount = 0
        orderedForSync(items).forEach { item ->
            when (retryQueueItem(item)) {
                is SyncRetryResult.Success -> successCount += 1
                is SyncRetryResult.Failed -> failedCount += 1
                is SyncRetryResult.Unsupported -> failedCount += 1
            }
        }
        return SyncBatchRetryResult(total = items.size, successCount = successCount, failedCount = failedCount)
    }

    private suspend fun orderedForSync(items: List<SyncQueueEntity>): List<SyncQueueEntity> {
        val sessionOpenedAtById = mutableMapOf<Long, Long>()
        val itemSessionIdByQueueId = mutableMapOf<Long, Long?>()
        items.forEach { item ->
            val sessionLocalId = when (item.entityType) {
                SyncEntityType.CASH_SESSION -> item.entityLocalId
                SyncEntityType.TRANSACTION -> transactionDao?.getByLocalId(item.entityLocalId)?.cashSessionLocalId
                SyncEntityType.CASH_EXPENSE -> cashExpenseDao?.getByLocalId(item.entityLocalId)?.cashSessionLocalId
                else -> null
            }
            itemSessionIdByQueueId[item.id] = sessionLocalId
            if (sessionLocalId != null && !sessionOpenedAtById.containsKey(sessionLocalId)) {
                val openedAt = cashSessionDao?.getByLocalId(sessionLocalId)?.openedAt ?: Long.MAX_VALUE
                sessionOpenedAtById[sessionLocalId] = openedAt
            }
        }
        return items.sortedWith(
            compareBy<SyncQueueEntity>(
                { item ->
                    val sid = itemSessionIdByQueueId[item.id]
                    if (sid == null) Long.MAX_VALUE else sessionOpenedAtById[sid] ?: Long.MAX_VALUE
                },
                { item -> itemSessionIdByQueueId[item.id] ?: Long.MAX_VALUE },
                { item ->
                    when {
                        item.entityType == SyncEntityType.CASH_SESSION && item.operation == SyncOperation.CREATE -> 0
                        item.entityType == SyncEntityType.TRANSACTION -> 1
                        item.entityType == SyncEntityType.CASH_EXPENSE -> 2
                        item.entityType == SyncEntityType.CASH_SESSION && item.operation == SyncOperation.UPDATE -> 3
                        else -> 4
                    }
                },
                { item -> item.createdAt }
            )
        )
    }

    private suspend fun retryQueueItem(item: SyncQueueEntity): SyncRetryResult {
        return when (val result = offlineSyncActions.syncEntity(item.entityType, item.entityLocalId)) {
            OfflineItemSyncResult.Synced -> SyncRetryResult.Success("Data tersinkron.")
            OfflineItemSyncResult.InReview -> SyncRetryResult.Failed("Menunggu tinjauan pemilik.")
            is OfflineItemSyncResult.Pending -> SyncRetryResult.Failed(result.message)
            is OfflineItemSyncResult.Failed -> SyncRetryResult.Failed(result.message)
        }
    }

    private fun SyncQueueEntity.toUiModel(): SyncQueueUiModel {
        val classification = conflictAwareClassification(status, lastError, lastErrorCode)
        return SyncQueueUiModel(
            localId = id,
            entityType = entityType,
            entityId = entityLocalId,
            syncStatus = status,
            retryCount = retryCount,
            lastError = lastError,
            lastErrorCode = lastErrorCode,
            errorCategory = classification.category,
            conflictTitle = classification.title,
            recommendation = classification.recommendation,
            createdAt = createdAt,
            updatedAt = updatedAt
        )
    }

    private fun conflictAwareClassification(
        status: SyncStatus,
        lastError: String?,
        lastErrorCode: String?,
    ): SyncErrorClassification {
        val classification = SyncErrorClassifier.classifyMessage(lastError, lastErrorCode)
        return if (status == SyncStatus.CONFLICT && classification.category != SyncErrorCategory.CONFLICT) {
            SyncErrorClassification(
                category = SyncErrorCategory.CONFLICT,
                recommendation = "Tinjau data lokal dan aturan bisnis server sebelum mencoba sync ulang.",
                title = classification.title
            )
        } else {
            classification
        }
    }

    private companion object {
        const val MAX_QUEUE_READ = 500
        const val REVIEWED_PREFIX = "[DITINJAU]"
    }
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
    val entityId: Long,
    val syncStatus: SyncStatus,
    val retryCount: Int,
    val lastError: String?,
    val lastErrorCode: String? = null,
    val errorCategory: SyncErrorCategory,
    val conflictTitle: String? = null,
    val recommendation: String,
    val createdAt: Long,
    val updatedAt: Long
) {
    val updatedAtText: String
        get() = Instant.ofEpochMilli(updatedAt)
            .atZone(ZoneId.systemDefault())
            .toLocalDateTime()
            .toString()
}

sealed interface SyncRetryResult {
    data class Success(val message: String) : SyncRetryResult
    data class Failed(val message: String) : SyncRetryResult
    data class Unsupported(val message: String) : SyncRetryResult
}

data class SyncBatchRetryResult(
    val total: Int,
    val successCount: Int,
    val failedCount: Int
)
