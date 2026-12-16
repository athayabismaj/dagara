package id.dagara.app.ui.auth

import android.os.Build
import id.dagara.app.data.auth.DefaultPinUnlockService
import id.dagara.app.data.auth.InMemoryOfflinePinVerifierStore
import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.v1.AuthApi
import id.dagara.app.data.remote.dto.UnlockDataDto
import id.dagara.app.data.remote.dto.UnlockRequestDto
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import id.dagara.app.data.repository.PinUnlockResult
import id.dagara.app.data.repository.RemoteAuthRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.session.SessionManager
import id.dagara.app.data.session.SessionUser
import id.dagara.app.data.session.TokenStore
import id.dagara.app.data.sync.BackendStatus
import id.dagara.app.data.sync.observeAutoSyncTriggers
import java.net.ConnectException
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Response

@OptIn(ExperimentalCoroutinesApi::class)
class OwnerBiometricUnlockTest {
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun resolveBiometricPromptMode_handlesApi30AndPreApi30() {
        assertEquals(
            BiometricPromptMode.STRONG_OR_DEVICE_CREDENTIAL,
            resolveBiometricPromptMode(
                sdkInt = Build.VERSION_CODES.R,
                canAuthenticateStrongOrCredential = true,
                canAuthenticateStrong = false,
                isDeviceSecure = false,
            )
        )
        assertEquals(
            BiometricPromptMode.UNAVAILABLE,
            resolveBiometricPromptMode(
                sdkInt = Build.VERSION_CODES.R,
                canAuthenticateStrongOrCredential = false,
                canAuthenticateStrong = true,
                isDeviceSecure = true,
            )
        )
        assertEquals(
            BiometricPromptMode.STRONG_ONLY,
            resolveBiometricPromptMode(
                sdkInt = Build.VERSION_CODES.Q,
                canAuthenticateStrongOrCredential = false,
                canAuthenticateStrong = true,
                isDeviceSecure = true,
            )
        )
        assertEquals(
            BiometricPromptMode.DEVICE_CREDENTIAL_KEYGUARD,
            resolveBiometricPromptMode(
                sdkInt = Build.VERSION_CODES.P,
                canAuthenticateStrongOrCredential = false,
                canAuthenticateStrong = false,
                isDeviceSecure = true,
            )
        )
        assertEquals(
            BiometricPromptMode.UNAVAILABLE,
            resolveBiometricPromptMode(
                sdkInt = Build.VERSION_CODES.P,
                canAuthenticateStrongOrCredential = false,
                canAuthenticateStrong = false,
                isDeviceSecure = false,
            )
        )
    }

    @Test
    fun ownerBiometricUnlock_clearsPinUnlockTriggersAutoSync_andPinFallbackStillWorks() = runTest(testDispatcher) {
        val sessionManager = buildLockedSessionManager(role = "OWNER")
        val pinUnlockService = DefaultPinUnlockService(
            authApiProvider = { FakeBiometricAuthApi(unlockOk = true) },
            sessionManager = sessionManager,
            deviceIdProvider = { "dev-owner" },
            verifierStore = InMemoryOfflinePinVerifierStore(),
            ioDispatcher = testDispatcher,
            cryptoDispatcher = testDispatcher,
        )
        val repository = RemoteAuthRepository(
            sessionManager = sessionManager,
            authApiProvider = { FakeBiometricAuthApi(unlockOk = true) },
            deviceIdProvider = { "dev-owner" },
            ioDispatcher = testDispatcher,
            pinUnlockService = pinUnlockService,
        )
        val viewModel = AuthViewModel(
            authRepository = repository,
        )

        val syncTriggers = AtomicInteger(0)
        val onlineFlow = MutableStateFlow(true)
        val backendFlow = MutableStateFlow(BackendStatus.CONNECTED)
        val syncJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            observeAutoSyncTriggers(
                onlineFlow = onlineFlow,
                backendStatusFlow = backendFlow,
                pinUnlockRequiredFlow = sessionManager.pinUnlockRequiredFlow,
                logger = {},
            ) {
                syncTriggers.incrementAndGet()
            }
        }
        advanceUntilIdle()
        assertTrue(sessionManager.requiresPinUnlock())
        assertEquals(0, syncTriggers.get())

        viewModel.unlockWithOwnerBiometric(isOwnerRole = true, isBiometricEnabled = true)
        advanceUntilIdle()

