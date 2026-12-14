package com.tbterminal.app.data.remote

import com.tbterminal.app.data.remote.v1.AppConfigApi
import com.tbterminal.app.data.session.SessionEvent
import com.tbterminal.app.data.session.SessionManager
import com.tbterminal.app.data.session.SessionUser
import com.tbterminal.app.data.session.TokenStore
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

class GoHeadersAndAppConfigTest {
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    @Test
    fun injectsMandatoryGoHeadersOnAuthenticatedAndPublicRequests() {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"data":{}}"""))
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"data":{}}"""))
        server.start()
        try {
            val tokenStore = FakeHeaderTokenStore().apply { saveTokens("jwt-123", "ref-123") }
            val client = OkHttpClient.Builder()
                .addInterceptor(
                    StandardHeadersInterceptor(
                        tokenStore = tokenStore,
                        deviceIdProvider = { "demo-android-pos-01" },
                        appVersionProvider = { "1.4.2" },
                    )
                )
                .build()

            // Authenticated endpoint gets Authorization + X-Device-Id + X-Request-Id + X-App-Name + X-App-Version
            client.newCall(Request.Builder().url(server.url("/api/v1/auth/me")).build()).execute().close()
            val meReq = server.takeRequest()
            assertEquals("Bearer jwt-123", meReq.getHeader("Authorization"))
            assertEquals("demo-android-pos-01", meReq.getHeader("X-Device-Id"))
            assertEquals("dagara", meReq.getHeader("X-App-Name"))
            assertEquals("1.4.2", meReq.getHeader("X-App-Version"))
            assertFalse(meReq.getHeader("X-Request-Id").isNullOrBlank())

            // Public login endpoint omits Authorization while keeping mandatory headers
            client.newCall(Request.Builder().url(server.url("/api/v1/auth/owner/login")).build()).execute().close()
            val loginReq = server.takeRequest()
            assertNull(loginReq.getHeader("Authorization"))
            assertEquals("demo-android-pos-01", loginReq.getHeader("X-Device-Id"))
            assertEquals("dagara", loginReq.getHeader("X-App-Name"))
            assertEquals("1.4.2", loginReq.getHeader("X-App-Version"))
            assertNotNull(loginReq.getHeader("X-Request-Id"))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun appConfigCheckerPrefersDagaraThenFallsBackToKasirAndOwner() = runBlocking {
        val server = MockWebServer()
        // 1. Both dagara & kasir present -> dagara takes precedence (blocks 1.0.0 when min=2.0.0)
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "data": {
                    "dagara": { "minSupportedVersion": "2.0.0", "latestVersion": "2.1.0" },
                    "kasir": { "minSupportedVersion": "1.0.0", "latestVersion": "1.0.0" },
                    "serverTime": "2026-12-09T06:00:00Z"
                  }
                }
                """.trimIndent()
            )
        )
        // 2. Only kasir & owner present while logged out -> falls back to kasir (allows 1.0.0)
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "data": {
                    "kasir": { "minSupportedVersion": "1.0.0", "latestVersion": "1.1.0" },
                    "owner": { "minSupportedVersion": "9.0.0", "latestVersion": "9.1.0" }
                  }
                }
                """.trimIndent()
            )
        )
        // 3. After OWNER login when dagara absent -> uses owner (blocks 1.0.0 vs min 9.0.0)
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "data": {
                    "kasir": { "minSupportedVersion": "1.0.0", "latestVersion": "1.1.0" },
                    "owner": { "minSupportedVersion": "9.0.0", "latestVersion": "9.1.0" }
                  }
                }
                """.trimIndent()
            )
        )
        server.start()
        try {
            val store = FakeHeaderTokenStore()
            val sessionManager = SessionManager(store)
            val api = Retrofit.Builder()
                .baseUrl(server.url("/"))
                .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
                .build()
                .create(AppConfigApi::class.java)
            val checker = AppConfigChecker(
                appConfigApiProvider = { api },
                sessionManager = sessionManager,
                currentVersionProvider = { "1.0.0" },
            )

            val event1Deferred = async(start = CoroutineStart.UNDISPATCHED) {
                withTimeout(5_000L) { sessionManager.events.first() }
            }
            val res1 = checker.checkOnStart()
            assertTrue(res1 is AppConfigCheckOutcome.UpdateRequired)
            assertEquals("2.0.0", (res1 as AppConfigCheckOutcome.UpdateRequired).minSupportedVersion)
            assertTrue(event1Deferred.await() is SessionEvent.AppUpdateRequired)

            val res2 = checker.checkOnStart()
            assertEquals(AppConfigCheckOutcome.Ok, res2)

            store.saveSessionUser(SessionUser("Pemilik", "OWNER", true))
            val event3Deferred = async(start = CoroutineStart.UNDISPATCHED) {
                withTimeout(5_000L) { sessionManager.events.first() }
            }
            val res3 = checker.checkOnStart()
            assertTrue(res3 is AppConfigCheckOutcome.UpdateRequired)
            assertEquals("9.0.0", (res3 as AppConfigCheckOutcome.UpdateRequired).minSupportedVersion)
            assertTrue(event3Deferred.await() is SessionEvent.AppUpdateRequired)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun globalPolicyInterceptorEmits426UpdateAnd403SuspendedAndPasswordChangeRequired() = runBlocking {
        val server = MockWebServer()
        server.enqueue(
            MockResponse().setResponseCode(426).setBody(
                """{"error":{"code":"APP_UPDATE_REQUIRED","message":"Harus update"}}"""
            )
        )
        server.enqueue(
            MockResponse().setResponseCode(403).setBody(
                """{"error":{"code":"TENANT_SUSPENDED","message":"Usaha ditangguhkan sementara"}}"""
            )
        )
        server.enqueue(
            MockResponse().setResponseCode(403).setBody(
                """{"error":{"code":"PASSWORD_CHANGE_REQUIRED","message":"Wajib ganti password"}}"""
            )
        )
        server.start()
        try {
            val store = FakeHeaderTokenStore().apply {
                saveTokens("a1", "r1")
                saveSessionUser(SessionUser("Owner", "OWNER", true))
            }
            val sessionManager = SessionManager(store)
            val client = OkHttpClient.Builder()
                .addInterceptor(GlobalPolicyInterceptor(sessionManager))
                .build()

            val ev1 = async(start = CoroutineStart.UNDISPATCHED) {
                withTimeout(5_000L) { sessionManager.events.first() }
            }
            client.newCall(Request.Builder().url(server.url("/api/v1/settings")).build()).execute().close()
            assertTrue(ev1.await() is SessionEvent.AppUpdateRequired)
            assertTrue(sessionManager.hasAccessToken())

            val ev2 = async(start = CoroutineStart.UNDISPATCHED) {
                withTimeout(5_000L) { sessionManager.events.first() }
            }
            client.newCall(Request.Builder().url(server.url("/api/v1/settings")).build()).execute().close()
            val suspended = ev2.await() as SessionEvent.AccountSuspended
            assertEquals("TENANT_SUSPENDED", suspended.code)
            assertFalse(sessionManager.hasAccessToken())

            store.saveTokens("a2", "r2")
            store.saveSessionUser(SessionUser("Kasir", "KASIR", true))
            val ev3 = async(start = CoroutineStart.UNDISPATCHED) {
                withTimeout(5_000L) { sessionManager.events.first() }
            }
            client.newCall(Request.Builder().url(server.url("/api/v1/settings")).build()).execute().close()
            assertEquals(SessionEvent.PasswordChangeRequired, ev3.await())
            assertTrue(sessionManager.readSessionUser()?.mustChangePassword == true)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun policyInterceptor_doesNotLogoutOn403TerminalInactive() = runBlocking {
        val server = MockWebServer()
        server.enqueue(
            MockResponse().setResponseCode(403).setBody(
                """{"error":{"code":"TERMINAL_INACTIVE","message":"Terminal is inactive"}}"""
            )
        )
        server.start()
        try {
            val store = FakeHeaderTokenStore().apply {
                saveTokens("a-kasir", "r-kasir")
                saveSessionUser(SessionUser("Budi Kasir", "KASIR", true))
            }
            val sessionManager = SessionManager(store)
            val client = OkHttpClient.Builder()
                .addInterceptor(GlobalPolicyInterceptor(sessionManager))
                .build()

            val resp = client.newCall(
                Request.Builder().url(server.url("/api/v1/sales/checkout")).build()
            ).execute()
            assertEquals(403, resp.code)
            resp.close()

            assertTrue(sessionManager.hasAccessToken())
            assertEquals("Budi Kasir", sessionManager.readSessionUser()?.name)
        } finally {
            server.shutdown()
        }
    }
}

private class FakeHeaderTokenStore : TokenStore {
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
