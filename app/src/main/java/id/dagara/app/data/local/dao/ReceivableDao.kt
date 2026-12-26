package id.dagara.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import id.dagara.app.data.local.entity.LocalReceivableEntity
import id.dagara.app.data.local.model.ScaledDecimal2
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.data.local.model.SyncStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface ReceivableDao {
    @Query("SELECT * FROM local_receivables WHERE deletedAt IS NULL ORDER BY occurredAt DESC")
    fun observeReceivables(): Flow<List<LocalReceivableEntity>>

    @Query("SELECT * FROM local_receivables WHERE localId = :localId LIMIT 1")
    suspend fun getByLocalId(localId: Long): LocalReceivableEntity?

    @Query("SELECT * FROM local_receivables WHERE transactionLocalId = :transactionLocalId AND deletedAt IS NULL ORDER BY createdAt ASC")
    suspend fun getByTransaction(transactionLocalId: Long): List<LocalReceivableEntity>

    @Query("SELECT * FROM local_receivables WHERE syncStatus = :status ORDER BY createdAt ASC LIMIT :limit")
    suspend fun getBySyncStatus(status: SyncStatus, limit: Int): List<LocalReceivableEntity>

    /**
     * Piutang dari penjualan di HP ini yang belum terhitung di data pelanggan: belum terkirim, atau baru terkirim setelah
     * [countedUntil]. Penjualan yang dibatalkan pemilik saat peninjauan tidak ikut.
     */
    @Query(
        """
        SELECT r.remainingAmount FROM local_receivables r
        INNER JOIN local_transactions t ON t.localId = r.transactionLocalId
        WHERE r.deletedAt IS NULL AND t.deletedAt IS NULL
            AND (r.customerLocalId = :customerLocalId OR (:customerServerId IS NOT NULL AND r.customerServerId = :customerServerId))
            AND (t.syncStatus != :syncedStatus OR COALESCE(t.syncedAt, 0) > :countedUntil)
            AND NOT EXISTS (
                SELECT 1 FROM sync_queue q
                WHERE q.entityLocalId = t.localId AND q.entityType = :entityType
                    AND (q.status = :dismissedStatus OR q.lastErrorCode = :rejectedCode)
            )
        """
    )
    suspend fun getUncountedDebts(
        customerLocalId: Long,
        customerServerId: String?,
        countedUntil: Long,
        rejectedCode: String,
        syncedStatus: SyncStatus = SyncStatus.SYNCED,
        dismissedStatus: SyncStatus = SyncStatus.DISMISSED,
        entityType: SyncEntityType = SyncEntityType.TRANSACTION,
    ): List<ScaledDecimal2>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(receivable: LocalReceivableEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReceivables(receivables: List<LocalReceivableEntity>): Unit

    @Query("UPDATE local_receivables SET paidAmount = :paidAmount, remainingAmount = :remainingAmount, status = :status, syncStatus = :syncStatus, updatedAt = :updatedAt WHERE localId = :localId")
    suspend fun updatePaymentState(
        localId: Long,
        paidAmount: ScaledDecimal2,
        remainingAmount: ScaledDecimal2,
        status: String,
        syncStatus: SyncStatus,
        updatedAt: Long
    ): Unit

    @Query(
        """
        UPDATE local_receivables
        SET syncStatus = :syncStatus,
            syncedAt = NULL,
            updatedAt = :updatedAt
        WHERE transactionLocalId = :transactionLocalId
            AND syncStatus != :syncedStatus
        """
    )
    suspend fun markReceivablesFailed(
        transactionLocalId: Long,
        syncStatus: SyncStatus,
        syncedStatus: SyncStatus,
        updatedAt: Long
    ): Unit

    @Query(
        """
        UPDATE local_receivables
        SET syncStatus = :failed,
            syncedAt = NULL,
            updatedAt = :updatedAt
        WHERE transactionLocalId IN (
            SELECT localId
            FROM local_transactions
            WHERE syncStatus = :syncing
                AND (updatedAt < :cutoffUpdatedAt OR updatedAt > :updatedAt)
        )
            AND syncStatus != :syncedStatus
        """
    )
    suspend fun recoverStaleSyncingReceivables(
        syncing: SyncStatus,
        failed: SyncStatus,
        syncedStatus: SyncStatus,
        cutoffUpdatedAt: Long,
        updatedAt: Long
    ): Unit

    @Query(
        """
        UPDATE local_receivables
        SET serverId = :serverId,
            transactionServerId = :transactionServerId,
            syncStatus = :syncStatus,
            syncedAt = :syncedAt,
            updatedAt = :updatedAt
        WHERE localId = :localId
        """
    )
    suspend fun markSynced(
        localId: Long,
        serverId: String?,
        transactionServerId: String,
        syncStatus: SyncStatus,
        syncedAt: Long,
        updatedAt: Long
    ): Unit

    @Query(
        """
        DELETE FROM local_receivables
        WHERE transactionLocalId IN (:transactionLocalIds)
          AND syncStatus = :syncedStatus
          AND (
              deletedAt IS NOT NULL
              OR (
                  remainingAmount <= 0
                  AND UPPER(TRIM(status)) IN ('PAID', 'LUNAS', 'SETTLED', 'CANCELLED', 'VOIDED')
              )
          )
        """
    )
    suspend fun deleteSettledByTransactionLocalIds(
        transactionLocalIds: List<Long>,
        syncedStatus: SyncStatus = SyncStatus.SYNCED,
    ): Int

    @Query(
        """
        DELETE FROM local_receivables
        WHERE syncStatus = :syncedStatus
          AND COALESCE(syncedAt, updatedAt) < :cutoffMillis
          AND (
              deletedAt IS NOT NULL
              OR (
                  remainingAmount <= 0
                  AND UPPER(TRIM(status)) IN ('PAID', 'LUNAS', 'SETTLED', 'CANCELLED', 'VOIDED')
              )
          )
          AND NOT EXISTS (
              SELECT 1 FROM local_transactions t
              WHERE t.localId = local_receivables.transactionLocalId
          )
        """
    )
    suspend fun deleteOrphanedSettledSyncedOlderThan(
        cutoffMillis: Long,
        syncedStatus: SyncStatus = SyncStatus.SYNCED,
    ): Int
}
