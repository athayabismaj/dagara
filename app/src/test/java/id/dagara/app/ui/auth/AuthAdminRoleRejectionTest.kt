package id.dagara.app.ui.auth

import id.dagara.app.data.model.AuthenticatedSession
import id.dagara.app.data.model.AuthenticatedUser
import id.dagara.app.data.model.UserProfile
import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.v1.AuthApi
import id.dagara.app.data.remote.dto.AuthDataDto
import id.dagara.app.data.remote.dto.AuthMembershipDto
import id.dagara.app.data.remote.dto.AuthTenantDto
import id.dagara.app.data.remote.dto.AuthUserDto
import id.dagara.app.data.remote.dto.CashierLoginRequestDto
import id.dagara.app.data.remote.dto.OwnerLoginRequestDto
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import id.dagara.app.data.repository.AuthRepository
import id.dagara.app.data.repository.PinUnlockResult
import id.dagara.app.data.repository.RemoteAuthRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.session.SessionManager
import id.dagara.app.data.session.SessionUser
import id.dagara.app.data.session.TokenStore
import id.dagara.app.navigation.AppAccessPolicy
import id.dagara.app.navigation.AppRoute
import id.dagara.app.navigation.resolveStartDestination
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Response

@OptIn(ExperimentalCoroutinesApi::class)
class AuthAdminRoleRejectionTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `remote repository rejects unsupported role login without persisting session`() = runBlocking {
        listOf("admin", "ADMIN", "guest").forEach { role ->
            val store = InMemoryTokenStore()
            val sessionManager = SessionManager(store)
            val repo = RemoteAuthRepository(StubLoginAuthApi(role), sessionManager)

            val result = repo.login("andi.admin@demo.id", "secret123")

            assertTrue(result is RepositoryResult.Error)
            val err = result as RepositoryResult.Error
            assertEquals("UNSUPPORTED_ROLE", err.code)
            assertNull(store.readAccessToken())
            assertNull(store.readRefreshToken())
            assertNull(store.readSessionUser())
            assertFalse(sessionManager.hasAccessToken())
        }
    }

    @Test
    fun `remote repository allows owner and kasir login`() = runBlocking {
        listOf("OWNER", "KASIR").forEach { role ->
            val store = InMemoryTokenStore()
            val sessionManager = SessionManager(store)
            val repo = RemoteAuthRepository(StubLoginAuthApi(role), sessionManager)

            val result = repo.login("user@demo.id", "secret123")

            assertTrue(result is RepositoryResult.Success)
            assertEquals("access-token", store.readAccessToken())
            assertEquals(role, store.readSessionUser()?.role)
        }
    }

    @Test
    fun `auth viewModel emits exact message when repository returns UNSUPPORTED_ROLE`() = runTest {
        val unsupportedMsg = "Role akun tidak didukung. Hubungi owner toko."
        val repo = FakeAuthRepository {
            RepositoryResult.Error("UNSUPPORTED_ROLE", unsupportedMsg)
        }
        val viewModel = AuthViewModel(repo)

        viewModel.login("andi.admin", "secret123")
        advanceUntilIdle()

        val state = viewModel.authState.value
        assertTrue(state is AuthState.Error)
        assertEquals(unsupportedMsg, (state as AuthState.Error).message)
    }

    @Test
    fun `auth viewModel blocks unsupported role even if upstream repository returned Success`() = runTest {
        val repo = FakeAuthRepository {
            RepositoryResult.Success(
                AuthenticatedSession(
                    token = "access-token",
                    user = AuthenticatedUser(name = "Andi Admin", role = "admin", userId = "u1"),
                ),
            )
        }
        val viewModel = AuthViewModel(repo)

        viewModel.login("andi.admin", "secret123")
        advanceUntilIdle()

        val state = viewModel.authState.value
        assertTrue(state is AuthState.Error)
        assertEquals("Peran akun tidak didukung. Hubungi pemilik toko.", (state as AuthState.Error).message)
    }

    @Test
    fun `auth viewModel emits Success for owner and kasir`() = runTest {
        listOf("OWNER", "KASIR").forEach { role ->
            val repo = FakeAuthRepository {
                RepositoryResult.Success(
                    AuthenticatedSession(
                        token = "access-token",
                        user = AuthenticatedUser(name = "User $role", role = role, userId = "u1"),
                    ),
                )
            }
            val viewModel = AuthViewModel(repo)

            viewModel.login("user", "secret123")
            advanceUntilIdle()

            val state = viewModel.authState.value
            assertTrue(state is AuthState.Success)
            assertEquals(role, (state as AuthState.Success).role)
        }
    }

    @Test
    fun `resolveStartDestination clears legacy stored admin session and returns Login`() {
        val store = InMemoryTokenStore().apply {
            saveTokens("old-access", "old-refresh")
            saveSessionUser(SessionUser("Legacy Admin", "ADMIN", true, "2026-01-01", null, "u-legacy"))
        }
        val sessionManager = SessionManager(store)

        val destination = sessionManager.resolveStartDestination()

        assertEquals(AppRoute.Login.route, destination)
        assertNull(store.readAccessToken())
        assertNull(store.readSessionUser())
    }

    private class StubLoginAuthApi(private val role: String) : AuthApi {
        private fun fakeAuthResponse(name: String) = Response.success(
            ApiEnvelope(
                data = AuthDataDto(
                    accessToken = "access-token",
                    refreshToken = "refresh-token",
                    user = AuthUserDto(id = "u-1", name = name, isActive = true),
                    membership = AuthMembershipDto(id = "m-1", role = role, username = name),
                    tenant = AuthTenantDto(id = "t-1", code = "demo", name = "Demo"),
                )
            )
        )

        override suspend fun ownerLogin(request: OwnerLoginRequestDto): Response<ApiEnvelope<AuthDataDto>> =
            fakeAuthResponse(request.email)
        override suspend fun cashierLogin(request: CashierLoginRequestDto): Response<ApiEnvelope<AuthDataDto>> =
            fakeAuthResponse(request.username)
        override suspend fun getOwnerTenants(): Response<ApiEnvelope<JsonElement>> = error("unused")
        override suspend fun switchTenant(request: id.dagara.app.data.remote.dto.SwitchTenantRequestDto): Response<ApiEnvelope<AuthDataDto>> = error("unused")
        override suspend fun logout(request: id.dagara.app.data.remote.dto.LogoutRequestDto): Response<ApiEnvelope<JsonObject>> = error("unused")
        override suspend fun logoutAll(): Response<ApiEnvelope<JsonObject>> = error("unused")
        override suspend fun getMe(): Response<ApiEnvelope<id.dagara.app.data.remote.dto.MeDataDto>> = error("unused")
        override suspend fun unlock(request: id.dagara.app.data.remote.dto.UnlockRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.UnlockDataDto>> = error("unused")
        override suspend fun changeMyPassword(request: id.dagara.app.data.remote.dto.ChangePasswordRequestDto): Response<ApiEnvelope<JsonElement>> = error("unused")
        override suspend fun changeMyPin(request: id.dagara.app.data.remote.dto.ChangePinRequestDto): Response<ApiEnvelope<JsonObject>> = error("unused")
        override suspend fun resetOwnerPin(request: id.dagara.app.data.remote.dto.ResetOwnerPinRequestDto): Response<ApiEnvelope<JsonObject>> = error("unused")
        override suspend fun forgotPin(): Response<ApiEnvelope<id.dagara.app.data.remote.dto.ForgotPinDataDto>> = error("unused")
        override suspend fun verifyPinResetCode(request: id.dagara.app.data.remote.dto.VerifyPinResetCodeRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.VerifyPinResetCodeDataDto>> = error("unused")
        override suspend fun resetPinWithCode(request: id.dagara.app.data.remote.dto.ResetPinWithCodeRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.ResetPinWithCodeDataDto>> = error("unused")
        override suspend fun forgotPassword(request: id.dagara.app.data.remote.dto.ForgotPasswordRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.ForgotPasswordDataDto>> = error("unused")
        override suspend fun resetPasswordWithOtp(request: id.dagara.app.data.remote.dto.ResetPasswordOtpRequestDto): Response<ApiEnvelope<JsonObject>> = error("unused")
        override suspend fun getSessions(): Response<ApiEnvelope<List<id.dagara.app.data.remote.dto.DeviceSessionDto>>> = error("unused")
        override suspend fun revokeSession(familyId: String): Response<ApiEnvelope<JsonObject>> = error("unused")
    }

    private class FakeAuthRepository(
        private val onLogin: () -> RepositoryResult<AuthenticatedSession>,
    ) : AuthRepository {
        override suspend fun login(username: String, password: String): RepositoryResult<AuthenticatedSession> = onLogin()
        override suspend fun unlock(pin: String): RepositoryResult<PinUnlockResult> = error("unused")
        override suspend fun resetPinWithPassword(currentPassword: String, newPin: String): RepositoryResult<Unit> = error("unused")
        override suspend fun getProfile(): RepositoryResult<UserProfile> = error("unused")
        override suspend fun changeMyPassword(oldPassword: String, newPassword: String): RepositoryResult<Unit> = error("unused")
        override suspend fun changeMyPin(oldPin: String, newPin: String): RepositoryResult<Unit> = error("unused")
    }

    private class InMemoryTokenStore : TokenStore {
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
}
