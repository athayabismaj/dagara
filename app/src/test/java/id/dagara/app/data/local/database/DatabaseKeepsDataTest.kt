package id.dagara.app.data.local.database

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import java.io.File
import java.io.RandomAccessFile
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Database HP toko versi 15 (berkas sungguhan) dibuka oleh pembuka yang dipakai aplikasi. Apa pun yang gagal, isinya tetap ada. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 34], application = Application::class)
class DatabaseKeepsDataTest {
    private val files = DatabaseFiles(testContext)
    private var opened: TbTerminalDatabase? = null
    private var openCount = 0

    @After
    fun tearDown() {
        opened?.close()
    }

    /** Aplikasi versi [version] dibuka dari awal di HP ini. */
    private fun startApp(version: Int = TbTerminalDatabase.DATABASE_VERSION, vararg migrations: Migration): DatabaseGate {
        opened?.close()
        lateinit var gate: DatabaseGate
        val database = TbTerminalDatabase.open(
            testContext, migrations = TbTerminalDatabase.MIGRATIONS + migrations, helper = AppVersion(version), onDamaged = { gate.onDamaged() },
        )
        opened = database
        gate = DatabaseGate(files) { database.also { openCount++ } }
        return gate
    }

    private fun installStorePhone() {
        files.database.parentFile!!.mkdirs()
        javaClass.getResourceAsStream("/database/versi-15.db")!!.use { source -> files.database.outputStream().use(source::copyTo) }
    }

    private fun content(): StoreContent = runBlocking { opened!!.storeContent() }

    private fun originalContent(): StoreContent {
        installStorePhone()
        assertTrue(runBlocking { startApp().open() })
        return content().also { it.assertComplete() }
    }

    private fun DatabaseGate.assertStops(reason: DatabaseStopReason) {
        assertFalse(runBlocking { open() })
        assertEquals(DatabaseState.Stopped(reason), state.value)
    }

    private fun assertStillThere(original: StoreContent) {
        assertTrue(runBlocking { startApp().open() })
        assertEquals(original, content())
    }

    @Test
    fun updateFromVersion15KeepsEverything() {
        val original = originalContent()
        val gate = startApp(16, migration(15, 16) { it.execSQL("CREATE TABLE catatan_baru (id INTEGER PRIMARY KEY NOT NULL)") })

        assertTrue(runBlocking { gate.open() })

        assertEquals(original, content())
        assertEquals(16, opened!!.openHelper.writableDatabase.version)
    }

    @Test
    fun updateThatFailsHalfwayChangesNothingAndTheFixedVersionContinues() {
        val original = originalContent()
        val broken = migration(15, 16) {
            it.execSQL("DELETE FROM sync_queue")
            it.execSQL("DROP TABLE checkout_drafts")
            error("gagal di tengah")
        }

        startApp(16, broken).assertStops(DatabaseStopReason.UPDATE_FAILED)
        assertTrue("versi perbaikan dipasang di atasnya", runBlocking { startApp(16, migration(15, 16) {}).open() })

        assertEquals(original, content())
    }

    @Test
    fun updateThatLeavesTheWrongTablesIsUndone() {
        val original = originalContent()

        startApp(16, migration(15, 16) { it.execSQL("DROP TABLE checkout_drafts") }).assertStops(DatabaseStopReason.UPDATE_FAILED)

        assertStillThere(original)
    }

    @Test
    fun updateWithoutAPathStopsInsteadOfStartingOver() {
        val original = originalContent()

        startApp(16).assertStops(DatabaseStopReason.UPDATE_FAILED)

        assertStillThere(original)
    }

    @Test
    fun databaseOfANewerAppStopsAndStaysIntact() {
        val original = originalContent()
        assertTrue(runBlocking { startApp(16, migration(15, 16) {}).open() })

        startApp().assertStops(DatabaseStopReason.NEWER_VERSION)

        assertTrue(runBlocking { startApp(16).open() })
        assertEquals(original, content())
    }

    @Test
    fun retryOpensOnceTheProblemIsGone() {
        originalContent()
        opened!!.close()
        val good = files.database.readBytes()
        files.database.writeBytes(ByteArray(8_192) { 7 })
        val gate = startApp()
        gate.assertStops(DatabaseStopReason.DAMAGED)

        files.database.writeBytes(good)

        assertTrue(runBlocking { gate.retry() })
        content().assertComplete()
    }

