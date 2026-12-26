package id.dagara.app.data.local.database

import id.dagara.app.data.cash.ShiftClosedByOther
import id.dagara.app.data.cash.ShiftCopyStore
import id.dagara.app.data.local.dao.CashExpenseDao
import id.dagara.app.data.local.dao.CashSessionDao
import id.dagara.app.data.local.dao.SyncQueueDao
import id.dagara.app.data.local.dao.TransactionDao
import id.dagara.app.data.local.entity.LocalCashSessionEntity
import id.dagara.app.data.local.mapper.hasUnsyncedLocalChanges
import id.dagara.app.data.local.mapper.toLocalCashSessionEntity
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.data.local.model.SyncOperation
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.model.CashSession

class CashSessionLocalDataSource(
    private val cashSessionDao: CashSessionDao,
    private val transactionDao: TransactionDao? = null,
    private val cashExpenseDao: CashExpenseDao? = null,
    private val syncQueueDao: SyncQueueDao? = null,
    private val shiftCopies: ShiftCopyStore? = null,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
) {
    suspend fun getCachedCashSessionByServerId(serverId: String): LocalCashSessionEntity? {
        return cashSessionDao.getByServerId(serverId)
    }

    suspend fun getLatestOpenMirroredSession(cashierUserId: String? = null): LocalCashSessionEntity? {
        val normalizedCashierUserId = cashierUserId?.trim()?.takeIf(String::isNotBlank)
        return if (normalizedCashierUserId != null) {
            cashSessionDao.getLatestMirroredByStatusAndCashier(
                status = CASH_SESSION_OPEN,
                cashierUserId = normalizedCashierUserId
            )
        } else {
            cashSessionDao.getLatestMirroredByStatus(CASH_SESSION_OPEN)
        }
    }

    suspend fun getLatestOpenSession(cashierUserId: String? = null): LocalCashSessionEntity? {
        val normalizedCashierUserId = cashierUserId?.trim()?.takeIf(String::isNotBlank)
        return if (normalizedCashierUserId != null) {
            cashSessionDao.getLatestByStatusAndCashier(
                status = CASH_SESSION_OPEN,
                cashierUserId = normalizedCashierUserId
            )
        } else {
            cashSessionDao.getLatestByStatus(CASH_SESSION_OPEN)
        }
    }

    suspend fun getUnsyncedOfflineSessions(): List<LocalCashSessionEntity> {
        return cashSessionDao.getUnsyncedOfflineSessions()
    }

    /** Ada shift lain milik kasir ini yang pembukaan atau penutupannya masih antre. */
    suspend fun hasOtherQueuedSession(cashierUserId: String, exceptLocalId: Long): Boolean =
        syncQueueDao?.getByStatusForOwner(SyncStatus.PENDING, cashierUserId).orEmpty()
            .any { it.entityType == SyncEntityType.CASH_SESSION && it.entityLocalId != exceptLocalId }

    fun now(): Long = clockMillis()

    /** [requestedAt]: [now] sebelum data ini diminta, supaya data HP yang terkirim di sela itu tidak dihitung dua kali. */
    suspend fun mirrorRemoteSession(session: CashSession, requestedAt: Long): LocalCashSessionEntity {
        // v1: sesi offline TIDAK diadopsi ke sesi server yang aktif. Item antrean merujuk sesi lewat
        // clientGeneratedId yang dibekukan; server menahan buka-sesi offline (409 ACTIVE_CASH_SESSION_EXISTS)
        // sampai sesi server ditutup.
        val existing = cashSessionDao.getByServerId(session.id)
        if (existing?.hasUnsyncedLocalChanges() == true) {
            return existing
        }
        val now = clockMillis()
        val entity = session.toLocalCashSessionEntity(existing = existing, now = now)
        shiftCopies?.save(session, copiedAt = now, requestedAt = requestedAt)
        val localId = cashSessionDao.upsert(entity)
        return cashSessionDao.getByLocalId(entity.localId.takeIf { it > 0L } ?: localId)
            ?: entity.copy(localId = localId)
    }

    suspend fun reconcileNoActiveRemoteSession(
        cashierUserId: String? = null,
        now: Long = clockMillis()
    ): Int {
        val normalizedCashierUserId = cashierUserId?.trim()?.takeIf(String::isNotBlank)
        return cashSessionDao.markMirroredOpenSessionsClosed(
            cashierUserId = normalizedCashierUserId,
            closedAt = now,
            updatedAt = now,
            syncedAt = now,
        )
    }

    private companion object {
        const val CASH_SESSION_OPEN = "OPEN"
    }

    /** Terisi bila shift terakhir kasir ini ditutup pemilik atau perangkat lain, sampai shift baru dibuka. */
    suspend fun shiftClosedByOther(cashierUserId: String): ShiftClosedByOther? = shiftCopies?.closedByOther(cashierUserId)
}
