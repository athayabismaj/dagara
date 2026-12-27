package id.dagara.app.data.repository

import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.remote.ServerUnavailabilityClassifier

private const val HTTP_TIMEOUT = 408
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
