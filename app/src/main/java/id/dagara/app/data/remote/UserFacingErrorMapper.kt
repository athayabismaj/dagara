package id.dagara.app.data.remote

import android.util.Log
import id.dagara.app.data.remote.ApiErrorCodes as Code
import java.util.Locale

/**
 * Satu-satunya sumber pesan galat transport dan API yang dilihat pengguna.
 *
 * Teks dipilih hanya dari `error.code`, status HTTP, dan `details`. Pesan dari server tidak pernah
 * ditampilkan. Kode yang belum dikenal memakai [UNKNOWN] dan kode aslinya masuk log.
 */
internal object UserFacingErrorMapper {
    const val UNKNOWN = "Belum berhasil. Coba lagi."

    private const val SLOW = "Internetnya lambat. Coba lagi."
    const val NO_INTERNET = "Tidak ada internet. Nyalakan internet, lalu coba lagi."
    private const val DROPPED = "Internetnya putus. Periksa internet, lalu coba lagi."
    const val TROUBLE = "Dagara sedang gangguan. Coba lagi sebentar lagi."
    private const val CHECK_INPUT = "Belum berhasil. Periksa isianmu, lalu coba lagi."

    /** Status jaringan HP, dipasang saat aplikasi mulai. Tanpa itu, kode galatnya yang menentukan. */
    @Volatile
    var phoneHasInternet: (() -> Boolean)? = null

    fun hasInternet(assumed: Boolean = true): Boolean = runCatching { phoneHasInternet?.invoke() }.getOrNull() ?: assumed

    /** Untuk permintaan yang tidak dijawab: HP-nya tanpa internet, atau Dagara yang sedang gangguan. */
    fun unreachableMessage(assumedInternet: Boolean = true): String = if (hasInternet(assumedInternet)) TROUBLE else NO_INTERNET

    fun message(
        httpStatus: Int? = null,
        code: String? = null,
        retryAfterSeconds: Long? = null,
        parsedError: ParsedApiError? = null,
    ): String {
        val key = code?.trim()?.uppercase(Locale.ROOT).orEmpty()
        val status = httpStatus ?: key.removePrefix("HTTP_").toIntOrNull()
        val wait = (retryAfterSeconds ?: parsedError?.retryAfterSeconds)
            ?.takeIf { it > 0L }?.let(::formatRetryWaitDuration)

        return transportMessage(key)
            ?: detailedMessage(key, wait, parsedError)
            ?: FIXED[key]
            ?: statusMessage(key, status, wait)
            ?: unknown(key, status)
    }

    private fun transportMessage(code: String): String? = when (code) {
        Code.NETWORK_TIMEOUT -> SLOW
        Code.NETWORK_UNAVAILABLE -> unreachableMessage(assumedInternet = false)
        Code.CONNECTION_FAILED, Code.CONNECT_TIMEOUT -> unreachableMessage()
        Code.CONNECTION_INTERRUPTED -> DROPPED
        Code.INVALID_RESPONSE, Code.EMPTY_BODY -> TROUBLE
        else -> null
    }

    /** Kode yang teksnya memakai angka atau nama dari `details`. */
    private fun detailedMessage(code: String, wait: String?, parsed: ParsedApiError?): String? = when (code) {
        Code.INVALID_PIN -> parsed?.attemptsLeft?.let { "PIN salah. Sisa $it kali coba." } ?: "PIN salah. Coba lagi."
        Code.PIN_LOCKED -> "PIN dikunci sementara. ${waitSentence(wait)}"
        Code.MANAGER_APPROVER_LOCKED -> "PIN pemilik salah terlalu sering. ${waitSentence(wait)}"
        "TOO_MANY_ATTEMPTS" -> "Terlalu sering salah. ${waitSentence(wait)}"
        Code.RATE_LIMITED, "TOO_MANY_REQUESTS" -> "Terlalu sering mencoba. ${waitSentence(wait)}"
        Code.PLAN_LIMIT_REACHED -> planLimitMessage(parsed)
        Code.VALIDATION_ERROR -> validationMessage(parsed)
        else -> null
    }

