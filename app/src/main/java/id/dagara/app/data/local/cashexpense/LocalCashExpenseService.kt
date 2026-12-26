package id.dagara.app.data.local.cashexpense

import androidx.room.withTransaction
import id.dagara.app.data.cash.ShiftCashReader
import id.dagara.app.data.local.checkout.exceedsMaxBaseQuantityScale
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

        if (type == CashMovementType.CASH_IN) {
            return LocalCashExpenseResult.Failed(CASH_IN_NOT_SUPPORTED_MESSAGE)
        }
        if (cashSessionLocalId <= 0L) {
            return LocalCashExpenseResult.Failed("Sesi kas lokal belum valid.")
        }
        if (amount <= BigDecimal.ZERO) {
            return LocalCashExpenseResult.Failed("Nominal $actionLabel harus lebih besar dari nol.")
        }
        if (exceedsMaxBaseQuantityScale(amount)) {
            return LocalCashExpenseResult.Failed("Nominal $actionLabel maksimal 2 angka desimal.")
        }
        if (normalizedDescription.isBlank()) {
            return LocalCashExpenseResult.Failed("Keterangan $actionLabel wajib diisi.")
        }

        return runSuspendCatching {
            database.withTransaction {
                val session = database.cashSessionDao().getByLocalId(cashSessionLocalId)
                    ?: return@withTransaction LocalCashExpenseResult.Failed("Sesi kas lokal tidak ditemukan.")
                if (!session.status.equals(CASH_SESSION_OPEN, ignoreCase = true)) {
                    return@withTransaction LocalCashExpenseResult.Failed("Mutasi kas hanya bisa dicatat pada sesi kas lokal terbuka.")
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
                    val inDrawer = shift?.session?.expectedCash ?: BigDecimal.ZERO
                    if (shift?.hasPendingReviews != true && amount > inDrawer) {
                        return@withTransaction LocalCashExpenseResult.Failed("Kas di laci hanya ${inDrawer.toRupiahText()}.")
                    }
                }
                val expense = LocalCashExpenseEntity(
                    serverId = null,
                    clientGeneratedId = SyncPayloads.newClientGeneratedId(),
                    deviceId = deviceId,
                    cashSessionLocalId = cashSessionLocalId,
                    cashSessionServerId = session.serverId,
                    category = normalizedCategory,
                    description = normalizedDescription,
                    amount = ScaledDecimal2.ofExact(amount),
                    occurredAt = now,
                    syncStatus = SyncStatus.PENDING,
                    createdAt = now,
                    updatedAt = now,
                    syncedAt = null,
                    deletedAt = null
                )
                val localId = database.cashExpenseDao().upsert(expense)
                val savedExpense = database.cashExpenseDao().getByLocalId(localId)
                    ?: error("Mutasi kas lokal gagal dibaca ulang.")
                database.syncQueueDao().enqueue(
                    SyncQueueEntity(
                        entityType = SyncEntityType.CASH_EXPENSE,
                        entityLocalId = localId,
                        operation = SyncOperation.CREATE,
                        payloadJson = SyncPayloads.cashExpense(savedExpense, session),
                        status = SyncStatus.PENDING,
                        createdAt = now,
                        updatedAt = now,
                        clientGeneratedId = savedExpense.clientGeneratedId,
                        ownerUserId = session.cashierUserId,
                        eventAt = savedExpense.occurredAt,
                    )
                )
                LocalCashExpenseResult.Success(savedExpense)
            }
        }.getOrElse { error ->
            LocalCashExpenseResult.Failed(error.message ?: "Mutasi kas lokal gagal dicatat.")
        }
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
        const val DEFAULT_CATEGORY = "OPERASIONAL"
        const val CASH_IN_NOT_SUPPORTED_MESSAGE =
            "Kas masuk belum didukung server. Catat hanya pengeluaran kas, atau minta pemilik mencatat penyesuaian."
    }
}

sealed interface LocalCashExpenseResult {
    data class Success(val expense: LocalCashExpenseEntity) : LocalCashExpenseResult
    data class Failed(val message: String) : LocalCashExpenseResult
}
