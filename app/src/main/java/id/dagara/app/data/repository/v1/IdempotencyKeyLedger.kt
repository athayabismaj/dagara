package id.dagara.app.data.repository.v1

import id.dagara.app.data.local.database.PendingSubmissionRecord
import id.dagara.app.data.local.database.PendingSubmissionStatus
import id.dagara.app.data.local.database.PendingSubmissionStore
import id.dagara.app.data.remote.ServerUnavailabilityClassifier
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.sync.runSuspendCatching
import java.util.UUID

/**
 * Kunci idempotensi per aksi yang DIBUAT SEKALI dan DIPAKAI ULANG saat retry (CLAUDE.md).
 * Disimpan di [PendingSubmissionStore] agar bertahan saat app dimatikan di tengah request.
 * Kunci dilepas hanya setelah hasil definitif (sukses / ditolak server); hasil ambigu
 * (timeout, server tidak terjangkau, 5xx) mempertahankan kunci untuk percobaan berikutnya.
 */
class IdempotencyKeyLedger(
    private val store: PendingSubmissionStore?,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val newKey: () -> String = { UUID.randomUUID().toString() },
) {
    /** Kunci untuk [scope]; dipakai ulang bila [intent] (isi permintaan) sama dengan percobaan sebelumnya. */
    suspend fun keyFor(scope: String, intent: String): String {
        val existing = store?.let { runSuspendCatching { it.load(scope) }.getOrNull() }
        if (existing != null && existing.intentJson == intent) return existing.idempotencyKey
        val key = newKey()
        val now = clockMillis()
        store?.let {
            runSuspendCatching {
                it.save(
                    PendingSubmissionRecord(
                        scope = scope,
                        idempotencyKey = key,
                        intentJson = intent,
                        status = PendingSubmissionStatus.IN_FLIGHT,
                        createdAt = now,
                        updatedAt = now,
                    )
                )
            }
        }
        return key
    }

    /** Lepas kunci bila hasilnya definitif; pertahankan bila ambigu. */
    suspend fun settle(scope: String, result: RepositoryResult<*>) {
        if (isAmbiguous(result)) return
        store?.let { runSuspendCatching { it.clear(scope) } }
    }

    suspend fun clear(scope: String) {
        store?.let { runSuspendCatching { it.clear(scope) } }
    }

    companion object {
        fun isAmbiguous(result: RepositoryResult<*>): Boolean = when (result) {
            is RepositoryResult.Success -> false
            is RepositoryResult.Error -> ServerUnavailabilityClassifier.isServerUnavailable(result) ||
                (result.httpStatus ?: 0) >= 500
            is RepositoryResult.Exception -> true
        }
    }
}
