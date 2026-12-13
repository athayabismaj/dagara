package com.tbterminal.app.data.remote

import com.tbterminal.app.BuildConfig
import com.tbterminal.app.data.remote.dto.RefreshRequestDto
import com.tbterminal.app.data.remote.v1.TokenRefreshApi
import com.tbterminal.app.data.session.SessionManager
import com.tbterminal.app.data.session.TokenStore
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.NoRouteToHostException
import java.net.PortUnreachableException
import java.net.UnknownHostException
import java.util.UUID
import okhttp3.Authenticator
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route

private val publicUnauthenticatedPaths = setOf(
    "/api/v1/auth/owner/login",
    "/api/v1/auth/cashier/login",
    "/api/v1/auth/refresh",
    "/api/v1/auth/password/forgot",
    "/api/v1/auth/password/reset",
    "/api/v1/app-config",
    "/api/v1/readiness",
)

private val credentialCheckPaths = setOf(
    "/api/v1/auth/unlock",
    "/api/v1/auth/me/pin",
    "/api/v1/auth/me/pin/reset",
    "/api/v1/auth/me/password",
)

private val nonRevokingUnlockCodes = setOf(
    ApiErrorCodes.INVALID_PIN,
    ApiErrorCodes.PIN_LOCKED,
)

private val nonRevokingCredentialCodes = setOf(
    ApiErrorCodes.INVALID_PIN,
    ApiErrorCodes.PIN_LOCKED,
    ApiErrorCodes.UNAUTHORIZED,
    ApiErrorCodes.VALIDATION_ERROR,
    "INVALID_PASSWORD",
    "INVALID_CREDENTIALS",
)

private fun peekParsedError(response: Response): ParsedApiError? {
    val rawBody = runCatching { response.peekBody(8192).string() }.getOrNull()
    return ApiErrorParser.parse(
        httpStatus = response.code,
        rawBody = rawBody,
        retryAfterHeader = response.headers["Retry-After"],
    )
}

internal fun isPublicAuthPath(encodedPath: String): Boolean {
    return publicUnauthenticatedPaths.any { encodedPath.endsWith(it) }
}

internal fun isCredentialMaxAttemptsRevocation(response: Response): Boolean {
    val path = response.request.url.encodedPath
    if (credentialCheckPaths.none { path.endsWith(it) }) {
        return false
    }
    if (response.code != HttpURLConnection.HTTP_UNAUTHORIZED && response.code != HttpURLConnection.HTTP_FORBIDDEN) {
        return false
    }
    val parsed = peekParsedError(response) ?: return false
    return parsed.code == ApiErrorCodes.PIN_MAX_ATTEMPTS_EXCEEDED || parsed.forceLogout
}

internal fun isNonSessionRevokingCredentialError(response: Response): Boolean {
    val path = response.request.url.encodedPath
    if (credentialCheckPaths.none { path.endsWith(it) }) {
        return false
    }
    if (isCredentialMaxAttemptsRevocation(response)) {
        return false
    }
    val parsed = peekParsedError(response) ?: return false
    val allowedCodes = if (path.endsWith("/api/v1/auth/unlock")) {
        nonRevokingUnlockCodes
    } else {
        nonRevokingCredentialCodes
    }
    return parsed.code in allowedCodes
}

/**
 * Injects Go API standard headers on every outgoing request:
 * - `Authorization: Bearer <token>` (skipped on public endpoints)
 * - `X-Device-Id`
 * - `X-Request-Id`
 * - `X-App-Name: dagara`
 * - `X-App-Version`
 */
class StandardHeadersInterceptor(
    private val tokenStore: TokenStore? = null,
    private val deviceIdProvider: () -> String = { "" },
    private val requestIdProvider: () -> String = { UUID.randomUUID().toString() },
    private val appName: String = APP_NAME_HEADER_VALUE,
    private val appVersionProvider: () -> String = { BuildConfig.VERSION_NAME },
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val builder = original.newBuilder()

        val deviceId = deviceIdProvider().trim()
        if (deviceId.isNotEmpty() && original.header(HEADER_DEVICE_ID).isNullOrBlank()) {
            builder.header(HEADER_DEVICE_ID, deviceId)
        }
        if (original.header(HEADER_REQUEST_ID).isNullOrBlank()) {
            val requestId = requestIdProvider().trim().ifEmpty { UUID.randomUUID().toString() }
            builder.header(HEADER_REQUEST_ID, requestId)
        }
        if (original.header(HEADER_APP_NAME).isNullOrBlank()) {
            builder.header(HEADER_APP_NAME, appName)
        }
        val appVersion = appVersionProvider().trim()
        if (appVersion.isNotEmpty() && original.header(HEADER_APP_VERSION).isNullOrBlank()) {
            builder.header(HEADER_APP_VERSION, appVersion)
        }

        if (tokenStore != null &&
            original.header("Authorization").isNullOrBlank() &&
            !isPublicAuthPath(original.url.encodedPath)
        ) {
            val accessToken = tokenStore.readAccessToken()
            if (!accessToken.isNullOrBlank()) {
                builder.header("Authorization", "Bearer $accessToken")
            }
        }

        return chain.proceed(builder.build())
    }

    companion object {
        const val HEADER_DEVICE_ID = "X-Device-Id"
        const val HEADER_REQUEST_ID = "X-Request-Id"
        const val HEADER_APP_NAME = "X-App-Name"
        const val HEADER_APP_VERSION = "X-App-Version"
        const val APP_NAME_HEADER_VALUE = "dagara"
    }
}

