package id.dagara.app.data.sync.catalog

import id.dagara.app.data.remote.NetworkResult
import java.time.Instant
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/**
 * Delta sync katalog sesuai dagara-be/docs/ARCHITECTURE.md §4:
 * 1. Simpan `meta.serverTime` sinkron terakhir yang BERHASIL.
 * 2. Berikutnya kirim `updatedSince = serverTime − 5 menit` (UTC RFC3339) → overlap MVCC.
 * 3. Baris nonaktif ikut terkirim; klien dedupe `(id, updatedAt)` dan menandai nonaktif (tidak menghapus).
 * Sinkron pertama (tanpa cursor) = full sync berpaginasi.
 */
data class DeltaPage<T>(
    val items: List<T>,
    val page: Int,
    val totalPages: Int,
    val serverTime: String?,
)

interface DeltaCursorStore {
    suspend fun get(resource: String): String?
    suspend fun set(resource: String, serverTime: String)
}

sealed interface DeltaSyncOutcome {
    data class Synced(
        val resource: String,
        val fullSync: Boolean,
        val received: Int,
        val applied: Int,
        val serverTime: String?,
    ) : DeltaSyncOutcome

    data class Failed(val resource: String, val code: String, val message: String) : DeltaSyncOutcome
}

object DeltaSyncPolicy {
    const val OVERLAP_MINUTES = 5L
    const val PAGE_SIZE = 100
    const val MAX_PAGES = 1_000

    private val RFC3339_UTC: DateTimeFormatter = DateTimeFormatter.ISO_INSTANT

    /** `updatedSince` untuk request berikutnya, atau null (full sync) bila cursor kosong/tidak valid. */
    fun updatedSinceFor(cursor: String?): String? {
        val instant = parseInstant(cursor) ?: return null
        return RFC3339_UTC.format(instant.minus(OVERLAP_MINUTES, ChronoUnit.MINUTES).truncatedTo(ChronoUnit.SECONDS))
    }

    fun parseInstant(raw: String?): Instant? {
        val trimmed = raw?.trim()?.takeIf(String::isNotEmpty) ?: return null
        return runCatching { OffsetDateTime.parse(trimmed).toInstant() }.getOrNull()
            ?: runCatching { Instant.parse(trimmed) }.getOrNull()
    }

    /** true bila [incoming] lebih baru ATAU sama dengan [existing] (replay overlap tetap idempoten). */
    fun isNewerOrSame(incoming: String?, existing: String?): Boolean {
        val inc = parseInstant(incoming) ?: return true
        val ex = parseInstant(existing) ?: return true
        return !inc.isBefore(ex)
    }

    /** Dedupe per id, menyisakan versi dengan `updatedAt` terbaru. Urutan kemunculan pertama dipertahankan. */
    fun <T> dedupeLatest(items: List<T>, idOf: (T) -> String, updatedAtOf: (T) -> String?): List<T> {
        val byId = LinkedHashMap<String, T>()
        for (item in items) {
            val id = idOf(item).trim().lowercase()
            val current = byId[id]
            if (current == null || isNewerOrSame(updatedAtOf(item), updatedAtOf(current))) {
                byId[id] = item
            }
        }
        return byId.values.toList()
    }
}

class DeltaSyncRunner(
    private val cursorStore: DeltaCursorStore,
    private val pageSize: Int = DeltaSyncPolicy.PAGE_SIZE,
    private val maxPages: Int = DeltaSyncPolicy.MAX_PAGES,
) {
    /**
     * Menarik semua halaman lalu menerapkan hasil dedupe via [apply] (mengembalikan jumlah baris
     * yang benar-benar diubah). Cursor HANYA dimajukan bila seluruh halaman dan [apply] sukses,
     * memakai `serverTime` halaman pertama (paling awal → aman untuk overlap).
     */
    suspend fun <T> run(
        resource: String,
        fetch: suspend (page: Int, limit: Int, updatedSince: String?) -> NetworkResult<DeltaPage<T>>,
        idOf: (T) -> String,
        updatedAtOf: (T) -> String?,
        apply: suspend (List<T>) -> Int,
    ): DeltaSyncOutcome {
        val cursor = cursorStore.get(resource)
        val updatedSince = DeltaSyncPolicy.updatedSinceFor(cursor)
        val collected = ArrayList<T>()
        var serverTime: String? = null
        var page = 1
        while (page <= maxPages) {
            when (val result = fetch(page, pageSize, updatedSince)) {
                is NetworkResult.Success -> {
                    val data = result.data
                    if (serverTime == null) serverTime = data.serverTime
                    collected += data.items
                    val last = data.totalPages <= page || data.items.size < pageSize
                    if (last) break
                    page++
                }
                is NetworkResult.Error -> return DeltaSyncOutcome.Failed(resource, result.code, result.message)
                is NetworkResult.Exception -> return DeltaSyncOutcome.Failed(
                    resource,
                    "NETWORK_UNAVAILABLE",
                    result.e.message ?: "Koneksi ke server bermasalah.",
                )
            }
        }
        val deduped = DeltaSyncPolicy.dedupeLatest(collected, idOf, updatedAtOf)
        val applied = runCatching { apply(deduped) }.getOrElse { error ->
            return DeltaSyncOutcome.Failed(resource, "LOCAL_APPLY_FAILED", error.message ?: "Gagal menyimpan katalog lokal.")
        }
        serverTime?.takeIf(String::isNotBlank)?.let { cursorStore.set(resource, it) }
        return DeltaSyncOutcome.Synced(
            resource = resource,
            fullSync = updatedSince == null,
            received = collected.size,
            applied = applied,
            serverTime = serverTime,
        )
    }
}
