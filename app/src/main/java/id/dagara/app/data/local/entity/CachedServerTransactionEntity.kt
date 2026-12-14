package id.dagara.app.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import id.dagara.app.data.local.model.ScaledDecimal2

@Entity(
    tableName = "cached_server_transactions",
    primaryKeys = ["ownerUserId", "serverId"],
    indices = [
        Index(value = ["ownerUserId", "transactionEpochMillis"]),
        Index(value = ["ownerUserId", "cachedAt"]),
        Index(value = ["ownerUserId", "receiptId"]),
        Index(value = ["ownerUserId", "status"]),
        Index(value = ["clientGeneratedId"]),
    ]
)
data class CachedServerTransactionEntity(
    val ownerUserId: String,
    val serverId: String,
    val clientGeneratedId: String? = null,
    val receiptId: String,
    val sessionId: String,
    val customerId: String? = null,
    val customerName: String? = null,
    val cashierId: String = "",
    val cashierName: String? = null,
    val paymentMethodsJson: String = "[]",
    val type: String,
    val status: String,
    val total: ScaledDecimal2 = ScaledDecimal2.ZERO,
    val paidAmount: ScaledDecimal2 = ScaledDecimal2.ZERO,
    val remainingAmount: ScaledDecimal2 = ScaledDecimal2.ZERO,
    val createdAtIso: String,
    val transactionEpochMillis: Long,
    val voidedAt: String? = null,
    val voidReason: String? = null,
    val voidedByName: String? = null,
    val refundInfoJson: String? = null,
    val detailJson: String? = null,
    val hasDetail: Boolean = false,
    val detailStatus: String? = null,
    val detailCachedAt: Long? = null,
    val cachedAt: Long,
)
