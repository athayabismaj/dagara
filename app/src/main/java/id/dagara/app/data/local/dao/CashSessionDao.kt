package id.dagara.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import id.dagara.app.data.local.entity.LocalCashSessionEntity
import id.dagara.app.data.local.model.ScaledDecimal2
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.data.local.model.SyncOperation
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.sync.CashSessionActiveBlockingMatcher
import kotlinx.coroutines.flow.Flow

@Dao
interface CashSessionDao {
    @Query("SELECT * FROM local_cash_sessions WHERE deletedAt IS NULL ORDER BY openedAt DESC")
    fun observeSessions(): Flow<List<LocalCashSessionEntity>>

    @Query("SELECT * FROM local_cash_sessions WHERE status = :status AND deletedAt IS NULL ORDER BY openedAt DESC LIMIT 1")
    suspend fun getLatestByStatus(status: String): LocalCashSessionEntity?

    /**
     * Shift yang pembukaannya diputuskan pemilik "Tidak dicatat" tidak lagi dianggap terbuka. Bila versi lama meninggalkan dua shift
     * terbuka, yang sudah dikenal server didahulukan: shift satunya baru bisa terkirim setelah yang ini ditutup.
     */
    @Query(
        """
        SELECT * FROM local_cash_sessions
        WHERE status = :status
          AND cashierUserId = :cashierUserId
          AND deletedAt IS NULL
          AND syncStatus != 'DISMISSED'
        ORDER BY serverId IS NULL, openedAt DESC
        LIMIT 1
        """
    )
    suspend fun getLatestByStatusAndCashier(
        status: String,
        cashierUserId: String
    ): LocalCashSessionEntity?

    @Query(
        """
        SELECT * FROM local_cash_sessions
        WHERE cashierUserId = :cashierUserId AND closedAt IS NOT NULL AND deletedAt IS NULL AND syncStatus != 'DISMISSED'
        ORDER BY closedAt DESC
        LIMIT 1
        """
    )
    suspend fun getLastClosed(cashierUserId: String): LocalCashSessionEntity?

    @Query(
        """
        SELECT * FROM local_cash_sessions
        WHERE status = :status
          AND deviceId = :deviceId
          AND deletedAt IS NULL
        ORDER BY openedAt DESC
        LIMIT 1
        """
    )
    suspend fun getLatestByStatusAndDevice(
        status: String,
        deviceId: String
    ): LocalCashSessionEntity?

    @Query(
        """
        SELECT * FROM local_cash_sessions
        WHERE status = :status
          AND cashierUserId = :cashierUserId
          AND serverId IS NOT NULL
          AND deletedAt IS NULL
        ORDER BY openedAt DESC
        LIMIT 1
        """
    )
    suspend fun getLatestMirroredByStatusAndCashier(
        status: String,
        cashierUserId: String
    ): LocalCashSessionEntity?

    @Query(
        """
        SELECT * FROM local_cash_sessions
        WHERE status = :status
          AND serverId IS NOT NULL
          AND deletedAt IS NULL
        ORDER BY openedAt DESC
        LIMIT 1
        """
    )
    suspend fun getLatestMirroredByStatus(status: String): LocalCashSessionEntity?

    @Query("SELECT * FROM local_cash_sessions WHERE localId = :localId LIMIT 1")
    suspend fun getByLocalId(localId: Long): LocalCashSessionEntity?

    @Query("SELECT * FROM local_cash_sessions WHERE serverId = :serverId AND deletedAt IS NULL LIMIT 1")
    suspend fun getByServerId(serverId: String): LocalCashSessionEntity?

    @Query("SELECT * FROM local_cash_sessions WHERE serverId = :serverId")
    suspend fun getAllByServerId(serverId: String): List<LocalCashSessionEntity>

    @Query("SELECT * FROM local_cash_sessions WHERE syncStatus = :status ORDER BY createdAt ASC LIMIT :limit")
    suspend fun getBySyncStatus(status: SyncStatus, limit: Int): List<LocalCashSessionEntity>

    @Query(
        """
        SELECT * FROM local_cash_sessions
        WHERE serverId IS NULL
          AND deletedAt IS NULL
          AND syncStatus NOT IN (:syncedStatus, 'DISMISSED')
        ORDER BY openedAt ASC
        """
    )
    suspend fun getUnsyncedOfflineSessions(syncedStatus: SyncStatus = SyncStatus.SYNCED): List<LocalCashSessionEntity>

    @Query("SELECT COUNT(*) FROM local_cash_sessions WHERE status = :status AND deletedAt IS NULL")
    suspend fun countByStatus(status: String): Int

