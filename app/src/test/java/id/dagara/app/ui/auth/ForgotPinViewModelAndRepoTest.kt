package id.dagara.app.ui.auth

import id.dagara.app.data.auth.DefaultPinUnlockService
import id.dagara.app.data.auth.InMemoryOfflinePinVerifierStore
import id.dagara.app.data.auth.OfflinePinLockoutRecord
import id.dagara.app.data.auth.resolvePinVerifierUserId
import id.dagara.app.data.local.isolation.TenantRecoveryPinResult
import id.dagara.app.data.local.isolation.TenantRecoveryPinVerifier
import id.dagara.app.data.model.AuthenticatedSession
import id.dagara.app.data.model.UserProfile
import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.remote.dto.AuthDataDto
import id.dagara.app.data.remote.dto.CashierLoginRequestDto
import id.dagara.app.data.remote.dto.ChangePasswordRequestDto
import id.dagara.app.data.remote.dto.ChangePinRequestDto
import id.dagara.app.data.remote.dto.DeviceSessionDto
import id.dagara.app.data.remote.dto.ForgotPasswordDataDto
import id.dagara.app.data.remote.dto.ForgotPasswordRequestDto
import id.dagara.app.data.remote.dto.ForgotPinDataDto
import id.dagara.app.data.remote.dto.LogoutRequestDto
import id.dagara.app.data.remote.dto.MeDataDto
import id.dagara.app.data.remote.dto.OwnerLoginRequestDto
import id.dagara.app.data.remote.dto.RefreshRequestDto
import id.dagara.app.data.remote.dto.ResetOwnerPinRequestDto
import id.dagara.app.data.remote.dto.ResetPasswordOtpRequestDto
import id.dagara.app.data.remote.dto.ResetPinWithCodeDataDto
import id.dagara.app.data.remote.dto.ResetPinWithCodeRequestDto
import id.dagara.app.data.remote.dto.SwitchTenantRequestDto
import id.dagara.app.data.remote.dto.TokenPairDto
import id.dagara.app.data.remote.dto.UnlockDataDto
import id.dagara.app.data.remote.dto.UnlockRequestDto
import id.dagara.app.data.remote.dto.VerifyPinResetCodeDataDto
import id.dagara.app.data.remote.dto.VerifyPinResetCodeRequestDto
import id.dagara.app.data.remote.v1.AuthApi
import id.dagara.app.data.repository.AuthRepository
import id.dagara.app.data.repository.ForgotPinChallenge
import id.dagara.app.data.repository.PinResetVerification
import id.dagara.app.data.repository.PinUnlockResult
import id.dagara.app.data.repository.RemoteAuthRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.session.SessionEvent
import id.dagara.app.data.session.SessionManager
import id.dagara.app.data.session.SessionUser
import id.dagara.app.data.session.TokenStore
import id.dagara.app.ui.auth.components.OtpCodeLogic
import java.io.IOException
import java.net.UnknownHostException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Response

@OptIn(ExperimentalCoroutinesApi::class)
class ForgotPinViewModelAndRepoTest {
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
    fun offlineBlocksForgotPinVerifyResendAndResetWithoutCallingApi() = runTest(dispatcher) {
        val repo = FakeForgotPinAuthRepository()
        var online = false
        val vm = ForgotPinViewModel(
            authRepository = repo,
            isOnlineProvider = { online },
            tickIntervalMillis = 100L,
            elapsedRealtimeMillis = { testScheduler.currentTime },
        )

        vm.requestStartForgotPin()
        advanceUntilIdle()
        assertEquals(0, repo.forgotCalls)
        assertFalse(vm.uiState.value.shouldNavigateToResetScreen)
        assertEquals(ForgotPinValidatorAndErrorMapper.FAILURE_OFFLINE, vm.entryState.value.noticeMessage)

        // Start online, then lose connection before verify/resend/reset
        online = true
        vm.requestStartForgotPin()
        advanceUntilIdle()
        assertEquals(1, repo.forgotCalls)
        assertTrue(vm.uiState.value.shouldNavigateToResetScreen)
        vm.consumeNavigationToResetScreen()

        online = false
        vm.onCodeDigitsChanged(OtpCodeLogic.fromCodeString("246810"))
        vm.submitCodeStep()
        advanceUntilIdle()
        assertEquals(0, repo.verifyCalls)
        assertEquals(ForgotPinValidatorAndErrorMapper.FAILURE_OFFLINE, vm.uiState.value.failureMessage)

        // Force countdown to 0 and test offline resend
        vm.resendCode()
        assertEquals(1, repo.forgotCalls)
    }

