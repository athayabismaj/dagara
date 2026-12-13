package com.tbterminal.app.data.remote

import com.tbterminal.app.data.remote.v1.AuthApi
import com.tbterminal.app.data.remote.v1.TokenRefreshApi
import com.tbterminal.app.data.repository.RemoteAuthRepository
import com.tbterminal.app.data.repository.RepositoryResult
import com.tbterminal.app.data.session.SessionEvent
import com.tbterminal.app.data.session.SessionManager
import com.tbterminal.app.data.session.SessionUser
import com.tbterminal.app.data.session.TokenStore
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

class PasswordChangeTokenRotationTest {

    private class MemoryTokenStore(
        initialAccess: String?,
        initialRefresh: String?,
    ) : TokenStore {
        private val lock = Any()
        private var accessToken: String? = initialAccess
        private var refreshToken: String? = initialRefresh
        private var sessionUser: SessionUser? = SessionUser(
            name = "Owner",
            role = "OWNER",
            isActive = true,
            userId = "usr-owner-1",
            membershipId = "mbr-owner-1",
        )

        override fun readAccessToken(): String? = synchronized(lock) { accessToken }
        override fun readRefreshToken(): String? = synchronized(lock) { refreshToken }
        override fun saveAccessToken(token: String) = synchronized(lock) { accessToken = token }
        override fun saveTokens(accessToken: String, refreshToken: String) = synchronized(lock) {
            this.accessToken = accessToken
            this.refreshToken = refreshToken
        }

        override fun readSessionUser(): SessionUser? = synchronized(lock) { sessionUser }
        override fun saveSessionUser(user: SessionUser) = synchronized(lock) { sessionUser = user }
        override fun clearAccessToken() = synchronized(lock) {
            accessToken = null
            refreshToken = null
            sessionUser = null
        }
    }

