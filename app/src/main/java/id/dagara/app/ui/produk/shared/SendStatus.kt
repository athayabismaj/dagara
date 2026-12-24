package id.dagara.app.ui.produk.shared

import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.remote.ServerUnavailabilityClassifier
import id.dagara.app.data.repository.RepositoryResult

/** Nasib satu permintaan simpan. */
internal enum class SendStatus {
    /** Tidak pernah sampai ke server. */
    NOT_SENT,

    /** Tidak diketahui apakah server sudah menyimpan. */
    UNKNOWN,

    /** Server menjawab: tersimpan atau ditolak dengan `error.code`. */
    ANSWERED,
}

private val NOT_SENT_CODES = setOf(
    ApiErrorCodes.NETWORK_UNAVAILABLE,
    ApiErrorCodes.CONNECT_TIMEOUT,
    ApiErrorCodes.CONNECTION_FAILED,
)
private val UNKNOWN_CODES = setOf(
    ApiErrorCodes.NETWORK_TIMEOUT,
    ApiErrorCodes.CONNECTION_INTERRUPTED,
    ApiErrorCodes.INVALID_RESPONSE,
    ApiErrorCodes.EMPTY_BODY,
    // Permintaan dengan kunci yang sama masih dikerjakan server.
    ApiErrorCodes.CONFLICT,
)

/** Ditolak sebelum server memeriksa kunci; tidak menjawab nasib permintaan sebelumnya. */
private val STATUS_BEFORE_KEY_CHECK = setOf(401, 403, 426, 429)

/**
 * [isRecheck] = kunci yang sama pernah dikirim dan jawabannya hilang. Saat itu hanya jawaban yang membuktikan nasib
 * permintaan pertama yang boleh membuka kunci isian.
 */
internal fun RepositoryResult<*>.sendStatus(isRecheck: Boolean): SendStatus = when (this) {
    is RepositoryResult.Success -> SendStatus.ANSWERED
    is RepositoryResult.Exception -> {
        val neverSent = ServerUnavailabilityClassifier.isDefinitelyUnprocessedServerUnavailable(this)
        if (neverSent && !isRecheck) SendStatus.NOT_SENT else SendStatus.UNKNOWN
    }
    is RepositoryResult.Error -> when {
        code in NOT_SENT_CODES -> if (isRecheck) SendStatus.UNKNOWN else SendStatus.NOT_SENT
        code in UNKNOWN_CODES || httpStatus == 408 || (httpStatus != null && httpStatus >= 500) -> SendStatus.UNKNOWN
        isRecheck && httpStatus in STATUS_BEFORE_KEY_CHECK -> SendStatus.UNKNOWN
        else -> SendStatus.ANSWERED
    }
}

internal val RepositoryResult<*>.isServerError: Boolean get() = (this as? RepositoryResult.Error)?.httpStatus == 500

/** Penolakan yang tidak menunjuk kolom tertentu. */
internal fun rejectionMessage(error: RepositoryResult.Error, forbidden: String, fallback: String): String = when {
    error.httpStatus == 429 -> error.retryAfterSeconds
        ?.let { "Terlalu banyak percobaan. Tunggu $it detik, lalu coba lagi." }
        ?: "Terlalu banyak percobaan. Tunggu sebentar, lalu coba lagi."
    error.code == ApiErrorCodes.PRODUCT_NOT_FOUND || error.code == ApiErrorCodes.NOT_FOUND ->
        "Produk ini sudah tidak ada. Kembali ke Daftar produk dan muat ulang."
    error.code == ApiErrorCodes.FORBIDDEN -> forbidden
    else -> error.message.ifBlank { fallback }
}
