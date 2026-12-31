package id.dagara.app.data.sync.v1

import android.util.Log
import androidx.room.withTransaction
import id.dagara.app.data.cash.OnlineShiftOpenings
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.entity.SyncQueueEntity
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.data.local.model.SyncOperation
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.local.stock.StockRecheck
import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.ApiErrorParser
import id.dagara.app.data.remote.ServerUnavailabilityClassifier
import id.dagara.app.data.remote.UserFacingErrorMapper
import id.dagara.app.data.remote.v1.CashierSyncReviewDto
import id.dagara.app.data.remote.v1.SyncResponseDataDto
import id.dagara.app.data.remote.v1.SyncV1Api
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.sync.OfflineSyncCoordinator
import id.dagara.app.data.sync.runSuspendCatching
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.Response

/** Ringkasan satu putaran sinkron. */
data class V1SyncRunResult(
    val synced: Int = 0,
    val inReview: Int = 0,
    val failed: Int = 0,
    val deferred: Int = 0,
    /** Putaran berhenti karena gangguan yang mengenai semua kiriman (jaringan/503/429/…). */
    val transient: SyncItemOutcome.Transient? = null,
    /** Antrean dijeda karena kondisi global (ditangguhkan/wajib update/ganti password). */
    val paused: SyncItemOutcome.Paused? = null,
    val authRequired: Boolean = false,
    /** Waktu paling awal item tertunda boleh dicoba lagi (backoff). */
    val nextAttemptAtMillis: Long? = null,
)

/**
 * Mesin sinkronisasi antrean offline ke `/api/v1/sync/…` dan `POST /customers`.
 *
 * Urutan kirim: pelanggan dulu, lalu waktu kejadian (buka sesi → pengeluaran & checkout →
 * tutup sesi → sesi berikutnya), dengan peringkat ketergantungan sebagai pemutus seri.
 * Payload diambil apa adanya dari `payloadJson` (tidak pernah dibangun ulang; pengecualiannya
 * [GeneralCustomerFallback] dan rujukan shift di [OnlineShiftOpenings]). Item FAILED
 * dan IN_REVIEW tidak pernah dihapus, baik otomatis maupun oleh pengguna.
 *
 * Satu item yang terus gagal tidak menahan item lain, tetapi urutan yang saling bergantung tetap
 * dijaga [SyncDependencyGate]. Jeda coba ulang makin panjang menurut [SyncRetryPolicy].
 */
