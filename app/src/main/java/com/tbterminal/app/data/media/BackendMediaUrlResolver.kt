package com.tbterminal.app.data.media

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal object BackendMediaUrlResolver {
    @Volatile
    var activeBaseUrlProvider: () -> String? = { null }

    fun resolveUrl(rawUrl: String?, activeBaseUrl: String? = activeBaseUrlProvider()): String? {
        val trimmed = rawUrl?.trim()?.takeIf(String::isNotEmpty) ?: return null
        if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            return trimmed
        }
        if (trimmed.startsWith("/") && !activeBaseUrl.isNullOrBlank()) {
            val base = activeBaseUrl.toHttpUrlOrNull() ?: return trimmed
            return base.newBuilder()
                .encodedPath("/")
                .build()
                .resolve(trimmed)
                ?.toString()
                ?: trimmed
        }
        return trimmed
    }

    fun isSameOrigin(requestUrl: HttpUrl, activeBaseUrl: String?): Boolean {
        val base = activeBaseUrl?.trim()?.takeIf(String::isNotEmpty)?.toHttpUrlOrNull() ?: return false
        return requestUrl.scheme.equals(base.scheme, ignoreCase = true) &&
            requestUrl.host.equals(base.host, ignoreCase = true) &&
            requestUrl.port == base.port
    }
}
