package id.dagara.app.data.local.database

import android.content.Context
import java.io.File
import java.io.RandomAccessFile

/**
 * Berkas database dan dua penanda kecil di sebelahnya.
 *
 * Penandanya di `noBackupFilesDir`: tidak ikut cadangan Android maupun pindah HP, dan terhapus bersama databasenya saat aplikasi
 * dicopot atau datanya dihapus lewat pengaturan Android. Jadi penanda hanya ada bila databasenya memang seharusnya ada.
 */
class DatabaseFiles(
    val database: File,
    markerDirectory: File,
) {
    constructor(context: Context) : this(
        context.getDatabasePath(TbTerminalDatabase.DATABASE_NAME),
        context.noBackupFilesDir,
    )

    private val created = File(markerDirectory, "${database.name}.created")
    private val damaged = File(markerDirectory, "${database.name}.damaged")

    /** Catatan SQLite yang belum digabung ke berkas utama ikut memuat penjualan terakhir. */
    val all: List<File> get() = listOf(database, sibling("-wal"), sibling("-journal")).filter { it.length() > 0 }

    val hasContent: Boolean get() = database.length() > 0
    val wasCreated: Boolean get() = created.exists()
    val isMarkedDamaged: Boolean get() = damaged.exists()

    fun markCreated() {
        if (!wasCreated && hasContent) created.write()
    }

    fun markDamaged() = damaged.write()

    fun clearDamaged() {
        damaged.delete()
    }

    /** Versi yang tertulis di kepala berkas, tanpa membuka databasenya. */
    fun storedVersion(): Int? = runCatching {
        RandomAccessFile(database, "r").use { file ->
            file.seek(USER_VERSION_OFFSET)
            file.readInt()
        }
    }.getOrNull()

    private fun sibling(suffix: String) = File(database.path + suffix)

    private fun File.write() {
        runCatching {
            parentFile?.mkdirs()
            writeText("1")
        }
    }

    private companion object {
        const val USER_VERSION_OFFSET = 60L
    }
}