    private fun statusMessage(code: String, status: Int?, wait: String?): String? {
        // Kode umum dan kode buatan klien "HTTP_xxx" dipilih menurut statusnya.
        val generic = code.isEmpty() || code.startsWith("HTTP_") || code in GENERIC_CODES
        if (!generic) return null
        return when {
            status == 401 || code == Code.UNAUTHORIZED -> "Masuk lagi untuk melanjutkan."
            status == 403 || code == Code.FORBIDDEN -> "Akunmu tidak punya izin untuk ini. Minta ke pemilik."
            status == 404 || code == Code.NOT_FOUND -> "Datanya sudah tidak ada. Muat ulang."
            status == 409 || code == Code.CONFLICT -> "Datanya baru saja berubah. Muat ulang, lalu coba lagi."
            status == 410 -> "Sudah kedaluwarsa. Buat lagi yang baru."
            status == 413 -> "Berkasnya terlalu besar. Pilih yang lebih kecil."
            status == 423 -> "PIN dikunci sementara. ${waitSentence(wait)}"
            status == 426 -> FIXED[Code.APP_UPDATE_REQUIRED]
            status == 429 -> "Terlalu sering mencoba. ${waitSentence(wait)}"
            status != null && status >= 500 -> TROUBLE
            code == Code.SERVICE_UNAVAILABLE || code == Code.INTERNAL_SERVER_ERROR -> TROUBLE
            status == 400 || status == 422 -> CHECK_INPUT
            code == Code.INVALID_REQUEST || code == Code.UNPROCESSABLE_ENTITY -> CHECK_INPUT
            else -> UNKNOWN
        }
    }

    private fun unknown(code: String, status: Int?): String {
        // runCatching: test unit biasa tidak punya android.util.Log.
        runCatching { Log.w("Dagara", "Kode galat belum dikenal: $code (HTTP $status)") }
        return UNKNOWN
    }

    private fun waitSentence(wait: String?): String =
        if (wait != null) "Coba lagi dalam $wait." else "Tunggu sebentar, lalu coba lagi."

    private fun validationMessage(parsed: ParsedApiError?): String {
        val detail = parsed?.validationDetail() ?: return CHECK_INPUT
        val label = FIELD_LABELS[detail.field.lowercase(Locale.ROOT)] ?: return CHECK_INPUT
        return formatValidationReasonIndonesian(label, detail.reason, detail.index)
    }

    private fun planLimitMessage(parsed: ParsedApiError?): String {
        val name = parsed?.planLimitResource?.lowercase(Locale.ROOT)?.let(PLAN_RESOURCES::get)
        val max = parsed?.planLimitMax
        if (name == null || max == null) return "Paket langgananmu sudah penuh. Naikkan paket untuk menambah."
        val used = parsed.planLimitCurrent?.let { " (sudah $it)" }.orEmpty()
        return "Paket langgananmu hanya untuk $max $name$used. Naikkan paket untuk menambah."
    }

    fun isNetworkErrorCode(code: String?): Boolean {
        val normalized = code?.trim()?.uppercase(Locale.ROOT) ?: return false
        return normalized in NETWORK_ERROR_CODES
    }

    /** Hanya mengenali kalimat buatan objek ini. Dihapus setelah semua layar memakai kode galat. */
    @Deprecated("Pakai isNetworkErrorCode(code)")
    fun isNetworkOrServerMessage(message: String?): Boolean = message?.trim() in NETWORK_MESSAGES

    internal fun formatRetryWaitDuration(seconds: Long): String {
        val safe = seconds.coerceAtLeast(1L)
        if (safe < 60L) return "$safe detik"
        val minutes = safe / 60L
        val remaining = safe % 60L
        return if (remaining == 0L) "$minutes menit" else "$minutes menit $remaining detik"
    }

    private val NETWORK_MESSAGES = setOf(SLOW, NO_INTERNET, DROPPED, TROUBLE)

    private val NETWORK_ERROR_CODES = setOf(
        Code.NETWORK_TIMEOUT,
        Code.NETWORK_UNAVAILABLE,
        Code.CONNECTION_FAILED,
        Code.CONNECT_TIMEOUT,
        Code.CONNECTION_INTERRUPTED,
        "HTTP_502",
        "HTTP_503",
        "HTTP_504",
        Code.SERVICE_UNAVAILABLE,
    )

    private val GENERIC_CODES = setOf(
        Code.INVALID_REQUEST,
        Code.UNAUTHORIZED,
        Code.FORBIDDEN,
        Code.NOT_FOUND,
        Code.METHOD_NOT_ALLOWED,
        Code.CONFLICT,
        Code.UNPROCESSABLE_ENTITY,
        Code.SERVICE_UNAVAILABLE,
        Code.INTERNAL_SERVER_ERROR,
    )

    private val PLAN_RESOURCES = mapOf(
        "outlets" to "toko",
        "users" to "pengguna",
        "terminals" to "perangkat kasir",
        "products" to "produk",
    )

    private val FIELD_LABELS = mapOf(
        "name" to "Nama",
        "phone" to "Nomor HP",
        "email" to "Email",
        "username" to "Nama pengguna",
        "password" to "Kata sandi",
        "newpassword" to "Kata sandi baru",
        "pin" to "PIN",
        "amount" to "Jumlah uang",
        "price" to "Harga",
        "retailprice" to "Harga",
        "quantity" to "Jumlah barang",
        "qty" to "Jumlah barang",
        "note" to "Catatan",
        "notes" to "Catatan",
        "reason" to "Alasan",
        "address" to "Alamat",
    )

    private val FIXED: Map<String, String> = FIXED_ERROR_MESSAGES
}