class AuthInterceptor(
    private val tokenStore: TokenStore
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (!request.header("Authorization").isNullOrBlank() || isPublicAuthPath(request.url.encodedPath)) {
            return chain.proceed(request)
        }
        val accessToken = tokenStore.readAccessToken()
        if (accessToken.isNullOrBlank()) {
            return chain.proceed(request)
        }
        return chain.proceed(
            request.newBuilder()
                .header("Authorization", "Bearer $accessToken")
                .build()
        )
    }
}

/**
 * Reacts strictly to Go `error.code` policy responses across authenticated & unauthenticated requests:
 * - HTTP 426 / `APP_UPDATE_REQUIRED` -> blocking update required dialog
 * - HTTP 403 `TENANT_SUSPENDED` / `MEMBERSHIP_DISABLED` -> account suspended screen
 * - HTTP 403 `PASSWORD_CHANGE_REQUIRED` -> forced password change screen
 */
class GlobalPolicyInterceptor(
    private val sessionManager: SessionManager
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        when (response.code) {
            HTTP_UPGRADE_REQUIRED -> {
                val parsed = peekParsedError(response)
                val message = UserFacingErrorMapper.message(
                    httpStatus = response.code,
                    code = parsed?.code ?: ApiErrorCodes.APP_UPDATE_REQUIRED,
                    backendMessage = parsed?.message,
                    parsedError = parsed,
                )
                sessionManager.handleAppUpdateRequired(message = message)
            }
            HttpURLConnection.HTTP_FORBIDDEN -> {
                val parsed = peekParsedError(response) ?: return response
                when (parsed.code) {
                    ApiErrorCodes.TENANT_SUSPENDED,
                    ApiErrorCodes.MEMBERSHIP_DISABLED -> {
                        val message = UserFacingErrorMapper.message(
                            httpStatus = response.code,
                            code = parsed.code,
                            backendMessage = parsed.message,
                            parsedError = parsed,
                        )
                        sessionManager.handleAccountSuspended(parsed.code, message)
                    }
                    ApiErrorCodes.PASSWORD_CHANGE_REQUIRED -> {
                        sessionManager.handlePasswordChangeRequired()
                    }
                }
            }
        }
        return response
    }

    private companion object {
        const val HTTP_UPGRADE_REQUIRED = 426
    }
}

class UnauthorizedInterceptor(
    private val sessionManager: SessionManager
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())

        if (!sessionManager.hasAccessToken()) {
            return response
        }

        if (response.code == HttpURLConnection.HTTP_UNAUTHORIZED && response.request.header("Authorization") != null) {
            when {
                isCredentialMaxAttemptsRevocation(response) ->
                    sessionManager.handleUnauthorized(
                        UserFacingErrorMapper.message(code = ApiErrorCodes.PIN_MAX_ATTEMPTS_EXCEEDED)
                    )
                !isNonSessionRevokingCredentialError(response) ->
                    sessionManager.handleUnauthorized()
            }
        } else if (response.code == HttpURLConnection.HTTP_FORBIDDEN &&
            response.request.header("Authorization") != null &&
            isCredentialMaxAttemptsRevocation(response)
        ) {
            sessionManager.handleUnauthorized(
                UserFacingErrorMapper.message(code = ApiErrorCodes.PIN_MAX_ATTEMPTS_EXCEEDED)
            )
        }

        return response
    }
}