    @Test
    fun rateLimited429StartsCountdownFromRetryAfterOnInitialAndResend() = runTest(dispatcher) {
        val repo = FakeForgotPinAuthRepository()
        var nowElapsed = 1_000L
        val vm = ForgotPinViewModel(
            authRepository = repo,
            isOnlineProvider = { true },
            tickIntervalMillis = 1_000L,
            elapsedRealtimeMillis = { nowElapsed },
        )

        repo.forgotResult = RepositoryResult.Error(
            code = ApiErrorCodes.RATE_LIMITED,
            message = "Too many requests",
            retryAfterSeconds = 5L,
            httpStatus = 429,
        )
        vm.requestStartForgotPin()
        advanceTimeBy(1L)
        assertEquals(1, repo.forgotCalls)
        assertEquals(5, vm.entryState.value.cooldownRemainingSeconds)
        assertTrue(vm.entryState.value.noticeMessage?.contains("5 detik") == true)

        // Calling again while cooldown is active does NOT hit API
        vm.requestStartForgotPin()
        assertEquals(1, repo.forgotCalls)

        // Tick down 5 seconds
        repeat(5) {
            nowElapsed += 1_000L
            advanceTimeBy(1_000L)
        }
        assertEquals(0, vm.entryState.value.cooldownRemainingSeconds)

        // Now succeeds with resendAfterSeconds = 3
        repo.forgotResult = RepositoryResult.Success(
            ForgotPinChallenge(maskedEmail = "k•••@usaha.id", recipient = "OWNER", resendAfterSeconds = 3)
        )
        vm.requestStartForgotPin()
        advanceTimeBy(1L)
        assertEquals(2, repo.forgotCalls)
        assertEquals("OWNER", vm.uiState.value.recipient)
        assertEquals(3, vm.uiState.value.resendRemainingSeconds)

        // Tick resend countdown to 0
        repeat(3) {
            nowElapsed += 1_000L
            advanceTimeBy(1_000L)
        }
        assertEquals(0, vm.uiState.value.resendRemainingSeconds)

        // Resend gets 429 with Retry-After = 4 -> resendRemainingSeconds updates to 4
        repo.forgotResult = RepositoryResult.Error(
            code = ApiErrorCodes.RATE_LIMITED,
            message = "Rate limited",
            retryAfterSeconds = 4L,
            httpStatus = 429,
        )
        vm.resendCode()
        advanceTimeBy(1L)
        assertEquals(4, vm.uiState.value.resendRemainingSeconds)
        assertTrue(vm.uiState.value.failureMessage?.contains("4 detik") == true)
    }

