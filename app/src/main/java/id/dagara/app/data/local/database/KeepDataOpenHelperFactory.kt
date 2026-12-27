package id.dagara.app.data.local.database

import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory

/** Kenapa data di HP tidak bisa dibuka. */
enum class DatabaseStopReason {
    /** Pembaruan isi database gagal atau jalurnya tidak ada. */
    UPDATE_FAILED,

    /** Databasenya ditulis versi aplikasi yang lebih baru. */
    NEWER_VERSION,
    DAMAGED,

    /** Databasenya pernah ada di pemasangan ini, tetapi berkasnya hilang atau kosong. */
    MISSING,
    CANNOT_OPEN,
}

class DatabaseStopException(val reason: DatabaseStopReason, cause: Throwable? = null) :
    IllegalStateException("Database berhenti: $reason", cause)

/**
 * Membuka database tanpa pernah mengosongkannya. Bawaan Android menghapus berkas yang rusak; di sini hanya dilaporkan lewat [onDamaged].
 * Kegagalan pembaruan terjadi di dalam transaksi SQLite, jadi isi lama kembali seperti semula.
 */
internal class KeepDataOpenHelperFactory(
    private val real: SupportSQLiteOpenHelper.Factory = FrameworkSQLiteOpenHelperFactory(),
    private val onDamaged: () -> Unit,
) : SupportSQLiteOpenHelper.Factory {
    override fun create(configuration: SupportSQLiteOpenHelper.Configuration): SupportSQLiteOpenHelper = real.create(
        SupportSQLiteOpenHelper.Configuration.builder(configuration.context)
            .name(configuration.name)
            .callback(KeepDataCallback(configuration.callback))
            .noBackupDirectory(configuration.useNoBackupDirectory)
            .allowDataLossOnRecovery(false)
            .build(),
    )

    private inner class KeepDataCallback(private val room: SupportSQLiteOpenHelper.Callback) :
        SupportSQLiteOpenHelper.Callback(room.version) {
        override fun onConfigure(db: SupportSQLiteDatabase) = room.onConfigure(db)

        override fun onCreate(db: SupportSQLiteDatabase) = room.onCreate(db)

        override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) =
            stopOnFailure(DatabaseStopReason.UPDATE_FAILED) { room.onUpgrade(db, oldVersion, newVersion) }

        override fun onDowngrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int): Unit =
            throw DatabaseStopException(DatabaseStopReason.NEWER_VERSION)

        /** Room mencocokkan susunan tabel di sini. */
        override fun onOpen(db: SupportSQLiteDatabase) = stopOnFailure(DatabaseStopReason.UPDATE_FAILED) { room.onOpen(db) }

        /** Sengaja tidak memanggil bawaannya, karena bawaannya menghapus berkas. */
        override fun onCorruption(db: SupportSQLiteDatabase) = onDamaged()

        private fun stopOnFailure(reason: DatabaseStopReason, block: () -> Unit) {
            try {
                block()
            } catch (failure: IllegalStateException) {
                throw DatabaseStopException(reason, failure)
            } catch (failure: IllegalArgumentException) {
                throw DatabaseStopException(reason, failure)
            } catch (failure: android.database.sqlite.SQLiteDatabaseCorruptException) {
                throw failure
            } catch (failure: android.database.sqlite.SQLiteFullException) {
                throw failure
            } catch (failure: android.database.SQLException) {
                throw DatabaseStopException(reason, failure)
            }
        }
    }
}
