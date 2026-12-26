package id.dagara.app.data.local.cashsession

import androidx.room.withTransaction
import id.dagara.app.data.local.checkout.exceedsMaxBaseQuantityScale
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.entity.LocalCashSessionEntity
import id.dagara.app.data.local.entity.LocalTransactionEntity
import id.dagara.app.data.local.entity.SyncQueueEntity
import id.dagara.app.data.local.model.ScaledDecimal2
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.data.local.model.SyncOperation
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.sync.TrustedOfflineClock
import id.dagara.app.data.sync.v1.SyncPayloads
import id.dagara.app.navigation.AppAccessPolicy
import java.math.BigDecimal

class LocalCashSessionService(
    private val database: TbTerminalDatabase,
    private val deviceId: String? = null,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val trustedOfflineClock: TrustedOfflineClock? = null,
    private val roleProvider: () -> String? = { "KASIR" },
) {
    private suspend fun resolveNowMillis(): Long {
        return trustedOfflineClock?.nowMillis() ?: clockMillis()
    }

    suspend fun openLocalSession(
        cashierUserId: String,
        startingCash: BigDecimal,
        openingNote: String? = null,
    ): LocalCashSessionResult {
        if (!AppAccessPolicy.canOpenCashSession(roleProvider())) {
            return LocalCashSessionResult.Failed("Hanya kasir yang dapat membuka sesi kas.")
        }
        val validationError = validateOpenInput(cashierUserId, startingCash)
            ?: validateSingleOpenSession(cashierUserId)
        if (validationError != null) {
            return LocalCashSessionResult.Failed(validationError)
        }

        return runCatching {
            database.withTransaction {
                val now = resolveNowMillis()
                trustedOfflineClock?.advanceLastTrustedFloor(now)
                val startingScaled = ScaledDecimal2.ofExact(startingCash)
                val localId = database.cashSessionDao().upsert(
                    LocalCashSessionEntity(
                        serverId = null,
                        clientGeneratedId = SyncPayloads.newClientGeneratedId(),
                        deviceId = deviceId,
                        cashierUserId = cashierUserId.trim(),
                        status = CASH_SESSION_OPEN,
                        openedAt = now,
                        closedAt = null,
                        startingCash = startingScaled,
                        expectedCash = startingScaled,
                        actualCash = null,
                        difference = null,
                        openingNote = openingNote?.trim()?.takeIf(String::isNotBlank),
                        closingNote = null,
                        syncStatus = SyncStatus.PENDING,
                        createdAt = now,
                        updatedAt = now,
                        syncedAt = null,
                        deletedAt = null
                    )
                )
                val session = database.cashSessionDao().getByLocalId(localId)
                    ?: error("Sesi kas lokal gagal dibaca ulang.")
                database.syncQueueDao().enqueue(
                    SyncQueueEntity(
                        entityType = SyncEntityType.CASH_SESSION,
                        entityLocalId = localId,
                        operation = SyncOperation.CREATE,
                        payloadJson = SyncPayloads.openSession(session),
                        status = SyncStatus.PENDING,
                        createdAt = now,
                        updatedAt = now,
                        clientGeneratedId = session.clientGeneratedId,
                        ownerUserId = session.cashierUserId,
                        eventAt = session.openedAt,
                    )
                )
                LocalCashSessionResult.Success(session)
            }
        }.getOrElse { error ->
            LocalCashSessionResult.Failed(error.message ?: "Sesi kas lokal gagal dibuka.")
        }
    }

    /**
     * Penjualan lokal sesi kas yang masih OPEN: transaksi + total pembayaran tunai.
     * Hanya estimasi tampilan laci; angka final tetap dari server setelah sinkron.
     */
    suspend fun getSessionSales(localId: Long): LocalSessionSales {
        val cashSales = database.paymentDao().sumCashPaymentsByCashSession(localId).toBigDecimal()
        val serverCopyAt = database.cashSessionDao().getByLocalId(localId)?.serverCopyAt()
        return LocalSessionSales(
            transactions = database.transactionDao().getByCashSession(localId),
            cashSales = cashSales,
            cashSalesSinceServerCopy = serverCopyAt
                ?.let { database.paymentDao().sumCashPaymentsSinceServerCopy(localId, it).toBigDecimal() }
                ?: cashSales,
        )
    }

    suspend fun closeLocalSession(
        localId: Long,
        closingCash: BigDecimal,
        closingNote: String? = null
    ): LocalCashSessionResult {
        if (localId <= 0L) return LocalCashSessionResult.Failed("Sesi kas lokal belum valid.")
        if (closingCash < BigDecimal.ZERO) {
            return LocalCashSessionResult.Failed("Kas fisik akhir tidak boleh kurang dari nol.")
        }
        if (exceedsMaxBaseQuantityScale(closingCash)) {
            return LocalCashSessionResult.Failed("Kas fisik akhir maksimal 2 angka desimal.")
        }

        return runCatching {
            database.withTransaction {
                val session = database.cashSessionDao().getByLocalId(localId)
                    ?: return@withTransaction LocalCashSessionResult.Failed("Sesi kas lokal tidak ditemukan.")
                if (!session.status.equals(CASH_SESSION_OPEN, ignoreCase = true)) {
                    return@withTransaction LocalCashSessionResult.Failed("Sesi kas lokal sudah ditutup.")
                }

                val maxTx = database.transactionDao().getMaxOccurredAtByCashSession(localId) ?: 0L
                val maxExp = database.cashExpenseDao().getMaxOccurredAtByCashSession(localId) ?: 0L
                val sessionFloor = maxOf(session.openedAt, maxTx, maxExp)
                val now = maxOf(resolveNowMillis(), sessionFloor)
                trustedOfflineClock?.advanceLastTrustedFloor(now)
                val cashSales = database.paymentDao().sumCashPaymentsByCashSession(localId)
                val cashIn = database.cashExpenseDao().sumCashInByCashSession(localId)
                val cashOut = database.cashExpenseDao().sumCashOutByCashSession(localId)
                val expectedCash = session.startingCash + cashSales + cashIn - cashOut
                val actualCash = ScaledDecimal2.ofExact(closingCash)
                database.cashSessionDao().closeSession(
                    localId = localId,
                    status = CASH_SESSION_CLOSED,
                    closedAt = now,
                    expectedCash = expectedCash,
                    actualCash = actualCash,
                    difference = actualCash - expectedCash,
                    closingNote = closingNote?.trim()?.takeIf(String::isNotBlank),
                    syncStatus = SyncStatus.PENDING,
                    updatedAt = now
                )

                val closedSession = database.cashSessionDao().getByLocalId(localId)
                    ?: error("Sesi kas lokal gagal dibaca ulang.")
                val closeClientGeneratedId = SyncPayloads.newClientGeneratedId()
                database.syncQueueDao().enqueue(
                    SyncQueueEntity(
                        entityType = SyncEntityType.CASH_SESSION,
                        entityLocalId = localId,
                        operation = SyncOperation.UPDATE,
                        payloadJson = SyncPayloads.closeSession(closedSession, closeClientGeneratedId),
                        status = SyncStatus.PENDING,
                        createdAt = now,
                        updatedAt = now,
                        clientGeneratedId = closeClientGeneratedId,
                        ownerUserId = closedSession.cashierUserId,
                        eventAt = closedSession.closedAt ?: now,
                    )
                )
                LocalCashSessionResult.Success(closedSession)
            }
        }.getOrElse { error ->
            LocalCashSessionResult.Failed(error.message ?: "Sesi kas lokal gagal ditutup.")
        }
    }

    suspend fun validateSingleOpenSession(cashierUserId: String): String? {
        if (cashierUserId.isBlank()) return "Kasir sesi lokal belum valid."
        return if (openShiftOf(cashierUserId) != null) "Masih ada sesi kas lokal yang terbuka." else null
    }

    suspend fun find(localId: Long): LocalCashSessionEntity? = database.cashSessionDao().getByLocalId(localId)

    suspend fun openShiftOf(cashierUserId: String): LocalCashSessionEntity? =
        database.cashSessionDao().getLatestByStatusAndCashier(CASH_SESSION_OPEN, cashierUserId.trim())

    /**
     * Menarik kembali Buka shift yang baru saja pasti ditolak server, supaya tidak ada shift yang menggantung di HP. `false` bila
     * shift itu sudah dikenal server atau sudah punya penjualan atau catatan kas; saat itu tidak ada yang dihapus.
     */
    suspend fun withdrawUnsentOpening(localId: Long): Boolean = database.withTransaction {
        val session = database.cashSessionDao().getByLocalId(localId) ?: return@withTransaction false
        val isUsed = !session.serverId.isNullOrBlank() || !session.status.equals(CASH_SESSION_OPEN, ignoreCase = true) ||
            database.transactionDao().getByCashSession(localId).isNotEmpty() || database.cashExpenseDao().getByCashSession(localId).isNotEmpty()
        val opening = database.syncQueueDao().getLatestForEntityAndOperation(localId, SyncEntityType.CASH_SESSION, SyncOperation.CREATE)
        if (isUsed || opening == null) return@withTransaction false
        database.syncQueueDao().deleteByIds(listOf(opening.id))
        database.cashSessionDao().deleteByLocalIds(listOf(localId))
        true
    }

    private fun validateOpenInput(cashierUserId: String, startingCash: BigDecimal): String? {
        if (cashierUserId.isBlank()) return "Kasir sesi lokal belum valid."
        if (startingCash < BigDecimal.ZERO) return "Modal awal tidak boleh kurang dari nol."
        if (exceedsMaxBaseQuantityScale(startingCash)) return "Modal awal maksimal 2 angka desimal."
        return null
    }

    internal companion object {
        const val CASH_SESSION_OPEN = "OPEN"
        const val CASH_SESSION_CLOSED = "CLOSED"
    }
}

sealed interface LocalCashSessionResult {
    data class Success(val session: LocalCashSessionEntity) : LocalCashSessionResult
    data class Failed(val message: String) : LocalCashSessionResult
}

data class LocalSessionSales(
    val transactions: List<LocalTransactionEntity>,
    val cashSales: BigDecimal,
    /** Bagian [cashSales] yang belum termasuk di `expectedCash` salinan sesi server. */
    val cashSalesSinceServerCopy: BigDecimal = cashSales,
)

/** Kapan angka sesi ini terakhir disalin dari server; `null` untuk sesi yang hanya ada di HP. */
internal fun LocalCashSessionEntity.serverCopyAt(): Long? = syncedAt.takeIf { !serverId.isNullOrBlank() }