    @Test
    fun verifyCodeMapsInvalidExpiredExhaustedAndNetworkErrorsCleanly() = runTest(dispatcher) {
        val repo = FakeForgotPinAuthRepository()
        var nowElapsed = 1_000L
        val vm = ForgotPinViewModel(
            authRepository = repo,
            isOnlineProvider = { true },
            tickIntervalMillis = 1_000L,
            elapsedRealtimeMillis = { nowElapsed },
        )

        vm.requestStartForgotPin()
        advanceTimeBy(1L)
        assertEquals(ForgotPinStep.CODE, vm.uiState.value.step)

        // Incomplete code
        vm.onCodeDigitsChanged(OtpCodeLogic.fromCodeString("12"))
        vm.submitCodeStep()
        assertEquals(0, repo.verifyCalls)
        assertEquals(ForgotPinValidatorAndErrorMapper.ERROR_INCOMPLETE, vm.uiState.value.codeError)

        // Invalid code
        repo.verifyResult = RepositoryResult.Error(ApiErrorCodes.PIN_RESET_CODE_INVALID, "invalid")
        vm.onCodeDigitsChanged(OtpCodeLogic.fromCodeString("111222"))
        vm.submitCodeStep()
        advanceTimeBy(1L)
        assertEquals(ForgotPinValidatorAndErrorMapper.ERROR_CODE_INVALID, vm.uiState.value.codeError)

        // Expired code
        repo.verifyResult = RepositoryResult.Error(ApiErrorCodes.PIN_RESET_CODE_EXPIRED, "expired")
        vm.onCodeDigitsChanged(OtpCodeLogic.fromCodeString("246810"))
        vm.submitCodeStep()
        advanceTimeBy(1L)
        assertNull(vm.uiState.value.codeError)
        assertEquals(ForgotPinValidatorAndErrorMapper.ERROR_CODE_EXPIRED, vm.uiState.value.failureMessage)

        // Exhausted code
        repo.verifyResult = RepositoryResult.Error(ApiErrorCodes.PIN_RESET_CODE_EXHAUSTED, "exhausted")
        vm.submitCodeStep()
        advanceTimeBy(1L)
        assertEquals(ForgotPinValidatorAndErrorMapper.ERROR_CODE_EXHAUSTED, vm.uiState.value.failureMessage)

        // Raw exception during API call never leaks raw exception text
        repo.verifyResult = RepositoryResult.Exception(RuntimeException("Secret internal socket failure"))
        vm.submitCodeStep()
        advanceTimeBy(1L)
        assertFalse(vm.uiState.value.failureMessage.orEmpty().contains("Secret internal"))
        assertEquals(ForgotPinValidatorAndErrorMapper.FAILURE_VERIFY_CODE, vm.uiState.value.failureMessage)

        // IOException during API call shows offline message
        repo.verifyResult = RepositoryResult.Exception(IOException("dns failure"))
        vm.submitCodeStep()
        advanceTimeBy(1L)
        assertEquals(ForgotPinValidatorAndErrorMapper.FAILURE_OFFLINE, vm.uiState.value.failureMessage)
    }

    @Test
    fun newPinValidatesClientRulesHandlesPinTooWeakAndTokenInvalid() = runTest(dispatcher) {
        val repo = FakeForgotPinAuthRepository()
        val vm = ForgotPinViewModel(authRepository = repo, isOnlineProvider = { true })

        vm.requestStartForgotPin()
        advanceTimeBy(1L)
        vm.onCodeDigitsChanged(OtpCodeLogic.fromCodeString("246810"))
        vm.submitCodeStep()
        advanceTimeBy(1L)
        assertEquals(ForgotPinStep.NEW_PIN, vm.uiState.value.step)

        // Weak PINs rejected client-side
        listOf("111111", "123456", "654321", "012345", "987654").forEach { weak ->
            vm.onNewPinDigitsChanged(OtpCodeLogic.fromCodeString(weak))
            vm.onConfirmPinDigitsChanged(OtpCodeLogic.fromCodeString(weak))
            vm.submitNewPinStep()
            assertEquals(ForgotPinValidatorAndErrorMapper.ERROR_PIN_WEAK, vm.uiState.value.newPinError)
            assertEquals(0, repo.resetCalls)
        }

        // Mismatch rejected client-side
        vm.onNewPinDigitsChanged(OtpCodeLogic.fromCodeString("246810"))
        vm.onConfirmPinDigitsChanged(OtpCodeLogic.fromCodeString("246819"))
        vm.submitNewPinStep()
        assertNull(vm.uiState.value.newPinError)
        assertEquals(ForgotPinValidatorAndErrorMapper.ERROR_PIN_MISMATCH, vm.uiState.value.confirmPinError)
        assertEquals(0, repo.resetCalls)

        // Server PIN_TOO_WEAK
        repo.resetResult = RepositoryResult.Error(ApiErrorCodes.PIN_TOO_WEAK, "weak pin")
        vm.onConfirmPinDigitsChanged(OtpCodeLogic.fromCodeString("246810"))
        vm.submitNewPinStep()
        advanceTimeBy(1L)
        assertEquals(ForgotPinValidatorAndErrorMapper.ERROR_PIN_WEAK, vm.uiState.value.newPinError)

        // Server PIN_RESET_TOKEN_INVALID -> return to Step 1 and prompt to request new code
        repo.resetResult = RepositoryResult.Error(ApiErrorCodes.PIN_RESET_TOKEN_INVALID, "invalid token")
        vm.submitNewPinStep()
        advanceTimeBy(1L)
        assertEquals(ForgotPinStep.CODE, vm.uiState.value.step)
        assertEquals(OtpCodeLogic.emptyDigits(), vm.uiState.value.codeDigits)
        assertEquals(ForgotPinValidatorAndErrorMapper.ERROR_TOKEN_INVALID, vm.uiState.value.failureMessage)
    }