    @Test
    fun damagedFileIsNeverDeletedOrRewritten() {
        val damaged = ByteArray(40_960) { (it % 251).toByte() }
        files.database.parentFile!!.mkdirs()
        files.database.writeBytes(damaged)

        startApp().assertStops(DatabaseStopReason.DAMAGED)
        startApp().assertStops(DatabaseStopReason.DAMAGED)

        assertArrayEquals(damaged, files.database.readBytes())
    }

    @Test
    fun damageFoundWhileWorkingStopsTheAppNowAndOnTheNextStart() {
        originalContent()
        val page = opened!!.openHelper.writableDatabase.query("SELECT rootpage FROM sqlite_master WHERE name = 'sync_queue'")
            .use { it.moveToFirst(); it.getLong(0) }
        opened!!.close()
        val good = files.database.readBytes()
        RandomAccessFile(files.database, "rw").use { file ->
            file.seek((page - 1) * PAGE_SIZE)
            file.write(ByteArray(PAGE_SIZE) { 0x5A })
        }
        val size = files.database.length()

        val gate = startApp()
        assertTrue("kerusakannya belum terlihat saat dibuka", runBlocking { gate.open() })
        runCatching { content() }
        assertEquals(DatabaseState.Stopped(DatabaseStopReason.DAMAGED), gate.state.value)
        startApp().assertStops(DatabaseStopReason.DAMAGED)
        assertEquals(size, files.database.length())

        opened!!.close()
        files.database.writeBytes(good)
        assertTrue("berkasnya sudah dipulihkan", runBlocking { startApp().open() })
        assertFalse(files.isMarkedDamaged)
    }

    @Test
    fun lostOrEmptyFileIsNotReplacedByAnEmptyDatabase() {
        originalContent()
        opened!!.close()

        files.all.forEach { it.delete() }
        startApp().assertStops(DatabaseStopReason.MISSING)
        assertFalse(files.database.exists())

        files.database.createNewFile()
        startApp().assertStops(DatabaseStopReason.MISSING)
        assertEquals(0L, files.database.length())
    }

    @Test
    fun newInstallReinstallAndClearedDataStartNormally() {
        assertTrue("pemasangan baru", runBlocking { startApp().open() })
        assertTrue(files.wasCreated)
        opened!!.close()

        // Mencopot aplikasi atau menghapus datanya lewat pengaturan Android mengosongkan seluruh folder aplikasi.
        testContext.dataDir.deleteRecursively()
        testContext.noBackupFilesDir.mkdirs()

        assertTrue("setelah datanya dihapus", runBlocking { startApp().open() })
        assertEquals(0, runBlocking { opened!!.syncQueueDao().getAllNonSynced() }.size)
    }

    /** Penanda yang ikut pindah ke HP baru tanpa databasenya akan menahan aplikasi yang sehat. */
    @Test
    fun markerLivesWhereAndroidNeverBacksItUp() {
        assertTrue(runBlocking { startApp().open() })

        assertEquals(1, testContext.noBackupFilesDir.listFiles()!!.count { it.name.startsWith(TbTerminalDatabase.DATABASE_NAME) })
    }

    @Test
    fun manyCallersOpenTheDatabaseOnce() {
        installStorePhone()
        val gate = startApp()

        assertTrue(runBlocking { List(8) { async { gate.open() } }.awaitAll() }.all { it })

        assertEquals(1, openCount)
    }

    /** Versi aplikasi yang lebih baru, tanpa harus menulis susunan tabel barunya. */
    private class AppVersion(private val version: Int) : SupportSQLiteOpenHelper.Factory {
        override fun create(configuration: SupportSQLiteOpenHelper.Configuration): SupportSQLiteOpenHelper {
            val app = configuration.callback
            val callback = object : SupportSQLiteOpenHelper.Callback(version) {
                override fun onConfigure(db: SupportSQLiteDatabase) = app.onConfigure(db)
                override fun onCreate(db: SupportSQLiteDatabase) = app.onCreate(db)
                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = app.onUpgrade(db, oldVersion, newVersion)
                override fun onDowngrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = app.onDowngrade(db, oldVersion, newVersion)
                override fun onOpen(db: SupportSQLiteDatabase) = app.onOpen(db)
                override fun onCorruption(db: SupportSQLiteDatabase) = app.onCorruption(db)
            }
            return FrameworkSQLiteOpenHelperFactory().create(
                SupportSQLiteOpenHelper.Configuration.builder(configuration.context).name(configuration.name).callback(callback).build(),
            )
        }
    }

    private fun migration(from: Int, to: Int, change: (SupportSQLiteDatabase) -> Unit) = object : Migration(from, to) {
        override fun migrate(db: SupportSQLiteDatabase) = change(db)
    }

    private companion object {
        const val PAGE_SIZE = 4_096
    }
}
