package id.dagara.app.data.cash

import id.dagara.app.data.local.dao.PendingSubmissionDao
import id.dagara.app.data.local.database.PendingSubmissionRecord
import id.dagara.app.data.local.database.PendingSubmissionStatus
import id.dagara.app.data.local.entity.PendingSubmissionEntity
import id.dagara.app.data.sync.runSuspendCatching
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json

/**
 * Data layar Kas shift dari server, disimpan sebagai catatan layar di `pending_submissions`: menambah tabel berarti menaikkan versi
 * database dan itu menghapus antrean yang belum terkirim. Bukan kiriman, jadi tidak dihitung sebagai data yang belum terkirim.
 */
internal class ShiftStateStore(private val dao: PendingSubmissionDao) {
    suspend fun <T> save(ownerUserId: String, scope: String, value: T, serializer: KSerializer<T>, savedAt: Long) = dao.upsert(
        PendingSubmissionEntity(
            ownerUserId = ownerUserId, scope = scope, idempotencyKey = scope, intentJson = scope,
            payloadJson = json.encodeToString(serializer, value), status = PendingSubmissionStatus.IN_FLIGHT.name,
            schemaVersion = PendingSubmissionRecord.CURRENT_SCHEMA_VERSION, createdAt = savedAt, updatedAt = savedAt,
        )
    )

    suspend fun <T> load(ownerUserId: String, scope: String, serializer: KSerializer<T>): T? {
        val raw = dao.get(ownerUserId, scope)?.payloadJson ?: return null
        return runSuspendCatching { json.decodeFromString(serializer, raw) }.getOrNull()
    }

    suspend fun delete(ownerUserId: String, scope: String) = dao.delete(ownerUserId, scope)

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
    }
}
