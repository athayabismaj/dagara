package id.dagara.app.data.sync.v1

import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.entity.SyncQueueEntity
import id.dagara.app.data.local.model.ScaledDecimal2
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.data.local.model.SyncOperation
import id.dagara.app.data.local.model.SyncStatus

/** Cerminkan hasil sync ke entitas lokal (serverId, nomor dokumen server, status sinkron). */
internal object SyncLocalEntityUpdater {
    private const val CASH_SESSION_OPEN = "OPEN"

    suspend fun markSynced(
        database: TbTerminalDatabase,
        item: SyncQueueEntity,
        serverId: String?,
        documentNumber: String?,
        now: Long,
    ) {
        val sid = serverId?.takeIf(String::isNotBlank)
        when (item.entityType) {
            SyncEntityType.CUSTOMER -> {
                val dao = database.customerDao()
                val customer = dao.getByLocalId(item.entityLocalId) ?: return
                // Delta sync bisa lebih dulu menyimpan baris server yang sama: buang duplikatnya.
                sid?.let { dao.getByServerId(it) }?.takeIf { it.localId != customer.localId }?.let { duplicate ->
                    dao.markDeleted(duplicate.localId, now, SyncStatus.SYNCED)
                    dao.upsert(duplicate.copy(serverId = null, deletedAt = now))
                }
                val saved = if (GeneralCustomerFallback.wasSentAsGeneral(item)) {
                    customer.copy(isContractor = false, creditAllowed = false, creditLimit = ScaledDecimal2.ZERO)
                } else {
                    customer
                }
                dao.upsert(
                    saved.copy(
                        serverId = sid ?: customer.serverId,
                        code = documentNumber ?: customer.code,
                        syncStatus = SyncStatus.SYNCED,
                        updatedAt = now,
                    )
                )
            }
            SyncEntityType.CASH_SESSION -> {
                val dao = database.cashSessionDao()
                val session = dao.getByLocalId(item.entityLocalId) ?: return
                val isClose = item.operation == SyncOperation.UPDATE
                // Pembukaan tersinkron tapi sesi sudah ditutup lokal: tunggu penutupan tersinkron.
                val status = if (isClose || session.status.equals(CASH_SESSION_OPEN, ignoreCase = true)) {
                    SyncStatus.SYNCED
                } else {
                    SyncStatus.PENDING
                }
                val resolvedServerId = (if (isClose) null else sid) ?: session.serverId
                dao.upsert(
                    session.copy(
                        serverId = resolvedServerId,
                        sessionNumber = documentNumber ?: session.sessionNumber,
                        syncStatus = status,
                        syncedAt = if (status == SyncStatus.SYNCED) now else session.syncedAt,
                        updatedAt = now,
                    )
                )
                if (!isClose && resolvedServerId != null) {
                    // Versi lama bisa menyalin shift ini dari server lebih dulu sebagai baris kedua: satukan isinya.
                    dao.getAllByServerId(resolvedServerId).filter { it.localId != session.localId }.forEach { copy ->
                        database.transactionDao().moveToCashSession(copy.localId, session.localId)
                        database.cashExpenseDao().moveToCashSession(copy.localId, session.localId)
                        dao.deleteByLocalIds(listOf(copy.localId))
                    }
                    database.transactionDao().updateCashSessionServerIdForLocalSession(session.localId, resolvedServerId, now)
                    database.cashExpenseDao().updateCashSessionServerIdForLocalSession(session.localId, resolvedServerId, now)
                }
            }
            SyncEntityType.CASH_EXPENSE, SyncEntityType.CASH_IN -> {
                val dao = database.cashExpenseDao()
                val expense = dao.getByLocalId(item.entityLocalId) ?: return
                dao.upsert(
                    expense.copy(
                        serverId = sid ?: expense.serverId,
                        expenseNumber = documentNumber ?: expense.expenseNumber,
                        syncStatus = SyncStatus.SYNCED,
                        syncedAt = now,
                        updatedAt = now,
                    )
                )
            }
            SyncEntityType.TRANSACTION -> {
                val dao = database.transactionDao()
                val tx = dao.getByLocalId(item.entityLocalId) ?: return
                val resolved = sid ?: tx.serverId
                if (resolved != null) {
                    dao.markSynced(tx.localId, resolved, SyncStatus.SYNCED, now, now, receiptNumber = documentNumber)
                } else {
                    dao.updateSyncStatus(tx.localId, SyncStatus.SYNCED, now, now)
                }
            }
        }
    }

    suspend fun markStatus(database: TbTerminalDatabase, item: SyncQueueEntity, status: SyncStatus, now: Long) {
        when (item.entityType) {
            SyncEntityType.CUSTOMER -> database.customerDao().updateSyncStatus(item.entityLocalId, status, now)
            SyncEntityType.CASH_SESSION -> database.cashSessionDao().updateSyncStatus(item.entityLocalId, status, null, now)
            SyncEntityType.CASH_EXPENSE, SyncEntityType.CASH_IN -> database.cashExpenseDao().updateSyncStatus(item.entityLocalId, status, null, now)
            SyncEntityType.TRANSACTION -> database.transactionDao().updateSyncStatus(item.entityLocalId, status, null, now)
        }
    }
}