        assertEquals(UnlockState.Success, viewModel.unlockState.value)
        assertFalse(sessionManager.requiresPinUnlock())
        assertEquals(1, syncTriggers.get())

        // Re-lock and verify PIN fallback still unlocks normally
        sessionManager.lockForResume()
        viewModel.forceClearUnlockState()
        assertTrue(sessionManager.requiresPinUnlock())
        viewModel.unlock("123456")
        advanceUntilIdle()
        assertEquals(UnlockState.Success, viewModel.unlockState.value)
        assertFalse(sessionManager.requiresPinUnlock())

        syncJob.cancel()
    }

    @Test
    fun cashierBlockedFromBiometricUnlock_inRepositoryAndViewModel() = runTest(testDispatcher) {
        val sessionManager = buildLockedSessionManager(role = "KASIR")
        val pinUnlockService = DefaultPinUnlockService(
            authApiProvider = { FakeBiometricAuthApi(unlockOk = true) },
            sessionManager = sessionManager,
            deviceIdProvider = { "dev-kasir" },
            verifierStore = InMemoryOfflinePinVerifierStore(),
            ioDispatcher = testDispatcher,
            cryptoDispatcher = testDispatcher,
        )
        val repository = RemoteAuthRepository(
            sessionManager = sessionManager,
            authApiProvider = { FakeBiometricAuthApi(unlockOk = true) },
            deviceIdProvider = { "dev-kasir" },
            ioDispatcher = testDispatcher,
            pinUnlockService = pinUnlockService,
        )
        val repoResult = repository.unlockWithOwnerBiometric()
        assertTrue(repoResult is RepositoryResult.Error)
        assertTrue(sessionManager.requiresPinUnlock())

        val viewModel = AuthViewModel(authRepository = repository)
        viewModel.unlockWithOwnerBiometric(isOwnerRole = false, isBiometricEnabled = true)
        advanceUntilIdle()
        assertEquals(UnlockState.Idle, viewModel.unlockState.value)
        assertTrue(sessionManager.requiresPinUnlock())
    }

    @Test
    fun activeLockoutBlocksOwnerBiometricUnlock() = runTest(testDispatcher) {
        val sessionManager = buildLockedSessionManager(role = "OWNER")
        val verifierStore = InMemoryOfflinePinVerifierStore(pbkdf2Iterations = 1_000)
        val elapsedProvider = { 1_000L + testScheduler.currentTime }
        var throwOffline = false
        val api = FakeBiometricAuthApi(unlockOk = true, throwOfflineProvider = { throwOffline })
        val pinUnlockService = DefaultPinUnlockService(
            authApiProvider = { api },
            sessionManager = sessionManager,
            deviceIdProvider = { "dev-owner" },
            verifierStore = verifierStore,
            ioDispatcher = testDispatcher,
            elapsedRealtimeMillis = elapsedProvider,
            bootCountProvider = { 1L },
            cryptoDispatcher = testDispatcher,
        )
        pinUnlockService.recordOnlineVerifiedPin("123456")
        throwOffline = true
        // Trigger deterministic local monotonic PIN lockout (5 wrong attempts offline)
        repeat(5) {
            pinUnlockService.unlock("999999")
        }
        val activeLockout = pinUnlockService.readActiveLockout()
        assertTrue(activeLockout?.isLocked == true)

        val repository = RemoteAuthRepository(
            sessionManager = sessionManager,
            authApiProvider = { api },
            deviceIdProvider = { "dev-owner" },
            ioDispatcher = testDispatcher,
            pinUnlockService = pinUnlockService,
        )
        val repoRes = repository.unlockWithOwnerBiometric()
        assertTrue(repoRes is RepositoryResult.Success && (repoRes.data as? PinUnlockResult.Failed)?.isLocked == true)
        assertTrue(sessionManager.requiresPinUnlock())

        val viewModel = AuthViewModel(
            authRepository = repository,
            elapsedRealtimeMillis = elapsedProvider,
        )
        viewModel.unlockWithOwnerBiometric(isOwnerRole = true, isBiometricEnabled = true)
        runCurrent()
        assertTrue(viewModel.unlockState.value is UnlockState.LockedOut)
        assertTrue(sessionManager.requiresPinUnlock())
        viewModel.forceClearUnlockState()
    }

    private fun buildLockedSessionManager(role: String): SessionManager {
        val store = FakeBiometricTokenStore(role)
        return SessionManager(store).apply { lockForResume() }
    }
}

