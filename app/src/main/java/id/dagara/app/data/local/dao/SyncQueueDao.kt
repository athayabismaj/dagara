package id.dagara.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import id.dagara.app.data.local.entity.SyncQueueEntity
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.data.local.model.SyncOperation
import id.dagara.app.data.local.model.SyncStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface SyncQueueDao {
    @Query("SELECT * FROM sync_queue ORDER BY createdAt DESC")
    fun observeQueue(): Flow<List<SyncQueueEntity>>

    @Query("SELECT * FROM sync_queue WHERE status = :status ORDER BY createdAt ASC LIMIT :limit")
    suspend fun getByStatus(
        status: SyncStatus,
        limit: Int
    ): List<SyncQueueEntity>

    @Query("SELECT * FROM sync_queue WHERE status = :status AND UPPER(lastErrorCode) = UPPER(:errorCode) ORDER BY createdAt ASC LIMIT :limit")
    suspend fun getByStatusAndErrorCode(
        status: SyncStatus,
        errorCode: String,
        limit: Int = 100,
    ): List<SyncQueueEntity>

    @Query("SELECT * FROM sync_queue WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): SyncQueueEntity?

    @Query(
        """
        SELECT * FROM sync_queue
        WHERE entityLocalId = :entityLocalId
            AND entityType = :entityType
        ORDER BY createdAt DESC
        LIMIT 1
        """
    )
    suspend fun getLatestForEntity(
        entityLocalId: Long,
        entityType: id.dagara.app.data.local.model.SyncEntityType
    ): SyncQueueEntity?

    @Query(
        """
        SELECT * FROM sync_queue
        WHERE entityLocalId = :entityLocalId
            AND entityType = :entityType
            AND operation = :operation
        ORDER BY createdAt DESC
        LIMIT 1
        """
    )
    suspend fun getLatestForEntityAndOperation(
        entityLocalId: Long,
        entityType: SyncEntityType,
        operation: id.dagara.app.data.local.model.SyncOperation
    ): SyncQueueEntity?

    @Query("SELECT COUNT(*) FROM sync_queue WHERE status NOT IN (:settled)")
    fun observePendingCount(settled: List<SyncStatus> = listOf(SyncStatus.SYNCED, SyncStatus.DISMISSED)): Flow<Int>

    @Query("SELECT COUNT(*) FROM sync_queue WHERE status = :status")
    fun observeCountByStatus(status: SyncStatus): Flow<Int>

    @Query("SELECT COUNT(*) FROM sync_queue WHERE status = :status")
    suspend fun countByStatus(status: SyncStatus): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueue(item: SyncQueueEntity): Long

    @Update
    suspend fun update(item: SyncQueueEntity): Unit

    @Query(
        """
        UPDATE sync_queue
        SET status = :status,
            retryCount = retryCount + :retryIncrement,
            lastError = :lastError,
            lastErrorCode = :lastErrorCode,
            updatedAt = :updatedAt
        WHERE id = :id
        """
    )
    suspend fun updateStatus(
        id: Long,
        status: SyncStatus,
        lastError: String?,
        lastErrorCode: String?,
        retryIncrement: Int,
        updatedAt: Long
    ): Unit

    @Query(
        """
        UPDATE sync_queue
        SET status = :pendingStatus,
            lastError = NULL,
            lastErrorCode = NULL,
            updatedAt = :updatedAt
        WHERE entityType = :entityType
          AND operation = :operation
          AND entityLocalId IN (:entityLocalIds)
          AND status NOT IN (:syncedStatus, :dismissedStatus)
        """
    )
    suspend fun resetToPendingForEntities(
        entityType: SyncEntityType,
        operation: SyncOperation,
        entityLocalIds: List<Long>,
        updatedAt: Long,
        pendingStatus: SyncStatus = SyncStatus.PENDING,
        syncedStatus: SyncStatus = SyncStatus.SYNCED,
        dismissedStatus: SyncStatus = SyncStatus.DISMISSED,
    ): Int

    @Query(
        """
        UPDATE sync_queue
        SET status = :failed,
            retryCount = retryCount + 1,
            lastError = :lastError,
            lastErrorCode = NULL,
            updatedAt = :updatedAt
        WHERE entityType = :entityType
            AND status != :syncedStatus
            AND entityLocalId IN (
                SELECT localId
                FROM local_transactions
                WHERE syncStatus = :syncing
                    AND (updatedAt < :cutoffUpdatedAt OR updatedAt > :updatedAt)
            )
        """
    )
    suspend fun recoverStaleSyncingTransactions(
        syncing: SyncStatus,
        failed: SyncStatus,
        syncedStatus: SyncStatus,
        entityType: SyncEntityType,
        cutoffUpdatedAt: Long,
        lastError: String,
        updatedAt: Long
    ): Unit

    @Query(
        """
        UPDATE sync_queue
        SET status = :targetStatus,
            retryCount = retryCount + 1,
            lastError = :lastError,
            lastErrorCode = NULL,
            updatedAt = :updatedAt
        WHERE entityType = :entityType
            AND status != :syncedStatus
            AND entityLocalId IN (
                SELECT localId
                FROM local_cash_sessions
                WHERE syncStatus = :syncing
                    AND (updatedAt < :cutoffUpdatedAt OR updatedAt > :updatedAt)
            )
        """
    )
    suspend fun recoverStaleSyncingCashSessions(
        syncing: SyncStatus,
        targetStatus: SyncStatus,
        syncedStatus: SyncStatus,
        entityType: SyncEntityType,
        cutoffUpdatedAt: Long,
        lastError: String,
        updatedAt: Long,
    ): Unit

    @Query(
        """
        UPDATE sync_queue
        SET status = :targetStatus,
            retryCount = retryCount + 1,
            lastError = :lastError,
            lastErrorCode = NULL,
            updatedAt = :updatedAt
        WHERE entityType = :entityType
            AND status != :syncedStatus
            AND entityLocalId IN (
                SELECT localId
                FROM local_cash_expenses
                WHERE syncStatus = :syncing
                    AND (updatedAt < :cutoffUpdatedAt OR updatedAt > :updatedAt)
            )
        """
    )
    suspend fun recoverStaleSyncingCashExpenses(
        syncing: SyncStatus,
        targetStatus: SyncStatus,
        syncedStatus: SyncStatus,
        entityType: SyncEntityType,
        cutoffUpdatedAt: Long,
        lastError: String,
        updatedAt: Long,
    ): Unit

    @Query("DELETE FROM sync_queue WHERE status = :status")
    suspend fun deleteByStatus(status: SyncStatus): Unit

    @Query("SELECT * FROM sync_queue WHERE status = :syncedStatus AND updatedAt < :cutoffMillis")
    suspend fun getSyncedOlderThan(
        cutoffMillis: Long,
        syncedStatus: SyncStatus = SyncStatus.SYNCED,
    ): List<SyncQueueEntity>

    @Query("DELETE FROM sync_queue WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>): Int

    // region v14 (/api/v1/sync)

    /** Item siap kirim milik [ownerUserId], urut kronologis (lihat V1SyncEngine untuk urutan ketergantungan). */
    @Query(
        """
        SELECT * FROM sync_queue
        WHERE status IN (:statuses)
            AND (ownerUserId = :ownerUserId OR ownerUserId IS NULL)
            AND nextAttemptAt <= :nowMillis
        ORDER BY eventAt ASC, id ASC
        """
    )
    suspend fun getSendable(statuses: List<SyncStatus>, ownerUserId: String, nowMillis: Long): List<SyncQueueEntity>

    @Query("SELECT * FROM sync_queue WHERE status = :status AND (ownerUserId = :ownerUserId OR ownerUserId IS NULL)")
    suspend fun getByStatusForOwner(status: SyncStatus, ownerUserId: String): List<SyncQueueEntity>

    @Query("UPDATE sync_queue SET status = :pending, updatedAt = :nowMillis WHERE status = :syncing")
    suspend fun recoverSyncing(
        nowMillis: Long,
        syncing: SyncStatus = SyncStatus.SYNCING,
        pending: SyncStatus = SyncStatus.PENDING,
    ): Int

    @Query("SELECT MIN(nextAttemptAt) FROM sync_queue WHERE status = :pending AND (ownerUserId = :ownerUserId OR ownerUserId IS NULL) AND nextAttemptAt > :nowMillis")
    suspend fun nextDeferredAttemptAt(ownerUserId: String, nowMillis: Long, pending: SyncStatus = SyncStatus.PENDING): Long?

    @Query("UPDATE sync_queue SET flagsJson = :flagsJson WHERE id = :id")
    suspend fun updateFlags(id: Long, flagsJson: String?)

    /** Penjualan dan catatan kas shift [cashSessionLocalId], juga yang sudah terkirim. */
    @Query(
        """
        SELECT * FROM sync_queue
        WHERE (entityType = :transactionType AND entityLocalId IN
                (SELECT localId FROM local_transactions WHERE cashSessionLocalId = :cashSessionLocalId))
            OR (entityType IN (:cashEntryTypes) AND entityLocalId IN
                (SELECT localId FROM local_cash_expenses WHERE cashSessionLocalId = :cashSessionLocalId))
        """
    )
    suspend fun getAllInCashSession(
        cashSessionLocalId: Long,
        transactionType: SyncEntityType = SyncEntityType.TRANSACTION,
        cashEntryTypes: List<SyncEntityType> = SyncEntityType.cashEntries,
    ): List<SyncQueueEntity>

    /** Penjualan dan catatan kas shift [cashSessionLocalId] yang masih antre (menahan penutupan shift). */
    @Query(
        """
        SELECT * FROM sync_queue
        WHERE status = :pending
            AND (
                (entityType = :transactionType AND entityLocalId IN
                    (SELECT localId FROM local_transactions WHERE cashSessionLocalId = :cashSessionLocalId))
                OR (entityType IN (:cashEntryTypes) AND entityLocalId IN
                    (SELECT localId FROM local_cash_expenses WHERE cashSessionLocalId = :cashSessionLocalId))
            )
        """
    )
    suspend fun getPendingInCashSession(
        cashSessionLocalId: Long,
        pending: SyncStatus = SyncStatus.PENDING,
        transactionType: SyncEntityType = SyncEntityType.TRANSACTION,
        cashEntryTypes: List<SyncEntityType> = SyncEntityType.cashEntries,
    ): List<SyncQueueEntity>

    /** Percepat item yang tadi ditolak 409 karena menunggu data lain (induknya baru saja tersinkron). */
    @Query(
        """
        UPDATE sync_queue SET nextAttemptAt = :nextAttemptAt
        WHERE status = :pending
            AND httpStatus = 409
            AND nextAttemptAt > :nextAttemptAt
            AND (ownerUserId = :ownerUserId OR ownerUserId IS NULL)
        """
    )
    suspend fun releaseWaitingForDependency(
        ownerUserId: String,
        nextAttemptAt: Long,
        pending: SyncStatus = SyncStatus.PENDING,
    ): Int

    @Query("SELECT * FROM sync_queue WHERE status != :syncedStatus ORDER BY eventAt ASC, id ASC")
    suspend fun getAllNonSynced(syncedStatus: SyncStatus = SyncStatus.SYNCED): List<SyncQueueEntity>

    // endregion
}
