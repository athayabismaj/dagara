package id.dagara.app.ui.checkout

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteException
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.SupportSQLiteStatement
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.local.database.TbTerminalDatabase

/**
 * Meniru HP yang mati di tengah penyimpanan: setelah [dieAfterWrites] tulisan, tidak ada satu pun tulisan yang sampai ke
 * penyimpanan, termasuk pengesahan transaksi, sampai [revive]. Isi yang tersisa persis seperti saat aplikasi mati.
 */
internal class CrashPoint {
    private var writesLeft: Int? = null
    var isDead = false
        private set
    var writes = 0
        private set
    var onDeath: () -> Unit = {}

    fun dieAfterWrites(count: Int) {
        writesLeft = count
        writes = 0
    }

    fun revive() {
        writesLeft = null
        isDead = false
    }

    fun beforeWrite() {
        if (!survivesNextWrite()) throw SQLiteException("Aplikasi mati")
    }

    fun survivesNextWrite(): Boolean {
        if (isDead) return false
        val left = writesLeft
        if (left == 0) {
            isDead = true
            onDeath()
            return false
        }
        writes++
        if (left != null) writesLeft = left - 1
        return true
    }
}

internal fun crashingDatabase(crash: CrashPoint): TbTerminalDatabase =
    Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), TbTerminalDatabase::class.java)
        .allowMainThreadQueries()
        .setQueryExecutor { it.run() }
        .setTransactionExecutor { it.run() }
        .openHelperFactory(CrashingHelperFactory(crash))
        .build()

private class CrashingHelperFactory(private val crash: CrashPoint) : SupportSQLiteOpenHelper.Factory {
    private val real = FrameworkSQLiteOpenHelperFactory()

    override fun create(configuration: SupportSQLiteOpenHelper.Configuration): SupportSQLiteOpenHelper {
        val helper = real.create(configuration)
        return object : SupportSQLiteOpenHelper by helper {
            override val writableDatabase: SupportSQLiteDatabase
                get() = CrashingSqliteDatabase(helper.writableDatabase, crash)
        }
    }
}

private class CrashingSqliteDatabase(
    private val real: SupportSQLiteDatabase,
    private val crash: CrashPoint,
) : SupportSQLiteDatabase by real {
    override fun compileStatement(sql: String): SupportSQLiteStatement = CrashingStatement(real.compileStatement(sql), sql, crash)

    override fun execSQL(sql: String) {
        if (sql.isDataWrite()) crash.beforeWrite()
        real.execSQL(sql)
    }

    override fun execSQL(sql: String, bindArgs: Array<out Any?>) {
        if (sql.isDataWrite()) crash.beforeWrite()
        real.execSQL(sql, bindArgs)
    }

    override fun insert(table: String, conflictAlgorithm: Int, values: ContentValues): Long {
        crash.beforeWrite()
        return real.insert(table, conflictAlgorithm, values)
    }

    /** Pengesahan juga satu langkah: mati tepat sebelumnya membatalkan seluruh transaksi. */
    override fun setTransactionSuccessful() {
        if (crash.survivesNextWrite()) real.setTransactionSuccessful()
    }
}

private class CrashingStatement(
    private val real: SupportSQLiteStatement,
    private val sql: String,
    private val crash: CrashPoint,
) : SupportSQLiteStatement by real {

    override fun execute() {
        if (sql.isDataWrite()) crash.beforeWrite()
        real.execute()
    }

    override fun executeUpdateDelete(): Int {
        if (sql.isDataWrite()) crash.beforeWrite()
        return real.executeUpdateDelete()
    }

    override fun executeInsert(): Long {
        if (sql.isDataWrite()) crash.beforeWrite()
        return real.executeInsert()
    }
}

/** Catatan perubahan tabel milik Room sendiri bukan data aplikasi. */
private fun String.isDataWrite(): Boolean {
    val statement = trimStart().uppercase()
    return listOf("INSERT", "UPDATE", "DELETE", "REPLACE").any(statement::startsWith) && "ROOM_TABLE_MODIFICATION_LOG" !in statement
}
