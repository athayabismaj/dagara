package id.dagara.app.data.sync

import id.dagara.app.data.remote.parseRetryAfterSeconds
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import retrofit2.Response

internal data class ParsedSyncError(
    val code: String?,
    val message: String,
    val retryAfterSeconds: Long? = null,
)

internal object SyncErrorResponseParser {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun parseHttpError(
        response: Response<*>,
        defaultMessage: String,
        clockMillis: () -> Long = { System.currentTimeMillis() },
    ): ParsedSyncError {
        val rawBody = runCatching { response.errorBody()?.string().orEmpty() }.getOrDefault("")
        val jsonObj = rawBody.takeIf(String::isNotBlank)?.let { raw ->
            runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull()
        }
        val nestedErrorObj = jsonObj?.get("error") as? JsonObject
        val code = (jsonObj?.get("code") as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank)
            ?: (nestedErrorObj?.get("code") as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank)
        val parsedMessage = (jsonObj?.get("message") as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank)
            ?: (nestedErrorObj?.get("message") as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank)
            ?: (jsonObj?.get("error") as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank)
        val retryAfterSeconds = parseRetryAfterSeconds(response.headers()["Retry-After"], clockMillis)
        val message = when {
            parsedMessage != null -> parsedMessage
            response.code() == 401 -> "Masuk lagi supaya data bisa dikirim."
            response.code() == 403 -> "Akun ini tidak boleh mengirim data ini."
            response.code() == 429 -> "Server sedang sibuk. Akan dicoba lagi otomatis."
            jsonObj == null && rawBody.isNotBlank() && !rawBody.trimStart().startsWith("{") -> rawBody.trim()
            else -> defaultMessage
        }
        return ParsedSyncError(code = code, message = message, retryAfterSeconds = retryAfterSeconds)
    }
}