    @Query(
        """
        SELECT COUNT(*) FROM local_cash_sessions
        WHERE serverId IS NULL
          AND deletedAt IS NULL
          AND syncStatus = :pending
          AND (:cashierUserId IS NULL OR cashierUserId = :cashierUserId)
        """
    )
    suspend fun countPendingOpenSessions(
        pending: SyncStatus = SyncStatus.PENDING,
        cashierUserId: String? = null,
    ): Int

    @Query(
        """
        SELECT COUNT(*) FROM local_cash_sessions s
        WHERE s.status = :closedStatus
          AND s.serverId IS NOT NULL
          AND s.deletedAt IS NULL
          AND s.syncStatus = :pending
          AND (:cashierUserId IS NULL OR s.cashierUserId = :cashierUserId)
          AND NOT EXISTS (
              SELECT 1 FROM local_transactions t
              WHERE t.cashSessionLocalId = s.localId
                AND t.deletedAt IS NULL
                AND t.syncStatus IN (:pending, :syncing, :failed, :conflict)
          )
          AND NOT EXISTS (
              SELECT 1 FROM local_cash_expenses e
              WHERE e.cashSessionLocalId = s.localId
                AND e.deletedAt IS NULL
                AND e.syncStatus IN (:pending, :syncing, :failed, :conflict)
          )
        """
    )
    suspend fun countActionablePendingCloseSessions(
        closedStatus: String = "CLOSED",
        pending: SyncStatus = SyncStatus.PENDING,
        syncing: SyncStatus = SyncStatus.SYNCING,
        failed: SyncStatus = SyncStatus.FAILED,
        conflict: SyncStatus = SyncStatus.CONFLICT,
        cashierUserId: String? = null,
    ): Int

