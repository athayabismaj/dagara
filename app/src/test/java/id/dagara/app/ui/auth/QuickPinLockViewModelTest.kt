package id.dagara.app.ui.auth

import id.dagara.app.data.auth.DefaultPinUnlockService
import id.dagara.app.data.auth.InMemoryOfflinePinVerifierStore
import id.dagara.app.data.auth.PinUnlockService
import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.v1.AuthApi
import id.dagara.app.data.remote.dto.UnlockDataDto
import id.dagara.app.data.remote.dto.UnlockRequestDto
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import id.dagara.app.data.repository.PinUnlockResult
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.session.SessionManager
import id.dagara.app.data.session.SessionUser
import id.dagara.app.data.session.TokenStore
import java.net.ConnectException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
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
class QuickPinLockViewModelTest {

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
    fun arbitraryPinsAreRejected_andValidPinUnlocks() = runTest(testDispatcher) {
        val fakeService = FakeQuickLockPinUnlockService { pin ->
            if (pin == "654321") {
                RepositoryResult.Success(PinUnlockResult.Unlocked)
            } else {
                RepositoryResult.Success(PinUnlockResult.Failed(message = "PIN salah", attemptsLeft = 4))
            }
        }
        val vm = QuickPinLockViewModel(pinUnlockService = fakeService)

        vm.lockScreen()
        assertTrue(vm.uiState.value.isScreenLocked)

        vm.updatePinInput("1234")
        vm.unlockScreen()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isScreenLocked)
        assertEquals("", vm.uiState.value.pinInput)
        assertEquals("PIN salah. Sisa percobaan: 4.", vm.uiState.value.errorMessage)

