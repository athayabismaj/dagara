package id.dagara.app.data.repository

import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.remote.ServerUnavailabilityClassifier

private const val HTTP_TIMEOUT = 408
private const val HTTP_CONFLICT = 409
private val CLIENT_ERRORS = 400..499
private val STATUSES_AFTER_KEY_LOOKUP = setOf(400, 404, 409, 422)

/** Penolakan server yang memutuskan nasib kiriman ini sendiri. `CONFLICT` tidak: kiriman dengan kunci yang sama masih diproses. */
internal val RepositoryResult.Error.isClearRefusal: Boolean
    get() = httpStatus in CLIENT_ERRORS && httpStatus != HTTP_TIMEOUT && !hasCode(ApiErrorCodes.CONFLICT)

/**
 * Penolakan yang juga memutuskan nasib kiriman SEBELUMNYA dengan isi dan kunci yang sama. Syaratnya lebih ketat: yang ditolak
 * sebelum server mencari kuncinya (belum masuk, terlalu sering, aplikasi harus diperbarui) tidak mengatakan apa pun tentang
 * kiriman yang jawabannya hilang. [comesAfterKeyLookup] untuk kode 403 yang diketahui baru muncul sesudah kunci dicari.
 */
internal fun RepositoryResult.Error.settlesEarlierRequest(comesAfterKeyLookup: (code: String) -> Boolean = { false }): Boolean =
    isClearRefusal && !code.startsWith("HTTP_") && (
        comesAfterKeyLookup(code.trim().uppercase()) ||
            (httpStatus in STATUSES_AFTER_KEY_LOOKUP && !ServerUnavailabilityClassifier.isAuthError(this))
        )

internal fun RepositoryResult.Error.hasCode(expected: String): Boolean = code.trim().equals(expected, ignoreCase = true)

/** Lama server mengingat jawaban satu kunci (`DefaultIdempotencyTTL` di dagara-be). */
private const val SERVER_KEY_MEMORY_MILLIS = 30L * 24L * 60L * 60L * 1000L
private const val HTTP_SERVER_ERROR = 500

/**
 * Kiriman ulang yang lebih tua dari ingatan server. Penolakan dan galat server tidak lagi membuktikan apa pun: yang dulu sudah
 * tersimpan pun ditolak, karena kuncinya kembar di database. Jawaban seperti itu diperlakukan sebagai [ApiErrorCodes.IDEMPOTENCY_KEY_REUSED],
 * jadi catatannya selesai dan pengguna diminta melihat riwayat sebelum mencatat lagi.
 */
internal fun <T> RepositoryResult<T>.judgedByKeyAge(sentAt: Long, now: Long): RepositoryResult<T> =
    if (isKeyForgotten(sentAt, now) && this is RepositoryResult.Error && (httpStatus == HTTP_SERVER_ERROR || settlesEarlierRequest())) {
        copy(code = ApiErrorCodes.IDEMPOTENCY_KEY_REUSED, httpStatus = HTTP_CONFLICT)
    } else {
        this
    }

internal fun isKeyForgotten(sentAt: Long, now: Long): Boolean = now - sentAt > SERVER_KEY_MEMORY_MILLIS