class RefreshTokenAuthenticator(
    private val tokenStore: TokenStore,
    private val sessionManager: SessionManager,
    private val refreshApi: TokenRefreshApi,
    private val refreshLock: Any = SHARED_REFRESH_LOCK,
) : Authenticator {
    private val ambiguousConsumedTokens = LinkedHashSet<String>()

    override fun authenticate(route: Route?, response: Response): Request? {
        if (responseCount(response) >= MAX_AUTH_ATTEMPTS) return null
        if (isPublicAuthPath(response.request.url.encodedPath)) return null
        if (isNonSessionRevokingCredentialError(response)) return null
        if (isCredentialMaxAttemptsRevocation(response)) {
            sessionManager.handleUnauthorized(
                UserFacingErrorMapper.message(code = ApiErrorCodes.PIN_MAX_ATTEMPTS_EXCEEDED)
            )
            return null
        }

        val sentToken = response.request.header("Authorization")
            ?.removePrefix("Bearer ")
            ?.takeIf(String::isNotBlank)
            ?: return null

        return synchronized(refreshLock) {
            val latestToken = tokenStore.readAccessToken()
            if (!latestToken.isNullOrBlank() && latestToken != sentToken) {
                return@synchronized response.request.withBearerToken(latestToken)
            }

            val refreshToken = tokenStore.readRefreshToken()
            if (refreshToken.isNullOrBlank() || ambiguousConsumedTokens.contains(refreshToken)) {
                sessionManager.handleUnauthorized()
                return@synchronized null
            }

            val refreshResponse = try {
                refreshApi.refresh(RefreshRequestDto(refreshToken)).execute()
            } catch (io: IOException) {
                if (!io.isPreConnectFailure()) {
                    recordAmbiguousToken(refreshToken)
                    sessionManager.handleUnauthorized()
                }
                return@synchronized null
            } catch (_: Exception) {
                return@synchronized null
            }

            if (!refreshResponse.isSuccessful) {
                val rawError = runCatching { refreshResponse.errorBody()?.string() }.getOrNull()
                val parsed = ApiErrorParser.parse(refreshResponse.code(), rawError)
                when {
                    refreshResponse.code() == HTTP_UPGRADE_REQUIRED ||
                        parsed.code == ApiErrorCodes.APP_UPDATE_REQUIRED -> {
                        sessionManager.handleAppUpdateRequired(
                            UserFacingErrorMapper.message(
                                httpStatus = refreshResponse.code(),
                                code = parsed.code,
                                backendMessage = parsed.message,
                                parsedError = parsed,
                            )
                        )
                    }
                    refreshResponse.code() == HttpURLConnection.HTTP_FORBIDDEN &&
                        (parsed.code == ApiErrorCodes.TENANT_SUSPENDED ||
                            parsed.code == ApiErrorCodes.MEMBERSHIP_DISABLED) -> {
                        sessionManager.handleAccountSuspended(
                            code = parsed.code,
                            message = UserFacingErrorMapper.message(
                                httpStatus = refreshResponse.code(),
                                code = parsed.code,
                                backendMessage = parsed.message,
                                parsedError = parsed,
                            ),
                        )
                    }
                    refreshResponse.code() == HttpURLConnection.HTTP_UNAUTHORIZED ||
                        refreshResponse.code() == HttpURLConnection.HTTP_FORBIDDEN -> {
                        sessionManager.handleUnauthorized()
                    }
                }
                return@synchronized null
            }

            val refreshed = refreshResponse.body()?.data
            if (refreshed == null || refreshed.accessToken.isBlank() || refreshed.refreshToken.isBlank()) {
                sessionManager.handleUnauthorized()
                return@synchronized null
            }

            ambiguousConsumedTokens.remove(refreshToken)
            sessionManager.updateTokens(refreshed.accessToken, refreshed.refreshToken)
            response.request.withBearerToken(refreshed.accessToken)
        }
    }

    private fun recordAmbiguousToken(token: String) {
        if (ambiguousConsumedTokens.size >= MAX_TRACKED_AMBIGUOUS_TOKENS) {
            ambiguousConsumedTokens.iterator().next().let(ambiguousConsumedTokens::remove)
        }
        ambiguousConsumedTokens.add(token)
    }

    private fun Throwable.isPreConnectFailure(): Boolean {
        var current: Throwable? = this
        while (current != null) {
            if (
                current is UnknownHostException ||
                current is ConnectException ||
                current is NoRouteToHostException ||
                current is PortUnreachableException
            ) {
                return true
            }
            current = current.cause
        }
        return false
    }

    private fun responseCount(response: Response): Int {
        var count = 1
        var prior = response.priorResponse
        while (prior != null) {
            count++
            prior = prior.priorResponse
        }
        return count
    }

    private fun Request.withBearerToken(token: String): Request {
        return newBuilder().header("Authorization", "Bearer $token").build()
    }

    private companion object {
        val SHARED_REFRESH_LOCK = Any()
        const val MAX_AUTH_ATTEMPTS = 2
        const val MAX_TRACKED_AMBIGUOUS_TOKENS = 32
        const val HTTP_UPGRADE_REQUIRED = 426
    }
}
