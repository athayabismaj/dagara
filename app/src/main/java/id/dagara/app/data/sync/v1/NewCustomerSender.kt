package id.dagara.app.data.sync.v1

import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.entity.SyncQueueEntity
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.remote.ApiErrorCodes
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/** Hasil mengirim satu pelanggan baru sebelum pembayaran online. */
sealed interface NewCustomerResult {
    /** Sudah punya id server, baru saja atau sejak tadi. */
    data object Sent : NewCustomerResult

    /** Server tidak terjangkau; penjualannya masih bisa disimpan di HP. */
    data object Unreachable : NewCustomerResult

    /** Belum ada kepastian sampai batas tunggu, biasanya karena antrean lain masih dikirim. */
    data object Busy : NewCustomerResult

    /** Dibuat kasir lain di HP ini; hanya kasir itu yang bisa mengirimnya. */
    data object OwnedByOther : NewCustomerResult
    data object SignInRequired : NewCustomerResult

    /** [isFinal]: ditolak karena datanya, jadi mencoba lagi tidak menolong. */
    data class Refused(
        val code: String?,
        val httpStatus: Int?,
        val message: String?,
        val retryAfterSeconds: Long? = null,
        val isFinal: Boolean = false,
    ) : NewCustomerResult
}

/**
 * Mengirim pelanggan yang dibuat saat offline tepat sebelum dipakai membayar online. Selalu lewat [V1SyncEngine] dengan isi
 * dan `clientGeneratedId` dari antrean, jadi kiriman ulang dijawab dengan pelanggan yang sama dan tidak pernah menjadi dua.
 */
class NewCustomerSender(
    private val database: TbTerminalDatabase,
    private val engine: V1SyncEngine,
    private val ownerUserIdProvider: () -> String?,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val timeout: Duration = 30.seconds,
) {
    suspend fun send(customerLocalId: Long): NewCustomerResult {
        if (isSent(customerLocalId)) return NewCustomerResult.Sent
        val owner = ownerUserIdProvider()?.takeIf(String::isNotBlank) ?: return NewCustomerResult.SignInRequired
        val item = queued(customerLocalId) ?: return NewCustomerResult.Refused(null, null, null)
        if (item.ownerUserId != null && item.ownerUserId != owner) return NewCustomerResult.OwnedByOther
        waitRequestedByServer(item)?.let { return it }

        var run: V1SyncRunResult? = null
        withTimeoutOrNull(timeout) {
            coroutineScope {
                val sending = async { engine.syncItem(owner, item.id) }
                // Putaran sinkron lain mengirim pelanggan paling dulu; tidak perlu menunggu sisa antreannya.
                while (sending.isActive && !isSent(customerLocalId)) delay(POLL_INTERVAL)
                if (sending.isActive) sending.cancel() else run = sending.await()
            }
        }
        if (isSent(customerLocalId)) return NewCustomerResult.Sent
        return run?.let { problemOf(it, customerLocalId) } ?: NewCustomerResult.Busy
    }

    private suspend fun isSent(localId: Long) = !database.customerDao().getByLocalId(localId)?.serverId.isNullOrBlank()

    private suspend fun queued(localId: Long) = database.syncQueueDao().getLatestForEntity(localId, SyncEntityType.CUSTOMER)

    /** Permintaan menunggu dari server dihormati, sama seperti "Kirim sekarang". */
    private fun waitRequestedByServer(item: SyncQueueEntity): NewCustomerResult? {
        val remaining = item.nextAttemptAt - clockMillis()
        if (item.status != SyncStatus.PENDING || remaining <= 0 || SyncRetryPolicy.mayBypassDelay(item)) return null
        if (item.httpStatus == HTTP_UNAVAILABLE) return NewCustomerResult.Unreachable
        return NewCustomerResult.Refused(
            code = ApiErrorCodes.RATE_LIMITED,
            httpStatus = HTTP_TOO_MANY_REQUESTS,
            message = null,
            retryAfterSeconds = (remaining + MILLIS_PER_SECOND - 1) / MILLIS_PER_SECOND,
        )
    }

    private suspend fun problemOf(run: V1SyncRunResult, localId: Long): NewCustomerResult {
        val transient = run.transient
        val paused = run.paused
        return when {
            run.authRequired -> NewCustomerResult.SignInRequired
            paused != null -> NewCustomerResult.Refused(paused.code, null, paused.message)
            transient != null && !transient.itemLevel && transient.httpStatus != HTTP_TOO_MANY_REQUESTS -> NewCustomerResult.Unreachable
            transient != null ->
                NewCustomerResult.Refused(transient.code, transient.httpStatus, transient.message, transient.retryAfterSeconds)
            else -> queued(localId).let { item ->
                NewCustomerResult.Refused(item?.lastErrorCode, item?.httpStatus, item?.lastError, isFinal = item?.status == SyncStatus.FAILED)
            }
        }
    }

    private companion object {
        val POLL_INTERVAL = 200.milliseconds
        const val HTTP_TOO_MANY_REQUESTS = 429
        const val HTTP_UNAVAILABLE = 503
        const val MILLIS_PER_SECOND = 1_000L
    }
}
