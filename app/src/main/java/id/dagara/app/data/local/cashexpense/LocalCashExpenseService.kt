package id.dagara.app.data.local.cashexpense

import androidx.room.withTransaction
import id.dagara.app.data.cash.CashEntryCategories
import id.dagara.app.data.cash.ShiftCashReader
import id.dagara.app.data.cash.UncertainCashEntry
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.entity.LocalCashExpenseEntity
import id.dagara.app.data.local.entity.LocalCashSessionEntity
import id.dagara.app.data.local.entity.SyncQueueEntity
import id.dagara.app.data.local.model.ScaledDecimal2
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.data.local.model.SyncOperation
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.sync.OfflineSessionAgePolicy
import id.dagara.app.data.sync.TrustedOfflineClock
import id.dagara.app.data.sync.runSuspendCatching
import id.dagara.app.data.sync.v1.SyncPayloads
import id.dagara.app.data.model.expectedCash
import id.dagara.app.data.validation.isWholeRupiah
import id.dagara.app.ui.common.toRupiahText
import java.math.BigDecimal

enum class CashMovementType {
    CASH_IN,
    CASH_OUT
}

class LocalCashExpenseService(
    private val database: TbTerminalDatabase,
    private val deviceId: String? = null,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val trustedOfflineClock: TrustedOfflineClock? = null,
) {
    suspend fun addLocalCashMovement(
        cashSessionLocalId: Long,
        type: CashMovementType,
        amount: BigDecimal,
        description: String,
        category: String = DEFAULT_CATEGORY
    ): LocalCashExpenseResult {
        val normalizedDescription = description.trim()
        val baseCategory = category.trim().ifBlank { DEFAULT_CATEGORY }
        val normalizedCategory = if (type == CashMovementType.CASH_IN) {
            if (baseCategory.startsWith("CASH_IN", ignoreCase = true)) baseCategory else "CASH_IN: $baseCategory"
        } else {
            if (baseCategory.startsWith("CASH_OUT", ignoreCase = true)) baseCategory else "CASH_OUT: $baseCategory"
        }
        val actionLabel = if (type == CashMovementType.CASH_IN) "kas masuk" else "pengeluaran"

        if (cashSessionLocalId <= 0L) {
            return LocalCashExpenseResult.Failed("Shift belum siap. Buka ulang halaman, lalu coba lagi.")
        }
        if (amount <= BigDecimal.ZERO) {
            return LocalCashExpenseResult.Failed("Nominal $actionLabel harus lebih besar dari nol.")
        }
        if (!amount.isWholeRupiah()) {
            return LocalCashExpenseResult.Failed("Nominal $actionLabel harus rupiah bulat.")
        }
        if (normalizedDescription.isBlank()) {
            return LocalCashExpenseResult.Failed("Keterangan $actionLabel wajib diisi.")
        }

        return runSuspendCatching {
            database.withTransaction {
                val session = database.cashSessionDao().getByLocalId(cashSessionLocalId)
                    ?: return@withTransaction LocalCashExpenseResult.Failed("Shift tidak ditemukan. Buka ulang halaman.")
                if (!session.status.equals(CASH_SESSION_OPEN, ignoreCase = true)) {
                    return@withTransaction LocalCashExpenseResult.Failed("Uang keluar atau masuk hanya bisa dicatat saat shift terbuka.")
                }

                val maxTx = database.transactionDao().getMaxOccurredAtByCashSession(cashSessionLocalId) ?: 0L
                val maxExp = database.cashExpenseDao().getMaxOccurredAtByCashSession(cashSessionLocalId) ?: 0L
                val sessionFloor = maxOf(session.openedAt, maxTx, maxExp)
                val rawNow = trustedOfflineClock?.nowMillis() ?: clockMillis()
                val now = maxOf(rawNow, sessionFloor)
                trustedOfflineClock?.advanceLastTrustedFloor(now)
                if (session.serverId.isNullOrBlank()) {
                    val ageAlert = OfflineSessionAgePolicy.evaluateOpenedAt(
                        openedAtMillis = session.openedAt,
                        nowMillis = now,
                    )
                    if (ageAlert?.isExpired == true) {
                        return@withTransaction LocalCashExpenseResult.Failed(ageAlert.message)
                    }
                }
                if (type == CashMovementType.CASH_OUT) {
                    val shift = ShiftCashReader(database).read(cashSessionLocalId)
                    // Selama masih dicocokkan batasnya belum diketahui; server yang memeriksanya.
                    val inDrawer = shift?.session?.expectedCash
                    if (shift?.hasPendingReviews != true && inDrawer != null && amount > inDrawer) {
                        return@withTransaction LocalCashExpenseResult.Failed("Kas di laci hanya ${inDrawer.toRupiahText()}.", isDrawerShort = true)
                    }
                }
                val savedExpense =
                    saveQueued(session, type, normalizedCategory, normalizedDescription, amount, now, SyncPayloads.newClientGeneratedId())
                LocalCashExpenseResult.Success(savedExpense)
            }
        }.getOrElse { error ->
            LocalCashExpenseResult.Failed(error.message.takeIf { error is IllegalArgumentException || error is IllegalStateException } ?: "Catatan kas belum tersimpan. Coba lagi.")
        }
    }

    /**
     * Kas masuk atau keluar yang ternyata tidak pernah sampai ke server sebelum shiftnya ditutup. Dicatat ke shift itu dengan waktu
     * aslinya, juga bila shiftnya sudah ditutup. Kuncinya menjadi identitas, jadi dipanggil dua kali tetap satu catatan.
     */
    suspend fun addMissedEntry(entry: UncertainCashEntry): LocalCashExpenseResult = runSuspendCatching {
        database.withTransaction {
            database.cashExpenseDao().getByClientGeneratedId(entry.idempotencyKey)?.let { return@withTransaction LocalCashExpenseResult.Success(it) }
            val session = database.cashSessionDao().getByServerId(entry.shiftId)
                ?: return@withTransaction LocalCashExpenseResult.Failed("Shift catatan ini tidak ditemukan di HP.")
            val occurredAt = entry.sentAt.coerceIn(session.openedAt, maxOf(session.openedAt, session.closedAt ?: Long.MAX_VALUE))
            LocalCashExpenseResult.Success(
                saveQueued(session, entry.type, "${entry.type.name}: ${entry.category}", entry.description, entry.amount.toBigDecimal(), occurredAt, entry.idempotencyKey)
            )
        }
    }.getOrElse { LocalCashExpenseResult.Failed("Catatan kas belum bisa disimpan di HP ini. Coba lagi.") }

    private suspend fun saveQueued(
        session: LocalCashSessionEntity,
        type: CashMovementType,
        category: String,
        description: String,
        amount: BigDecimal,
        occurredAt: Long,
        clientGeneratedId: String,
    ): LocalCashExpenseEntity {
        val now = trustedOfflineClock?.nowMillis() ?: clockMillis()
        val localId = database.cashExpenseDao().upsert(
            LocalCashExpenseEntity(
                clientGeneratedId = clientGeneratedId,
                deviceId = deviceId,
                cashSessionLocalId = session.localId,
                cashSessionServerId = session.serverId,
                category = category,
                description = description,
                amount = ScaledDecimal2.ofExact(amount),
                occurredAt = occurredAt,
                syncStatus = SyncStatus.PENDING,
                createdAt = now,
                updatedAt = now,
            )
        )
        val saved = database.cashExpenseDao().getByLocalId(localId) ?: error("Mutasi kas lokal gagal dibaca ulang.")
        database.syncQueueDao().enqueue(
            SyncQueueEntity(
                entityType = if (type == CashMovementType.CASH_IN) SyncEntityType.CASH_IN else SyncEntityType.CASH_EXPENSE,
                entityLocalId = localId,
                operation = SyncOperation.CREATE,
                payloadJson = SyncPayloads.cashEntry(saved, session),
                status = SyncStatus.PENDING,
                createdAt = now,
                updatedAt = now,
                clientGeneratedId = saved.clientGeneratedId,
                ownerUserId = session.cashierUserId,
                eventAt = saved.occurredAt,
            )
        )
        return saved
    }

    suspend fun addLocalExpense(
        cashSessionLocalId: Long,
        amount: BigDecimal,
        description: String,
        category: String = DEFAULT_CATEGORY
    ): LocalCashExpenseResult = addLocalCashMovement(
        cashSessionLocalId = cashSessionLocalId,
        type = CashMovementType.CASH_OUT,
        amount = amount,
        description = description,
        category = category
    )

    suspend fun getLocalExpenses(cashSessionLocalId: Long): List<LocalCashExpenseEntity> {
        return database.cashExpenseDao().getByCashSession(cashSessionLocalId)
    }

    internal companion object {
        const val CASH_SESSION_OPEN = "OPEN"
        const val DEFAULT_CATEGORY = CashEntryCategories.OTHER
    }
}

sealed interface LocalCashExpenseResult {
    data class Success(val expense: LocalCashExpenseEntity) : LocalCashExpenseResult
    data class Failed(val message: String, val isDrawerShort: Boolean = false) : LocalCashExpenseResult
}
