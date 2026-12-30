package id.dagara.app.ui.kasir.kunci

import android.app.Application
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import id.dagara.app.data.auth.DefaultPinUnlockService
import id.dagara.app.data.auth.InMemoryOfflinePinVerifierStore
import id.dagara.app.data.auth.PinUnlockService
import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.v1.AuthApi
import id.dagara.app.data.remote.dto.UnlockDataDto
import id.dagara.app.data.remote.dto.UnlockRequestDto
import id.dagara.app.ui.auth.QuickPinLockUiState
import id.dagara.app.ui.auth.QuickPinLockViewModel
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import id.dagara.app.data.repository.PinUnlockResult
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.session.SessionManager
import id.dagara.app.data.session.SessionUser
import id.dagara.app.data.session.TokenStore
import id.dagara.app.ui.theme.DagaraTheme
import java.net.ConnectException
import retrofit2.Response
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
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class KasirKunciStateTest {

    @get:Rule
    val composeRule = createComposeRule()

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
    fun arbitraryPinDoesNotUnlockPosLock_andValidPinUnlocks() = runTest(testDispatcher) {
        val fakeService = FakePinUnlockService { pin ->
            if (pin == "654321") {
                RepositoryResult.Success(PinUnlockResult.Unlocked)
            } else {
                RepositoryResult.Success(PinUnlockResult.Failed(message = "PIN salah", attemptsLeft = 4))
            }
        }
        val vm = buildViewModel(fakeService)
        advanceUntilIdle()

        vm.lockScreen()
        assertTrue(vm.uiState.value.isScreenLocked)

        // Arbitrary PINs must keep POS locked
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

        // Correct PIN unlocks screen
        vm.updatePinInput("654321")
        vm.unlockScreen()
        advanceUntilIdle()
        assertFalse(vm.uiState.value.isScreenLocked)
        assertEquals("", vm.uiState.value.pinInput)
        assertNull(vm.uiState.value.errorMessage)
        assertFalse(vm.uiState.value.isUnlocking)
    }

    @Test
    fun whileVerifying_isUnlockingIsTrue_andPreventsDuplicateSubmissionsAndInput() = runTest(testDispatcher) {
        val gate = CompletableDeferred<RepositoryResult<PinUnlockResult>>()
        val fakeService = FakePinUnlockService { gate.await() }
        val vm = buildViewModel(fakeService)
        advanceUntilIdle()

        vm.lockScreen()
        vm.updatePinInput("654321")
        vm.unlockScreen()
        testDispatcher.scheduler.runCurrent()

        assertTrue(vm.uiState.value.isUnlocking)
        assertTrue(vm.uiState.value.isScreenLocked)

        // Duplicate clicks and input edits are ignored while verifying
        vm.updatePinInput("111111")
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
    fun offlineWithoutVerifier_showsButuhKoneksiMessageAndKeepsScreenLocked() = runTest(testDispatcher) {
        val fakeService = FakePinUnlockService {
            RepositoryResult.Error("OFFLINE_VERIFIER_UNAVAILABLE", "Butuh koneksi untuk membuka kunci")
        }
        val vm = buildViewModel(fakeService)
        advanceUntilIdle()

        vm.lockScreen()
        vm.updatePinInput("654321")
        vm.unlockScreen()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.isScreenLocked)
        assertEquals("Butuh koneksi untuk membuka kunci", vm.uiState.value.errorMessage)
        assertEquals("", vm.uiState.value.pinInput)
    }

    @Test
    fun lockoutResponseStartsCountdownAndBlocksInputUntilExpired() = runTest(testDispatcher) {
        var nowMillis = 1_800_000_000_000L
        var elapsedMillis = 20_000L
        val fakeService = FakePinUnlockService {
            RepositoryResult.Success(
                PinUnlockResult.Failed(
                    message = "PIN terkunci",
                    attemptsLeft = 0,
                    lockedUntilEpochMillis = nowMillis + 30_000L,
                    isLocked = true,
                    remainingLockMillis = 30_000L,
                )
            )
        }
        val vm = buildViewModel(
            pinUnlockService = fakeService,
            clockMillis = { nowMillis },
            elapsedRealtimeMillis = { elapsedMillis },
            lockoutTickIntervalMillis = 100L,
        )
        advanceUntilIdle()

        vm.lockScreen()
        vm.updatePinInput("999999")
        vm.unlockScreen()
        testDispatcher.scheduler.runCurrent()

        assertTrue(vm.uiState.value.isScreenLocked)
        assertEquals(30L, vm.uiState.value.remainingLockSeconds)
        assertTrue(vm.uiState.value.errorMessage?.contains("00:30") == true)

        // Further input is blocked during lockout
        vm.updatePinInput("654321")
        vm.unlockScreen()
        testDispatcher.scheduler.runCurrent()
        assertEquals(1, fakeService.submittedPins.size)

        // Advance past monotonic lockout expiry so countdown ends cleanly
        nowMillis += 30_010L
        elapsedMillis += 30_010L
        advanceTimeBy(150L)
        testDispatcher.scheduler.runCurrent()
        assertEquals(0L, vm.uiState.value.remainingLockSeconds)
        assertTrue(vm.uiState.value.isScreenLocked)
    }

    @Test
    fun quickPinLockoutCountdown_ignoresWallClockForwardAndBackwardJumps() = runTest(testDispatcher) {
        var wallMillis = 1_800_000_000_000L
        var elapsedMillis = 20_000L
        val fakeService = FakePinUnlockService {
            RepositoryResult.Success(
                PinUnlockResult.Failed(
                    message = "PIN terkunci",
                    attemptsLeft = 0,
                    lockedUntilEpochMillis = wallMillis + 30_000L,
                    isLocked = true,
                    remainingLockMillis = 30_000L,
                )
            )
        }
        val vm = buildViewModel(
            pinUnlockService = fakeService,
            clockMillis = { wallMillis },
            elapsedRealtimeMillis = { elapsedMillis },
            lockoutTickIntervalMillis = 100L,
        )
        advanceUntilIdle()

        vm.lockScreen()
        vm.updatePinInput("999999")
        vm.unlockScreen()
        testDispatcher.scheduler.runCurrent()
        assertEquals(30L, vm.uiState.value.remainingLockSeconds)

        // Advance wall clock +1 hour while monotonic elapsed advances 1s -> remains locked at 29s
        wallMillis += 3_600_000L
        elapsedMillis += 1_000L
        advanceTimeBy(100L)
        testDispatcher.scheduler.runCurrent()
        assertEquals(29L, vm.uiState.value.remainingLockSeconds)
        assertTrue(vm.uiState.value.errorMessage?.contains("00:29") == true)

        // Move wall clock back -2 hours while monotonic elapsed advances 1s -> 28s, does NOT jump by +1 hour
        wallMillis -= 7_200_000L
        elapsedMillis += 1_000L
        advanceTimeBy(100L)
        testDispatcher.scheduler.runCurrent()
        assertEquals(28L, vm.uiState.value.remainingLockSeconds)
        assertTrue(vm.uiState.value.errorMessage?.contains("00:28") == true)

        // Input remains blocked during monotonic lockout
        vm.updatePinInput("654321")
        vm.unlockScreen()
        testDispatcher.scheduler.runCurrent()
        assertEquals(1, fakeService.submittedPins.size)

        // After monotonic 28s+ pass -> countdown ends
        elapsedMillis += 28_001L
        advanceTimeBy(100L)
        testDispatcher.scheduler.runCurrent()
        assertEquals(0L, vm.uiState.value.remainingLockSeconds)
        assertNull(vm.uiState.value.errorMessage)
    }

    @Test
    fun failClosedWhenPinUnlockServiceMissing() = runTest(testDispatcher) {
        val vm = buildViewModel(pinUnlockService = null)
        advanceUntilIdle()

        vm.lockScreen()
        vm.updatePinInput("123456")
        vm.unlockScreen()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.isScreenLocked)
        assertEquals("Layanan verifikasi PIN tidak tersedia.", vm.uiState.value.errorMessage)
    }

    @Test
    fun keypadIsDisabled_whileVerifyingOrLockedOut() {
        var clicks = 0
        var lock by mutableStateOf(QuickPinLockUiState(isScreenLocked = true, pinInput = "12345", isUnlocking = true))
        composeRule.setContent {
            DagaraTheme { KasirLockScreen("Budi", lock, onDigit = { clicks++ }, onBackspace = { clicks++ }, onUnlock = { clicks++ }, onForgotPin = {}, onLogout = {}) }
        }
        composeRule.onNodeWithText("Memeriksa PIN…").assertIsDisplayed()
        listOf("kunci-angka-1", "kunci-buka", "kunci-hapus").forEach { composeRule.onNodeWithTag(it).assertIsNotEnabled().performClick() }

        lock = QuickPinLockUiState(isScreenLocked = true, errorMessage = "PIN terkunci hingga 10:00:30 · 00:30", remainingLockSeconds = 30L)
        composeRule.onNodeWithText("00:30", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("kunci-angka-1").assertIsNotEnabled().performClick()
        composeRule.onNodeWithTag("kunci-buka").assertDoesNotExist()
        assertEquals(0, clicks)
    }

    @Test
    fun sixDigitsAreCheckedAtOnce_olderShortPinNeedsTheOpenButton() {
        val service = FakePinUnlockService { RepositoryResult.Success(PinUnlockResult.Failed(message = "PIN salah", attemptsLeft = 4)) }
        val vm = buildViewModel(service)
        vm.lockScreen()
        testDispatcher.scheduler.runCurrent()
        composeRule.setContent {
            val lock by vm.uiState.collectAsState()
            DagaraTheme { KasirLockScreen("Budi", lock, vm::appendDigit, vm::deleteDigit, vm::unlockScreen, onForgotPin = {}, onLogout = {}) }
        }
        fun tap(tag: String) = composeRule.onNodeWithTag(tag).performClick()
        "123".forEach { tap("kunci-angka-$it") }
        composeRule.onNodeWithTag("kunci-buka").assertDoesNotExist()
        tap("kunci-angka-4")
        tap("kunci-hapus")
        assertEquals("123", vm.uiState.value.pinInput)
        tap("kunci-angka-4")
        tap("kunci-buka")
        testDispatcher.scheduler.runCurrent()
        assertEquals(listOf("1234"), service.submittedPins)
        "123456".forEach { tap("kunci-angka-$it") }
        testDispatcher.scheduler.runCurrent()
        assertEquals(listOf("1234", "123456"), service.submittedPins)
    }

    @Test
    fun `ketukan cepat tidak hilang dan satu PIN hanya diperiksa sekali`() = runTest(testDispatcher) {
        val gate = CompletableDeferred<RepositoryResult<PinUnlockResult>>()
        val service = FakePinUnlockService { gate.await() }
        val vm = buildViewModel(service)
        vm.lockScreen()
        testDispatcher.scheduler.runCurrent()

        "6543219870".forEach(vm::appendDigit)
        testDispatcher.scheduler.runCurrent()

        assertEquals(listOf("654321"), service.submittedPins)
        gate.complete(RepositoryResult.Success(PinUnlockResult.Unlocked))
        advanceUntilIdle()
        assertFalse(vm.uiState.value.isScreenLocked)
    }

    @Test
    fun `layar yang diputar meneruskan isian dan pemeriksaan, layar yang ditutup membuangnya`() = runTest(testDispatcher) {
        val gate = CompletableDeferred<RepositoryResult<PinUnlockResult>>()
        val service = FakePinUnlockService { gate.await() }
        val vm = buildViewModel(service)
        vm.lockScreen()
        "123".forEach(vm::appendDigit)

        vm.lockScreen()
        assertEquals("123", vm.uiState.value.pinInput)

        vm.onScreenClosed()
        assertEquals("", vm.uiState.value.pinInput)
        vm.lockScreen()
        "123456".forEach(vm::appendDigit)
        testDispatcher.scheduler.runCurrent()
        vm.lockScreen()
        assertTrue(vm.uiState.value.isUnlocking)
        assertTrue(vm.uiState.value.isScreenLocked)
        assertEquals(listOf("123456"), service.submittedPins)
        gate.complete(RepositoryResult.Success(PinUnlockResult.Unlocked))
        advanceUntilIdle()
        assertFalse(vm.uiState.value.isScreenLocked)
    }

    @Test
    fun `hitung mundur dilepas hanya bila kuncinya sudah tidak tercatat`() = runTest(testDispatcher) {
        val locked = PinUnlockResult.Failed("PIN terkunci", attemptsLeft = 0, isLocked = true, remainingLockMillis = 30_000L)
        var stored: () -> PinUnlockResult.Failed? = { locked }
        val service = FakePinUnlockService(readLockout = { stored() }) { RepositoryResult.Success(locked) }
        val vm = buildViewModel(service, clockMillis = { 1_800_000_000_000L }, elapsedRealtimeMillis = { 20_000L })
        fun reopen() {
            vm.onScreenClosed()
            vm.lockScreen()
            testDispatcher.scheduler.runCurrent()
        }
        vm.lockScreen()
        testDispatcher.scheduler.runCurrent()
        assertEquals(30L, vm.uiState.value.remainingLockSeconds)

        reopen()
        assertTrue("Masih tercatat", vm.uiState.value.isLockedOut)

        stored = { error("penyimpanan rusak") }
        reopen()
        assertTrue("Gagal dibaca tidak melepas kunci", vm.uiState.value.isLockedOut)

        stored = { null }
        vm.refreshLockout()
        testDispatcher.scheduler.runCurrent()
        assertFalse("PIN sudah diganti", vm.uiState.value.isLockedOut)
        assertTrue(vm.uiState.value.isScreenLocked)
        assertNull(vm.uiState.value.errorMessage)
        "12".forEach(vm::appendDigit)
        assertEquals("12", vm.uiState.value.pinInput)
        vm.onScreenClosed()
    }

    @Test
    fun quickPinLockedResultWithMissingRemainingMillisStillEntersCountdown() = runTest(testDispatcher) {
        val nowMillis = 1_800_000_000_000L
        var elapsedMillis = 20_000L
        var zeroRemaining = false
        val fakeService = FakePinUnlockService {
            RepositoryResult.Success(
                PinUnlockResult.Failed(
                    message = "PIN terkunci",
                    attemptsLeft = 0,
                    lockedUntilEpochMillis = if (zeroRemaining) null else nowMillis - 5_000L,
                    isLocked = true,
                    remainingLockMillis = if (zeroRemaining) 0L else null,
                )
            )
        }
        val vm = buildViewModel(
            pinUnlockService = fakeService,
            clockMillis = { nowMillis },
            elapsedRealtimeMillis = { elapsedMillis },
            lockoutTickIntervalMillis = 100L,
        )
        advanceUntilIdle()

        vm.lockScreen()
        vm.updatePinInput("999999")
        vm.unlockScreen()
        testDispatcher.scheduler.runCurrent()

        assertTrue(vm.uiState.value.isScreenLocked)
        assertEquals(30L, vm.uiState.value.remainingLockSeconds)

        elapsedMillis += 30_001L
        advanceTimeBy(150L)
        testDispatcher.scheduler.runCurrent()
        assertEquals(0L, vm.uiState.value.remainingLockSeconds)

        zeroRemaining = true
        vm.updatePinInput("999999")
        vm.unlockScreen()
        testDispatcher.scheduler.runCurrent()
        assertEquals(30L, vm.uiState.value.remainingLockSeconds)

        elapsedMillis += 30_001L
        advanceTimeBy(150L)
        testDispatcher.scheduler.runCurrent()
        assertEquals(0L, vm.uiState.value.remainingLockSeconds)
    }

    @Test
    fun offlineQuickPinPhoneFlow_locksCountdownDisablesInput_rejectsCorrectPinUntilExpiry_andOnlineClearsLockout() = runTest(testDispatcher) {
        var wallMillis = 1_800_000_000_000L
        var elapsedMillis = 20_000L
        var isOnline = true
        val tokenStore = object : TokenStore {
            private var access: String? = "access-token"
            private var refresh: String? = "refresh-token"
            private var user: SessionUser? = SessionUser("Kasir", "KASIR", true, "2026-01-01", null, userId = "kasir-quick")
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
        val sessionManager = SessionManager(tokenStore)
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
                return Response.success(ApiEnvelope(data = UnlockDataDto(valid = true, attemptsLeft = 5)))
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
        service.recordOnlineVerifiedPin("654321")

        val vm = buildViewModel(
            pinUnlockService = service,
            clockMillis = { wallMillis },
            elapsedRealtimeMillis = { elapsedMillis },
            lockoutTickIntervalMillis = 100L,
        )
        advanceUntilIdle()

        // Lock POS & go offline
        vm.lockScreen()
        isOnline = false

        for (attempt in 1..4) {
            vm.updatePinInput("000000")
            vm.unlockScreen()
            testDispatcher.scheduler.runCurrent()
            assertEquals("PIN salah. Sisa percobaan: ${5 - attempt}.", vm.uiState.value.errorMessage)
        }

        // 5th wrong attempt -> 30s lockout countdown
        vm.updatePinInput("000000")
        vm.unlockScreen()
        testDispatcher.scheduler.runCurrent()
        assertEquals(30L, vm.uiState.value.remainingLockSeconds)
        assertTrue(vm.uiState.value.errorMessage?.contains("00:30") == true)

        // Input is blocked in UI, AND direct service call with correct PIN is rejected while locked
        vm.updatePinInput("654321")
        assertEquals("", vm.uiState.value.pinInput)
        val directWhileLocked = (service.unlock("654321") as RepositoryResult.Success).data as PinUnlockResult.Failed
        assertTrue(directWhileLocked.isLocked)

        // Advance past monotonic expiry -> unlocks offline
        elapsedMillis += 30_001L
        wallMillis += 30_001L
        advanceTimeBy(150L)
        testDispatcher.scheduler.runCurrent()
        assertEquals(0L, vm.uiState.value.remainingLockSeconds)

        vm.updatePinInput("654321")
        vm.unlockScreen()
        advanceUntilIdle()
        assertFalse(vm.uiState.value.isScreenLocked)

        // Lock again, trigger offline lockout, unlock ONLINE -> offline lockout cleared
        vm.lockScreen()
        repeat(5) {
            vm.updatePinInput("000000")
            vm.unlockScreen()
            testDispatcher.scheduler.runCurrent()
        }
        assertTrue(vm.uiState.value.remainingLockSeconds > 0L)
        isOnline = true
        assertEquals(RepositoryResult.Success(PinUnlockResult.Unlocked), service.unlock("654321"))
        assertNull(verifierStore.readLockout("kasir-quick"))

        // Offline again starts fresh with 4 attemptsLeft after 1 wrong PIN
        elapsedMillis += 30_001L
        advanceTimeBy(150L)
        testDispatcher.scheduler.runCurrent()
        isOnline = false
        vm.updatePinInput("000000")
        vm.unlockScreen()
        testDispatcher.scheduler.runCurrent()
        assertEquals("PIN salah. Sisa percobaan: 4.", vm.uiState.value.errorMessage)
    }

    private fun buildViewModel(
        pinUnlockService: PinUnlockService?,
        clockMillis: () -> Long = { System.currentTimeMillis() },
        elapsedRealtimeMillis: () -> Long = clockMillis,
        lockoutTickIntervalMillis: Long = 1_000L,
    ) = QuickPinLockViewModel(pinUnlockService, clockMillis, elapsedRealtimeMillis, lockoutTickIntervalMillis)
}

private class FakePinUnlockService(
    private val readLockout: () -> PinUnlockResult.Failed? = { null },
    private val responder: suspend (String) -> RepositoryResult<PinUnlockResult>,
) : PinUnlockService {
    val submittedPins = mutableListOf<String>()

    override suspend fun unlock(pin: String): RepositoryResult<PinUnlockResult> {
        submittedPins.add(pin)
        return responder(pin)
    }

    override suspend fun readActiveLockout(): PinUnlockResult.Failed? = readLockout()
    override suspend fun recordOnlineVerifiedPin(pin: String) = Unit
    override fun clearOfflineState() = Unit
}