    @Test
    fun resetPinWithCodeUpdatesMainAndRecoveryVerifiersClearsLockoutAndKeepsPinLocked() = runTest(dispatcher) {
        var nowWall = 1_800_000_000_000L
        var nowElapsed = 10_000L
        val sessionUser = SessionUser(
            name = "Sari Lestari",
            role = "KASIR",
            isActive = true,
            lastLoginAt = null,
            userId = "usr-kasir-1",
            username = "sari",
            tenantId = "ten-1",
            tenantCode = "TOKO01",
            tenantName = "Toko Maju",
        )
        val tokenStore = InMemoryForgotPinTokenStore().apply {
            saveTokens("acc-1", "ref-1")
            saveSessionUser(sessionUser)
        }
        val sessionManager = SessionManager(tokenStore).apply { lockForResume() }
        val verifierStore = InMemoryOfflinePinVerifierStore(pbkdf2Iterations = 100)
        val userKey = resolvePinVerifierUserId(sessionUser)!!

        // Seed old verifier (123456) for both main and tenant recovery, plus active local lockout
        val oldRecord = verifierStore.deriveVerifierRecord(
            userId = userKey,
            pin = "123456",
            verifiedAtMillis = nowWall,
            verifiedAtElapsedMillis = nowElapsed,
            verifiedAtBootCount = 1L,
        )!!.copy(tenantId = "ten-1", role = "KASIR", displayName = "Sari Lestari")
        verifierStore.updateVerifierRecord(oldRecord)
        verifierStore.saveTenantRecoveryVerifier(oldRecord)
        verifierStore.saveLockout(
            OfflinePinLockoutRecord(
                userId = userKey,
                failedAttempts = 5,
                lockedUntilEpochMillis = nowWall + 30_000L,
                lockedUntilElapsedMillis = nowElapsed + 30_000L,
                lockDurationMillis = 30_000L,
                lockBootCount = 1L,
            )
        )

        var networkOffline = false
        val api = ProgrammablePinResetAuthApi(
            onUnlock = {
                if (networkOffline) throw UnknownHostException("offline")
                Response.success(ApiEnvelope(data = UnlockDataDto(valid = true, attemptsLeft = 5)))
            }
        )
        val pinUnlockService = DefaultPinUnlockService(
            authApiProvider = { api },
            sessionManager = sessionManager,
            deviceIdProvider = { "android-dev-1" },
            verifierStore = verifierStore,
            ioDispatcher = dispatcher,
            elapsedRealtimeMillis = { nowElapsed },
            bootCountProvider = { 1L },
            clockMillis = { nowWall },
        )
        val repo = RemoteAuthRepository(
            sessionManager = sessionManager,
            authApiProvider = { api },
            deviceIdProvider = { "android-dev-1" },
            ioDispatcher = dispatcher,
            pinUnlockService = pinUnlockService,
            clockMillis = { nowWall },
        )
        val recoveryVerifier = TenantRecoveryPinVerifier(
            verifierStore = verifierStore,
            ioDispatcher = dispatcher,
            cryptoDispatcher = dispatcher,
            clockMillis = { nowWall },
            elapsedRealtimeMillis = { nowElapsed },
            bootCountProvider = { 1L },
        )

        // Confirm locked out initially
        assertNotNull(pinUnlockService.readActiveLockout())

        val forgotPinVm = ForgotPinViewModel(authRepository = repo, isOnlineProvider = { true })
        forgotPinVm.requestStartForgotPin()
        advanceUntilIdle()
        forgotPinVm.onCodeDigitsChanged(OtpCodeLogic.fromCodeString("246810"))
        forgotPinVm.submitCodeStep()
        advanceUntilIdle()
        forgotPinVm.onNewPinDigitsChanged(OtpCodeLogic.fromCodeString("258014"))
        forgotPinVm.onConfirmPinDigitsChanged(OtpCodeLogic.fromCodeString("258014"))
        forgotPinVm.submitNewPinStep()
        advanceUntilIdle()

        assertTrue(forgotPinVm.uiState.value.isCompleted)
        // Session remains locked so user unlocks via PinScreen
        assertTrue(sessionManager.requiresPinUnlock())
        // Local failed attempts / lockout cleared
        assertNull(verifierStore.readLockout(userKey))
        assertNull(pinUnlockService.readActiveLockout())

        // Offline unlock rejects old PIN and accepts new PIN
        networkOffline = true
        val oldOfflineUnlock = pinUnlockService.unlock("123456") as RepositoryResult.Success
        assertTrue(oldOfflineUnlock.data is PinUnlockResult.Failed)
        verifierStore.clearLockout(userKey)
        val newOfflineUnlock = pinUnlockService.unlock("258014") as RepositoryResult.Success
        assertEquals(PinUnlockResult.Unlocked, newOfflineUnlock.data)

        // Per-tenant recovery verifier also updated (old PIN fails, new PIN verifies)
        assertTrue(recoveryVerifier.verifyPin("ten-1", "123456") is TenantRecoveryPinResult.InvalidPin)
        assertTrue(recoveryVerifier.verifyPin("ten-1", "258014") is TenantRecoveryPinResult.Verified)
    }