    @Test
    fun changePassword_rotatesTokenAtomically_inFlightAndQueuedRequestsUseNewTokenWithoutSessionExpired() = runBlocking {
        val tokenStore = MemoryTokenStore("old-access", "old-refresh")
        val sessionManager = SessionManager(tokenStore)
        val events = Collections.synchronizedList(mutableListOf<SessionEvent>())
        val eventCollector = launch(Dispatchers.Unconfined) {
            sessionManager.events.collect { events.add(it) }
        }

        val activeServerToken = AtomicReference("old-access")
        val refreshCalls = AtomicInteger(0)
        val pingAuthHeaders = Collections.synchronizedList(mutableListOf<String?>())
        val passwordRequestEnteredServer = CountDownLatch(1)
        val allowPasswordResponse = CountDownLatch(1)

        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                return when (request.path) {
                    "/api/v1/auth/me/password" -> {
                        // Simulate Go backend atomically invalidating old tokens & issuing new TokenPair
                        activeServerToken.set("new-access")
                        passwordRequestEnteredServer.countDown()
                        allowPasswordResponse.await(5, TimeUnit.SECONDS)
                        MockResponse().setResponseCode(200).setBody(
                            """{"data":{"accessToken":"new-access","refreshToken":"new-refresh","tokenType":"Bearer","expiresIn":900},"meta":null}"""
                        )
                    }
                    "/api/v1/auth/refresh" -> {
                        refreshCalls.incrementAndGet()
                        MockResponse().setResponseCode(401).setBody(
                            """{"error":{"code":"REFRESH_TOKEN_REVOKED","message":"Refresh token revoked"}}"""
                        )
                    }
                    else -> {
                        val auth = request.getHeader("Authorization")
                        if (request.path?.startsWith("/api/v1/queued") == true ||
                            request.path?.startsWith("/api/v1/after") == true
                        ) {
                            pingAuthHeaders.add(auth)
                        }
                        if (auth == "Bearer ${activeServerToken.get()}") {
                            MockResponse().setResponseCode(200).setBody("""{"ok":true}""")
                        } else {
                            MockResponse().setResponseCode(401).setBody(
                                """{"error":{"code":"TOKEN_EXPIRED","message":"Token has been rotated"}}"""
                            )
                        }
                    }
                }
            }
        }
        server.start()

        try {
            val baseUrl = server.url("/").toString()
            val coordinator = TokenRotationCoordinator()
            val json = NetworkModule.NETWORK_JSON
            val refreshClient = OkHttpClient.Builder().build()
            val refreshApi = Retrofit.Builder()
                .baseUrl(baseUrl)
                .client(refreshClient)
                .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
                .build()
                .create(TokenRefreshApi::class.java)

            val okHttpClient = OkHttpClient.Builder()
                .addInterceptor(PasswordChangeTokenInterceptor(sessionManager, coordinator, json))
                .addInterceptor(
                    StandardHeadersInterceptor(
                        tokenStore = tokenStore,
                        deviceIdProvider = { "dev-1" },
                        tokenRotationCoordinator = coordinator,
                    )
                )
                .addInterceptor(GlobalPolicyInterceptor(sessionManager))
                .authenticator(
                    RefreshTokenAuthenticator(
                        tokenStore = tokenStore,
                        sessionManager = sessionManager,
                        refreshApi = refreshApi,
                        tokenRotationCoordinator = coordinator,
                    )
                )
                .addInterceptor(UnauthorizedInterceptor(sessionManager, coordinator))
                .build()

            val authApi = Retrofit.Builder()
                .baseUrl(baseUrl)
                .client(okHttpClient)
                .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
                .build()
                .create(AuthApi::class.java)

            val authRepo = RemoteAuthRepository(sessionManager, { authApi }, { "dev-1" }, Dispatchers.IO)

            // 1. Trigger PUT /api/v1/auth/me/password in background and wait until server received it & flipped token
            val changeJob = async(Dispatchers.IO) {
                authRepo.changeMyPassword("OldPass#123", "NewPass#456")
            }
            assertTrue(passwordRequestEnteredServer.await(5, TimeUnit.SECONDS))

            // 2. While password change is still awaiting HTTP 200:
            //    (a) An in-flight request already carrying old-access gets 401 -> waits in Authenticator -> retries with new-access -> 200!
            val inFlightJob = async(Dispatchers.IO) {
                val req = Request.Builder()
                    .url(server.url("/api/v1/inflight"))
                    .header("Authorization", "Bearer old-access")
                    .get()
                    .build()
                okHttpClient.newCall(req).execute().use { it.code to it.request.header("Authorization") }
            }

            //    (b) A queued request waits in StandardHeadersInterceptor -> reads new-access -> sends directly with new-access -> 200!
            val queuedJob = async(Dispatchers.IO) {
                val req = Request.Builder()
                    .url(server.url("/api/v1/queued"))
                    .get()
                    .build()
                okHttpClient.newCall(req).execute().use { it.code to it.request.header("Authorization") }
            }

            Thread.sleep(80)
            allowPasswordResponse.countDown()

            val changeResult = changeJob.await()
            val (inFlightCode, inFlightFinalAuth) = inFlightJob.await()
            val (queuedCode, queuedFinalAuth) = queuedJob.await()

            assertTrue(changeResult is RepositoryResult.Success)
            assertEquals(200, inFlightCode)
            assertEquals("Bearer new-access", inFlightFinalAuth)
            assertEquals(200, queuedCode)
            assertEquals("Bearer new-access", queuedFinalAuth)

            // 3. Subsequent request after password change must use new token cleanly
            val afterJob = async(Dispatchers.IO) {
                val req = Request.Builder()
                    .url(server.url("/api/v1/after"))
                    .get()
                    .build()
                okHttpClient.newCall(req).execute().use { it.code to it.request.header("Authorization") }
            }
            val (afterCode, afterAuth) = afterJob.await()
            assertEquals(200, afterCode)
            assertEquals("Bearer new-access", afterAuth)

            // Queued and subsequent calls never hit server with old-access
            assertEquals(listOf("Bearer new-access", "Bearer new-access"), pingAuthHeaders.toList())
            assertEquals("new-access", sessionManager.readAccessToken())
            assertEquals("new-refresh", sessionManager.readRefreshToken())
            assertTrue(sessionManager.hasAccessToken())
            assertEquals(0, refreshCalls.get())
            assertTrue("Expected zero session logout events, got: $events", events.isEmpty())
        } finally {
            eventCollector.cancelAndJoin()
            server.shutdown()
        }
    }

    @Test
    fun unauthorizedInterceptor_ignoresStaleToken401AfterRotation_andLogsOutOnlyOnCurrentToken401() = runBlocking {
        val tokenStore = MemoryTokenStore("new-access", "new-refresh")
        val sessionManager = SessionManager(tokenStore)
        val events = Collections.synchronizedList(mutableListOf<SessionEvent>())
        val eventCollector = launch(Dispatchers.Unconfined) {
            sessionManager.events.collect { events.add(it) }
        }

        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(401).setBody("""{"error":{"code":"UNAUTHORIZED"}}"""))
        server.enqueue(MockResponse().setResponseCode(401).setBody("""{"error":{"code":"UNAUTHORIZED"}}"""))
        server.start()

        try {
            val coordinator = TokenRotationCoordinator()
            val client = OkHttpClient.Builder()
                .addInterceptor(UnauthorizedInterceptor(sessionManager, coordinator))
                .build()

            // Stale-token 401: sent old-access while current token is new-access -> MUST NOT emit Unauthorized
            val staleReq = Request.Builder()
                .url(server.url("/api/v1/sync"))
                .header("Authorization", "Bearer old-access")
                .get()
                .build()
            client.newCall(staleReq).execute().use { assertEquals(401, it.code) }
            assertTrue("Stale token 401 must not trigger SessionEvent.Unauthorized", events.isEmpty())
            assertTrue(sessionManager.hasAccessToken())

            // Current-token 401: sent new-access matching current stored token -> MUST emit Unauthorized
            val currentReq = Request.Builder()
                .url(server.url("/api/v1/sync"))
                .header("Authorization", "Bearer new-access")
                .get()
                .build()
            client.newCall(currentReq).execute().use { assertEquals(401, it.code) }
            assertEquals(1, events.count { it is SessionEvent.Unauthorized })
        } finally {
            eventCollector.cancelAndJoin()
            server.shutdown()
        }
    }
}