private class FakeBiometricTokenStore(role: String) : TokenStore {
    private var access: String? = "token-123"
    private var refresh: String? = "refresh-123"
    private var user: SessionUser? = SessionUser(
        name = if (role == "OWNER") "Pemilik Toko" else "Kasir 1",
        role = role,
        isActive = true,
        joinedAt = "2026-01-01T00:00:00Z",
        lastLoginAt = null,
        userId = "uid-$role",
        username = role.lowercase(),
    )

    override fun readAccessToken(): String? = access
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

private class FakeBiometricAuthApi(
    private val unlockOk: Boolean,
    private val throwOfflineProvider: () -> Boolean = { false },
) : AuthApi {
    override suspend fun ownerLogin(request: id.dagara.app.data.remote.dto.OwnerLoginRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.AuthDataDto>> = error("unused")
    override suspend fun cashierLogin(request: id.dagara.app.data.remote.dto.CashierLoginRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.AuthDataDto>> = error("unused")
    override suspend fun getOwnerTenants(): Response<ApiEnvelope<JsonElement>> = error("unused")
    override suspend fun switchTenant(request: id.dagara.app.data.remote.dto.SwitchTenantRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.AuthDataDto>> = error("unused")
    override suspend fun logout(request: id.dagara.app.data.remote.dto.LogoutRequestDto): Response<ApiEnvelope<JsonObject>> = error("unused")
    override suspend fun logoutAll(): Response<ApiEnvelope<JsonObject>> = error("unused")
    override suspend fun getMe(): Response<ApiEnvelope<id.dagara.app.data.remote.dto.MeDataDto>> = error("unused")
    override suspend fun unlock(request: UnlockRequestDto): Response<ApiEnvelope<UnlockDataDto>> {
        if (throwOfflineProvider()) {
            throw ConnectException("offline")
        }
        return if (unlockOk) {
            Response.success(
                ApiEnvelope(
                    data = UnlockDataDto(
                        valid = true,
                        attemptsLeft = 5,
                        lockedUntil = null,
                    )
                )
            )
        } else {
            Response.error(
                423,
                """{"error":{"code":"PIN_LOCKED","message":"PIN terkunci","details":{"attemptsLeft":0,"lockedUntil":"2026-12-04T22:00:00Z"}}}"""
                    .toResponseBody("application/json".toMediaType())
            )
        }
    }
    override suspend fun changeMyPassword(request: id.dagara.app.data.remote.dto.ChangePasswordRequestDto): Response<ApiEnvelope<JsonElement>> =
        Response.success(ApiEnvelope(data = JsonObject(emptyMap())))
    override suspend fun changeMyPin(request: id.dagara.app.data.remote.dto.ChangePinRequestDto): Response<ApiEnvelope<JsonObject>> =
        Response.success(ApiEnvelope(data = JsonObject(emptyMap())))
    override suspend fun resetOwnerPin(request: id.dagara.app.data.remote.dto.ResetOwnerPinRequestDto): Response<ApiEnvelope<JsonObject>> =
        Response.success(ApiEnvelope(data = JsonObject(emptyMap())))
    override suspend fun forgotPassword(request: id.dagara.app.data.remote.dto.ForgotPasswordRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.ForgotPasswordDataDto>> = error("unused")
    override suspend fun forgotPin(): Response<ApiEnvelope<id.dagara.app.data.remote.dto.ForgotPinDataDto>> = error("unused")
    override suspend fun verifyPinResetCode(request: id.dagara.app.data.remote.dto.VerifyPinResetCodeRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.VerifyPinResetCodeDataDto>> = error("unused")
    override suspend fun resetPinWithCode(request: id.dagara.app.data.remote.dto.ResetPinWithCodeRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.ResetPinWithCodeDataDto>> = error("unused")
    override suspend fun resetPasswordWithOtp(request: id.dagara.app.data.remote.dto.ResetPasswordOtpRequestDto): Response<ApiEnvelope<JsonObject>> = error("unused")
    override suspend fun getSessions(): Response<ApiEnvelope<List<id.dagara.app.data.remote.dto.DeviceSessionDto>>> = error("unused")
    override suspend fun revokeSession(familyId: String): Response<ApiEnvelope<JsonObject>> = error("unused")
}