    @Query(
        """
        UPDATE local_cash_sessions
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

    @Query(
        """
        SELECT * FROM local_cash_sessions
        WHERE serverId IS NULL
          AND deletedAt IS NULL
          AND (syncStatus = :pending OR syncStatus = :failed)
          AND (:cashierUserId IS NULL OR cashierUserId = :cashierUserId)
        ORDER BY openedAt ASC
        LIMIT :limit
        """
    )
    suspend fun getOpenSyncCandidates(
        pending: SyncStatus,
        failed: SyncStatus,
        limit: Int,
        cashierUserId: String? = null,
    ): List<LocalCashSessionEntity>

    @Query(
        """
        SELECT * FROM local_cash_sessions
        WHERE status = :closedStatus
          AND serverId IS NOT NULL
          AND deletedAt IS NULL
          AND (syncStatus = :pending OR syncStatus = :failed)
          AND (:cashierUserId IS NULL OR cashierUserId = :cashierUserId)
        ORDER BY closedAt ASC
        LIMIT :limit
        """
    )
    suspend fun getCloseSyncCandidates(
        closedStatus: String,
        pending: SyncStatus,
        failed: SyncStatus,
        limit: Int,
        cashierUserId: String? = null,
    ): List<LocalCashSessionEntity>

    @Query(
        """
        SELECT * FROM local_cash_sessions s
        WHERE s.deletedAt IS NULL
          AND (:cashierUserId IS NULL OR s.cashierUserId = :cashierUserId)
          AND (
              (s.serverId IS NULL AND s.syncStatus IN (:pending, :failed))
              OR (s.status = :closedStatus AND s.serverId IS NOT NULL AND s.syncStatus IN (:pending, :failed))
              OR EXISTS (
                  SELECT 1 FROM local_transactions t
                  WHERE t.cashSessionLocalId = s.localId
                    AND t.deletedAt IS NULL
                    AND t.syncStatus IN (:pending, :failed)
                    AND (:cashierUserId IS NULL OR t.cashierUserId = :cashierUserId)
              )
              OR EXISTS (
                  SELECT 1 FROM local_cash_expenses e
                  WHERE e.cashSessionLocalId = s.localId
                    AND e.deletedAt IS NULL
                    AND e.syncStatus IN (:pending, :failed)
              )
          )
        ORDER BY s.openedAt ASC, s.localId ASC
        LIMIT :limit
        """
    )
    suspend fun getSessionsNeedingSync(
        closedStatus: String = "CLOSED",
        pending: SyncStatus = SyncStatus.PENDING,
        failed: SyncStatus = SyncStatus.FAILED,
        limit: Int = 50,
        cashierUserId: String? = null,
    ): List<LocalCashSessionEntity>

    @Query(
        """
        SELECT localId FROM local_cash_sessions
        WHERE deletedAt IS NULL
          AND serverId IS NULL
          AND cashierUserId = :cashierUserId
          AND (
              syncStatus IN (:failed, :conflict)
              OR localId IN (
                  SELECT entityLocalId FROM sync_queue
                  WHERE entityType = :entityType
                    AND operation = :createOperation
                    AND lastErrorCode = :blockedErrorCode
              )
          )
        """
    )
    suspend fun getBlockedOpenSessionIdsForCashier(
        cashierUserId: String,
        blockedErrorCode: String = CashSessionActiveBlockingMatcher.ERROR_CODE_ACTIVE_SESSION_BLOCKING_OPEN,
        failed: SyncStatus = SyncStatus.FAILED,
        conflict: SyncStatus = SyncStatus.CONFLICT,
        entityType: SyncEntityType = SyncEntityType.CASH_SESSION,
        createOperation: SyncOperation = SyncOperation.CREATE,
    ): List<Long>

    @Query(
        """
        UPDATE local_cash_sessions
        SET syncStatus = :pendingStatus,
            updatedAt = :updatedAt
        WHERE localId IN (:localIds)
          AND serverId IS NULL
        """
    )
    suspend fun resetSessionsToPending(
        localIds: List<Long>,
        updatedAt: Long,
        pendingStatus: SyncStatus = SyncStatus.PENDING,
    ): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(session: LocalCashSessionEntity): Long

    @Query(
        """
        UPDATE local_cash_sessions
        SET syncStatus = :syncing,
            syncedAt = NULL,
            updatedAt = :updatedAt
        WHERE localId = :localId
          AND serverId IS NULL
          AND (syncStatus = :pending OR syncStatus = :failed OR syncStatus = :conflict)
        """
    )
    suspend fun markOpenSyncingIfPendingOrFailed(
        localId: Long,
        syncing: SyncStatus,
        pending: SyncStatus,
        failed: SyncStatus,
        conflict: SyncStatus,
        updatedAt: Long
    ): Int

    @Query(
        """
        UPDATE local_cash_sessions
        SET syncStatus = :syncing,
            syncedAt = NULL,
            updatedAt = :updatedAt
        WHERE localId = :localId
          AND status = :closedStatus
          AND serverId IS NOT NULL
          AND (syncStatus = :pending OR syncStatus = :failed OR syncStatus = :conflict)
        """
    )
    suspend fun markCloseSyncingIfPendingOrFailed(
        localId: Long,
        closedStatus: String,
        syncing: SyncStatus,
        pending: SyncStatus,
        failed: SyncStatus,
        conflict: SyncStatus,
        updatedAt: Long
    ): Int

    @Query(
        """
        UPDATE local_cash_sessions
        SET serverId = :serverId,
            syncStatus = :syncStatus,
            syncedAt = :syncedAt,
            updatedAt = :updatedAt
        WHERE localId = :localId
        """
    )
    suspend fun markOpenSynced(
        localId: Long,
        serverId: String,
        syncStatus: SyncStatus,
        syncedAt: Long,
        updatedAt: Long
    ): Unit

    @Query(
        """
        UPDATE local_cash_sessions
        SET syncStatus = :syncStatus,
            syncedAt = :syncedAt,
            updatedAt = :updatedAt
        WHERE localId = :localId
        """
    )
    suspend fun markCloseSynced(
        localId: Long,
        syncStatus: SyncStatus,
        syncedAt: Long,
        updatedAt: Long
    ): Unit

    @Query(
        """
        UPDATE local_cash_sessions
        SET syncStatus = :syncStatus,
            syncedAt = :syncedAt,
            updatedAt = :updatedAt
        WHERE localId = :localId
        """
    )
    suspend fun updateSyncStatus(
        localId: Long,
        syncStatus: SyncStatus,
        syncedAt: Long?,
        updatedAt: Long
    ): Unit

    @Query(
        """
        UPDATE local_cash_sessions
        SET status = :status,
            closedAt = :closedAt,
            expectedCash = :expectedCash,
            actualCash = :actualCash,
            difference = :difference,
            closingNote = :closingNote,
            syncStatus = :syncStatus,
            updatedAt = :updatedAt
        WHERE localId = :localId
        """
    )
    suspend fun closeSession(
        localId: Long,
        status: String,
        closedAt: Long,
        expectedCash: ScaledDecimal2?,
        actualCash: ScaledDecimal2?,
        difference: ScaledDecimal2?,
        closingNote: String?,
        syncStatus: SyncStatus,
        updatedAt: Long
    ): Unit

    @Query(
        """
        SELECT COUNT(*) FROM local_cash_sessions
        WHERE deletedAt IS NULL
          AND syncStatus NOT IN (:syncedStatus, 'DISMISSED')
          AND (:cashierUserId IS NULL OR cashierUserId = :cashierUserId)
        """
    )
    suspend fun countAllUnsyncedForUser(
        cashierUserId: String?,
        syncedStatus: SyncStatus = SyncStatus.SYNCED,
    ): Int

    @Query(
        """
        UPDATE local_cash_sessions
        SET status = :closedStatus,
            closedAt = COALESCE(closedAt, :closedAt),
            syncStatus = :syncedStatus,
            syncedAt = :syncedAt,
            updatedAt = :updatedAt
        WHERE deletedAt IS NULL
          AND status = :openStatus
          AND serverId IS NOT NULL
          AND syncStatus = :syncedStatus
          AND (:cashierUserId IS NULL OR cashierUserId = :cashierUserId OR cashierUserId IS NULL)
        """
    )
    suspend fun markMirroredOpenSessionsClosed(
        cashierUserId: String?,
        closedAt: Long,
        updatedAt: Long,
        syncedAt: Long = updatedAt,
        openStatus: String = "OPEN",
        closedStatus: String = "CLOSED",
        syncedStatus: SyncStatus = SyncStatus.SYNCED,
    ): Int

    @Query(
        """
        SELECT localId FROM local_cash_sessions
        WHERE UPPER(TRIM(status)) != UPPER(:closedStatus)
           OR syncStatus != :syncedStatus
           OR serverId IS NULL
           OR TRIM(serverId) = ''
        UNION
        SELECT entityLocalId FROM sync_queue
        WHERE entityType = :sessionEntityType
          AND status != :syncedStatus
        UNION
        SELECT DISTINCT cashSessionLocalId FROM local_transactions
        WHERE cashSessionLocalId IS NOT NULL
          AND (
              syncStatus != :syncedStatus
              OR EXISTS (
                  SELECT 1 FROM local_transaction_items i
                  WHERE i.transactionLocalId = local_transactions.localId
                    AND i.syncStatus != :syncedStatus
              )
              OR EXISTS (
                  SELECT 1 FROM local_payments p
                  WHERE p.transactionLocalId = local_transactions.localId
                    AND p.syncStatus != :syncedStatus
              )
              OR EXISTS (
                  SELECT 1 FROM local_receivables r
                  WHERE r.transactionLocalId = local_transactions.localId
                    AND r.syncStatus != :syncedStatus
              )
              OR EXISTS (
                  SELECT 1 FROM sync_queue q
                  WHERE q.entityType = :txEntityType
                    AND q.entityLocalId = local_transactions.localId
                    AND q.status != :syncedStatus
              )
          )
        UNION
        SELECT DISTINCT cashSessionLocalId FROM local_cash_expenses
        WHERE cashSessionLocalId IS NOT NULL
          AND (
              syncStatus != :syncedStatus
              OR EXISTS (
                  SELECT 1 FROM sync_queue q
                  WHERE q.entityType IN (:cashEntryTypes)
                    AND q.entityLocalId = local_cash_expenses.localId
                    AND q.status != :syncedStatus
              )
          )
        """
    )
    suspend fun getProtectedSessionIds(
        closedStatus: String = "CLOSED",
        syncedStatus: SyncStatus = SyncStatus.SYNCED,
        txEntityType: SyncEntityType = SyncEntityType.TRANSACTION,
        sessionEntityType: SyncEntityType = SyncEntityType.CASH_SESSION,
        cashEntryTypes: List<SyncEntityType> = SyncEntityType.cashEntries,
    ): List<Long>

    @Query(
        """
        SELECT s.localId FROM local_cash_sessions s
        WHERE UPPER(TRIM(s.status)) = UPPER(:closedStatus)
          AND s.syncStatus = :syncedStatus
          AND s.serverId IS NOT NULL
          AND TRIM(s.serverId) != ''
          AND COALESCE(s.closedAt, s.syncedAt, s.updatedAt) < :cutoffMillis
          AND COALESCE(s.syncedAt, s.updatedAt) < :cutoffMillis
          AND NOT EXISTS (
              SELECT 1 FROM local_transactions t
              WHERE t.cashSessionLocalId = s.localId
          )
          AND NOT EXISTS (
              SELECT 1 FROM local_cash_expenses e
              WHERE e.cashSessionLocalId = s.localId
          )
        """
    )
    suspend fun getSyncedClosedSessionCandidatesOlderThan(
        cutoffMillis: Long,
        closedStatus: String = "CLOSED",
        syncedStatus: SyncStatus = SyncStatus.SYNCED,
    ): List<Long>

    @Query("DELETE FROM local_cash_sessions WHERE localId IN (:localIds)")
    suspend fun deleteByLocalIds(localIds: List<Long>): Int

    @Query("SELECT COUNT(*) FROM local_cash_sessions WHERE UPPER(TRIM(status)) = 'OPEN' AND deletedAt IS NULL")
    suspend fun countOpenSessions(): Int

    @Query(
        """
        SELECT * FROM local_cash_sessions
        WHERE syncStatus != :syncedStatus
           OR (UPPER(TRIM(status)) = 'OPEN' AND deletedAt IS NULL)
        ORDER BY openedAt ASC, localId ASC
        """
    )
    suspend fun getUnsyncedOrOpenSessions(syncedStatus: SyncStatus = SyncStatus.SYNCED): List<LocalCashSessionEntity>
}
