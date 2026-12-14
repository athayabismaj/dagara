package id.dagara.app.data.remote

import id.dagara.app.data.session.SessionEvent
import id.dagara.app.data.session.SessionManager
import id.dagara.app.data.session.SessionUser
import id.dagara.app.data.session.TokenStore
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppVersionAndUpgradePolicyTest {

    @Test
    fun appVersionInfoMatchesSingleSourceSemver100() {
        assertEquals("1.0.0", AppVersionInfo.versionName)
        assertEquals(1, AppVersionInfo.versionCode)
        assertTrue(Regex("^\\d+\\.\\d+\\.\\d+$").matches(AppVersionInfo.versionName))
        assertTrue(AppConfigChecker.isVersionAtLeast(AppVersionInfo.versionName, "1.0.0"))
        assertFalse(AppConfigChecker.isVersionAtLeast(AppVersionInfo.versionName, "1.0.1"))
    }

    @Test
    fun standardHeadersInterceptorUsesAppVersionInfoByDefault() {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"data":{}}"""))
        server.start()
        try {
            val client = OkHttpClient.Builder()
                .addInterceptor(
                    StandardHeadersInterceptor(
                        tokenStore = null,
                        deviceIdProvider = { "android-test-01" },
                    )
                )
                .build()

            client.newCall(Request.Builder().url(server.url("/api/v1/ready")).build()).execute().close()
            val req = server.takeRequest()
            assertEquals("dagara", req.getHeader(StandardHeadersInterceptor.HEADER_APP_NAME))
            assertEquals(AppVersionInfo.versionName, req.getHeader(StandardHeadersInterceptor.HEADER_APP_VERSION))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun globalPolicyInterceptorParses426VersionDetailsWhenPresent() = runBlocking {
        val server = MockWebServer()
        server.enqueue(
            MockResponse().setResponseCode(426).setBody(
                """
                {
                  "error": {
                    "code": "APP_UPDATE_REQUIRED",
                    "message": "Versi aplikasi sudah tidak didukung",
                    "details": {
                      "min_supported_version": "1.2.0",
                      "latest_version": "1.3.0"
                    }
                  }
                }
                """.trimIndent()
            )
        )
        server.start()
        try {
            val sessionManager = SessionManager(InMemoryVersionTestTokenStore())
            val client = OkHttpClient.Builder()
                .addInterceptor(GlobalPolicyInterceptor(sessionManager))
                .build()

            val eventDeferred = async(start = CoroutineStart.UNDISPATCHED) {
                withTimeout(5_000L) { sessionManager.events.first() }
            }
            client.newCall(Request.Builder().url(server.url("/api/v1/settings")).build()).execute().close()

            val event = eventDeferred.await() as SessionEvent.AppUpdateRequired
            assertEquals("1.2.0", event.minVersion)
            assertEquals("1.3.0", event.latestVersion)
        } finally {
            server.shutdown()
        }
    }
}

private class InMemoryVersionTestTokenStore : TokenStore {
    private var access: String? = null
    private var refresh: String? = null
    private var user: SessionUser? = null

    override fun readAccessToken(): String? = access
    override fun hasStoredAccessToken(): Boolean = !access.isNullOrBlank()
    override fun readRefreshToken(): String? = refresh
    override fun saveAccessToken(token: String) { access = token }
    override fun saveTokens(accessToken: String, refreshToken: String) {
        access = accessToken
        refresh = refreshToken
    }
    override fun readSessionUser(): SessionUser? = user
    override fun saveSessionUser(user: SessionUser) { this.user = user }
    override fun clearAccessToken() {
        access = null
        refresh = null
        user = null
    }
}
