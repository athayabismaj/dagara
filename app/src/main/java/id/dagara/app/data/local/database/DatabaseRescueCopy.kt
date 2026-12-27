package id.dagara.app.data.local.database

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import id.dagara.app.data.sync.runSuspendCatching
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/** Isi yang masih bisa dibaca dari database yang tidak bisa dibuka aplikasi. */
data class RescueSummary(val unsent: Int, val parked: Int, val uncertain: Int, val openShifts: Int)

/** Keterangan di dalam salinan; dibutuhkan saat memulihkan. Tidak memuat token, kata sandi, maupun PIN. */
data class RescueInfo(val appVersion: String, val deviceId: String, val createdAt: String, val reason: DatabaseStopReason)

/**
 * Salinan data dari HP yang databasenya tidak bisa dibuka: satu ZIP berisi
 * - `database/…`: berkas database apa adanya, sama sampai byte terakhir;
 * - `data.json`: penjualan yang belum terkirim, transaksi diparkir, catatan belum pasti, dan shift, bila masih terbaca;
 * - `info.json` dan `BACA-DULU.txt`.
 *
 * Token, kata sandi, dan PIN tidak pernah disimpan di database (tempatnya di penyimpanan terenkripsi), jadi tidak ikut.
 * Berkas asli hanya dibaca; semua pemeriksaan memakai tiruannya. Cara memulihkan: docs/PENYELAMATAN_DATA.md.
 */
