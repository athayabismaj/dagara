package id.dagara.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import id.dagara.app.data.local.entity.LocalCashExpenseEntity
import id.dagara.app.data.local.model.ScaledDecimal2
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.data.local.model.SyncStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface CashExpenseDao {
    @Query("SELECT * FROM local_cash_expenses WHERE deletedAt IS NULL ORDER BY occurredAt DESC")
    fun observeExpenses(): Flow<List<LocalCashExpenseEntity>>

    @Query("SELECT * FROM local_cash_expenses WHERE cashSessionLocalId = :cashSessionLocalId AND deletedAt IS NULL ORDER BY occurredAt DESC")
    suspend fun getByCashSession(cashSessionLocalId: Long): List<LocalCashExpenseEntity>

    @Query("UPDATE local_cash_expenses SET cashSessionLocalId = :toLocalId WHERE cashSessionLocalId = :fromLocalId")
    suspend fun moveToCashSession(fromLocalId: Long, toLocalId: Long): Int

    @Query("SELECT * FROM local_cash_expenses WHERE localId = :localId AND deletedAt IS NULL LIMIT 1")
    suspend fun getByLocalId(localId: Long): LocalCashExpenseEntity?

    @Query("SELECT * FROM local_cash_expenses WHERE syncStatus = :status ORDER BY createdAt ASC LIMIT :limit")
    suspend fun getBySyncStatus(status: SyncStatus, limit: Int): List<LocalCashExpenseEntity>

    @Query(
        """
        SELECT * FROM local_cash_expenses
        WHERE deletedAt IS NULL
            AND (syncStatus = :pending OR syncStatus = :failed)
            AND (
                :cashierUserId IS NULL
                OR EXISTS (
                    SELECT 1 FROM local_cash_sessions s
                    WHERE s.localId = local_cash_expenses.cashSessionLocalId
                      AND s.cashierUserId = :cashierUserId
                )
            )
        ORDER BY occurredAt ASC
        LIMIT :limit
        """
    )
    suspend fun getSyncCandidates(
        pending: SyncStatus,
        failed: SyncStatus,
        limit: Int,
        cashierUserId: String? = null,
    ): List<LocalCashExpenseEntity>

    @Query(
        """
        SELECT * FROM local_cash_expenses
        WHERE cashSessionLocalId = :cashSessionLocalId
            AND deletedAt IS NULL
            AND (syncStatus = :pending OR syncStatus = :failed)
            AND (
                :cashierUserId IS NULL
                OR EXISTS (
                    SELECT 1 FROM local_cash_sessions s
                    WHERE s.localId = local_cash_expenses.cashSessionLocalId
                      AND s.cashierUserId = :cashierUserId
                )
            )
        ORDER BY occurredAt ASC
        LIMIT :limit
        """
    )
    suspend fun getSyncCandidatesByCashSession(
        cashSessionLocalId: Long,
        pending: SyncStatus,
        failed: SyncStatus,
        limit: Int,
        cashierUserId: String? = null,
    ): List<LocalCashExpenseEntity>

    @Query(
        """
        SELECT * FROM local_cash_expenses
        WHERE cashSessionLocalId IS NULL
          AND deletedAt IS NULL
          AND (syncStatus = :pending OR syncStatus = :failed)
          AND :cashierUserId IS NULL
        ORDER BY occurredAt ASC, localId ASC
        LIMIT :limit
        """
    )
    suspend fun getSyncCandidatesWithoutLocalSession(
        pending: SyncStatus,
        failed: SyncStatus,
        limit: Int,
        cashierUserId: String? = null,
    ): List<LocalCashExpenseEntity>

    @Query(
        """
        SELECT COUNT(*)
        FROM local_cash_expenses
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

    @Query("SELECT COALESCE(SUM(amount), 0) FROM local_cash_expenses WHERE cashSessionLocalId = :cashSessionLocalId AND deletedAt IS NULL")
    suspend fun sumExpensesByCashSession(cashSessionLocalId: Long): ScaledDecimal2

    @Query("SELECT COALESCE(SUM(amount), 0) FROM local_cash_expenses WHERE cashSessionLocalId = :cashSessionLocalId AND deletedAt IS NULL AND (category LIKE 'CASH_IN%' OR category LIKE 'KAS_MASUK%')")
    suspend fun sumCashInByCashSession(cashSessionLocalId: Long): ScaledDecimal2

    @Query("SELECT COALESCE(SUM(amount), 0) FROM local_cash_expenses WHERE cashSessionLocalId = :cashSessionLocalId AND deletedAt IS NULL AND (category NOT LIKE 'CASH_IN%' AND category NOT LIKE 'KAS_MASUK%')")
    suspend fun sumCashOutByCashSession(cashSessionLocalId: Long): ScaledDecimal2

    @Query(
        """
        UPDATE local_cash_expenses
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
        UPDATE local_cash_expenses
        SET syncStatus = :syncing,
            syncedAt = NULL,
            updatedAt = :updatedAt
        WHERE localId = :localId
            AND deletedAt IS NULL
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
        UPDATE local_cash_expenses
        SET serverId = :serverId,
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
        updatedAt: Long
    )

    @Query(
        """
        UPDATE local_cash_expenses
        SET syncStatus = :status,
            syncedAt = :syncedAt,
            updatedAt = :updatedAt
        WHERE localId = :localId
        """
    )
    suspend fun updateSyncStatus(
        localId: Long,
        status: SyncStatus,
        syncedAt: Long?,
        updatedAt: Long
    )

    @Query(
        """
        SELECT COUNT(*)
        FROM local_cash_expenses
        WHERE deletedAt IS NULL
            AND syncStatus = :pending
            AND (
                :cashierUserId IS NULL
                OR EXISTS (
                    SELECT 1 FROM local_cash_sessions s
                    WHERE s.localId = local_cash_expenses.cashSessionLocalId
                      AND s.cashierUserId = :cashierUserId
                )
            )
        """
    )
    suspend fun countPendingExpenses(
        pending: SyncStatus = SyncStatus.PENDING,
        cashierUserId: String? = null,
    ): Int

    @Query(
        """
        UPDATE local_cash_expenses
        SET syncStatus = :targetStatus,
            syncedAt = NULL,
            updatedAt = :updatedAt
        WHERE syncStatus = :syncing
          AND (updatedAt < :cutoffUpdatedAt OR updatedAt > :updatedAt)
        """
    )
    suspend fun recoverStaleSyncing(
        syncing: SyncStatus,
        targetStatus: SyncStatus,
        cutoffUpdatedAt: Long,
        updatedAt: Long,
    ): Int

    @Query("SELECT MAX(occurredAt) FROM local_cash_expenses WHERE cashSessionLocalId = :cashSessionLocalId AND deletedAt IS NULL")
    suspend fun getMaxOccurredAtByCashSession(cashSessionLocalId: Long): Long?

    @Query(
        """
        SELECT COUNT(*)
        FROM local_cash_expenses
        WHERE deletedAt IS NULL
            AND syncStatus NOT IN (:syncedStatus, 'DISMISSED')
            AND (
                :cashierUserId IS NULL
                OR EXISTS (
                    SELECT 1 FROM local_cash_sessions s
                    WHERE s.localId = local_cash_expenses.cashSessionLocalId
                      AND s.cashierUserId = :cashierUserId
                )
            )
        """
    )
    suspend fun countAllUnsyncedForUser(
        cashierUserId: String?,
        syncedStatus: SyncStatus = SyncStatus.SYNCED,
    ): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(expense: LocalCashExpenseEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExpenses(expenses: List<LocalCashExpenseEntity>): Unit

    @Query(
        """
        SELECT e.localId, e.cashSessionLocalId
        FROM local_cash_expenses e
        WHERE e.syncStatus = :syncedStatus
          AND e.occurredAt < :cutoffMillis
          AND COALESCE(e.syncedAt, e.updatedAt) < :cutoffMillis
          AND NOT EXISTS (
              SELECT 1 FROM sync_queue q
              WHERE q.entityType = :expenseEntityType
                AND q.entityLocalId = e.localId
                AND q.status != :syncedStatus
          )
        """
    )
    suspend fun getSyncedRetentionCandidatesOlderThan(
        cutoffMillis: Long,
        syncedStatus: SyncStatus = SyncStatus.SYNCED,
        expenseEntityType: SyncEntityType = SyncEntityType.CASH_EXPENSE,
    ): List<RetentionCashExpenseCandidate>

    @Query("SELECT localId FROM local_cash_expenses WHERE cashSessionLocalId IN (:sessionIds)")
    suspend fun getLocalIdsInSessions(sessionIds: List<Long>): List<Long>

    @Query("SELECT localId FROM local_cash_expenses WHERE syncStatus != :syncedStatus")
    suspend fun getUnsyncedLocalIds(syncedStatus: SyncStatus = SyncStatus.SYNCED): List<Long>

    @Query("DELETE FROM local_cash_expenses WHERE localId IN (:localIds)")
    suspend fun deleteByLocalIds(localIds: List<Long>): Int

    @Query("SELECT * FROM local_cash_expenses WHERE syncStatus != :syncedStatus ORDER BY occurredAt ASC, localId ASC")
    suspend fun getUnsyncedExpensesForExport(syncedStatus: SyncStatus = SyncStatus.SYNCED): List<LocalCashExpenseEntity>
}

data class RetentionCashExpenseCandidate(
    val localId: Long,
    val cashSessionLocalId: Long?,
)
