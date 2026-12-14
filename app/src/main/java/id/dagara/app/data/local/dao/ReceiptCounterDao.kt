package id.dagara.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import id.dagara.app.data.local.entity.LocalReceiptCounterEntity

@Dao
interface ReceiptCounterDao {
    @Query("SELECT * FROM local_receipt_counters WHERE terminalCode = :terminalCode AND dateWib = :dateWib LIMIT 1")
    suspend fun get(terminalCode: String, dateWib: String): LocalReceiptCounterEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: LocalReceiptCounterEntity)

    @Query(
        """
        UPDATE local_receipt_counters
        SET lastSequence = :expectedSequence - 1,
            updatedAt = :updatedAt
        WHERE terminalCode = :terminalCode
          AND dateWib = :dateWib
          AND lastSequence = :expectedSequence
        """
    )
    suspend fun rollbackIfLatest(
        terminalCode: String,
        dateWib: String,
        expectedSequence: Int,
        updatedAt: Long,
    ): Int

    @Query("DELETE FROM local_receipt_counters WHERE dateWib < :cutoffDateWib")
    suspend fun deleteBeforeDateWib(cutoffDateWib: String): Int
}