    @Test
    fun unauthorized401MidFlowTriggersSessionExpiredAndClearsForgotPinState() = runTest(dispatcher) {
        val tokenStore = InMemoryForgotPinTokenStore().apply {
            saveTokens("acc-1", "ref-1")
            saveSessionUser(
                SessionUser(
                    name = "Pemilik",
                    role = "OWNER",
                    isActive = true,
                    joinedAt = "2026-01-01",
                    lastLoginAt = null,
                    userId = "owner-1",
                )
            )
        }
        val sessionManager = SessionManager(tokenStore).apply { lockForResume() }
        val api = ProgrammablePinResetAuthApi(
            verifyResponse = {
                Response.error(
                    401,
                    """{"error":{"code":"UNAUTHORIZED","message":"Sesi dicabut"}}"""
                        .toResponseBody("application/json".toMediaType()),
                )
            }
        )
        val repo = RemoteAuthRepository(sessionManager, { api }, { "android-dev-1" }, dispatcher)
        val vm = ForgotPinViewModel(repo, isOnlineProvider = { true })

        val events = mutableListOf<SessionEvent>()
        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            events += sessionManager.events.first()
        }

        vm.requestStartForgotPin()
        advanceUntilIdle()
        vm.onCodeDigitsChanged(OtpCodeLogic.fromCodeString("246810"))
        vm.submitCodeStep()
        advanceUntilIdle()

