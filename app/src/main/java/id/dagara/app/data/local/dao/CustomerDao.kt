package id.dagara.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import id.dagara.app.data.local.entity.LocalCustomerEntity
import id.dagara.app.data.local.model.ScaledDecimal2
import id.dagara.app.data.local.model.SyncStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface CustomerDao {
    @Query("SELECT * FROM local_customers WHERE deletedAt IS NULL ORDER BY name ASC")
    fun observeCustomers(): Flow<List<LocalCustomerEntity>>

    @Query(
        """
        SELECT * FROM local_customers
        WHERE deletedAt IS NULL
            AND (
                :status IS NULL
                OR :status = 'all'
                OR (:status = 'active' AND isActive = 1)
                OR (:status = 'inactive' AND isActive = 0)
            )
            AND (:query IS NULL OR name LIKE '%' || :query || '%' OR phone LIKE '%' || :query || '%')
        ORDER BY name ASC
        LIMIT :limit OFFSET :offset
        """
    )
    suspend fun getCachedCustomers(
        query: String?,
        status: String? = null,
        limit: Int,
        offset: Int
    ): List<LocalCustomerEntity>

    @Query(
        """
        SELECT COUNT(*) FROM local_customers
        WHERE deletedAt IS NULL
            AND (
                :status IS NULL
                OR :status = 'all'
                OR (:status = 'active' AND isActive = 1)
                OR (:status = 'inactive' AND isActive = 0)
            )
            AND (:query IS NULL OR name LIKE '%' || :query || '%' OR phone LIKE '%' || :query || '%')
        """
    )
    suspend fun countCachedCustomers(
        query: String?,
        status: String? = null
    ): Long

    @Query("SELECT * FROM local_customers WHERE localId = :localId LIMIT 1")
    suspend fun getByLocalId(localId: Long): LocalCustomerEntity?

    @Query("SELECT * FROM local_customers WHERE serverId = :serverId LIMIT 1")
    suspend fun getByServerId(serverId: String): LocalCustomerEntity?

    @Query("SELECT * FROM local_customers WHERE clientGeneratedId = :clientGeneratedId LIMIT 1")
    suspend fun getByClientGeneratedId(clientGeneratedId: String): LocalCustomerEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(customer: LocalCustomerEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustomers(customers: List<LocalCustomerEntity>): Unit

    @Query("UPDATE local_customers SET syncStatus = :status, updatedAt = :updatedAt WHERE localId = :localId")
    suspend fun updateSyncStatus(
        localId: Long,
        status: SyncStatus,
        updatedAt: Long
    ): Unit

    @Query("UPDATE local_customers SET outstandingAmount = outstandingAmount + :amount WHERE serverId = :serverId")
    suspend fun addOutstanding(serverId: String, amount: ScaledDecimal2): Unit

    @Query("UPDATE local_customers SET deletedAt = :deletedAt, syncStatus = :status WHERE localId = :localId")
    suspend fun markDeleted(
        localId: Long,
        deletedAt: Long,
        status: SyncStatus
    ): Unit

    @Query("SELECT * FROM local_customers WHERE syncStatus != :syncedStatus ORDER BY createdAt ASC, localId ASC")
    suspend fun getUnsyncedCustomersForExport(syncedStatus: SyncStatus = SyncStatus.SYNCED): List<LocalCustomerEntity>
}
