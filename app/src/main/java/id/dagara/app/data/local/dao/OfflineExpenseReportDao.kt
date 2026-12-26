package id.dagara.app.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import id.dagara.app.data.local.model.ScaledDecimal2
import id.dagara.app.data.local.model.SyncStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface OfflineExpenseReportDao {
    @Query(
        """
        SELECT
            localId AS localId,
            occurredAt AS occurredAt,
            COALESCE(category, '-') AS category,
            amount AS amount,
            description AS description,
            syncStatus AS syncStatus
        FROM local_cash_expenses
        WHERE deletedAt IS NULL
            AND COALESCE(category, '') NOT LIKE 'CASH_IN%'
            AND occurredAt >= :startAt
            AND occurredAt < :endAt
        ORDER BY occurredAt DESC
        LIMIT :limit
        """
    )
    fun observeExpenses(
        startAt: Long,
        endAt: Long,
        limit: Int
    ): Flow<List<OfflineExpenseReportRow>>
}

data class OfflineExpenseReportRow(
    val localId: Long,
    val occurredAt: Long,
    val category: String,
    val amount: ScaledDecimal2,
    val description: String?,
    val syncStatus: SyncStatus
)
