package id.dagara.app.data.cash

import id.dagara.app.data.local.database.CashSessionLocalDataSource
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.sync.runSuspendCatching

/** Hasil shift kasir yang terakhir ditutup. */
data class LastShift(
    val closedAt: Long,
    /** `null`: uangnya belum dihitung. */
    val countedCash: Long?,
    /** `null`: belum pasti, atau uangnya belum dihitung. */
    val difference: Long?,
    val closedByOther: ShiftClosedByOther? = null,
)

/** Daftar shift di server hanya untuk pemilik, jadi shift terakhir dicari di HP lalu diperbarui lewat nomornya. */
class LastShiftReader(
    private val database: TbTerminalDatabase,
    private val repository: CashReconciliationRepository,
    private val sessions: CashSessionLocalDataSource,
) {
    private val copies = ShiftCopyStore(database.pendingSubmissionDao())

    suspend fun read(cashierId: String): LastShift? {
        val shift = database.cashSessionDao().getLastClosed(cashierId) ?: return null
        val closedAt = shift.closedAt ?: return null
        val isCounted = shift.actualCash != null
        return LastShift(
            closedAt = closedAt,
            countedCash = shift.actualCash?.toBigDecimal()?.toLong(),
            difference = shift.difference?.toBigDecimal()?.toLong()?.takeIf { isCounted && shift.syncStatus == SyncStatus.SYNCED },
            closedByOther = copies.closedByOther(cashierId)?.takeIf { it.shiftId == shift.serverId },
        )
    }

    /** Selisih bisa berubah setelah ditutup, misalnya karena data offline menyusul. */
    suspend fun refresh(cashierId: String) {
        val serverId = database.cashSessionDao().getLastClosed(cashierId)?.serverId?.takeIf(String::isNotBlank) ?: return
        val askedAt = sessions.now()
        val shift = (repository.getSessionById(serverId) as? RepositoryResult.Success)?.data ?: return
        runSuspendCatching { sessions.mirrorRemoteSession(shift, askedAt) }
    }
}
