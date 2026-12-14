package id.dagara.app.data.local.entity

import androidx.room.Entity

@Entity(
    tableName = "local_receipt_counters",
    primaryKeys = ["terminalCode", "dateWib"]
)
data class LocalReceiptCounterEntity(
    val terminalCode: String,
    val dateWib: String,
    val lastSequence: Int,
    val updatedAt: Long,
)
