package id.dagara.app.data.sync.v1

import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.entity.SyncQueueEntity
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.data.local.model.SyncOperation
import id.dagara.app.data.local.model.SyncStatus

/**
 * Menjaga urutan data yang saling bergantung ketika item lain boleh mendahului:
 * buka shift → penjualan/catatan kas → tutup shift, dan pelanggan baru → notanya.
 *
 * Hanya induk yang masih antre (PENDING) yang menahan. Induk FAILED/IN_REVIEW dibiarkan diputuskan
 * server, karena bisa jadi server sudah memilikinya.
 */
internal class SyncDependencyGate(private val database: TbTerminalDatabase) {
    suspend fun mustWait(item: SyncQueueEntity): Boolean = when (item.entityType) {
        SyncEntityType.CUSTOMER -> false
        SyncEntityType.TRANSACTION, SyncEntityType.CASH_EXPENSE, SyncEntityType.CASH_IN -> pendingParents(item).isNotEmpty()
        SyncEntityType.CASH_SESSION -> item.operation == SyncOperation.UPDATE && closeMustWait(item)
    }

    private suspend fun closeMustWait(close: SyncQueueEntity): Boolean {
        if (pending(close.entityLocalId, SyncEntityType.CASH_SESSION) != null) return true
        // Server menerima penjualan susulan pada shift yang sudah tutup, jadi penjualan yang terus
        // gagal tidak boleh menahan penutupan (dan shift berikutnya) selamanya.
        return database.syncQueueDao().getPendingInCashSession(close.entityLocalId).any { child ->
            !SyncRetryPolicy.isStuck(child) && pendingParents(child).none(SyncRetryPolicy::isStuck)
        }
    }

    private suspend fun pendingParents(item: SyncQueueEntity): List<SyncQueueEntity> {
        val sessionLocalId: Long?
        val customerLocalId: Long?
        if (item.entityType == SyncEntityType.TRANSACTION) {
            val transaction = database.transactionDao().getByLocalId(item.entityLocalId)
            sessionLocalId = transaction?.cashSessionLocalId
            customerLocalId = transaction?.customerLocalId
        } else {
            sessionLocalId = database.cashExpenseDao().getByLocalId(item.entityLocalId)?.cashSessionLocalId
            customerLocalId = null
        }
        return listOfNotNull(
            sessionLocalId?.let { pending(it, SyncEntityType.CASH_SESSION) },
            customerLocalId?.let { pending(it, SyncEntityType.CUSTOMER) },
        )
    }

    private suspend fun pending(entityLocalId: Long, type: SyncEntityType): SyncQueueEntity? =
        database.syncQueueDao()
            .getLatestForEntityAndOperation(entityLocalId, type, SyncOperation.CREATE)
            ?.takeIf { it.status == SyncStatus.PENDING }
}
