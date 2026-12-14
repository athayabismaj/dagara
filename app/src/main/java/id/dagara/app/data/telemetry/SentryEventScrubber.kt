package id.dagara.app.data.telemetry

import io.sentry.Breadcrumb
import io.sentry.SentryEvent
import io.sentry.protocol.Message
import io.sentry.protocol.Request

/**
 * Strips all PII, credentials, HTTP bodies/query strings, customer contact details,
 * and transaction data from Sentry events and breadcrumbs before transmission.
 */
object SentryEventScrubber {
    const val REDACTED = "[REDACTED]"

    private val ALLOWED_TAG_KEYS = setOf(
        "app_version",
        "app_version_code",
        "terminal_code",
        "environment",
    )

    private val SENSITIVE_KEY_TOKENS = listOf(
        "token",
        "access_token",
        "accesstoken",
        "refresh_token",
        "refreshtoken",
        "authorization",
        "bearer",
        "cookie",
        "set-cookie",
        "x-api-key",
        "api_key",
        "apikey",
        "password",
        "passwd",
        "pwd",
        "secret",
        "pin",
        "manager_pin",
        "managerpin",
        "old_pin",
        "new_pin",
        "customer",
        "pelanggan",
        "customer_name",
        "customername",
        "nama_pelanggan",
        "customer_phone",
        "customerphone",
        "customer_email",
        "customeremail",
        "phone",
        "telepon",
        "no_hp",
        "nohp",
        "whatsapp",
        "email",
        "address",
        "alamat",
        "transaction",
        "transaksi",
        "receipt",
        "struk",
        "items",
        "subtotal",
        "total",
        "paid_amount",
        "paidamount",
        "remaining_amount",
        "payment",
        "pembayaran",
        "discount",
        "diskon",
        "cart",
        "payload_json",
        "payloadjson",
        "cash_session",
        "cashsession",
        "amount",
        "price",
        "harga",
    )

    private val BEARER_REGEX = Regex("(?i)\\bBearer\\s+[A-Za-z0-9\\-._~+/]+=*")
    private val JWT_REGEX = Regex("\\beyJ[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]{8,}\\b")
    private val AUTH_HEADER_REGEX = Regex("(?i)(authorization\\s*[:=]\\s*)([^\\r\\n,;]+)")
    private val KV_SECRET_REGEX = Regex(
        "(?i)(\"?(?:access_?token|refresh_?token|token|password|passwd|secret|old_?pin|new_?pin|manager_?pin|pin|customer_?name|nama_?pelanggan|customer_?phone|phone|telepon|no_?hp|customer_?email|email)\"?\\s*[:=]\\s*)(\"[^\"]*\"|[^,\\s}\\]&]+)"
    )
    private val QUERY_URL_REGEX = Regex("(https?://[^\\s?#]+)\\?[^\\s#]*")
    private val EMAIL_REGEX = Regex("\\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}\\b")
    private val PHONE_REGEX = Regex("(?<!\\d)(?:\\+62|62|0)8[0-9\\-\\s]{7,14}(?!\\d)")

    fun scrubEvent(event: SentryEvent): SentryEvent {
        event.user = null
        event.request = event.request?.let(::scrubRequest)

        event.message = event.message?.let { msg ->
            Message().apply {
                formatted = msg.formatted?.let(::scrubString)
                message = msg.message?.let(::scrubString)
                params = msg.params?.map { scrubString(it) }
            }
        }

        event.exceptions?.forEach { ex ->
            ex.value = ex.value?.let(::scrubString)
        }

        val currentTags = event.tags
        if (currentTags != null) {
            val cleanedTags = mutableMapOf<String, String>()
            for ((k, v) in currentTags) {
                if (k in ALLOWED_TAG_KEYS) {
                    cleanedTags[k] = scrubString(v)
                } else if (!isSensitiveKey(k)) {
                    cleanedTags[k] = scrubString(v)
                }
            }
            event.tags = cleanedTags
        }

        val currentExtras = event.extras
        if (currentExtras != null) {
            event.extras = scrubMap(currentExtras)
        }

        for ((ctxKey, ctxValue) in event.contexts.entries.toList()) {
            if (isSensitiveKey(ctxKey)) {
                event.contexts.remove(ctxKey)
            } else if (ctxValue is Map<*, *>) {
                @Suppress("UNCHECKED_CAST")
                event.contexts[ctxKey] = scrubMap(ctxValue as Map<String, Any?>)
            }
        }

        event.breadcrumbs = event.breadcrumbs?.map(::scrubBreadcrumb)
        return event
    }

