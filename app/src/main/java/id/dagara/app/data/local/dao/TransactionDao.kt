package id.dagara.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import id.dagara.app.data.local.entity.LocalTransactionEntity
import id.dagara.app.data.local.model.LocalPendingTransactionWithError
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.data.local.model.SyncStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface TransactionDao {
    @Query("SELECT * FROM local_transactions WHERE deletedAt IS NULL ORDER BY occurredAt DESC")
    fun observeTransactions(): Flow<List<LocalTransactionEntity>>

    @Query("SELECT * FROM local_transactions WHERE localId = :localId LIMIT 1")
    suspend fun getByLocalId(localId: Long): LocalTransactionEntity?

    @Query("SELECT * FROM local_transactions WHERE clientGeneratedId = :clientGeneratedId LIMIT 1")
    suspend fun getByClientGeneratedId(clientGeneratedId: String): LocalTransactionEntity?

    @Query("SELECT COUNT(*) FROM local_transactions WHERE clientGeneratedId = :clientGeneratedId")
    suspend fun countByClientGeneratedId(clientGeneratedId: String): Int

    @Query("SELECT * FROM local_transactions WHERE serverId = :serverId LIMIT 1")
    suspend fun getByServerId(serverId: String): LocalTransactionEntity?

    @Query("SELECT * FROM local_transactions WHERE serverId = :serverId AND cashierUserId = :cashierUserId AND deletedAt IS NULL LIMIT 1")
    suspend fun getByServerIdForCashier(serverId: String, cashierUserId: String): LocalTransactionEntity?

    @Query("SELECT * FROM local_transactions WHERE deletedAt IS NULL AND cashierUserId = :cashierUserId ORDER BY occurredAt DESC")
    suspend fun getNonDeletedForCashier(cashierUserId: String): List<LocalTransactionEntity>

    /** Belum tercatat di server dan belum diputuskan pemilik; lihat [SyncStatus.isUnsent]. */
    @Query(
        "SELECT * FROM local_transactions WHERE deletedAt IS NULL AND cashierUserId = :cashierUserId " +
            "AND syncStatus NOT IN ('SYNCED', 'DISMISSED') ORDER BY occurredAt DESC, localId DESC"
    )
    fun observeUnsentOfCashier(cashierUserId: String): Flow<List<LocalTransactionEntity>>

    @Query(
        """
        SELECT * FROM local_transactions
        WHERE cashSessionLocalId = :cashSessionLocalId
          AND deletedAt IS NULL
        ORDER BY occurredAt ASC
        """
    )
    suspend fun getByCashSession(cashSessionLocalId: Long): List<LocalTransactionEntity>

    @Query("UPDATE local_transactions SET cashSessionLocalId = :toLocalId WHERE cashSessionLocalId = :fromLocalId")
    suspend fun moveToCashSession(fromLocalId: Long, toLocalId: Long): Int

    @Query("SELECT * FROM local_transactions WHERE syncStatus = :status ORDER BY createdAt ASC LIMIT :limit")
    suspend fun getBySyncStatus(status: SyncStatus, limit: Int): List<LocalTransactionEntity>

    @Query(
        """
        SELECT localId
        FROM local_transactions
        WHERE deletedAt IS NULL
            AND (syncStatus = :pending OR syncStatus = :failed)
        ORDER BY occurredAt ASC
        """
    )
    suspend fun getSyncableLocalIds(
        pending: SyncStatus,
        failed: SyncStatus
    ): List<Long>

    @Query(
        """
        SELECT localId
        FROM local_transactions
        WHERE deletedAt IS NULL
            AND syncStatus = :pending
            AND (:cashierUserId IS NULL OR cashierUserId = :cashierUserId)
        ORDER BY occurredAt ASC
        LIMIT :limit
        """
    )
    suspend fun getPendingLocalIdsForAutoSync(
        pending: SyncStatus,
        limit: Int,
        cashierUserId: String? = null,
    ): List<Long>

    @Query(
        """
        SELECT localId
        FROM local_transactions
        WHERE cashSessionLocalId = :cashSessionLocalId
          AND deletedAt IS NULL
          AND syncStatus IN (:pending, :failed)
          AND (:cashierUserId IS NULL OR cashierUserId = :cashierUserId)
        ORDER BY occurredAt ASC, localId ASC
        LIMIT :limit
        """
    )
    suspend fun getPendingLocalIdsForSession(
        cashSessionLocalId: Long,
        pending: SyncStatus = SyncStatus.PENDING,
        failed: SyncStatus = SyncStatus.PENDING,
        limit: Int,
        cashierUserId: String? = null,
    ): List<Long>

    @Query(
        """
        SELECT localId
        FROM local_transactions
        WHERE cashSessionLocalId IS NULL
          AND deletedAt IS NULL
          AND syncStatus IN (:pending, :failed)
          AND (:cashierUserId IS NULL OR cashierUserId = :cashierUserId)
        ORDER BY occurredAt ASC, localId ASC
        LIMIT :limit
        """
    )
    suspend fun getPendingLocalIdsWithoutLocalSession(
        pending: SyncStatus = SyncStatus.PENDING,
        failed: SyncStatus = SyncStatus.PENDING,
        limit: Int,
        cashierUserId: String? = null,
    ): List<Long>

    @Query(
        """
        SELECT COUNT(*)
        FROM local_transactions
        WHERE deletedAt IS NULL
            AND syncStatus = :pending
            AND (:cashierUserId IS NULL OR cashierUserId = :cashierUserId)
        """
    )
    suspend fun countPendingTransactions(
        pending: SyncStatus = SyncStatus.PENDING,
        cashierUserId: String? = null,
    ): Int

    @Query(
        """
        SELECT * FROM local_transactions
        WHERE deletedAt IS NULL
            AND (syncStatus = :pending OR syncStatus = :syncing OR syncStatus = :failed OR syncStatus = :conflict)
        ORDER BY occurredAt DESC
        LIMIT :limit
        """
    )
    fun observeUnsyncedTransactions(
        pending: SyncStatus,
        syncing: SyncStatus,
        failed: SyncStatus,
        conflict: SyncStatus,
        limit: Int
    ): Flow<List<LocalTransactionEntity>>

    @Query(
        """
        SELECT
            localId,
            transactionCode,
            occurredAt,
            total,
            paidAmount,
            remainingAmount,
            syncStatus,
            (
                SELECT q.lastError
                FROM sync_queue q
                WHERE q.entityLocalId = local_transactions.localId
                    AND q.entityType = :entityType
                ORDER BY q.createdAt DESC
                LIMIT 1
            ) AS lastError
        FROM local_transactions
        WHERE deletedAt IS NULL
            AND (syncStatus = :pending OR syncStatus = :syncing OR syncStatus = :failed OR syncStatus = :conflict)
        ORDER BY occurredAt DESC
        LIMIT :limit
        """
    )
    fun observeUnsyncedTransactionsWithError(
        pending: SyncStatus,
        syncing: SyncStatus,
        failed: SyncStatus,
        conflict: SyncStatus,
        entityType: SyncEntityType,
        limit: Int
    ): Flow<List<LocalPendingTransactionWithError>>

    @Query(
        """
        SELECT
            localId,
            transactionCode,
            occurredAt,
            total,
            paidAmount,
            remainingAmount,
            syncStatus,
            (
                SELECT q.lastError
                FROM sync_queue q
                WHERE q.entityLocalId = local_transactions.localId
                    AND q.entityType = :entityType
                ORDER BY q.createdAt DESC
                LIMIT 1
            ) AS lastError
        FROM local_transactions
        WHERE deletedAt IS NULL
            AND (syncStatus = :pending OR syncStatus = :syncing OR syncStatus = :failed OR syncStatus = :conflict)
            AND (:cashierUserId IS NULL OR cashierUserId = :cashierUserId)
        ORDER BY occurredAt DESC
        LIMIT :limit
        """
    )
    fun observeUnsyncedTransactionsWithErrorForUser(
        pending: SyncStatus,
        syncing: SyncStatus,
        failed: SyncStatus,
        conflict: SyncStatus,
        entityType: SyncEntityType,
        cashierUserId: String?,
        limit: Int
    ): Flow<List<LocalPendingTransactionWithError>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(transaction: LocalTransactionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTransactions(transactions: List<LocalTransactionEntity>): Unit

    @Query("UPDATE local_transactions SET syncStatus = :status, syncedAt = :syncedAt, updatedAt = :updatedAt WHERE localId = :localId")
    suspend fun updateSyncStatus(localId: Long, status: SyncStatus, syncedAt: Long?, updatedAt: Long): Unit

    @Query("UPDATE local_transactions SET status = :status, updatedAt = :updatedAt WHERE serverId = :serverId")
    suspend fun updateStatusByServerId(serverId: String, status: String, updatedAt: Long): Int

    @Query(
        """
        UPDATE local_transactions
        SET cashSessionServerId = :serverId,
            updatedAt = :updatedAt
        WHERE cashSessionLocalId = :cashSessionLocalId
            AND (cashSessionServerId IS NULL OR TRIM(cashSessionServerId) = '')
        """
    )
    suspend fun updateCashSessionServerIdForLocalSession(
        cashSessionLocalId: Long,
        serverId: String,
        updatedAt: Long
    ): Int

    @Query(
        """
        SELECT COUNT(*)
        FROM local_transactions
        WHERE cashSessionLocalId = :cashSessionLocalId
            AND deletedAt IS NULL
            AND (syncStatus = :pending OR syncStatus = :syncing OR syncStatus = :failed OR syncStatus = :conflict)
        """
    )
    suspend fun countUnsyncedByCashSession(
        cashSessionLocalId: Long,
        pending: SyncStatus,
        syncing: SyncStatus,
        failed: SyncStatus,
        conflict: SyncStatus
    ): Int

    @Query(
        """
        UPDATE local_transactions
        SET syncStatus = :syncing,
            syncedAt = NULL,
            updatedAt = :updatedAt
        WHERE localId = :localId
            AND (syncStatus = :pending OR syncStatus = :failed OR syncStatus = :conflict)
        """
    )
    suspend fun markSyncingIfPendingOrFailed(
        localId: Long,
        syncing: SyncStatus,
        pending: SyncStatus,
        failed: SyncStatus,
        conflict: SyncStatus,
        updatedAt: Long
    ): Int

    @Query(
        """
        UPDATE local_transactions
        SET syncStatus = :failed,
            syncedAt = NULL,
            updatedAt = :updatedAt
        WHERE syncStatus = :syncing
            AND (updatedAt < :cutoffUpdatedAt OR updatedAt > :updatedAt)
        """
    )
    suspend fun recoverStaleSyncing(
        syncing: SyncStatus,
        failed: SyncStatus,
        cutoffUpdatedAt: Long,
        updatedAt: Long
    ): Int

    @Query(
        """
        UPDATE local_transactions
        SET serverId = :serverId,
            transactionCode = COALESCE(NULLIF(TRIM(:receiptNumber), ''), transactionCode),
            syncStatus = :status,
            syncedAt = :syncedAt,
            updatedAt = :updatedAt
        WHERE localId = :localId
        """
    )
    suspend fun markSynced(
        localId: Long,
        serverId: String,
        status: SyncStatus,
        syncedAt: Long,
        updatedAt: Long,
        receiptNumber: String? = null,
    ): Unit

    @Query("SELECT transactionCode FROM local_transactions WHERE deletedAt IS NULL AND transactionCode LIKE :prefix")
    suspend fun getTransactionCodesForDatePrefix(prefix: String): List<String>

    @Query("SELECT COUNT(*) FROM local_transactions WHERE deletedAt IS NULL AND syncStatus NOT IN (:syncedStatus, 'DISMISSED') AND (:cashierUserId IS NULL OR cashierUserId = :cashierUserId)")
    suspend fun countAllUnsyncedForUser(
        cashierUserId: String?,
        syncedStatus: SyncStatus = SyncStatus.SYNCED,
    ): Int

    @Query("SELECT MAX(occurredAt) FROM local_transactions WHERE cashSessionLocalId = :cashSessionLocalId AND deletedAt IS NULL")
    suspend fun getMaxOccurredAtByCashSession(cashSessionLocalId: Long): Long?

    @Query("UPDATE local_transactions SET deletedAt = :deletedAt, syncStatus = :status, updatedAt = :updatedAt WHERE localId = :localId")
    suspend fun markDeleted(localId: Long, deletedAt: Long, status: SyncStatus, updatedAt: Long): Unit

    @Query(
        """
        SELECT t.localId, t.cashSessionLocalId
        FROM local_transactions t
        WHERE t.syncStatus = :syncedStatus
          AND t.occurredAt < :cutoffMillis
          AND COALESCE(t.syncedAt, t.updatedAt) < :cutoffMillis
          AND NOT EXISTS (
              SELECT 1 FROM local_transaction_items i
              WHERE i.transactionLocalId = t.localId
                AND i.syncStatus != :syncedStatus
          )
          AND NOT EXISTS (
              SELECT 1 FROM local_payments p
              WHERE p.transactionLocalId = t.localId
                AND p.syncStatus != :syncedStatus
          )
          AND NOT EXISTS (
              SELECT 1 FROM local_receivables r
              WHERE r.transactionLocalId = t.localId
                AND (
                    r.syncStatus != :syncedStatus
                    OR (
                        r.deletedAt IS NULL
                        AND (
                            r.remainingAmount > 0
                            OR UPPER(TRIM(r.status)) NOT IN ('PAID', 'LUNAS', 'SETTLED', 'CANCELLED', 'VOIDED')
                        )
                    )
                )
          )
          AND NOT EXISTS (
              SELECT 1 FROM sync_queue q
              WHERE q.entityType = :txEntityType
                AND q.entityLocalId = t.localId
                AND q.status != :syncedStatus
          )
        """
    )
    suspend fun getSyncedRetentionCandidatesOlderThan(
        cutoffMillis: Long,
        syncedStatus: SyncStatus = SyncStatus.SYNCED,
        txEntityType: SyncEntityType = SyncEntityType.TRANSACTION,
    ): List<RetentionTransactionCandidate>

    @Query("SELECT localId FROM local_transactions WHERE cashSessionLocalId IN (:sessionIds)")
    suspend fun getLocalIdsInSessions(sessionIds: List<Long>): List<Long>

    @Query("SELECT localId FROM local_transactions WHERE syncStatus != :syncedStatus")
    suspend fun getUnsyncedLocalIds(syncedStatus: SyncStatus = SyncStatus.SYNCED): List<Long>

    @Query("DELETE FROM local_transactions WHERE localId IN (:localIds)")
    suspend fun deleteByLocalIds(localIds: List<Long>): Int

    @Query(
        """
        SELECT * FROM local_transactions
        WHERE syncStatus != :syncedStatus
           OR localId IN (
               SELECT entityLocalId FROM sync_queue
               WHERE entityType = :txEntityType
                 AND status != :syncedStatus
           )
        ORDER BY occurredAt ASC, localId ASC
        """
    )
    suspend fun getUnsyncedTransactionsForExport(
        syncedStatus: SyncStatus = SyncStatus.SYNCED,
        txEntityType: SyncEntityType = SyncEntityType.TRANSACTION,
    ): List<LocalTransactionEntity>
}

data class RetentionTransactionCandidate(
    val localId: Long,
    val cashSessionLocalId: Long?,
)
