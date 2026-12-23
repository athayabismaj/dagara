package id.dagara.app.data.remote

import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

@Serializable
data class TenantOption(
    val id: String? = null,
    val code: String,
    val name: String,
    val status: String? = null,
)

data class ParsedApiError(
    val httpStatus: Int,
    val code: String,
    val message: String,
    val requestId: String? = null,
    val details: JsonObject? = null,
    val retryable: Boolean? = null,
    val retryAfterSeconds: Long? = null,
    val attemptsLeft: Int? = null,
    val lockedUntil: String? = null,
    val forceLogout: Boolean = false,
    val tenants: List<TenantOption> = emptyList(),
    val planLimitResource: String? = null,
    val planLimitCurrent: Long? = null,
    val planLimitMax: Long? = null,
)

/**
 * Single centralized parser for `/api/v1` error envelopes:
 * `{"error":{"code":"...","message":"...","details":{...}},"requestId":"..."}`.
 *
 * Decisions MUST rely exclusively on [ParsedApiError.code] and structured [ParsedApiError.details],
 * never by matching substrings inside [ParsedApiError.message].
 */
object ApiErrorParser {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    fun parse(
        httpStatus: Int,
        rawBody: String?,
        retryAfterHeader: String? = null,
        clockMillis: () -> Long = { System.currentTimeMillis() },
    ): ParsedApiError {
        val headerRetryAfter = parseRetryAfterSeconds(retryAfterHeader, clockMillis)
        val trimmed = rawBody?.trim().orEmpty()
        if (trimmed.isEmpty()) {
            return ParsedApiError(
                httpStatus = httpStatus,
                code = defaultCodeForStatus(httpStatus),
                message = "",
                retryAfterSeconds = headerRetryAfter,
            )
        }

        val envelope = runCatching { json.decodeFromString<ApiErrorEnvelope>(trimmed) }.getOrNull()
        val errorBody = envelope?.error
        if (errorBody != null && (errorBody.code.isNotBlank() || errorBody.message.isNotBlank())) {
            val code = errorBody.code.trim().uppercase(Locale.ROOT)
                .ifBlank { defaultCodeForStatus(httpStatus) }
            val details = errorBody.details
            return buildParsedError(
                httpStatus = httpStatus,
                code = code,
                message = errorBody.message.trim(),
                requestId = envelope.requestId?.trim()?.takeIf(String::isNotBlank),
                details = details,
                headerRetryAfter = headerRetryAfter,
            )
        }

        val root = runCatching { json.parseToJsonElement(trimmed).jsonObject }.getOrNull()
        if (root != null) {
            val nestedError = runCatching { root["error"]?.jsonObject }.getOrNull()
            val code = (nestedError?.get("code")?.jsonPrimitive?.contentOrNull
                ?: root["code"]?.jsonPrimitive?.contentOrNull)
                ?.trim()?.uppercase(Locale.ROOT)
                ?.takeIf(String::isNotBlank)
                ?: defaultCodeForStatus(httpStatus)
            val message = (nestedError?.get("message")?.jsonPrimitive?.contentOrNull
                ?: root["message"]?.jsonPrimitive?.contentOrNull)
                ?.trim()
                .orEmpty()
            val details = runCatching { nestedError?.get("details")?.jsonObject }.getOrNull()
                ?: runCatching { root["details"]?.jsonObject }.getOrNull()
            val requestId = root["requestId"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf(String::isNotBlank)
            return buildParsedError(
                httpStatus = httpStatus,
                code = code,
                message = message,
                requestId = requestId,
                details = details,
                headerRetryAfter = headerRetryAfter,
            )
        }

        return ParsedApiError(
            httpStatus = httpStatus,
            code = defaultCodeForStatus(httpStatus),
            message = "",
            retryAfterSeconds = headerRetryAfter,
        )
    }

    private fun buildParsedError(
        httpStatus: Int,
        code: String,
        message: String,
        requestId: String?,
        details: JsonObject?,
        headerRetryAfter: Long?,
    ): ParsedApiError {
        val detailsRetryAfter = details?.get("retryAfterSeconds")?.jsonPrimitive?.longOrNull
            ?.takeIf { it > 0L }
        val retryAfterSeconds = detailsRetryAfter ?: headerRetryAfter
        val retryable = details?.get("retryable")?.jsonPrimitive?.booleanOrNull
        val attemptsLeft = details?.get("attemptsLeft")?.jsonPrimitive?.intOrNull
        val lockedUntil = details?.get("lockedUntil")?.jsonPrimitive?.contentOrNull?.trim()?.takeIf(String::isNotBlank)
        val forceLogout = details?.get("forceLogout")?.jsonPrimitive?.booleanOrNull == true ||
            code == ApiErrorCodes.PIN_MAX_ATTEMPTS_EXCEEDED
        val tenants = parseTenants(details?.get("tenants") as? JsonArray)
        val planLimitResource = details?.get("resource")?.jsonPrimitive?.contentOrNull?.trim()?.takeIf(String::isNotBlank)
            ?: details?.get("limitType")?.jsonPrimitive?.contentOrNull?.trim()?.takeIf(String::isNotBlank)
        val planLimitCurrent = details?.get("current")?.jsonPrimitive?.longOrNull
            ?: details?.get("used")?.jsonPrimitive?.longOrNull
        val planLimitMax = details?.get("limit")?.jsonPrimitive?.longOrNull
            ?: details?.get("max")?.jsonPrimitive?.longOrNull

        return ParsedApiError(
            httpStatus = httpStatus,
            code = code,
            message = message,
            requestId = requestId,
            details = details,
            retryable = retryable,
            retryAfterSeconds = retryAfterSeconds,
            attemptsLeft = attemptsLeft,
            lockedUntil = lockedUntil,
            forceLogout = forceLogout,
            tenants = tenants,
            planLimitResource = planLimitResource,
            planLimitCurrent = planLimitCurrent,
            planLimitMax = planLimitMax,
        )
    }

    private fun parseTenants(array: JsonArray?): List<TenantOption> {
        if (array == null) return emptyList()
        return array.mapNotNull { element ->
            val obj = runCatching { element.jsonObject }.getOrNull() ?: return@mapNotNull null
            val code = obj["code"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val name = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (code.isBlank() && name.isBlank()) return@mapNotNull null
            TenantOption(
                id = obj["id"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf(String::isNotBlank),
                code = code,
                name = name.ifBlank { code },
                status = obj["status"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf(String::isNotBlank),
            )
        }
    }

    internal fun defaultCodeForStatus(httpStatus: Int): String = when (httpStatus) {
        426 -> ApiErrorCodes.APP_UPDATE_REQUIRED
        429 -> ApiErrorCodes.RATE_LIMITED
        else -> "HTTP_$httpStatus"
    }

    internal fun parseRetryAfterSeconds(
        headerValue: String?,
        clockMillis: () -> Long = { System.currentTimeMillis() },
    ): Long? {
        val trimmed = headerValue?.trim()?.takeIf(String::isNotBlank) ?: return null
        trimmed.toLongOrNull()?.let { numericSeconds ->
            return if (numericSeconds >= 0L) numericSeconds.coerceAtLeast(1L) else null
        }
        val parsedDate = runCatching {
            ZonedDateTime.parse(trimmed, DateTimeFormatter.RFC_1123_DATE_TIME)
        }.getOrNull() ?: return null
        val diffMillis = parsedDate.toInstant().toEpochMilli() - clockMillis()
        return ((diffMillis + 999L) / 1000L).coerceAtLeast(1L)
    }
}

data class StockVersionConflictDetails(
    val productId: String,
    val expectedVersion: Long,
    val currentVersion: Long,
)

data class CsvImportRowErrorDetail(
    val row: Int,
    val identifier: String,
    val message: String,
)

data class PaymentExceedsBalanceDetails(
    val remainingAmount: Long,
    val requestedAmount: Long,
)

data class AmountPaidExceedsTotalDetails(
    val total: Long,
    val amountPaid: Long,
)

data class ValidationErrorDetail(
    val field: String,
    val reason: String? = null,
    val index: Int? = null,
)

fun JsonObject.toValidationErrorDetail(): ValidationErrorDetail? {
    val field = this["field"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf(String::isNotBlank)
        ?: return null
    val reason = this["reason"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf(String::isNotBlank)
    val index = this["index"]?.jsonPrimitive?.intOrNull?.takeIf { it >= 0 }
    return ValidationErrorDetail(field = field, reason = reason, index = index)
}

fun ParsedApiError.validationDetail(): ValidationErrorDetail? = details?.toValidationErrorDetail()

fun formatValidationReasonIndonesian(
    fieldLabel: String,
    reason: String?,
    index: Int? = null,
): String {
    val target = if (index != null && index >= 0) "$fieldLabel butir ${index + 1}" else fieldLabel
    val desc = when (reason?.trim()?.lowercase(Locale.ROOT)) {
        "required", "blank", "empty", "missing" -> "tidak boleh kosong."
        "too_long", "max_length", "exceeds_max_length", "length" -> "terlalu panjang."
        "too_short", "min_length" -> "terlalu pendek."
        "too_many", "max_items", "exceeds_max_items" -> "melebihi jumlah maksimal butir."
        "duplicate", "duplicated", "not_unique" -> "tidak boleh ganda."
        "control_char", "control_character", "control_chars", "newline", "forbidden_char", "invalid_char", "invalid_characters" ->
            "tidak boleh berisi baris baru atau karakter kontrol."
        "out_of_range", "range", "min", "max" -> "di luar batas yang diizinkan."
        "invalid_format", "format" -> "format tidak valid."
        "invalid" -> "tidak valid."
        else -> "tidak valid."
    }
    return "$target $desc"
}

fun ParsedApiError.stockVersionConflict(): StockVersionConflictDetails? {
    val obj = details ?: return null
    val productId = obj["productId"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
    val expected = obj["expectedVersion"]?.jsonPrimitive?.longOrNull ?: return null
    val current = obj["currentVersion"]?.jsonPrimitive?.longOrNull ?: return null
    return StockVersionConflictDetails(
        productId = productId,
        expectedVersion = expected,
        currentVersion = current,
    )
}

fun ParsedApiError.csvImportRowErrors(): List<CsvImportRowErrorDetail> {
    val errors = details?.get("errors") as? JsonArray ?: return emptyList()
    return errors.mapNotNull { element ->
        val obj = runCatching { element.jsonObject }.getOrNull() ?: return@mapNotNull null
        val row = obj["row"]?.jsonPrimitive?.intOrNull ?: 0
        val identifier = obj["sku"]?.jsonPrimitive?.contentOrNull
            ?: obj["identifier"]?.jsonPrimitive?.contentOrNull
            ?: ""
        val message = obj["message"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (message.isBlank()) return@mapNotNull null
        CsvImportRowErrorDetail(row = row, identifier = identifier, message = message)
    }
}

fun ParsedApiError.paymentExceedsBalance(): PaymentExceedsBalanceDetails? {
    val obj = details ?: return null
    val remaining = obj["remainingAmount"]?.jsonPrimitive?.longOrNull ?: return null
    val requested = obj["requestedAmount"]?.jsonPrimitive?.longOrNull ?: return null
    return PaymentExceedsBalanceDetails(remainingAmount = remaining, requestedAmount = requested)
}

fun ParsedApiError.amountPaidExceedsTotal(): AmountPaidExceedsTotalDetails? {
    val obj = details ?: return null
    val total = obj["total"]?.jsonPrimitive?.longOrNull ?: return null
    val paid = obj["amountPaid"]?.jsonPrimitive?.longOrNull ?: return null
    return AmountPaidExceedsTotalDetails(total = total, amountPaid = paid)
}