    fun scrubBreadcrumb(breadcrumb: Breadcrumb): Breadcrumb {
        breadcrumb.message = breadcrumb.message?.let(::scrubString)
        val dataSnapshot = breadcrumb.data.toMap()
        dataSnapshot.forEach { (key, value) ->
            when {
                isSensitiveKey(key) -> breadcrumb.setData(key, REDACTED)
                key.equals("url", ignoreCase = true) || key.equals("http.url", ignoreCase = true) -> {
                    breadcrumb.setData(key, stripQueryString(value.toString()))
                }
                else -> {
                    val scrubbed = scrubAny(value)
                    if (scrubbed != null) {
                        breadcrumb.setData(key, scrubbed)
                    } else {
                        breadcrumb.removeData(key)
                    }
                }
            }
        }
        return breadcrumb
    }

    private fun scrubRequest(request: Request): Request {
        return Request().apply {
            method = request.method
            url = request.url?.let(::stripQueryString)
            queryString = null
            data = null
            cookies = null
            val cleanedHeaders = request.headers
                ?.filterKeys { key -> !isSensitiveHeader(key) }
                ?.mapValues { (_, v) -> scrubString(v) }
            headers = cleanedHeaders?.toMutableMap()
        }
    }

    private fun scrubMap(input: Map<String, Any?>): MutableMap<String, Any?> {
        val output = mutableMapOf<String, Any?>()
        for ((key, value) in input) {
            if (isSensitiveKey(key)) {
                output[key] = REDACTED
            } else {
                output[key] = scrubAny(value)
            }
        }
        return output
    }

    private fun scrubAny(value: Any?): Any? {
        return when (value) {
            null -> null
            is String -> scrubString(value)
            is Map<*, *> -> {
                val out = mutableMapOf<String, Any?>()
                for ((k, v) in value) {
                    val keyStr = k?.toString().orEmpty()
                    if (isSensitiveKey(keyStr)) {
                        out[keyStr] = REDACTED
                    } else {
                        out[keyStr] = scrubAny(v)
                    }
                }
                out
            }
            is Iterable<*> -> value.map(::scrubAny)
            is Array<*> -> value.map(::scrubAny)
            else -> value
        }
    }

    internal fun scrubString(raw: String): String {
        if (raw.isEmpty()) return raw
        var result = raw
        result = QUERY_URL_REGEX.replace(result) { match -> "${match.groupValues[1]}?${REDACTED}" }
        result = BEARER_REGEX.replace(result, "Bearer $REDACTED")
        result = JWT_REGEX.replace(result, REDACTED)
        result = AUTH_HEADER_REGEX.replace(result) { match -> "${match.groupValues[1]}$REDACTED" }
        result = KV_SECRET_REGEX.replace(result) { match ->
            val prefix = match.groupValues[1]
            val valuePart = match.groupValues[2]
            if (valuePart.startsWith("\"") && valuePart.endsWith("\"")) {
                "$prefix\"$REDACTED\""
            } else {
                "$prefix$REDACTED"
            }
        }
        result = EMAIL_REGEX.replace(result, REDACTED)
        result = PHONE_REGEX.replace(result, REDACTED)
        return result
    }

    internal fun stripQueryString(rawUrl: String): String {
        val qIdx = rawUrl.indexOf('?')
        return if (qIdx >= 0) rawUrl.substring(0, qIdx) else rawUrl
    }

    private fun isSensitiveHeader(headerName: String): Boolean {
        val normalized = headerName.trim().lowercase()
        return normalized == "authorization" ||
            normalized == "proxy-authorization" ||
            normalized == "cookie" ||
            normalized == "set-cookie" ||
            normalized == "x-api-key" ||
            normalized.contains("token") ||
            normalized.contains("auth") ||
            normalized.contains("secret") ||
            normalized.contains("password") ||
            normalized.contains("pin")
    }

    private fun isSensitiveKey(key: String): Boolean {
        val normalized = key.trim().lowercase()
        if (normalized.isEmpty()) return false
        if (normalized in ALLOWED_TAG_KEYS) return false
        return SENSITIVE_KEY_TOKENS.any { token ->
            normalized == token ||
                normalized.contains("_$token") ||
                normalized.contains("${token}_") ||
                normalized.contains(token)
        }
    }
}
