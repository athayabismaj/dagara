package id.dagara.app.data.local.database

import androidx.room.withTransaction

/** Beberapa tulisan ke HP yang harus sah bersama: semuanya tersimpan, atau tidak satu pun. */
fun interface AtomicLocalWrite {
    suspend fun run(writes: suspend () -> Unit)
}

class RoomAtomicLocalWrite(private val database: TbTerminalDatabase) : AtomicLocalWrite {
    override suspend fun run(writes: suspend () -> Unit) = database.withTransaction { writes() }
}
