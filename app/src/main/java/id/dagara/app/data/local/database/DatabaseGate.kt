package id.dagara.app.data.local.database

import android.database.sqlite.SQLiteDatabaseCorruptException
import id.dagara.app.data.sync.runSuspendCatching
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed interface DatabaseState {
    data object Opening : DatabaseState
    data object Ready : DatabaseState
    data class Stopped(val reason: DatabaseStopReason) : DatabaseState
}

/**
 * Satu-satunya pintu ke database saat aplikasi mulai. Selama [state] bukan [DatabaseState.Ready], tidak ada layar maupun pekerjaan
 * latar yang boleh membaca atau menulis.
 *
 * Tidak menambah pekerjaan saat semuanya normal: database memang selalu dibuka di awal, di sini hanya dilakukan lebih dulu. Isi
 * berkas diperiksa hanya bila sebelumnya pernah dilaporkan rusak.
 */
class DatabaseGate(
    private val files: DatabaseFiles,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val database: () -> TbTerminalDatabase,
) {
    private val mutex = Mutex()
    private val _state = MutableStateFlow<DatabaseState>(DatabaseState.Opening)
    val state: StateFlow<DatabaseState> = _state.asStateFlow()

    /** `true` bila database siap dipakai. Aman dipanggil dari mana saja; membukanya hanya sekali. */
    suspend fun open(): Boolean {
        if (_state.value == DatabaseState.Opening) {
            withContext(ioDispatcher) {
                mutex.withLock { if (_state.value == DatabaseState.Opening) _state.value = tryOpen() }
            }
        }
        return _state.value == DatabaseState.Ready
    }

    suspend fun retry(): Boolean {
        val stopped = _state.value
        if (stopped is DatabaseState.Stopped) _state.compareAndSet(stopped, DatabaseState.Opening)
        return open()
    }

    /** Dipanggil saat SQLite menemukan kerusakan di tengah pemakaian. */
    fun onDamaged() {
        files.markDamaged()
        _state.compareAndSet(DatabaseState.Ready, DatabaseState.Stopped(DatabaseStopReason.DAMAGED))
    }

    private suspend fun tryOpen(): DatabaseState {
        if (files.wasCreated && !files.hasContent) return DatabaseState.Stopped(DatabaseStopReason.MISSING)
        val failure = runSuspendCatching {
            val opened = database().openHelper.writableDatabase
            if (files.isMarkedDamaged) {
                val isSound = opened.query("PRAGMA quick_check(1)").use { it.moveToFirst() && it.getString(0) == "ok" }
                if (!isSound) throw SQLiteDatabaseCorruptException("quick_check")
                files.clearDamaged()
            }
        }.exceptionOrNull()
        if (failure != null) return DatabaseState.Stopped(failure.stopReason())
        files.markCreated()
        return DatabaseState.Ready
    }

    private fun Throwable.stopReason(): DatabaseStopReason = generateSequence(this) { it.cause }.take(MAX_CAUSES).firstNotNullOfOrNull {
        when (it) {
            is DatabaseStopException -> it.reason
            is SQLiteDatabaseCorruptException -> DatabaseStopReason.DAMAGED
            else -> null
        }
    } ?: DatabaseStopReason.CANNOT_OPEN

    private companion object {
        const val MAX_CAUSES = 8
    }
}
