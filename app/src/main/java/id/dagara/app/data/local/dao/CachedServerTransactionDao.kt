package id.dagara.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import id.dagara.app.data.local.entity.CachedServerTransactionEntity

@Dao
interface CachedServerTransactionDao {
    @Query(
        """
        SELECT * FROM cached_server_transactions
        WHERE ownerUserId = :ownerUserId AND serverId = :serverId
        LIMIT 1
        """
    )
    suspend fun getByOwnerAndServerId(
        ownerUserId: String,
        serverId: String,
    ): CachedServerTransactionEntity?

    @Query(
        """
        SELECT * FROM cached_server_transactions
        WHERE ownerUserId = :ownerUserId AND serverId IN (:serverIds)
        """
    )
    suspend fun getByOwnerAndServerIds(
        ownerUserId: String,
        serverIds: List<String>,
    ): List<CachedServerTransactionEntity>

    @Query(
        """
        SELECT * FROM cached_server_transactions
        WHERE ownerUserId = :ownerUserId
        ORDER BY transactionEpochMillis DESC, cachedAt DESC
        """
    )
    suspend fun getAllForOwner(ownerUserId: String): List<CachedServerTransactionEntity>

    @Query(
        """
        SELECT MAX(cachedAt) FROM cached_server_transactions
        WHERE ownerUserId = :ownerUserId
        """
    )
    suspend fun getMaxCachedAtForOwner(ownerUserId: String): Long?

    @Query(
        """
        SELECT COUNT(*) FROM cached_server_transactions
        WHERE ownerUserId = :ownerUserId
        """
    )
    suspend fun countForOwner(ownerUserId: String): Int

    @Query("SELECT DISTINCT ownerUserId FROM cached_server_transactions")
    suspend fun getDistinctOwnerUserIds(): List<String>

    @Query(
        """
        SELECT * FROM cached_server_transactions
        WHERE ownerUserId = :ownerUserId
          AND ((:activeSessionId IS NOT NULL AND sessionId = :activeSessionId) OR transactionEpochMillis >= :sinceEpochMillis)
          AND (hasDetail = 0 OR detailJson IS NULL OR detailStatus IS NULL OR UPPER(TRIM(detailStatus)) != UPPER(TRIM(status)))
        ORDER BY transactionEpochMillis DESC, cachedAt DESC
        LIMIT :limit
        """
    )
    suspend fun getCandidatesNeedingDetailPrefetch(
        ownerUserId: String,
        activeSessionId: String?,
        sinceEpochMillis: Long,
        limit: Int,
    ): List<CachedServerTransactionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CachedServerTransactionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<CachedServerTransactionEntity>)

    @Query(
        """
        UPDATE cached_server_transactions
        SET status = :status,
            cachedAt = :cachedAt
        WHERE ownerUserId = :ownerUserId AND serverId = :serverId
        """
    )
    suspend fun updateStatus(
        ownerUserId: String,
        serverId: String,
        status: String,
        cachedAt: Long,
    ): Int

    @Query(
        """
        DELETE FROM cached_server_transactions
        WHERE ownerUserId = :ownerUserId AND transactionEpochMillis < :cutoffEpochMillis
        """
    )
    suspend fun deleteOlderThan(
        ownerUserId: String,
        cutoffEpochMillis: Long,
    ): Int

    @Query(
        """
        DELETE FROM cached_server_transactions
        WHERE transactionEpochMillis < :cutoffEpochMillis
        """
    )
    suspend fun deleteOlderThanAllOwners(cutoffEpochMillis: Long): Int

    @Query(
        """
        DELETE FROM cached_server_transactions
        WHERE ownerUserId = :ownerUserId
          AND serverId IN (
              SELECT serverId FROM cached_server_transactions
              WHERE ownerUserId = :ownerUserId
              ORDER BY transactionEpochMillis DESC, cachedAt DESC, serverId DESC
              LIMIT -1 OFFSET :maxRows
          )
        """
    )
    suspend fun trimToCapForOwner(
        ownerUserId: String,
        maxRows: Int,
    ): Int

    @Query("DELETE FROM cached_server_transactions WHERE ownerUserId = :ownerUserId")
    suspend fun deleteAllForOwner(ownerUserId: String): Int
}
