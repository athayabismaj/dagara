package com.tbterminal.app.ui.auth

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.tbterminal.app.ui.common.AppBranding
import com.tbterminal.app.data.auth.DefaultPinUnlockService
import com.tbterminal.app.data.auth.InMemoryOfflinePinVerifierStore
import com.tbterminal.app.data.model.AuthenticatedSession
import com.tbterminal.app.data.model.UserProfile
import com.tbterminal.app.data.remote.ApiEnvelope
import com.tbterminal.app.data.remote.v1.AuthApi
import com.tbterminal.app.data.remote.dto.UnlockDataDto
import com.tbterminal.app.data.remote.dto.UnlockRequestDto
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import com.tbterminal.app.data.repository.AuthRepository
import com.tbterminal.app.data.repository.PinUnlockResult
import com.tbterminal.app.data.repository.RemoteAuthRepository
import com.tbterminal.app.data.repository.RepositoryResult
import com.tbterminal.app.data.session.SessionManager
import com.tbterminal.app.data.session.SessionUser
import com.tbterminal.app.data.session.TokenStore
import com.tbterminal.app.ui.theme.TbterminalappTheme
import java.net.ConnectException
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import retrofit2.Response

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class PinScreenBehaviorTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun keypadEntryBackspaceAndAutoCompleteWork() {
        var state by mutableStateOf(PinUiState())
        var completedPin = ""
        var switched = false

        composeRule.setContent {
            TbterminalappTheme {
                PinScreen(
                    state = state,
                    onDigit = { d -> state = state.copy(pin = state.pin + d, error = null) },
                    onBackspace = { state = state.copy(pin = state.pin.dropLast(1), error = null) },
                    onComplete = { completedPin = it },
                    onSwitchAccount = { switched = true }
                )
            }
        }

        composeRule.onNodeWithTag("pin-key-1").performClick()
        composeRule.onNodeWithTag("pin-key-2").performClick()
        composeRule.onNodeWithContentDescription("2 dari 6 digit terisi").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("Hapus digit").performClick()
        composeRule.onNodeWithContentDescription("1 dari 6 digit terisi").assertIsDisplayed()

        listOf("2", "3", "4", "5", "6").forEach { d ->
            composeRule.onNodeWithTag("pin-key-$d").performClick()
        }
        assertEquals("123456", completedPin)

        composeRule.onNodeWithText("Masukkan PIN").assertDoesNotExist()
        composeRule.onNodeWithText("Masukkan 6 digit PIN untuk otentikasi kasir").assertDoesNotExist()
        composeRule.onNodeWithText("Gunakan akun lain").assertDoesNotExist()

        val backBounds = composeRule.onNodeWithTag("pin-back-button").getBoundsInRoot()
        val chipBounds = composeRule.onNodeWithTag("pin-user-chip").getBoundsInRoot()
        val dotsBounds = composeRule.onNodeWithTag("pin-dots-row").getBoundsInRoot()
        assertTrue(backBounds.bottom < dotsBounds.top)
        assertTrue(backBounds.left < 40.dp)
        assertTrue(chipBounds.left > backBounds.right)
        assertEquals(backBounds.top.value, chipBounds.top.value, 2f)
        assertTrue(chipBounds.bottom < dotsBounds.top)

        composeRule.onNodeWithTag("pin-back-button").performClick()
        assertTrue(switched)
        composeRule.onNodeWithText("Terminal · v1.0.0").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun errorMessageDoesNotShiftKeypadAndHasProperSemantics() {
        var state by mutableStateOf(PinUiState())

        composeRule.setContent {
            TbterminalappTheme {
                PinScreen(
                    state = state,
                    onDigit = {},
                    onBackspace = {},
                    onComplete = {},
                    onSwitchAccount = {}
                )
            }
        }

        val initialKey1Bounds = composeRule.onNodeWithTag("pin-key-1").getBoundsInRoot()
        composeRule.onNodeWithTag("pin-dots-row")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))

        state = state.copy(error = "PIN salah. Silakan coba lagi.")
        composeRule.waitForIdle()

        val errorKey1Bounds = composeRule.onNodeWithTag("pin-key-1").getBoundsInRoot()
        assertEquals(initialKey1Bounds.top, errorKey1Bounds.top)
        composeRule.onNodeWithText("PIN salah. Silakan coba lagi.").assertIsDisplayed()
        composeRule.onNodeWithTag("pin-error-text")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Assertive))
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun forgotPinIsPositionedBelowDotsAndAboveKeypad() {
        composeRule.setContent {
            TbterminalappTheme {
                PinScreen(
                    state = PinUiState(),
                    onDigit = {},
                    onBackspace = {},
                    onComplete = {},
                    onSwitchAccount = {},
                    onForgotPin = {}
                )
            }
        }

        val chipBounds = composeRule.onNodeWithTag("pin-user-chip").getBoundsInRoot()
        val dotsBounds = composeRule.onNodeWithTag("pin-dots-row").getBoundsInRoot()
        val forgotBounds = composeRule.onNodeWithTag("pin-forgot-pin").getBoundsInRoot()
        val sheetBounds = composeRule.onNodeWithTag("pin-keypad-sheet").getBoundsInRoot()
        val key1Bounds = composeRule.onNodeWithTag("pin-key-1").getBoundsInRoot()

        assertTrue(chipBounds.bottom <= sheetBounds.top)
        assertTrue(dotsBounds.top >= sheetBounds.top)
        assertTrue(forgotBounds.top >= dotsBounds.bottom)
        assertTrue(forgotBounds.bottom <= key1Bounds.top)
        assertTrue(key1Bounds.top >= sheetBounds.top)
        composeRule.onNodeWithText("Lupa PIN?").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun tabletUsesTwoColumnLayoutWithHeroOnLeftAndKeypadOnRight() {
        composeRule.setContent {
            TbterminalappTheme {
                PinScreen(
                    state = PinUiState(),
                    onDigit = {},
                    onBackspace = {},
                    onComplete = {},
                    onSwitchAccount = {}
                )
            }
        }

        val backBounds = composeRule.onNodeWithTag("pin-back-button").getBoundsInRoot()
        val chipBounds = composeRule.onNodeWithTag("pin-user-chip").getBoundsInRoot()
        val sheetBounds = composeRule.onNodeWithTag("pin-keypad-sheet").getBoundsInRoot()
        val dotsBounds = composeRule.onNodeWithTag("pin-dots-row").getBoundsInRoot()
        val key1Bounds = composeRule.onNodeWithTag("pin-key-1").getBoundsInRoot()
        val key3Bounds = composeRule.onNodeWithTag("pin-key-3").getBoundsInRoot()

        assertEquals(backBounds.top.value, chipBounds.top.value, 2f)
        assertTrue(chipBounds.right <= sheetBounds.left + 2.dp)
        assertTrue(dotsBounds.left >= sheetBounds.left)
        val keypadWidth = key3Bounds.right - key1Bounds.left
        // Tablet input panel max width 334dp minus horizontal padding (28*2 = 56dp) or 334dp
        assertTrue(keypadWidth.value in 275f..336f)
        composeRule.onNodeWithText(AppBranding.PRODUCT_NAME).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun lockoutHidesDotsKeypadAndOldAlertWhileKeepingForgotPinAndBackToLogin() {
        var backClicks = 0
        var forgotClicks = 0

        composeRule.setContent {
            TbterminalappTheme {
                PinScreen(
                    state = PinUiState(
                        userName = "budi",
                        initials = "BU",
                        error = "Terlalu banyak percobaan · 00:30",
                        isLockedOut = true,
                        lockoutSecondsRemaining = 30L
                    ),
                    onDigit = {},
                    onBackspace = {},
                    onComplete = {},
                    onSwitchAccount = { backClicks++ },
                    onForgotPin = { forgotClicks++ }
                )
            }
        }

        composeRule.onNodeWithText("PIN terkunci").assertIsDisplayed()
        composeRule.onNodeWithText("Terlalu banyak percobaan salah").assertIsDisplayed()
        composeRule.onNodeWithText("Coba lagi dalam").assertIsDisplayed()
        composeRule.onNodeWithText("00:30").assertIsDisplayed()
        composeRule.onNodeWithText("Terlalu banyak percobaan · 00:30").assertDoesNotExist()
        composeRule.onNodeWithTag("pin-dots-row").assertDoesNotExist()
        composeRule.onNodeWithTag("pin-key-1").assertDoesNotExist()
        composeRule.onNodeWithTag("pin-key-backspace").assertDoesNotExist()

        composeRule.onNodeWithTag("pin-forgot-pin").performClick()
        assertEquals(1, forgotClicks)

        composeRule.onNodeWithContentDescription("Kembali ke login").performClick()
        assertEquals(1, backClicks)
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun tabletLockoutUsesTwoColumnLayoutWithCountdownOnRightAndNoDotsOrKeypad() {
        var backClicks = 0
        var forgotClicks = 0

        composeRule.setContent {
            TbterminalappTheme {
                PinScreen(
                    state = PinUiState(
                        userName = "budi",
                        initials = "BU",
                        isLockedOut = true,
                        lockoutSecondsRemaining = 26L
                    ),
                    onDigit = {},
                    onBackspace = {},
                    onComplete = {},
                    onSwitchAccount = { backClicks++ },
                    onForgotPin = { forgotClicks++ }
                )
            }
        }

        val backBounds = composeRule.onNodeWithTag("pin-back-button").getBoundsInRoot()
        val chipBounds = composeRule.onNodeWithTag("pin-user-chip").getBoundsInRoot()
        val sheetBounds = composeRule.onNodeWithTag("pin-keypad-sheet").getBoundsInRoot()
        val lockedPanelBounds = composeRule.onNodeWithTag("pin-locked-panel").getBoundsInRoot()

        assertTrue(chipBounds.right <= sheetBounds.left + 2.dp)
        assertTrue(lockedPanelBounds.left >= sheetBounds.left)
        assertEquals(backBounds.top.value, chipBounds.top.value, 4f)

        composeRule.onNodeWithText(AppBranding.PRODUCT_NAME).assertIsDisplayed()
        composeRule.onNodeWithText("PIN terkunci").assertIsDisplayed()
        composeRule.onNodeWithText("Terlalu banyak percobaan salah").assertIsDisplayed()
        composeRule.onNodeWithText("Coba lagi dalam").assertIsDisplayed()
        composeRule.onNodeWithText("00:26").assertIsDisplayed()
        composeRule.onNodeWithTag("pin-dots-row").assertDoesNotExist()
        composeRule.onNodeWithTag("pin-key-1").assertDoesNotExist()

        composeRule.onNodeWithTag("pin-forgot-pin").performClick()
        assertEquals(1, forgotClicks)

        composeRule.onNodeWithTag("pin-back-button").performClick()
        assertEquals(1, backClicks)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun lockoutLiveRegionThrottlesTalkBackToTenSecondIntervalsAndUnlocksBackToKeypad() {
        var state by mutableStateOf(
            PinUiState(
                userName = "budi",
                initials = "BU",
                isLockedOut = true,
                lockoutSecondsRemaining = 26L
            )
        )

        composeRule.setContent {
            TbterminalappTheme {
                PinScreen(
                    state = state,
                    onDigit = {},
                    onBackspace = {},
                    onComplete = {},
                    onSwitchAccount = {}
                )
            }
        }

        composeRule.onNodeWithTag("pin-locked-panel")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
        composeRule.onNodeWithContentDescription("PIN terkunci, coba lagi dalam 26 detik").assertIsDisplayed()

        // Intermediate second (25) updates visual countdown without spamming TalkBack announcement
        state = state.copy(lockoutSecondsRemaining = 25L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("00:25").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("PIN terkunci, coba lagi dalam 26 detik").assertIsDisplayed()

        // Multiple of 10 (20) updates TalkBack announcement
        state = state.copy(lockoutSecondsRemaining = 20L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("00:20").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("PIN terkunci, coba lagi dalam 20 detik").assertIsDisplayed()

        // Unlocking returns automatically to normal PIN keypad
        state = state.copy(isLockedOut = false, lockoutSecondsRemaining = 0L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pin-dots-row").assertIsDisplayed()
        composeRule.onNodeWithTag("pin-key-1").assertIsDisplayed()
        composeRule.onNodeWithTag("pin-locked-panel").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp-mdpi")
    fun lockoutHandlesLongUsernameSmallScreenAndLargeFontScaleCleanly() {
        composeRule.setContent {
            TbterminalappTheme {
                val baseDensity = LocalDensity.current
                CompositionLocalProvider(
                    LocalDensity provides Density(baseDensity.density, fontScale = 1.8f)
                ) {
                    PinScreen(
                        state = PinUiState(
                            userName = "Kasir Cabang Utama Barokah Jaya Sejahtera",
                            initials = "KC",
                            isLockedOut = true,
                            lockoutSecondsRemaining = 26L
                        ),
                        onDigit = {},
                        onBackspace = {},
                        onComplete = {},
                        onSwitchAccount = {}
                    )
                }
            }
        }

        val backBounds = composeRule.onNodeWithTag("pin-back-button").getBoundsInRoot()
        val chipBounds = composeRule.onNodeWithTag("pin-user-chip").getBoundsInRoot()
        assertTrue(chipBounds.left > backBounds.right)
        assertTrue(chipBounds.right <= 320.dp)
        composeRule.onNodeWithText("PIN terkunci").assertIsDisplayed()
        composeRule.onNodeWithText("00:26").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun wrongPinErrorAutoDismissesAfterThreeSeconds() {
        val fakeRepo = object : AuthRepository {
            override suspend fun login(username: String, password: String): RepositoryResult<AuthenticatedSession> =
                error("unused")

            override suspend fun unlock(pin: String): RepositoryResult<PinUnlockResult> =
                RepositoryResult.Success(PinUnlockResult.Failed(message = "PIN salah", attemptsLeft = 4))

            override suspend fun resetPinWithPassword(currentPassword: String, newPin: String): RepositoryResult<Unit> =
                error("unused")

            override suspend fun getProfile(): RepositoryResult<UserProfile> = error("unused")
            override suspend fun changeMyPassword(oldPassword: String, newPassword: String): RepositoryResult<Unit> =
                error("unused")

            override suspend fun changeMyPin(oldPin: String, newPin: String): RepositoryResult<Unit> = error("unused")
        }
        val viewModel = AuthViewModel(fakeRepo)

        composeRule.setContent {
            TbterminalappTheme {
                PinScreen(
                    viewModel = viewModel,
                    userName = "Pemilik Toko",
                    onUnlockSuccess = {},
                    onBackToLogin = {}
                )
            }
        }

        listOf("9", "9", "9", "9", "9", "9").forEach { d ->
            composeRule.onNodeWithTag("pin-key-$d").performClick()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("PIN salah. Silakan coba lagi.").assertIsDisplayed()

        composeRule.mainClock.advanceTimeBy(3100L)
        composeRule.waitForIdle()

        composeRule.onNodeWithText("PIN salah. Silakan coba lagi.").assertDoesNotExist()
        assertEquals(UnlockState.Idle, viewModel.unlockState.value)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun offlineWithoutVerifierShowsButuhKoneksiVerbatimInsteadOfGenericNetworkAlert() {
        val fakeRepo = object : AuthRepository {
            override suspend fun login(username: String, password: String): RepositoryResult<AuthenticatedSession> =
                error("unused")

            override suspend fun unlock(pin: String): RepositoryResult<PinUnlockResult> =
                RepositoryResult.Error("OFFLINE_VERIFIER_UNAVAILABLE", "Butuh koneksi untuk membuka kunci")

            override suspend fun resetPinWithPassword(currentPassword: String, newPin: String): RepositoryResult<Unit> =
                error("unused")

            override suspend fun getProfile(): RepositoryResult<UserProfile> = error("unused")
            override suspend fun changeMyPassword(oldPassword: String, newPassword: String): RepositoryResult<Unit> =
                error("unused")

            override suspend fun changeMyPin(oldPin: String, newPin: String): RepositoryResult<Unit> = error("unused")
        }
        val viewModel = AuthViewModel(fakeRepo)

        composeRule.setContent {
            TbterminalappTheme {
                PinScreen(
                    viewModel = viewModel,
                    userName = "Kasir",
                    onUnlockSuccess = {},
                    onBackToLogin = {}
                )
            }
        }

        listOf("1", "2", "3", "4", "5", "6").forEach { d ->
            composeRule.onNodeWithTag("pin-key-$d").performClick()
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Butuh koneksi untuk membuka kunci").assertIsDisplayed()
        composeRule.onNodeWithText("Periksa koneksi internet.").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun offlineWrongPinFiveTimesShowsLockoutCountdownAndDisablesKeypad() {
        var wallMillis = 1_800_000_000_000L
        var elapsedMillis = 50_000L
        var unlockApiCalls = 0
        val tokenStore = object : TokenStore {
            private var access: String? = "access-token"
            private var refresh: String? = "refresh-token"
            private var user: SessionUser? = SessionUser("Kasir", "kasir", true, "2026-01-01", null, userId = "kasir-ui")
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
        val sessionManager = SessionManager(tokenStore).apply { lockForResume() }
        val verifierStore = InMemoryOfflinePinVerifierStore(pbkdf2Iterations = 10)
        verifierStore.saveVerifier(
            userId = "kasir-ui",
            pin = "123456",
            verifiedAtMillis = wallMillis,
            verifiedAtElapsedMillis = elapsedMillis,
            verifiedAtBootCount = 1L,
        )
        val offlineApi = object : AuthApi {
            override suspend fun ownerLogin(request: com.tbterminal.app.data.remote.dto.OwnerLoginRequestDto): Response<ApiEnvelope<com.tbterminal.app.data.remote.dto.AuthDataDto>> = error("unused")
            override suspend fun cashierLogin(request: com.tbterminal.app.data.remote.dto.CashierLoginRequestDto): Response<ApiEnvelope<com.tbterminal.app.data.remote.dto.AuthDataDto>> = error("unused")
            override suspend fun getOwnerTenants(): Response<ApiEnvelope<JsonElement>> = error("unused")
            override suspend fun switchTenant(request: com.tbterminal.app.data.remote.dto.SwitchTenantRequestDto): Response<ApiEnvelope<com.tbterminal.app.data.remote.dto.AuthDataDto>> = error("unused")
            override suspend fun logout(request: com.tbterminal.app.data.remote.dto.LogoutRequestDto): Response<ApiEnvelope<JsonObject>> = error("unused")
            override suspend fun logoutAll(): Response<ApiEnvelope<JsonObject>> = error("unused")
            override suspend fun getMe(): Response<ApiEnvelope<com.tbterminal.app.data.remote.dto.MeDataDto>> = error("unused")
            override suspend fun unlock(request: UnlockRequestDto): Response<ApiEnvelope<UnlockDataDto>> {
                unlockApiCalls++
                throw ConnectException("offline")
            }
            override suspend fun changeMyPassword(request: com.tbterminal.app.data.remote.dto.ChangePasswordRequestDto): Response<ApiEnvelope<JsonElement>> = error("unused")
            override suspend fun changeMyPin(request: com.tbterminal.app.data.remote.dto.ChangePinRequestDto): Response<ApiEnvelope<JsonObject>> = error("unused")
            override suspend fun resetOwnerPin(request: com.tbterminal.app.data.remote.dto.ResetOwnerPinRequestDto): Response<ApiEnvelope<JsonObject>> = error("unused")
            override suspend fun forgotPassword(request: com.tbterminal.app.data.remote.dto.ForgotPasswordRequestDto): Response<ApiEnvelope<com.tbterminal.app.data.remote.dto.ForgotPasswordDataDto>> = error("unused")
            override suspend fun resetPasswordWithOtp(request: com.tbterminal.app.data.remote.dto.ResetPasswordOtpRequestDto): Response<ApiEnvelope<JsonObject>> = error("unused")
            override suspend fun getSessions(): Response<ApiEnvelope<List<com.tbterminal.app.data.remote.dto.DeviceSessionDto>>> = error("unused")
            override suspend fun revokeSession(familyId: String): Response<ApiEnvelope<JsonObject>> = error("unused")
        }
        val pinUnlockService = DefaultPinUnlockService(
            authApiProvider = { offlineApi },
            sessionManager = sessionManager,
            verifierStore = verifierStore,
            ioDispatcher = Dispatchers.Main.immediate,
            elapsedRealtimeMillis = { elapsedMillis },
            bootCountProvider = { 1L },
            clockMillis = { wallMillis },
        )
        val repo = RemoteAuthRepository(
            sessionManager = sessionManager,
            authApiProvider = { offlineApi },
            ioDispatcher = Dispatchers.Main.immediate,
            clockMillis = { wallMillis },
            pinUnlockService = pinUnlockService,
        )
        val viewModel = AuthViewModel(
            authRepository = repo,
            clockMillis = { wallMillis },
            tickIntervalMillis = 1_000L,
            elapsedRealtimeMillis = { elapsedMillis },
        )

        composeRule.setContent {
            TbterminalappTheme {
                PinScreen(
                    viewModel = viewModel,
                    userName = "Kasir",
                    onUnlockSuccess = {},
                    onBackToLogin = {},
                )
            }
        }

        // Submit wrong PIN 5 times via UI keypad
        repeat(5) {
            repeat(6) {
                composeRule.onNodeWithTag("pin-key-9").performClick()
            }
            composeRule.waitForIdle()
        }

        assertEquals(5, unlockApiCalls)
        assertTrue(viewModel.unlockState.value is UnlockState.LockedOut)
        composeRule.onNodeWithText("PIN terkunci").assertIsDisplayed()
        composeRule.onNodeWithText("Terlalu banyak percobaan salah").assertIsDisplayed()
        composeRule.onNodeWithText("00:30").assertIsDisplayed()
        composeRule.onNodeWithText("PIN terkunci hingga", substring = true).assertDoesNotExist()
        composeRule.onNodeWithTag("pin-dots-row").assertDoesNotExist()
        composeRule.onNodeWithTag("pin-key-1").assertDoesNotExist()
        composeRule.onNodeWithTag("pin-key-backspace").assertDoesNotExist()

        // Calling unlock while locked does not trigger API unlock
        viewModel.unlock("123456")
        composeRule.waitForIdle()
        assertEquals(5, unlockApiCalls)
        viewModel.forceClearUnlockState()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun rapidClicksOnPinScreenViewModelOverload_ignoreExtraDigitsAndTriggerSingleUnlock() {
        val gate = kotlinx.coroutines.CompletableDeferred<PinUnlockResult>()
        val unlockedPins = mutableListOf<String>()
        var unlockSuccessCount = 0
        val fakeRepo = object : AuthRepository {
            override suspend fun login(username: String, password: String): RepositoryResult<AuthenticatedSession> =
                error("unused")

            override suspend fun unlock(pin: String): RepositoryResult<PinUnlockResult> {
                unlockedPins += pin
                return RepositoryResult.Success(gate.await())
            }

            override suspend fun resetPinWithPassword(currentPassword: String, newPin: String): RepositoryResult<Unit> =
                error("unused")

            override suspend fun getProfile(): RepositoryResult<UserProfile> = error("unused")
            override suspend fun changeMyPassword(oldPassword: String, newPassword: String): RepositoryResult<Unit> =
                error("unused")

            override suspend fun changeMyPin(oldPin: String, newPin: String): RepositoryResult<Unit> = error("unused")
        }
        val viewModel = AuthViewModel(fakeRepo)

        composeRule.setContent {
            TbterminalappTheme {
                PinScreen(
                    viewModel = viewModel,
                    userName = "Kasir",
                    onUnlockSuccess = { unlockSuccessCount++ },
                    onBackToLogin = {},
                )
            }
        }

        listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0").forEach { d ->
            composeRule.onNodeWithTag("pin-key-$d").performClick()
        }
        composeRule.waitForIdle()

        assertEquals(listOf("123456"), unlockedPins)
        assertEquals("123456", viewModel.pinInput.value)
        assertEquals(UnlockState.Loading, viewModel.unlockState.value)

        gate.complete(PinUnlockResult.Unlocked)
        composeRule.waitForIdle()

        assertEquals(listOf("123456"), unlockedPins)
        assertEquals(1, unlockSuccessCount)
    }
}
