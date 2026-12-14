package id.dagara.app.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import id.dagara.app.data.local.model.ScaledDecimal2
import id.dagara.app.data.local.model.SyncStatus

@Entity(
    tableName = "local_payments",
    indices = [
        Index("serverId"),
        Index(value = ["clientGeneratedId"], unique = true),
        Index("transactionLocalId"),
        Index("transactionServerId"),
        Index("method"),
        Index("paidAt"),
        Index("syncStatus")
    ]
)
data class LocalPaymentEntity(
    @PrimaryKey(autoGenerate = true) val localId: Long = 0,
    val serverId: String? = null,
    val clientGeneratedId: String,
    val deviceId: String? = null,
    val transactionLocalId: Long,
    val transactionServerId: String? = null,
    val method: String,
    val amount: ScaledDecimal2 = ScaledDecimal2.ZERO,
    val reference: String? = null,
    val paidAt: Long = System.currentTimeMillis(),
    val syncStatus: SyncStatus = SyncStatus.PENDING,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncedAt: Long? = null,
    val deletedAt: Long? = null
)