        assertFalse(sessionManager.hasAccessToken())
        assertTrue(events.singleOrNull() is SessionEvent.Unauthorized)
        assertFalse(vm.uiState.value.isActive)
        assertEquals(OtpCodeLogic.emptyDigits(), vm.uiState.value.codeDigits)
        job.cancel()
    }

    @Test
    fun cancellingForgotPinPreservesLockoutCountdownWhenReturningToPin() = runTest(dispatcher) {
        var nowWall = 1_800_000_000_000L
        var nowElapsed = 5_000L
        val sessionUser = SessionUser(
            name = "Kasir",
            role = "KASIR",
            isActive = true,
            joinedAt = "2026-01-01",
            lastLoginAt = null,
            userId = "k-1",
            tenantId = "t-1",
        )
        val tokenStore = InMemoryForgotPinTokenStore().apply {
            saveTokens("acc-1", "ref-1")
            saveSessionUser(sessionUser)
        }
        val sessionManager = SessionManager(tokenStore).apply { lockForResume() }
        val verifierStore = InMemoryOfflinePinVerifierStore(pbkdf2Iterations = 50)
        val userKey = resolvePinVerifierUserId(sessionUser)!!
        verifierStore.saveLockout(
            OfflinePinLockoutRecord(
                userId = userKey,
                failedAttempts = 5,
                lockedUntilEpochMillis = nowWall + 45_000L,
                lockedUntilElapsedMillis = nowElapsed + 45_000L,
                lockDurationMillis = 60_000L,
                lockBootCount = 1L,
            )
        )
        val api = ProgrammablePinResetAuthApi()
        val pinUnlockService = DefaultPinUnlockService(
            authApiProvider = { api },
            sessionManager = sessionManager,
            verifierStore = verifierStore,
            ioDispatcher = dispatcher,
            elapsedRealtimeMillis = { nowElapsed },
            bootCountProvider = { 1L },
            clockMillis = { nowWall },
        )
        val repo = RemoteAuthRepository(sessionManager, { api }, { "dev" }, dispatcher, pinUnlockService = pinUnlockService)
        val authVm = AuthViewModel(repo, clockMillis = { nowWall }, tickIntervalMillis = 1_000L, elapsedRealtimeMillis = { nowElapsed })
        val forgotVm = ForgotPinViewModel(repo, isOnlineProvider = { true })

        authVm.refreshPersistedLockout()
        advanceTimeBy(1L)
        assertTrue(authVm.unlockState.value is UnlockState.LockedOut)

        // Open Lupa PIN then cancel back to PIN after 5 seconds
        forgotVm.requestStartForgotPin()
        advanceTimeBy(1L)
        nowWall += 5_000L
        nowElapsed += 5_000L
        advanceTimeBy(5_000L)
        forgotVm.cancelFlow()

        authVm.refreshPersistedLockout()
        advanceTimeBy(1L)
        val locked = authVm.unlockState.value as UnlockState.LockedOut
        assertEquals(40L, locked.remainingSeconds)
        authVm.forceClearUnlockState()
    }
}

private class FakeForgotPinAuthRepository : AuthRepository {
    var forgotCalls = 0
    var verifyCalls = 0
    var resetCalls = 0
    var forgotResult: RepositoryResult<ForgotPinChallenge> = RepositoryResult.Success(
        ForgotPinChallenge(maskedEmail = "h•••@usaha.id", recipient = "SELF", resendAfterSeconds = 59)
    )
    var verifyResult: RepositoryResult<PinResetVerification> = RepositoryResult.Success(
        PinResetVerification(resetToken = "rst-token-1")
    )
    var resetResult: RepositoryResult<Unit> = RepositoryResult.Success(Unit)

    override suspend fun login(username: String, password: String): RepositoryResult<AuthenticatedSession> = error("unused")
    override suspend fun unlock(pin: String): RepositoryResult<PinUnlockResult> = error("unused")
    override suspend fun resetPinWithPassword(currentPassword: String, newPin: String): RepositoryResult<Unit> = error("unused")
    override suspend fun getProfile(): RepositoryResult<UserProfile> = error("unused")
    override suspend fun changeMyPassword(oldPassword: String, newPassword: String): RepositoryResult<Unit> = error("unused")
    override suspend fun changeMyPin(oldPin: String, newPin: String): RepositoryResult<Unit> = error("unused")

    override suspend fun requestForgotPinCode(): RepositoryResult<ForgotPinChallenge> {
        forgotCalls++
        return forgotResult
    }

    override suspend fun verifyPinResetCode(code: String): RepositoryResult<PinResetVerification> {
        verifyCalls++
        return verifyResult
    }

    override suspend fun resetPinWithCode(resetToken: String, newPin: String): RepositoryResult<Unit> {
        resetCalls++
        return resetResult
    }
}

