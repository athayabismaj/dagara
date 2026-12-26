package id.dagara.app.data.sync.v1

import id.dagara.app.data.local.entity.SyncQueueEntity
import kotlinx.serialization.encodeToString

/** Penanda aplikasi di `sync_queue.flagsJson`. Beberapa penanda bisa ada bersamaan tanpa saling menimpa. */
internal object SyncQueueMarks {
    fun has(item: SyncQueueEntity, mark: String): Boolean = mark in read(item.flagsJson)

    fun set(item: SyncQueueEntity, mark: String, present: Boolean): SyncQueueEntity {
        val others = read(item.flagsJson) - mark
        return encoded(item, if (present) others + mark else others)
    }

    /** Isi penanda yang diawali [prefix]. */
    fun value(item: SyncQueueEntity, prefix: String): String? =
        read(item.flagsJson).firstOrNull { it.startsWith(prefix) }?.removePrefix(prefix)

    fun setValue(item: SyncQueueEntity, prefix: String, value: String): SyncQueueEntity =
        encoded(item, read(item.flagsJson).filterNot { it.startsWith(prefix) } + (prefix + value))

    fun withServerFlags(item: SyncQueueEntity, flags: List<String>): SyncQueueEntity = encoded(item, (flags + read(item.flagsJson)).distinct())

    private fun encoded(item: SyncQueueEntity, marks: List<String>) =
        item.copy(flagsJson = marks.takeIf { it.isNotEmpty() }?.let { SyncPayloads.json.encodeToString(it) })

    private fun read(flagsJson: String?): List<String> =
        flagsJson?.let { runCatching { SyncPayloads.json.decodeFromString<List<String>>(it) }.getOrNull() }.orEmpty()
}
