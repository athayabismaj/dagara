package id.dagara.app.data.sync.v1

import id.dagara.app.data.local.entity.SyncQueueEntity
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.remote.ApiErrorCodes
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/** Hasil mengirim satu item antrean sekarang juga, di depan antrean lain. */
sealed interface QueuedSendResult {
    /** Sudah punya id server, baru saja atau sejak tadi. */
    data object Sent : QueuedSendResult

    /** Server tidak terjangkau; item tetap di antrean. */
    data object Unreachable : QueuedSendResult

    /** Belum ada kepastian sampai batas tunggu, biasanya karena antrean lain masih dikirim. */
    data object Busy : QueuedSendResult

    /** Dibuat kasir lain di HP ini; hanya kasir itu yang bisa mengirimnya. */
    data object OwnedByOther : QueuedSendResult
    data object SignInRequired : QueuedSendResult

    /** [isFinal]: ditolak karena datanya, jadi mencoba lagi tidak menolong. */
    data class Refused(
        val code: String?,
        val httpStatus: Int?,
        val message: String?,
        val retryAfterSeconds: Long? = null,
        val isFinal: Boolean = false,
    ) : QueuedSendResult
}

/**
 * Mengirim satu item antrean tanpa menunggu putaran sinkron. Selalu lewat [V1SyncEngine] dengan isi dan `clientGeneratedId`
 * dari antrean, jadi kiriman ulang dijawab dengan data yang sama dan tidak pernah menjadi dua.
 */
class QueuedItemSender(
    private val engine: V1SyncEngine,
    private val ownerUserIdProvider: () -> String?,
    private val clockMillis: () -> Long,
    private val timeout: Duration,
) {
    suspend fun send(find: suspend () -> SyncQueueEntity?, isSent: suspend () -> Boolean): QueuedSendResult {
        if (isSent()) return QueuedSendResult.Sent
        val owner = ownerUserIdProvider()?.takeIf(String::isNotBlank) ?: return QueuedSendResult.SignInRequired
        val item = find() ?: return QueuedSendResult.Refused(null, null, null)
        if (item.ownerUserId != null && item.ownerUserId != owner) return QueuedSendResult.OwnedByOther
        waitRequestedByServer(item)?.let { return it }

        var run: V1SyncRunResult? = null
        withTimeoutOrNull(timeout) {
            coroutineScope {
                val sending = async { engine.syncItem(owner, item.id) }
                // Putaran sinkron lain bisa sudah mengirim item ini; tidak perlu menunggu sisa antreannya.
                while (sending.isActive && !isSent()) delay(POLL_INTERVAL)
                if (sending.isActive) sending.cancel() else run = sending.await()
            }
        }
        if (isSent()) return QueuedSendResult.Sent
        return run?.let { problemOf(it, find()) } ?: QueuedSendResult.Busy
    }

    /** Permintaan menunggu dari server dihormati, sama seperti "Sinkronkan sekarang". */
    private fun waitRequestedByServer(item: SyncQueueEntity): QueuedSendResult? {
        val remaining = item.nextAttemptAt - clockMillis()
        if (item.status != SyncStatus.PENDING || remaining <= 0 || SyncRetryPolicy.mayBypassDelay(item)) return null
        if (item.httpStatus == HTTP_UNAVAILABLE) return QueuedSendResult.Unreachable
        return QueuedSendResult.Refused(
            code = ApiErrorCodes.RATE_LIMITED,
            httpStatus = HTTP_TOO_MANY_REQUESTS,
            message = null,
            retryAfterSeconds = (remaining + MILLIS_PER_SECOND - 1) / MILLIS_PER_SECOND,
        )
    }

    private fun problemOf(run: V1SyncRunResult, item: SyncQueueEntity?): QueuedSendResult {
        val transient = run.transient
        val paused = run.paused
        return when {
            run.authRequired -> QueuedSendResult.SignInRequired
            paused != null -> QueuedSendResult.Refused(paused.code, null, paused.message)
            transient != null && !transient.itemLevel && transient.httpStatus != HTTP_TOO_MANY_REQUESTS -> QueuedSendResult.Unreachable
            transient != null ->
                QueuedSendResult.Refused(transient.code, transient.httpStatus, transient.message, transient.retryAfterSeconds)
            else -> QueuedSendResult.Refused(item?.lastErrorCode, item?.httpStatus, item?.lastError, isFinal = item?.status == SyncStatus.FAILED)
        }
    }

    private companion object {
        val POLL_INTERVAL = 200.milliseconds
        const val HTTP_TOO_MANY_REQUESTS = 429
        const val HTTP_UNAVAILABLE = 503
        const val MILLIS_PER_SECOND = 1_000L
    }
}