class V1SyncEngine(
    private val database: TbTerminalDatabase,
    private val apiProvider: () -> SyncV1Api,
    private val deviceId: String,
    private val onlineOpenings: OnlineShiftOpenings? = null,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
) {
    private val gate = SyncDependencyGate(database)
    private val stockRecheck = StockRecheck(database.appSettingDao())
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    suspend fun runOnce(ownerUserId: String, includeFailed: Boolean = false): V1SyncRunResult =
        OfflineSyncCoordinator.withSyncLock { runUnlocked(ownerUserId, includeFailed, onlyQueueId = null) }

    /** Kirim ulang satu item (aksi eksplisit kasir); FAILED ikut dikirim dengan payload yang sama. */
    suspend fun syncItem(ownerUserId: String, queueId: Long): V1SyncRunResult =
        OfflineSyncCoordinator.withSyncLock { runUnlocked(ownerUserId, includeFailed = true, onlyQueueId = queueId) }

    private suspend fun runUnlocked(ownerUserId: String, includeFailed: Boolean, onlyQueueId: Long?): V1SyncRunResult {
        val dao = database.syncQueueDao()
        dao.recoverSyncing(clockMillis())
        settleOldDismissals(ownerUserId)
        val statuses = if (includeFailed) listOf(SyncStatus.PENDING, SyncStatus.FAILED) else listOf(SyncStatus.PENDING)
        val now = clockMillis()
        val candidates = if (onlyQueueId != null) {
            listOfNotNull(dao.getById(onlyQueueId)?.takeIf { it.status in statuses && it.isOwnedBy(ownerUserId) })
        } else {
            val sendable = if (includeFailed) {
                dao.getSendable(statuses, ownerUserId, Long.MAX_VALUE)
                    .filter { it.nextAttemptAt <= now || SyncRetryPolicy.mayBypassDelay(it) }
            } else {
                dao.getSendable(statuses, ownerUserId, now)
            }
            val recoverable = if (includeFailed) {
                emptyList()
            } else {
                dao.getByStatusForOwner(SyncStatus.FAILED, ownerUserId)
                    .filter { GeneralCustomerFallback.canRecover(it) || RejectedContentResend.isDue(it) }
            }
            sendable + recoverable
        }.sortedWith(SEND_ORDER)

        var result = V1SyncRunResult()
        var newItemErrors = 0
        for (item in candidates) {
            if (gate.mustWait(item)) continue
            val (sentItem, outcome) = send(item)
            result = apply(sentItem, outcome, result)
            if (outcome is SyncItemOutcome.Transient && outcome.itemLevel) {
                if (!SyncRetryPolicy.isKnownBad(item)) newItemErrors++
                val serverLooksBroken = newItemErrors >= SyncRetryPolicy.MAX_NEW_ITEM_ERRORS_PER_RUN
                if (serverLooksBroken || onlyQueueId != null) result = result.copy(transient = outcome)
            }
            if (result.transient != null || result.paused != null || result.authRequired) break
        }
        val nextAttempt = dao.nextDeferredAttemptAt(ownerUserId, clockMillis())
        return result.copy(nextAttemptAtMillis = nextAttempt)
    }

    /** Hasil kiriman beserta item yang sudah ditandai bila terkirim lewat [GeneralCustomerFallback]. */
    private suspend fun send(item: SyncQueueEntity): Pair<SyncQueueEntity, SyncItemOutcome> {
        val sentAt = clockMillis()
        if (item.entityType in SyncEntityType.drawerEntries) database.syncQueueDao().updateFlags(item.id, SentWindow.beforeSending(item, sentAt).flagsJson)
        val payload = onlineOpenings?.withKnownShift(item.payloadJson) ?: item.payloadJson
        val sent = post(item, payload)
        val first = if (item.endpoint() == Endpoint.OPEN) onlineOpenings?.settle(item, sent) ?: sent else sent
        val generalPayload = GeneralCustomerFallback.payloadAfterRefusal(item, first)
        val final = generalPayload?.let { post(item, it) } ?: first
        val answered = if (item.entityType in SyncEntityType.drawerEntries) SentWindow.afterAnswer(item, final, sentAt) else item
        return GeneralCustomerFallback.mark(answered, sentAsGeneral = generalPayload != null) to
            SyncOutcomeClassifier.classify(final)
    }

    private suspend fun post(item: SyncQueueEntity, payloadJson: String): SyncHttpResult {
        val body = payloadJson.toRequestBody(jsonMedia)
        val api = apiProvider()
        return try {
            when (item.endpoint()) {
                Endpoint.CUSTOMER -> api.createCustomer(body, deviceId).toCustomerResult()
                Endpoint.OPEN -> api.openCashSession(body, deviceId).toSyncResult { it.sessionNumber }
                Endpoint.CLOSE -> api.closeCashSession(body, deviceId).toSyncResult { it.sessionNumber }
                Endpoint.EXPENSE -> api.cashExpense(body, deviceId).toSyncResult { it.expenseNumber }
                Endpoint.CASH_IN -> api.cashIn(body, deviceId).toSyncResult { it.cashInNumber }
                Endpoint.CHECKOUT -> api.checkout(body, deviceId).toSyncResult { it.receiptNumber }
                null -> SyncHttpResult.Error(httpStatus = 400, code = "UNSUPPORTED_QUEUE_ITEM", message = "Jenis data tidak dikenal.")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: SerializationException) {
            SyncHttpResult.Unreadable(e.message.orEmpty())
        } catch (e: Exception) {
            SyncHttpResult.Network(
                "Internet bermasalah. Akan dicoba lagi otomatis.",
                neverLeftPhone = ServerUnavailabilityClassifier.neverLeftPhone(RepositoryResult.Exception(e)),
            )
        }
    }

    private suspend fun apply(item: SyncQueueEntity, outcome: SyncItemOutcome, acc: V1SyncRunResult): V1SyncRunResult {
        val now = clockMillis()
        val dao = database.syncQueueDao()
        logProblem(item, outcome)
        return when (outcome) {
            is SyncItemOutcome.Synced -> {
                database.withTransaction {
                    dao.update(
                        item.copy(
                            status = SyncStatus.SYNCED,
                            serverId = outcome.serverId ?: item.serverId,
                            documentNumber = outcome.documentNumber ?: item.documentNumber,
                            flagsJson = SyncQueueMarks.withServerFlags(RejectedContentResend.clear(item), outcome.flags).flagsJson,
                            lastError = null,
                            lastErrorCode = null,
                            httpStatus = null,
                            syncedAt = now,
                            updatedAt = now,
                        )
                    )
                    SyncLocalEntityUpdater.markSynced(database, item, outcome.serverId, outcome.documentNumber, now)
                    recheckStockOf(item)
                    releaseDependents(item, now + RELEASE_DELAY_MILLIS)
                }
                acc.copy(synced = acc.synced + 1)
            }
            is SyncItemOutcome.InReview -> {
                database.withTransaction {
                    dao.update(
                        item.copy(
                            status = SyncStatus.IN_REVIEW,
                            reviewId = outcome.reviewId,
                            reviewReasonCode = outcome.reasonCode,
                            lastErrorCode = outcome.reasonCode,
                            lastError = null,
                            httpStatus = 202,
                            updatedAt = now,
                        )
                    )
                    SyncLocalEntityUpdater.markStatus(database, item, SyncStatus.IN_REVIEW, now)
                }
                acc.copy(inReview = acc.inReview + 1)
            }
            is SyncItemOutcome.RetryItem -> {
                val streak = SyncRetryPolicy.dependencyStreak(item)
                dao.update(
                    item.copy(
                        status = SyncStatus.PENDING,
                        retryCount = streak + 1,
                        nextAttemptAt = now + SyncRetryPolicy.dependencyDelayMillis(streak),
                        lastErrorCode = outcome.code,
                        lastError = outcome.message,
                        httpStatus = 409,
                        updatedAt = now,
                    )
                )
                acc.copy(deferred = acc.deferred + 1)
            }
            is SyncItemOutcome.Transient -> {
                val streak = SyncRetryPolicy.itemErrorStreak(item)
                if (!outcome.itemLevel && streak > 0) {
                    // Gangguan jaringan tidak menghapus riwayat gagal milik item ini sendiri.
                    val delay = outcome.retryAfterSeconds?.let { it * 1000L } ?: SyncRetryPolicy.itemErrorDelayMillis(streak - 1)
                    val waiting = item.copy(status = SyncStatus.PENDING, nextAttemptAt = now + delay, updatedAt = now)
                    dao.update(if (SyncRetryPolicy.isWaitRequest(outcome.httpStatus)) SyncRetryPolicy.markWaitRequested(waiting) else waiting)
                    return acc.copy(transient = outcome)
                }
                val attempts = if (outcome.itemLevel) streak else item.retryCount
                val delay = outcome.retryAfterSeconds?.let { it * 1000L }
                    ?: if (outcome.itemLevel) SyncRetryPolicy.itemErrorDelayMillis(attempts) else SyncOutcomeClassifier.retryDelayMillis(attempts)
                dao.update(
                    item.copy(
                        status = SyncStatus.PENDING,
                        retryCount = attempts + 1,
                        nextAttemptAt = now + delay,
                        lastErrorCode = outcome.code,
                        lastError = outcome.message,
                        httpStatus = outcome.httpStatus,
                        updatedAt = now,
                    )
                )
                if (outcome.itemLevel) acc.copy(deferred = acc.deferred + 1) else acc.copy(transient = outcome)
            }
            is SyncItemOutcome.Paused -> {
                // Bukan kesalahan item: status & payload tidak diubah sama sekali.
                dao.updateFlags(item.id, item.flagsJson)
                acc.copy(paused = outcome)
            }
            is SyncItemOutcome.AuthRequired -> {
                dao.updateFlags(item.id, item.flagsJson)
                acc.copy(authRequired = true)
            }
            is SyncItemOutcome.Failed -> {
                database.withTransaction {
                    dao.update(
                        RejectedContentResend.markRefused(item).copy(
                            status = SyncStatus.FAILED,
                            lastErrorCode = outcome.code,
                            lastError = outcome.message,
                            httpStatus = outcome.httpStatus,
                            updatedAt = now,
                        )
                    )
                    SyncLocalEntityUpdater.markStatus(database, item, SyncStatus.FAILED, now)
                }
                acc.copy(failed = acc.failed + 1)
            }
        }
    }

    /** Layar hanya menulis penjelasannya; kodenya dicari di sini. Isi catatan dan data pelanggan tidak ikut ditulis. */
    private fun logProblem(item: SyncQueueEntity, outcome: SyncItemOutcome) {
        val code = when (outcome) {
            is SyncItemOutcome.InReview -> outcome.reasonCode
            is SyncItemOutcome.RetryItem -> outcome.code
            is SyncItemOutcome.Transient -> outcome.code
            is SyncItemOutcome.Paused -> outcome.code
            is SyncItemOutcome.Failed -> outcome.code
            is SyncItemOutcome.Synced, is SyncItemOutcome.AuthRequired -> return
        }
        runCatching { Log.w(LOG_TAG, "${item.entityType} #${item.id} belum terkirim: kode $code") }
    }

    /**
     * `GET /sync/reviews` (perangkat & kasir ini) → perbarui item IN_REVIEW: ACCEPTED menjadi
     * tersinkron, DISMISSED menjadi [SyncStatus.DISMISSED] (tidak dikirim lagi). Item tidak dihapus.
     */
    suspend fun refreshReviews(ownerUserId: String): Result<Int> = runSuspendCatching {
        val dao = database.syncQueueDao()
        val waiting = dao.getByStatusForOwner(SyncStatus.IN_REVIEW, ownerUserId)
        if (waiting.isEmpty()) return@runSuspendCatching 0
        val askedAt = clockMillis()
        val reviews = fetchReviews()
        val byClientId = reviews.associateBy { it.clientGeneratedId }
        val byReviewId = reviews.associateBy { it.id }
        var changed = 0
        val now = clockMillis()
        for (item in waiting) {
            val review = item.reviewId?.let(byReviewId::get) ?: item.clientGeneratedId?.let(byClientId::get) ?: continue
            when (review.status.uppercase()) {
                REVIEW_ACCEPTED -> database.withTransaction {
                    dao.update(
                        item.copy(
                            status = SyncStatus.SYNCED,
                            serverId = review.resultingResourceId ?: item.serverId,
                            lastError = review.resolutionNote,
                            syncedAt = now,
                            updatedAt = now,
                        )
                    )
                    SyncLocalEntityUpdater.markSynced(database, item, review.resultingResourceId, null, now)
                    recheckStockOf(item)
                    releaseDependents(item, now)
                    changed++
                }
                REVIEW_DISMISSED -> database.withTransaction {
                    dao.update(
                        item.copy(
                            status = SyncStatus.DISMISSED,
                            lastErrorCode = REVIEW_DISMISSED_CODE,
                            lastError = review.resolutionNote,
                            updatedAt = now,
                        )
                    )
                    SyncLocalEntityUpdater.markStatus(database, item, SyncStatus.DISMISSED, now)
                    if (item.entityType == SyncEntityType.TRANSACTION) stockRecheck.requestAll()
                    changed++
                }
                else -> {
                    if (review.reasonCode.isNotBlank() && review.reasonCode != item.reviewReasonCode) {
                        dao.update(item.copy(reviewId = review.id, reviewReasonCode = review.reasonCode, updatedAt = now))
                    }
                    if (item.entityType in SyncEntityType.drawerEntries) dao.updateFlags(item.id, SentWindow.stillWaiting(item, askedAt).flagsJson)
                }
            }
        }
        changed
    }

    /**
     * Stok di HP sudah dipotong saat penjualan dibuat, jadi tidak dipotong lagi di sini. Angka servernya diminta ulang
     * karena sinkron stok bisa saja membacanya di antara kiriman yang jawabannya tidak sampai dan kiriman ulangnya.
     */
    private suspend fun recheckStockOf(item: SyncQueueEntity) {
        if (item.entityType == SyncEntityType.TRANSACTION) stockRecheck.requestSinceSale(item.eventAt)
    }

    private suspend fun fetchReviews(): List<CashierSyncReviewDto> {
        val out = mutableListOf<CashierSyncReviewDto>()
        for (page in 1..MAX_REVIEW_PAGES) {
            val response = apiProvider().listReviews(deviceId = deviceId, page = page, limit = REVIEW_PAGE_LIMIT)
            if (!response.isSuccessful) error("Gagal memuat status tinjauan (HTTP ${response.code()}).")
            val envelope = response.body() ?: break
            val rows = envelope.data.orEmpty()
            out += rows
            val totalPages = envelope.paginationMeta()?.totalPages ?: 1
            if (rows.isEmpty() || page >= totalPages) break
        }
        return out
    }

    /** Pelanggan dan buka/tutup shift ditunggu data lain: yang tertunda karenanya tidak perlu menunggu jeda penuh. */
    private suspend fun releaseDependents(item: SyncQueueEntity, nextAttemptAt: Long) {
        if (item.entityType != SyncEntityType.CUSTOMER && item.entityType != SyncEntityType.CASH_SESSION) return
        val owner = item.ownerUserId ?: return
        database.syncQueueDao().releaseWaitingForDependency(owner, nextAttemptAt)
    }

    /** Versi lama menyimpan keputusan "tidak dicatat" sebagai FAILED, sehingga terus terhitung belum terkirim. */
    private suspend fun settleOldDismissals(ownerUserId: String) {
        val dao = database.syncQueueDao()
        val old = dao.getByStatusForOwner(SyncStatus.FAILED, ownerUserId).filter { it.lastErrorCode == REVIEW_DISMISSED_CODE }
        for (item in old) {
            val now = clockMillis()
            database.withTransaction {
                dao.update(item.copy(status = SyncStatus.DISMISSED, updatedAt = now))
                SyncLocalEntityUpdater.markStatus(database, item, SyncStatus.DISMISSED, now)
            }
        }
    }

    private fun <T> Response<ApiEnvelope<T>>.errorResult(): SyncHttpResult.Error {
        val raw = runCatching { errorBody()?.string() }.getOrNull()
        val parsed = ApiErrorParser.parse(code(), raw, headers()["Retry-After"])
        return SyncHttpResult.Error(
            httpStatus = code(),
            code = parsed.code,
            // Pesan server tidak disimpan: teksnya tampil di layar kirim, jadi dipilih dari error.code.
            message = UserFacingErrorMapper.message(
                httpStatus = code(),
                code = parsed.code,
                retryAfterSeconds = parsed.retryAfterSeconds,
                parsedError = parsed,
            ),
            details = parsed.details,
            retryAfterSeconds = parsed.retryAfterSeconds,
        )
    }

    private fun Response<ApiEnvelope<SyncResponseDataDto>>.toSyncResult(
        number: (SyncResponseDataDto) -> String?,
    ): SyncHttpResult {
        if (!isSuccessful) return errorResult()
        val data = body()?.data ?: return SyncHttpResult.Ok(code(), syncStatus = null)
        return SyncHttpResult.Ok(
            httpStatus = code(),
            syncStatus = data.syncStatus,
            serverId = data.serverId,
            documentNumber = number(data),
            reviewId = data.reviewId,
            reasonCode = data.reasonCode,
            flags = data.flags,
        )
    }

    private fun Response<ApiEnvelope<id.dagara.app.data.remote.v1.CustomerDataDto>>.toCustomerResult(): SyncHttpResult {
        if (!isSuccessful) return errorResult()
        val data = body()?.data
        return SyncHttpResult.Ok(
            httpStatus = code(),
            syncStatus = if (code() == 200) SyncOutcomeClassifier.DUPLICATE else SyncOutcomeClassifier.CREATED,
            serverId = data?.id,
            documentNumber = data?.code?.takeIf(String::isNotBlank),
        )
    }

    internal enum class Endpoint { CUSTOMER, OPEN, CLOSE, EXPENSE, CASH_IN, CHECKOUT }

    companion object {
        const val LOG_TAG = "DagaraSync"
        const val REVIEW_ACCEPTED = "ACCEPTED"
        const val REVIEW_DISMISSED = "DISMISSED"
        const val REVIEW_DISMISSED_CODE = "REVIEW_DISMISSED"
        private const val RELEASE_DELAY_MILLIS = 1_000L
        private const val MAX_REVIEW_PAGES = 5
        private const val REVIEW_PAGE_LIMIT = 100

        internal fun SyncQueueEntity.endpoint(): Endpoint? = when (entityType) {
            SyncEntityType.CUSTOMER -> Endpoint.CUSTOMER
            SyncEntityType.CASH_SESSION -> if (operation == SyncOperation.UPDATE) Endpoint.CLOSE else Endpoint.OPEN
            SyncEntityType.CASH_EXPENSE -> Endpoint.EXPENSE
            SyncEntityType.CASH_IN -> Endpoint.CASH_IN
            SyncEntityType.TRANSACTION -> Endpoint.CHECKOUT
        }

        /** Peringkat ketergantungan untuk waktu kejadian yang sama. */
        internal fun SyncQueueEntity.dependencyRank(): Int = when (endpoint()) {
            Endpoint.CUSTOMER -> 0
            Endpoint.OPEN -> 1
            Endpoint.EXPENSE, Endpoint.CASH_IN, Endpoint.CHECKOUT -> 2
            Endpoint.CLOSE -> 3
            null -> 4
        }

        /**
         * Pelanggan tidak bergantung pada apa pun sehingga selalu dikirim lebih dulu (jam dinding
         * pembuatan pelanggan bisa berbeda dari jam tepercaya transaksi). Sisanya kronologis.
         */
        internal val SEND_ORDER: Comparator<SyncQueueEntity> =
            compareBy<SyncQueueEntity>(
                { if (it.entityType == SyncEntityType.CUSTOMER) 0 else 1 },
                { it.eventAt },
                { it.dependencyRank() },
                { it.id },
            )

        private fun SyncQueueEntity.isOwnedBy(ownerUserId: String): Boolean =
            ownerUserId.isBlank() || this.ownerUserId == null || this.ownerUserId == ownerUserId
    }
}
