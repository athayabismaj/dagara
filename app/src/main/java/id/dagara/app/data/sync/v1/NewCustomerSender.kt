package id.dagara.app.data.sync.v1

import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.model.SyncEntityType
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** Mengirim pelanggan yang dibuat saat offline tepat sebelum dipakai membayar online. */
class NewCustomerSender(
    private val database: TbTerminalDatabase,
    engine: V1SyncEngine,
    ownerUserIdProvider: () -> String?,
    clockMillis: () -> Long = { System.currentTimeMillis() },
    timeout: Duration = 30.seconds,
) {
    private val sender = QueuedItemSender(engine, ownerUserIdProvider, clockMillis, timeout)

    suspend fun send(customerLocalId: Long): QueuedSendResult = sender.send(
        find = { database.syncQueueDao().getLatestForEntity(customerLocalId, SyncEntityType.CUSTOMER) },
        isSent = { !database.customerDao().getByLocalId(customerLocalId)?.serverId.isNullOrBlank() },
    )
}
