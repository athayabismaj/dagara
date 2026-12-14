package id.dagara.app.data.remote

import id.dagara.app.data.session.SessionManager
import id.dagara.app.data.session.SessionUser
import id.dagara.app.data.session.TokenStore
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UnauthorizedInterceptorTest {
    @Test
    fun authenticated401ClearsSession() {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(401))
        server.start()
        try {
            val tokenStore = InMemoryTokenStore().apply {
                saveTokens("access-token", "refresh-token")
                saveSessionUser(SessionUser("Kasir", "KASIR", true, "2026-09-01", null))
            }
            val sessionManager = SessionManager(tokenStore)
            val client = OkHttpClient.Builder()
                .addInterceptor(UnauthorizedInterceptor(sessionManager))
                .build()
            val request = Request.Builder()
                .url(server.url("/api/v1/sales"))
                .header("Authorization", "Bearer access-token")
                .build()

            client.newCall(request).execute().close()

            assertFalse(sessionManager.hasAccessToken())
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun unlock422And423KeepSessionIntact() {
        val server = MockWebServer()
        server.enqueue(
            MockResponse()
                .setResponseCode(422)
                .setBody("""{"error":{"code":"INVALID_PIN","message":"PIN salah","details":{"attemptsLeft":4}},"requestId":"req-1"}""")
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(423)
                .setBody("""{"error":{"code":"PIN_LOCKED","message":"PIN terkunci","details":{"retryAfterSeconds":30,"lockedUntil":"2026-11-19T10:00:30Z"}},"requestId":"req-2"}""")
        )
        server.start()
        try {
            val tokenStore = InMemoryTokenStore().apply {
                saveTokens("access-token", "refresh-token")
                saveSessionUser(SessionUser("Kasir", "KASIR", true, "2026-09-01", null))
            }
            val sessionManager = SessionManager(tokenStore)
            val client = OkHttpClient.Builder()
                .addInterceptor(UnauthorizedInterceptor(sessionManager))
                .build()

            repeat(2) {
                val request = Request.Builder()
                    .url(server.url("/api/v1/auth/unlock"))
                    .header("Authorization", "Bearer access-token")
                    .build()
                client.newCall(request).execute().close()
            }

            assertTrue(sessionManager.hasAccessToken())
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun unlock401InvalidPinPreservesSessionWhile403MaxAttemptsRevokes() {
        val server = MockWebServer()
        server.enqueue(
            MockResponse()
                .setResponseCode(401)
                .setBody("""{"error":{"code":"INVALID_PIN","message":"PIN salah","details":{"attemptsLeft":2}},"requestId":"req-1"}""")
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(403)
                .setBody("""{"error":{"code":"PIN_MAX_ATTEMPTS_EXCEEDED","message":"Batas percobaan PIN terlampaui"},"requestId":"req-2"}""")
        )
        server.start()
        try {
            val tokenStore = InMemoryTokenStore().apply {
                saveTokens("access-token", "refresh-token")
                saveSessionUser(SessionUser("Kasir", "KASIR", true, "2026-09-01", null))
            }
            val sessionManager = SessionManager(tokenStore)
            val client = OkHttpClient.Builder()
                .addInterceptor(UnauthorizedInterceptor(sessionManager))
                .build()

            client.newCall(
                Request.Builder()
                    .url(server.url("/api/v1/auth/unlock"))
                    .header("Authorization", "Bearer access-token")
                    .build()
            ).execute().close()
            assertTrue(sessionManager.hasAccessToken())

            client.newCall(
                Request.Builder()
                    .url(server.url("/api/v1/auth/unlock"))
                    .header("Authorization", "Bearer access-token")
                    .build()
            ).execute().close()
            assertFalse(sessionManager.hasAccessToken())
        } finally {
            server.shutdown()
        }
    }
}

private class InMemoryTokenStore : TokenStore {
    private var accessToken: String? = null
    private var refreshToken: String? = null
    private var user: SessionUser? = null

    override fun readAccessToken(): String? = accessToken
    override fun hasStoredAccessToken(): Boolean = !accessToken.isNullOrBlank()
    override fun readRefreshToken(): String? = refreshToken
    override fun saveAccessToken(token: String) { accessToken = token }
    override fun saveTokens(accessToken: String, refreshToken: String) {
        this.accessToken = accessToken
        this.refreshToken = refreshToken
    }
    override fun readSessionUser(): SessionUser? = user
    override fun saveSessionUser(user: SessionUser) { this.user = user }
    override fun clearAccessToken() {
        accessToken = null
        refreshToken = null
        user = null
    }
}
