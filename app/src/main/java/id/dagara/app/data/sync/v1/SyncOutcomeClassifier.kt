package id.dagara.app.data.sync.v1

import id.dagara.app.data.remote.ApiErrorCodes
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

/** Respons mentah satu kiriman sync (sudah dipisah dari Retrofit agar mudah diuji). */
sealed interface SyncHttpResult {
    data class Ok(
        val httpStatus: Int,
        val syncStatus: String?,
        val serverId: String? = null,
        val documentNumber: String? = null,
        val reviewId: String? = null,
        val reasonCode: String? = null,
        val flags: List<String> = emptyList(),
    ) : SyncHttpResult

    data class Error(
        val httpStatus: Int,
        val code: String,
        val message: String,
        val details: JsonObject? = null,
        val retryAfterSeconds: Long? = null,
    ) : SyncHttpResult

    /** Gagal jaringan (tanpa respons HTTP). */
    data class Network(val message: String) : SyncHttpResult
}

/** Tindakan klien per hasil sync (dagara-be docs/ARCHITECTURE.md §7, tabel status). */
sealed interface SyncItemOutcome {
    /** 201 CREATED / 200 DUPLICATE: tandai tersinkron. */
    data class Synced(
        val serverId: String?,
        val documentNumber: String?,
        val flags: List<String>,
        val duplicate: Boolean,
    ) : SyncItemOutcome

    /** 202 IN_REVIEW: berhenti retry otomatis, tampilkan "Menunggu pemilik". */
    data class InReview(val reviewId: String?, val reasonCode: String?) : SyncItemOutcome

    /** 409 retryable (ketergantungan belum tersinkron): item tetap antre, retry dengan backoff. */
    data class RetryItem(val code: String, val message: String) : SyncItemOutcome

    /** Jaringan / 5xx / 429 / 408: hentikan putaran, coba lagi nanti (hormati Retry-After). */
    data class Transient(val code: String, val message: String, val retryAfterSeconds: Long?) : SyncItemOutcome

    /**
     * Bukan kesalahan item (usaha ditangguhkan, keanggotaan nonaktif, wajib ganti password,
     * wajib update aplikasi): JEDA seluruh antrean, status item tetap PENDING, ditangani global.
     */
    data class Paused(val code: String, val message: String) : SyncItemOutcome

    /** 401 yang tidak terpulihkan oleh refresh token. */
    data class AuthRequired(val message: String) : SyncItemOutcome

    /** Kesalahan spesifik item (400/422, 403 TERMINAL_NOT_REGISTERED, …): FAILED, berhenti. */
    data class Failed(val code: String, val message: String, val httpStatus: Int?) : SyncItemOutcome
}

object SyncOutcomeClassifier {
    const val CREATED = "CREATED"
    const val DUPLICATE = "DUPLICATE"
    const val IN_REVIEW = "IN_REVIEW"

    private val RETRYABLE_CONFLICT_CODES = setOf(
        ApiErrorCodes.OFFLINE_DEPENDENCY_MISSING,
        ApiErrorCodes.ACTIVE_CASH_SESSION_EXISTS,
    )

    private val PAUSE_CODES = setOf(
        ApiErrorCodes.TENANT_SUSPENDED,
        ApiErrorCodes.MEMBERSHIP_DISABLED,
        ApiErrorCodes.PASSWORD_CHANGE_REQUIRED,
        ApiErrorCodes.APP_UPDATE_REQUIRED,
    )

    fun classify(result: SyncHttpResult): SyncItemOutcome = when (result) {
        is SyncHttpResult.Network -> SyncItemOutcome.Transient("NETWORK_UNAVAILABLE", result.message, null)
        is SyncHttpResult.Ok -> classifyOk(result)
        is SyncHttpResult.Error -> classifyError(result)
    }

    private fun classifyOk(ok: SyncHttpResult.Ok): SyncItemOutcome {
        val status = ok.syncStatus?.trim()?.uppercase()
        return when {
            status == IN_REVIEW || ok.httpStatus == 202 -> SyncItemOutcome.InReview(ok.reviewId, ok.reasonCode)
            status == CREATED || status == DUPLICATE || (status == null && ok.httpStatus in 200..201) ->
                SyncItemOutcome.Synced(
                    serverId = ok.serverId,
                    documentNumber = ok.documentNumber,
                    flags = ok.flags,
                    duplicate = status == DUPLICATE || (status == null && ok.httpStatus == 200),
                )
            // Status tak dikenal: aman dikirim ulang (dedupe server), jadi jangan dianggap gagal.
            else -> SyncItemOutcome.Transient("INVALID_RESPONSE", "Respons sinkronisasi tidak dikenali.", null)
        }
    }

    private fun classifyError(error: SyncHttpResult.Error): SyncItemOutcome {
        val code = error.code.trim().uppercase()
        val retryable = (error.details?.get("retryable") as? JsonPrimitive)?.booleanOrNull == true
        return when {
            error.httpStatus == 426 || code in PAUSE_CODES -> SyncItemOutcome.Paused(code.ifBlank { ApiErrorCodes.APP_UPDATE_REQUIRED }, error.message)
            error.httpStatus == 401 -> SyncItemOutcome.AuthRequired(error.message)
            error.httpStatus == 409 && (code in RETRYABLE_CONFLICT_CODES || retryable) ->
                SyncItemOutcome.RetryItem(code, error.message)
            error.httpStatus == 429 || error.httpStatus == 408 || error.httpStatus >= 500 ->
                SyncItemOutcome.Transient(code.ifBlank { "HTTP_${error.httpStatus}" }, error.message, error.retryAfterSeconds)
            else -> SyncItemOutcome.Failed(code.ifBlank { "HTTP_${error.httpStatus}" }, error.message, error.httpStatus)
        }
    }

    /** Backoff item retryable: 30 dtk × 2^n, maksimal 15 menit. */
    fun retryDelayMillis(retryCount: Int): Long {
        val exp = retryCount.coerceIn(0, 5)
        return (30_000L shl exp).coerceAtMost(15 * 60_000L)
    }
}
