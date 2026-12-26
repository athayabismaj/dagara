package id.dagara.app.data.cash

import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.data.local.model.SyncOperation
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.sync.v1.QueuedItemSender
import id.dagara.app.data.sync.v1.QueuedSendResult
import id.dagara.app.data.sync.v1.V1SyncEngine
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** Hasil mengirim pembukaan satu shift yang tersimpan di HP. */
sealed interface ShiftSendResult {
    /** Server mengenal shift ini, baru saja atau sejak tadi. */
    data object Sent : ShiftSendResult

    /** Pasti belum tersimpan: kasir masih punya shift lain yang terbuka di server. */
    data object OtherShiftOpen : ShiftSendResult

    /** Pasti belum tersimpan. [isFinal]: ditolak karena isinya, jadi tidak dikirim lagi sendiri. */
    data class NotSaved(val code: String?, val message: String?, val isFinal: Boolean) : ShiftSendResult

    /** Belum ada kepastian. Kiriman berikutnya membawa identitas yang sama, jadi tidak pernah menjadi shift kedua. */
    data object Unknown : ShiftSendResult

    /** Sudah diputuskan atau sedang ditinjau server; tidak dikirim ulang. */
    data object Settled : ShiftSendResult
}

/** Batas tunggunya pendek: kasir yang menekan Buka shift harus segera bisa berjualan, juga bila internet putus. */
class ShiftOpenSender(
    private val database: TbTerminalDatabase,
    engine: V1SyncEngine,
    ownerUserIdProvider: () -> String?,
    clockMillis: () -> Long = { System.currentTimeMillis() },
    timeout: Duration = 10.seconds,
) {
    private val sender = QueuedItemSender(engine, ownerUserIdProvider, clockMillis, timeout)

    suspend fun send(shiftLocalId: Long): ShiftSendResult {
        if (isSent(shiftLocalId)) return ShiftSendResult.Sent
        val before = queued(shiftLocalId) ?: return ShiftSendResult.Settled
        if (before.status != SyncStatus.PENDING) return ShiftSendResult.Settled
        // Percobaan sebelumnya mungkin sudah tersimpan tanpa jawaban, jadi penolakan sebelum diolah bukan kepastian.
        val isFirstTry = before.retryCount == 0 && before.lastErrorCode == null
        return when (val result = sender.send({ queued(shiftLocalId) }, { isSent(shiftLocalId) })) {
            QueuedSendResult.Sent -> ShiftSendResult.Sent
            QueuedSendResult.Unreachable, QueuedSendResult.Busy, QueuedSendResult.OwnedByOther -> ShiftSendResult.Unknown
            QueuedSendResult.SignInRequired ->
                if (isFirstTry) ShiftSendResult.NotSaved(ApiErrorCodes.UNAUTHORIZED, null, isFinal = false) else ShiftSendResult.Unknown
            is QueuedSendResult.Refused -> when {
                result.isFinal -> ShiftSendResult.NotSaved(result.code, result.message, isFinal = true)
                result.code.equals(ApiErrorCodes.ACTIVE_CASH_SESSION_EXISTS, ignoreCase = true) -> ShiftSendResult.OtherShiftOpen
                queued(shiftLocalId)?.status != SyncStatus.PENDING -> ShiftSendResult.Settled
                // Tanpa status HTTP: antrean dijeda untuk seluruh akun, misalnya aplikasi wajib diperbarui.
                result.httpStatus == null && isFirstTry -> ShiftSendResult.NotSaved(result.code, result.message, isFinal = false)
                else -> ShiftSendResult.Unknown
            }
        }
    }

    private suspend fun isSent(localId: Long) = !database.cashSessionDao().getByLocalId(localId)?.serverId.isNullOrBlank()

    private suspend fun queued(localId: Long) =
        database.syncQueueDao().getLatestForEntityAndOperation(localId, SyncEntityType.CASH_SESSION, SyncOperation.CREATE)
}