private class InMemoryForgotPinTokenStore : TokenStore {
    private var access: String? = null
    private var refresh: String? = null
    private var user: SessionUser? = null
    override fun readAccessToken(): String? = access
    override fun readRefreshToken(): String? = refresh
    override fun saveAccessToken(token: String) { access = token }
    override fun saveTokens(accessToken: String, refreshToken: String) { access = accessToken; refresh = refreshToken }
    override fun readSessionUser(): SessionUser? = user
    override fun saveSessionUser(user: SessionUser) { this.user = user }
    override fun clearAccessToken() { access = null; refresh = null; user = null }
}

private class ProgrammablePinResetAuthApi(
    private val onUnlock: suspend (UnlockRequestDto) -> Response<ApiEnvelope<UnlockDataDto>> = {
        Response.success(ApiEnvelope(data = UnlockDataDto(valid = true, attemptsLeft = 5)))
    },
    private val forgotResponse: suspend () -> Response<ApiEnvelope<ForgotPinDataDto>> = {
        Response.success(ApiEnvelope(data = ForgotPinDataDto("h•••@usaha.id", "OWNER", null, 59)))
    },
    private val verifyResponse: suspend (VerifyPinResetCodeRequestDto) -> Response<ApiEnvelope<VerifyPinResetCodeDataDto>> = {
        Response.success(ApiEnvelope(data = VerifyPinResetCodeDataDto(resetToken = "rst-1")))
    },
    private val resetWithCodeResponse: suspend (ResetPinWithCodeRequestDto) -> Response<ApiEnvelope<ResetPinWithCodeDataDto>> = {
        Response.success(ApiEnvelope(data = ResetPinWithCodeDataDto(updated = true)))
    },
) : AuthApi {
    override suspend fun ownerLogin(request: OwnerLoginRequestDto): Response<ApiEnvelope<AuthDataDto>> = error("unused")
    override suspend fun cashierLogin(request: CashierLoginRequestDto): Response<ApiEnvelope<AuthDataDto>> = error("unused")
    override suspend fun getOwnerTenants(): Response<ApiEnvelope<JsonElement>> = error("unused")
    override suspend fun switchTenant(request: SwitchTenantRequestDto): Response<ApiEnvelope<AuthDataDto>> = error("unused")
    override suspend fun logout(request: LogoutRequestDto): Response<ApiEnvelope<JsonObject>> = error("unused")
    override suspend fun logoutAll(): Response<ApiEnvelope<JsonObject>> = error("unused")
    override suspend fun getMe(): Response<ApiEnvelope<MeDataDto>> = error("unused")
    override suspend fun unlock(request: UnlockRequestDto): Response<ApiEnvelope<UnlockDataDto>> = onUnlock(request)
    override suspend fun changeMyPassword(request: ChangePasswordRequestDto): Response<ApiEnvelope<JsonElement>> = error("unused")
    override suspend fun changeMyPin(request: ChangePinRequestDto): Response<ApiEnvelope<JsonObject>> = error("unused")
    override suspend fun resetOwnerPin(request: ResetOwnerPinRequestDto): Response<ApiEnvelope<JsonObject>> = error("unused")
    override suspend fun forgotPin(): Response<ApiEnvelope<ForgotPinDataDto>> = forgotResponse()
    override suspend fun verifyPinResetCode(request: VerifyPinResetCodeRequestDto): Response<ApiEnvelope<VerifyPinResetCodeDataDto>> =
        verifyResponse(request)
    override suspend fun resetPinWithCode(request: ResetPinWithCodeRequestDto): Response<ApiEnvelope<ResetPinWithCodeDataDto>> =
        resetWithCodeResponse(request)
    override suspend fun forgotPassword(request: ForgotPasswordRequestDto): Response<ApiEnvelope<ForgotPasswordDataDto>> = error("unused")
    override suspend fun resetPasswordWithOtp(request: ResetPasswordOtpRequestDto): Response<ApiEnvelope<JsonObject>> = error("unused")
    override suspend fun getSessions(): Response<ApiEnvelope<List<DeviceSessionDto>>> = error("unused")
    override suspend fun revokeSession(familyId: String): Response<ApiEnvelope<JsonObject>> = error("unused")
}
