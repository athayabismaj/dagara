package id.dagara.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import id.dagara.app.data.local.entity.LocalTransactionItemEntity
import id.dagara.app.data.local.model.ScaledDecimal2
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.data.local.model.SyncStatus
import java.math.BigDecimal
import kotlinx.coroutines.flow.Flow

@Dao
interface TransactionItemDao {
    @Query("SELECT * FROM local_transaction_items WHERE transactionLocalId = :transactionLocalId AND deletedAt IS NULL ORDER BY localId ASC")
    fun observeByTransaction(transactionLocalId: Long): Flow<List<LocalTransactionItemEntity>>

    @Query("SELECT * FROM local_transaction_items WHERE transactionLocalId = :transactionLocalId AND deletedAt IS NULL ORDER BY localId ASC")
    suspend fun getByTransaction(transactionLocalId: Long): List<LocalTransactionItemEntity>

    @Query("SELECT * FROM local_transaction_items WHERE syncStatus = :status ORDER BY createdAt ASC LIMIT :limit")
    suspend fun getBySyncStatus(status: SyncStatus, limit: Int): List<LocalTransactionItemEntity>

    /** Baris [productServerId] di penjualan offline yang belum masuk ke stok server, milik akun mana pun di perangkat ini. */
    @Query(
        """
        SELECT DISTINCT i.localId AS itemLocalId, i.transactionLocalId AS transactionLocalId, i.quantity AS quantity,
            i.baseQuantity AS baseQuantity, i.conversionFactor AS conversionFactor, q.status AS status,
            COALESCE(q.ownerUserId, t.cashierUserId) AS ownerUserId
        FROM local_transaction_items i
        INNER JOIN local_transactions t ON t.localId = i.transactionLocalId
        INNER JOIN sync_queue q ON q.entityLocalId = t.localId AND q.entityType = :entityType
        WHERE i.productServerId = :productServerId
            AND i.deletedAt IS NULL
            AND t.deletedAt IS NULL
            AND q.status != :syncedStatus
            AND COALESCE(q.lastErrorCode, '') != :rejectedCode
        """
    )
    suspend fun getUnsentSaleLines(
        productServerId: String,
        rejectedCode: String,
        entityType: SyncEntityType = SyncEntityType.TRANSACTION,
        syncedStatus: SyncStatus = SyncStatus.SYNCED,
    ): List<UnsentSaleLine>

    /** Baris semua penjualan offline yang belum masuk ke stok server, milik akun mana pun di perangkat ini. */
    @Query(
        """
        SELECT i.localId AS itemLocalId, i.transactionLocalId AS transactionLocalId, i.productServerId AS productServerId,
            i.quantity AS quantity, i.baseQuantity AS baseQuantity, i.conversionFactor AS conversionFactor,
            q.status AS status, q.retryCount AS retryCount, q.httpStatus AS httpStatus
        FROM sync_queue q
        INNER JOIN local_transactions t ON t.localId = q.entityLocalId
        INNER JOIN local_transaction_items i ON i.transactionLocalId = t.localId
        WHERE q.entityType = :entityType
            AND q.status NOT IN (:settledStatuses)
            AND COALESCE(q.lastErrorCode, '') != :rejectedCode
            AND i.deletedAt IS NULL
            AND t.deletedAt IS NULL
        """
    )
    suspend fun getAllUnsentStockLines(
        rejectedCode: String,
        entityType: SyncEntityType = SyncEntityType.TRANSACTION,
        settledStatuses: List<SyncStatus> = listOf(SyncStatus.SYNCED, SyncStatus.DISMISSED),
    ): List<UnsentStockLine>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: LocalTransactionItemEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertItems(items: List<LocalTransactionItemEntity>): Unit

    @Query("UPDATE local_transaction_items SET syncStatus = :status, syncedAt = :syncedAt, updatedAt = :updatedAt WHERE localId = :localId")
    suspend fun updateSyncStatus(localId: Long, status: SyncStatus, syncedAt: Long?, updatedAt: Long): Unit

    @Query(
        """
        UPDATE local_transaction_items
        SET syncStatus = :status,
            syncedAt = NULL,
            updatedAt = :updatedAt
        WHERE transactionLocalId = :transactionLocalId
            AND syncStatus != :syncedStatus
        """
    )
    suspend fun markTransactionItemsFailed(
        transactionLocalId: Long,
        status: SyncStatus,
        syncedStatus: SyncStatus,
        updatedAt: Long
    ): Unit

    @Query(
        """
        UPDATE local_transaction_items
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
    suspend fun recoverStaleSyncingItems(
        syncing: SyncStatus,
        failed: SyncStatus,
        syncedStatus: SyncStatus,
        cutoffUpdatedAt: Long,
        updatedAt: Long
    ): Unit

    @Query(
        """
        UPDATE local_transaction_items
        SET transactionServerId = :transactionServerId,
            syncStatus = :status,
            syncedAt = :syncedAt,
            updatedAt = :updatedAt
        WHERE transactionLocalId = :transactionLocalId
        """
    )
    suspend fun markTransactionItemsSynced(
        transactionLocalId: Long,
        transactionServerId: String,
        status: SyncStatus,
        syncedAt: Long,
        updatedAt: Long
    ): Unit

    @Query("DELETE FROM local_transaction_items WHERE transactionLocalId IN (:transactionLocalIds)")
    suspend fun deleteByTransactionLocalIds(transactionLocalIds: List<Long>): Int

    @Query(
        """
        DELETE FROM local_transaction_items
        WHERE syncStatus = :syncedStatus
          AND COALESCE(syncedAt, updatedAt) < :cutoffMillis
          AND NOT EXISTS (
              SELECT 1 FROM local_transactions t
              WHERE t.localId = local_transaction_items.transactionLocalId
          )
        """
    )
    suspend fun deleteOrphanedSyncedOlderThan(
        cutoffMillis: Long,
        syncedStatus: SyncStatus = SyncStatus.SYNCED,
    ): Int
}

/** Hasil [TransactionItemDao.getUnsentSaleLines]. */
data class UnsentSaleLine(
    val itemLocalId: Long,
    val transactionLocalId: Long,
    val quantity: ScaledDecimal2,
    val baseQuantity: BigDecimal?,
    val conversionFactor: BigDecimal?,
    val status: SyncStatus,
    val ownerUserId: String?,
)

/** Hasil [TransactionItemDao.getAllUnsentStockLines]. */
data class UnsentStockLine(
    val itemLocalId: Long,
    val transactionLocalId: Long,
    val productServerId: String?,
    val quantity: ScaledDecimal2,
    val baseQuantity: BigDecimal?,
    val conversionFactor: BigDecimal?,
    val status: SyncStatus,
    val retryCount: Int,
    val httpStatus: Int?,
)
