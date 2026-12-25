package id.dagara.app.data.sync.v1

import id.dagara.app.data.local.entity.SyncQueueEntity
import kotlinx.serialization.encodeToString

/** Penanda aplikasi di `sync_queue.flagsJson`. Beberapa penanda bisa ada bersamaan tanpa saling menimpa. */
internal object SyncQueueMarks {
    fun has(item: SyncQueueEntity, mark: String): Boolean = mark in read(item.flagsJson)

    fun set(item: SyncQueueEntity, mark: String, present: Boolean): SyncQueueEntity {
        val others = read(item.flagsJson) - mark
        val all = if (present) others + mark else others
        return item.copy(flagsJson = all.takeIf { it.isNotEmpty() }?.let { SyncPayloads.json.encodeToString(it) })
    }

    private fun read(flagsJson: String?): List<String> =
        flagsJson?.let { runCatching { SyncPayloads.json.decodeFromString<List<String>>(it) }.getOrNull() }.orEmpty()
}
