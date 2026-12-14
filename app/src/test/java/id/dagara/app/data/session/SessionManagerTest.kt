package id.dagara.app.data.session

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SessionManagerTest {
    @Test
    fun `initialization checks session marker without decrypting token`() {
        val store = object : TokenStore {
            override fun readAccessToken(): String? = error("Token must not be decrypted during startup")
            override fun hasStoredAccessToken(): Boolean = true
            override fun readRefreshToken(): String? = null
            override fun saveAccessToken(token: String) = Unit
            override fun saveTokens(accessToken: String, refreshToken: String) = Unit
            override fun readSessionUser(): SessionUser? = null
            override fun saveSessionUser(user: SessionUser) = Unit
            override fun clearAccessToken() = Unit
        }

        val manager = SessionManager(store)

        assertTrue(manager.hasAccessToken())
        assertTrue(manager.requiresPinUnlock())
    }

    @Test
    fun saveAuthenticatedSession_persistsBothTokensAndUser() {
        val store = FakeTokenStore()
        val manager = SessionManager(store)
        val user = SessionUser("Kasir", "kasir", true, "2026-01-01", null, "user-1")

        manager.saveAuthenticatedSession("access", "refresh", user)

        assertEquals("access", store.readAccessToken())
        assertEquals("refresh", store.readRefreshToken())
        assertEquals(user, manager.readSessionUser())
        assertFalse(manager.requiresPinUnlock())
    }

    @Test
    fun logout_notifiesBackendThenClearsEntireSession() {
        val store = FakeTokenStore().apply {
            saveTokens("access", "refresh")
            saveSessionUser(SessionUser("Owner", "owner", true, "2026-01-01", null))
        }
        val manager = SessionManager(store)
        var notifiedToken: String? = null
        manager.configureRemoteLogout { token, _ -> notifiedToken = token }

        manager.logout()

        assertEquals("access", notifiedToken)
        assertNull(store.readAccessToken())
        assertNull(store.readRefreshToken())
        assertNull(store.readSessionUser())
        assertFalse(manager.hasAccessToken())
    }

    @Test
    fun handleUnauthorized_clearsSession() = runTest {
        val store = FakeTokenStore().apply { saveTokens("access", "refresh") }
        val manager = SessionManager(store)
        val emitted = mutableListOf<SessionEvent>()
        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            emitted.add(manager.events.first())
        }

        manager.handleUnauthorized("Batas percobaan terlampaui. Silakan login kembali.")
        job.join()

        assertFalse(manager.hasAccessToken())
        assertNull(store.readRefreshToken())
        assertEquals(
            listOf(SessionEvent.Unauthorized("Batas percobaan terlampaui. Silakan login kembali.")),
            emitted
        )
    }

    @Test
    fun handlePasswordChanged_clearsSessionWithoutRemoteLogoutAndEmitsEvent() = runTest {
        val store = FakeTokenStore().apply {
            saveTokens("access", "refresh")
            saveSessionUser(SessionUser("Owner", "owner", true, "2026-01-01", null, "usr-1"))
        }
        val manager = SessionManager(store)
        var remoteLogoutCalled = false
        manager.configureRemoteLogout { _, _ -> remoteLogoutCalled = true }

        val emitted = mutableListOf<SessionEvent>()
        val collectJob = launch(UnconfinedTestDispatcher(testScheduler)) {
            emitted.add(manager.events.first())
        }

        manager.handlePasswordChanged()
        collectJob.join()

        assertFalse(remoteLogoutCalled)
        assertFalse(manager.hasAccessToken())
        assertNull(store.readAccessToken())
        assertNull(store.readRefreshToken())
        assertNull(store.readSessionUser())
        assertEquals(listOf(SessionEvent.PasswordChanged), emitted)
    }
}

private class FakeTokenStore : TokenStore {
    private var accessToken: String? = null
    private var refreshToken: String? = null
    private var user: SessionUser? = null

    override fun readAccessToken(): String? = accessToken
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
