package id.dagara.app.data.sync.v1

import id.dagara.app.data.local.entity.SyncQueueEntity
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.remote.v1.CreateCustomerRequestDto
import kotlinx.serialization.encodeToString

/**
 * Pelanggan offline yang dibuat kasir sebagai kontraktor (atau dengan limit kredit) selalu ditolak
 * server dengan 403 `FORBIDDEN` sebelum apa pun disimpan, sehingga semua nota pelanggan itu ikut
 * tertahan. Item tersebut dikirim ulang satu kali sebagai pelanggan umum dengan `deviceId` dan
 * `clientGeneratedId` yang sama, jadi server tetap mengenalinya sebagai pelanggan yang sama.
 *
 * Yang dilepas hanya isi kiriman; `payloadJson` di antrean dan harga pada nota tidak berubah.
 */
internal object GeneralCustomerFallback {
    private const val FORBIDDEN = "FORBIDDEN"
    private const val HTTP_FORBIDDEN = 403

    /** Penanda di `sync_queue.flagsJson`: item ini terakhir dikirim sebagai pelanggan umum. */
    private val SENT_AS_GENERAL_JSON = SyncPayloads.json.encodeToString(listOf("SENT_AS_GENERAL_CUSTOMER"))

    /** Isi kiriman ulang, atau `null` bila penolakan ini bukan soal hak kasir atas kontraktor/limit. */
    fun payloadAfterRefusal(item: SyncQueueEntity, refusal: SyncHttpResult): String? {
        if (refusal !is SyncHttpResult.Error || !isForbidden(refusal.httpStatus, refusal.code)) return null
        return generalPayload(item)
    }

    /** Item yang sudah gagal di versi lama dan belum pernah dikirim sebagai pelanggan umum. */
    fun canRecover(item: SyncQueueEntity): Boolean =
        item.status == SyncStatus.FAILED &&
            !wasSentAsGeneral(item) &&
            isForbidden(item.httpStatus, item.lastErrorCode) &&
            generalPayload(item) != null

    fun wasSentAsGeneral(item: SyncQueueEntity): Boolean =
        item.entityType == SyncEntityType.CUSTOMER && item.flagsJson == SENT_AS_GENERAL_JSON

    fun mark(item: SyncQueueEntity, sentAsGeneral: Boolean): SyncQueueEntity =
        if (item.entityType != SyncEntityType.CUSTOMER) item
        else item.copy(flagsJson = SENT_AS_GENERAL_JSON.takeIf { sentAsGeneral })

    private fun isForbidden(httpStatus: Int?, code: String?): Boolean =
        httpStatus == HTTP_FORBIDDEN && code?.trim().equals(FORBIDDEN, ignoreCase = true)

    private fun generalPayload(item: SyncQueueEntity): String? {
        if (item.entityType != SyncEntityType.CUSTOMER) return null
        val request = runCatching {
            SyncPayloads.json.decodeFromString<CreateCustomerRequestDto>(item.payloadJson)
        }.getOrNull() ?: return null
        // Tanpa identitas offline, kiriman ulang bisa menjadi pelanggan ganda.
        if (request.clientGeneratedId.isNullOrBlank() || request.deviceId.isNullOrBlank()) return null
        if (!request.isContractor && (request.creditLimit ?: 0L) <= 0L) return null
        return SyncPayloads.json.encodeToString(request.copy(isContractor = false, creditLimit = null))
    }
}