        vm.updatePinInput("000000")
        vm.unlockScreen()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isScreenLocked)
        assertEquals(listOf("1234", "000000"), fakeService.submittedPins)

        vm.updatePinInput("654321")
        vm.unlockScreen()
        advanceUntilIdle()
        assertFalse(vm.uiState.value.isScreenLocked)
        assertEquals("", vm.uiState.value.pinInput)
        assertNull(vm.uiState.value.errorMessage)
        assertFalse(vm.uiState.value.isUnlocking)
    }

    @Test
    fun failClosed_whenPinUnlockServiceIsNull() = runTest(testDispatcher) {
        val vm = QuickPinLockViewModel(pinUnlockService = null)

        vm.lockScreen()
        vm.updatePinInput("123456")
        vm.unlockScreen()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.isScreenLocked)
        assertEquals("", vm.uiState.value.pinInput)
        assertEquals("PIN belum bisa diperiksa. Tutup aplikasi, lalu buka lagi.", vm.uiState.value.errorMessage)
        assertFalse(vm.uiState.value.isUnlocking)
    }

    @Test
    fun enforcesSingleFlightAndBlocksInputWhileVerifying() = runTest(testDispatcher) {
        val gate = CompletableDeferred<RepositoryResult<PinUnlockResult>>()
        val fakeService = FakeQuickLockPinUnlockService { gate.await() }
        val vm = QuickPinLockViewModel(pinUnlockService = fakeService)

        vm.lockScreen()
        vm.updatePinInput("654321")
        vm.unlockScreen()
        testDispatcher.scheduler.runCurrent()

        assertTrue(vm.uiState.value.isUnlocking)
        assertTrue(vm.uiState.value.isScreenLocked)

        // Rapid duplicate submissions and pin edits must be ignored while verifying
        vm.updatePinInput("111111")
        vm.unlockScreen()
        vm.unlockScreen()
        testDispatcher.scheduler.runCurrent()

        assertEquals(1, fakeService.submittedPins.size)
        assertEquals("654321", vm.uiState.value.pinInput)

        gate.complete(RepositoryResult.Success(PinUnlockResult.Unlocked))
        advanceUntilIdle()
        assertFalse(vm.uiState.value.isUnlocking)
        assertFalse(vm.uiState.value.isScreenLocked)
    }

    @Test
    fun onlineAndOfflineVerification_plusMonotonicLockoutAndFreshViewModelRestore() = runTest(testDispatcher) {
        var wallMillis = 1_800_000_000_000L
        var elapsedMillis = 20_000L
        var isOnline = true

        val sessionManager = SessionManager(
            InMemoryQuickLockTokenStore(
                SessionUser(
                    name = "Kasir",
                    role = "KASIR",
                    isActive = true,
                    joinedAt = "2026-01-01",
                    lastLoginAt = null,
                    userId = "kasir-vm-test",
                )
            )
        )
        val verifierStore = InMemoryOfflinePinVerifierStore(pbkdf2Iterations = 100)
        val api = object : AuthApi {
            override suspend fun ownerLogin(request: id.dagara.app.data.remote.dto.OwnerLoginRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.AuthDataDto>> = error("unused")
            override suspend fun cashierLogin(request: id.dagara.app.data.remote.dto.CashierLoginRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.AuthDataDto>> = error("unused")
            override suspend fun getOwnerTenants(): Response<ApiEnvelope<JsonElement>> = error("unused")
            override suspend fun switchTenant(request: id.dagara.app.data.remote.dto.SwitchTenantRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.AuthDataDto>> = error("unused")
            override suspend fun logout(request: id.dagara.app.data.remote.dto.LogoutRequestDto): Response<ApiEnvelope<JsonObject>> = error("unused")
            override suspend fun logoutAll(): Response<ApiEnvelope<JsonObject>> = error("unused")
            override suspend fun getMe(): Response<ApiEnvelope<id.dagara.app.data.remote.dto.MeDataDto>> = error("unused")
            override suspend fun unlock(request: UnlockRequestDto): Response<ApiEnvelope<UnlockDataDto>> {
                if (!isOnline) throw ConnectException("offline")
                return if (request.pin == "654321") {
                    Response.success(ApiEnvelope(data = UnlockDataDto(valid = true, attemptsLeft = 5)))
                } else {
                    Response.error(
                        422,
                        """{"error":{"code":"INVALID_PIN","message":"PIN salah","details":{"attemptsLeft":4}}}"""
                            .toResponseBody("application/json".toMediaType())
                    )
                }
            }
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
        val service = DefaultPinUnlockService(
            authApiProvider = { api },
            sessionManager = sessionManager,
            verifierStore = verifierStore,
            ioDispatcher = testDispatcher,
            elapsedRealtimeMillis = { elapsedMillis },
            bootCountProvider = { 1L },
            clockMillis = { wallMillis },
        )

        // 1. Offline without recorded verifier fails closed with Butuh koneksi message
        isOnline = false
        val noVerifierVm = QuickPinLockViewModel(
            pinUnlockService = service,
            clockMillis = { wallMillis },
            elapsedRealtimeMillis = { elapsedMillis },
            lockoutTickIntervalMillis = 100L,
        )
        noVerifierVm.lockScreen()
        noVerifierVm.updatePinInput("654321")
        noVerifierVm.unlockScreen()
        advanceUntilIdle()
        assertTrue(noVerifierVm.uiState.value.isScreenLocked)
        assertEquals(DefaultPinUnlockService.OFFLINE_VERIFIER_REQUIRED_MESSAGE, noVerifierVm.uiState.value.errorMessage)

        // 2. Online login/unlock records verifier and unlocks
        isOnline = true
        noVerifierVm.updatePinInput("654321")
        noVerifierVm.unlockScreen()
        advanceUntilIdle()
        assertFalse(noVerifierVm.uiState.value.isScreenLocked)

        // 3. Offline: 5 wrong PINs trigger 30s monotonic lockout
        isOnline = false
        noVerifierVm.lockScreen()
        repeat(5) {
            noVerifierVm.updatePinInput("000000")
            noVerifierVm.unlockScreen()
            testDispatcher.scheduler.runCurrent()
        }
        assertTrue(noVerifierVm.uiState.value.isScreenLocked)
        assertTrue(noVerifierVm.uiState.value.isLockedOut)
        assertEquals(30L, noVerifierVm.uiState.value.remainingLockSeconds)

        // Jumping wall clock forward must NOT bypass monotonic lockout
        wallMillis += 600_000L
        noVerifierVm.updatePinInput("654321")
        noVerifierVm.unlockScreen()
        testDispatcher.scheduler.runCurrent()
        assertTrue(noVerifierVm.uiState.value.isScreenLocked)
        assertTrue(noVerifierVm.uiState.value.isLockedOut)

        // Fresh ViewModel instance restores active persisted lockout
        val restoredVm = QuickPinLockViewModel(
            pinUnlockService = service,
            clockMillis = { wallMillis },
            elapsedRealtimeMillis = { elapsedMillis },
            lockoutTickIntervalMillis = 100L,
        )
        restoredVm.lockScreen()
        testDispatcher.scheduler.runCurrent()
        assertTrue(restoredVm.uiState.value.isScreenLocked)
        assertTrue(restoredVm.uiState.value.isLockedOut)
        assertEquals(30L, restoredVm.uiState.value.remainingLockSeconds)

        // Advance monotonic elapsed clock past 30s -> countdown expires -> valid offline PIN unlocks
        elapsedMillis += 30_001L
        advanceTimeBy(150L)
        testDispatcher.scheduler.runCurrent()
        assertFalse(restoredVm.uiState.value.isLockedOut)

        restoredVm.updatePinInput("654321")
        restoredVm.unlockScreen()
        advanceUntilIdle()
        assertFalse(restoredVm.uiState.value.isScreenLocked)
    }

    @Test
    fun forceLogoutErrorAndExceptionAllFailClosed() = runTest(testDispatcher) {
        var nextResult: () -> RepositoryResult<PinUnlockResult> = {
            RepositoryResult.Success(PinUnlockResult.ForceLogout("Sesi berakhir, login ulang."))
        }
        val fakeService = FakeQuickLockPinUnlockService { nextResult() }
        val vm = QuickPinLockViewModel(pinUnlockService = fakeService)

        vm.lockScreen()
        vm.updatePinInput("654321")
        vm.unlockScreen()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isScreenLocked)
        assertEquals("Sesi berakhir, login ulang.", vm.uiState.value.errorMessage)
        assertEquals("", vm.uiState.value.pinInput)

        nextResult = { RepositoryResult.Error("NETWORK", "Koneksi gagal") }
        vm.updatePinInput("654321")
        vm.unlockScreen()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isScreenLocked)
        assertEquals("Koneksi gagal", vm.uiState.value.errorMessage)
        assertEquals("", vm.uiState.value.pinInput)

        nextResult = { RepositoryResult.Exception(RuntimeException("boom")) }
        vm.updatePinInput("654321")
        vm.unlockScreen()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isScreenLocked)
        assertEquals("PIN belum bisa diperiksa. Coba lagi.", vm.uiState.value.errorMessage)
        assertEquals("", vm.uiState.value.pinInput)
    }
}

private class FakeQuickLockPinUnlockService(
    private val responder: suspend (String) -> RepositoryResult<PinUnlockResult>,
) : PinUnlockService {
    val submittedPins = mutableListOf<String>()

    override suspend fun unlock(pin: String): RepositoryResult<PinUnlockResult> {
        submittedPins.add(pin)
        return responder(pin)
    }

    override suspend fun recordOnlineVerifiedPin(pin: String) = Unit
    override fun clearOfflineState() = Unit
}

private class InMemoryQuickLockTokenStore(
    private var user: SessionUser?,
) : TokenStore {
    private var access: String? = "access-token"
    private var refresh: String? = "refresh-token"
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