class DatabaseRescueCopy(
    private val files: DatabaseFiles,
    private val workDirectory: File,
) {
    fun summary(): RescueSummary? = readData()?.let(::summaryOf)

    /** `true` bila salinannya sudah dibaca ulang dari tempat simpannya dan sama persis. */
    fun save(info: RescueInfo, output: () -> OutputStream?, input: () -> InputStream?): Boolean {
        val written = linkedMapOf<String, String>()
        val stream = output() ?: return false
        ZipOutputStream(stream.buffered()).use { zip ->
            fun add(name: String, source: InputStream) = source.use {
                zip.putNextEntry(ZipEntry(name))
                written[name] = it.copyAndHash(zip)
                zip.closeEntry()
            }
            val sources = files.all
            if (sources.isEmpty()) return false
            sources.forEach { add("$DATABASE_FOLDER/${it.name}", it.inputStream()) }
            readData()?.let { add(DATA_FILE, JSON.encodeToString(JsonObject.serializer(), it).byteInputStream()) }
            add(INFO_FILE, info.toJson().byteInputStream())
            add(README_FILE, README.byteInputStream())
        }
        return written == input()?.let(::hashesOf)
    }

    private fun hashesOf(source: InputStream): Map<String, String> = ZipInputStream(source.buffered()).use { zip ->
        generateSequence { zip.nextEntry }.associate { it.name to zip.copyAndHash(null) }
    }

    private fun InputStream.copyAndHash(target: OutputStream?): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(BUFFER_SIZE)
        while (true) {
            val count = read(buffer)
            if (count < 0) break
            digest.update(buffer, 0, count)
            target?.write(buffer, 0, count)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** Membuka tiruan database, karena SQLite bisa menulis ke berkas yang dibukanya. */
    private fun readData(): JsonObject? = try {
        workDirectory.deleteRecursively()
        workDirectory.mkdirs()
        files.all.forEach { it.copyTo(File(workDirectory, it.name)) }
        val copy = File(workDirectory, files.database.name)
        SQLiteDatabase.openDatabase(copy.path, null, SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.NO_LOCALIZED_COLLATORS) {}
            .use { db -> JsonObject(SECTIONS.mapValues { (_, query) -> db.rows(query) }) }
            .takeIf { data -> data.values.any { it != JsonNull } }
    } catch (_: Exception) {
        null
    } finally {
        workDirectory.deleteRecursively()
    }

    /** Baris yang sudah terbaca sebelum bagian yang rusak tetap ikut. `null` bila tabelnya sama sekali tidak terbaca. */
    private fun SQLiteDatabase.rows(query: String): JsonElement {
        val rows = mutableListOf<JsonElement>()
        val failure = runCatching {
            rawQuery(query, null).use { cursor -> while (cursor.moveToNext()) rows += cursor.toJson() }
        }.exceptionOrNull()
        return if (failure != null && rows.isEmpty()) JsonNull else JsonArray(rows)
    }

    private fun Cursor.toJson(): JsonObject = buildJsonObject {
        for (column in 0 until columnCount) {
            when (getType(column)) {
                Cursor.FIELD_TYPE_NULL -> put(getColumnName(column), JsonNull)
                Cursor.FIELD_TYPE_INTEGER -> put(getColumnName(column), getLong(column))
                Cursor.FIELD_TYPE_FLOAT -> put(getColumnName(column), getDouble(column))
                Cursor.FIELD_TYPE_STRING -> put(getColumnName(column), getString(column))
            }
        }
    }

    private fun summaryOf(data: JsonObject): RescueSummary {
        fun rows(section: String) = (data[section] as? JsonArray).orEmpty().map { it.jsonObject }
        fun JsonObject.text(column: String) = (get(column) as? JsonPrimitive)?.takeIf { it.isString }?.content
        fun String?.count(key: String): Int =
            this?.let { runCatching { JSON.parseToJsonElement(it).jsonObject.getValue(key).jsonArray.size }.getOrNull() } ?: 0
        return RescueSummary(
            unsent = rows(UNSENT).size,
            parked = rows(PARKED).sumOf { it.text("heldCartsJson").count("carts") + minOf(1, it.text("activeCartJson").count("items")) },
            uncertain = rows(UNCERTAIN).count { row -> row.text("scope")?.let { !PendingSubmissionScopes.isScreenState(it) } ?: true },
            openShifts = rows(SHIFTS).count { it.text("status").equals("OPEN", ignoreCase = true) },
        )
    }

    private fun RescueInfo.toJson(): String = JSON.encodeToString(
        JsonObject.serializer(),
        buildJsonObject {
            put("formatVersion", 1)
            put("appVersion", appVersion)
            put("databaseVersion", files.storedVersion())
            put("deviceId", deviceId)
            put("createdAt", createdAt)
            put("reason", reason.name)
        },
    )

    companion object {
        const val DATABASE_FOLDER = "database"
        const val DATA_FILE = "data.json"
        const val INFO_FILE = "info.json"
        const val README_FILE = "BACA-DULU.txt"
        const val UNSENT = "belumTerkirim"
        const val PARKED = "transaksiDiparkir"
        const val UNCERTAIN = "belumPasti"
        const val SHIFTS = "shift"
        private const val BUFFER_SIZE = 64 * 1024
        private val JSON = Json { prettyPrint = true }
        private val SECTIONS = linkedMapOf(
            UNSENT to "SELECT * FROM sync_queue WHERE status <> 'SYNCED' ORDER BY eventAt, id",
            PARKED to "SELECT * FROM checkout_drafts",
            UNCERTAIN to "SELECT * FROM pending_submissions",
            SHIFTS to "SELECT * FROM local_cash_sessions WHERE status = 'OPEN' OR syncStatus <> 'SYNCED'",
        )
        private val README = """
            Salinan data Dagara dari HP yang datanya tidak bisa dibuka.

            - Simpan berkas ini baik-baik. Isinya memuat transaksi, harga, dan data pelanggan.
            - Token, kata sandi, dan PIN tidak ada di dalamnya.
            - Jangan hapus aplikasi atau data aplikasinya di HP sebelum bantuan memastikan salinan ini terbaca.
            - Jangan catat ulang transaksi yang sudah dibuat. Yang belum terkirim masih bisa dikirim dari salinan ini.
        """.trimIndent()
    }
}
