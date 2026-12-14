package id.dagara.app.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.data.local.model.SyncOperation
import id.dagara.app.data.local.model.SyncStatus

@Entity(
    tableName = "sync_queue",
    indices = [
        Index("tenantId"),
        Index("status"),
        Index("entityType"),
        Index("createdAt"),
        Index("eventAt"),
    ]
)
data class SyncQueueEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val tenantId: String = "",
    val entityType: SyncEntityType,
    val entityLocalId: Long,
    val operation: SyncOperation,
    val payloadJson: String,
    val status: SyncStatus = SyncStatus.PENDING,
    val retryCount: Int = 0,
    val lastError: String? = null,
    val lastErrorCode: String? = null,
    val reviewId: String? = null,
    val reviewReasonCode: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    // v14 (Fase 11b-2, /api/v1/sync): payloadJson = body request v1 yang dibekukan saat dibuat.
    /** Kunci dedupe server `(deviceId, clientGeneratedId)`; tidak pernah berubah. */
    val clientGeneratedId: String? = null,
    val ownerUserId: String? = null,
    /** Waktu kejadian bisnis (urutan kirim kronologis: buka → transaksi/pengeluaran → tutup). */
    val eventAt: Long = 0L,
    /** Retry berikutnya tidak sebelum waktu ini (backoff / Retry-After). */
    val nextAttemptAt: Long = 0L,
    val serverId: String? = null,
    /** Nomor dokumen dari server (SHF-/EXP-/TRX-/CUS-). */
    val documentNumber: String? = null,
    val httpStatus: Int? = null,
    val flagsJson: String? = null,
    val syncedAt: Long? = null,
)
