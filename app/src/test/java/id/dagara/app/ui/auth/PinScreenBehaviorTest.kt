package id.dagara.app.ui.auth

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import id.dagara.app.ui.common.AppBranding
import id.dagara.app.data.auth.DefaultPinUnlockService
import id.dagara.app.data.auth.InMemoryOfflinePinVerifierStore
import id.dagara.app.data.model.AuthenticatedSession
import id.dagara.app.data.model.UserProfile
import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.v1.AuthApi
import id.dagara.app.data.remote.dto.UnlockDataDto
import id.dagara.app.data.remote.dto.UnlockRequestDto
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import id.dagara.app.data.repository.AuthRepository
import id.dagara.app.data.repository.PinUnlockResult
import id.dagara.app.data.repository.RemoteAuthRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.session.SessionManager
import id.dagara.app.data.session.SessionUser
import id.dagara.app.data.session.TokenStore
import id.dagara.app.ui.theme.DagaraTheme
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
        var state by mutableStateOf(PinUiState(userName = "Hendra Wijaya", initials = "HW"))
        var completedPin = ""
        var switched = false

        composeRule.setContent {
            DagaraTheme {
                PinScreen(
                    state = state,
                    onDigit = { d -> state = state.copy(pin = state.pin + d, error = null) },
                    onBackspace = { state = state.copy(pin = state.pin.dropLast(1), error = null) },
                    onComplete = { completedPin = it },
                    onSwitchAccount = { switched = true },
                )
            }
        }

        composeRule.onNodeWithText("Masukkan PIN").assertIsDisplayed()
        composeRule.onNodeWithTag("pin-back-button").assertDoesNotExist()
        // Chip tidak menampilkan nama secara visual, hanya label aksesibilitas
        composeRule.onNodeWithText("Hendra Wijaya").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Hendra Wijaya, ganti pengguna").assertIsDisplayed()

        composeRule.onNodeWithTag("pin-key-1").performClick()
        composeRule.onNodeWithTag("pin-key-2").performClick()
        composeRule.onNodeWithContentDescription("2 dari 6 digit terisi").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("Hapus").performClick()
        composeRule.onNodeWithContentDescription("1 dari 6 digit terisi").assertIsDisplayed()

        listOf("2", "3", "4", "5", "6").forEach { d ->
            composeRule.onNodeWithTag("pin-key-$d").performClick()
        }
        assertEquals("123456", completedPin)

        // Ganti akun lewat chip -> Masuk dengan akun lain -> dialog konfirmasi wajib
        composeRule.onNodeWithTag("pin-user-chip").performClick()
        composeRule.onNodeWithTag("pin-switch-account-option").performClick()
        composeRule.onNodeWithText("Keluar dan masuk dengan akun lain?").assertIsDisplayed()
        composeRule.onNodeWithTag("pin-switch-account-confirm").performClick()
        assertTrue(switched)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun errorMessageDoesNotShiftKeypadAndHasProperSemantics() {
        var state by mutableStateOf(PinUiState())

        composeRule.setContent {
            DagaraTheme {
                PinScreen(
                    state = state,
                    onDigit = {},
                    onBackspace = {},
                    onComplete = {},
                    onSwitchAccount = {},
                )
            }
        }

        val initialKey1Bounds = composeRule.onNodeWithTag("pin-key-1").getBoundsInRoot()
        composeRule.onNodeWithTag("pin-dots-row")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))

        state = state.copy(error = "PIN salah. Sisa 2 percobaan.")
        composeRule.waitForIdle()

        val errorKey1Bounds = composeRule.onNodeWithTag("pin-key-1").getBoundsInRoot()
        assertEquals(initialKey1Bounds.top, errorKey1Bounds.top)
        composeRule.onNodeWithText("PIN salah. Sisa 2 percobaan.").assertIsDisplayed()
        composeRule.onNodeWithTag("pin-error-text")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Assertive))
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun forgotPinIsPositionedBelowDotsAndAboveKeypad() {
        var forgotClicks = 0
        composeRule.setContent {
            DagaraTheme {
                PinScreen(
                    state = PinUiState(),
                    onDigit = {},
                    onBackspace = {},
                    onComplete = {},
                    onSwitchAccount = {},
                    onForgotPin = { forgotClicks++ },
                )
            }
        }

        val chipBounds = composeRule.onNodeWithTag("pin-user-chip").getBoundsInRoot()
        val dotsBounds = composeRule.onNodeWithTag("pin-dots-row").getBoundsInRoot()
        val forgotBounds = composeRule.onNodeWithTag("pin-forgot-link").getBoundsInRoot()
        val key1Bounds = composeRule.onNodeWithTag("pin-key-1").getBoundsInRoot()

        assertTrue(chipBounds.bottom < dotsBounds.top)
        assertTrue(forgotBounds.top >= dotsBounds.bottom)
        assertTrue(forgotBounds.bottom <= key1Bounds.top)
        composeRule.onNodeWithText("Lupa PIN?").performClick()
        assertEquals(1, forgotClicks)
    }

    @Test
    @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun tabletUsesTwoColumnLayoutWithHeroOnLeftAndKeypadOnRight() {
        composeRule.setContent {
            DagaraTheme {
                PinScreen(
                    state = PinUiState(),
                    onDigit = {},
                    onBackspace = {},
                    onComplete = {},
                    onSwitchAccount = {},
                )
            }
        }

        val chipBounds = composeRule.onNodeWithTag("pin-user-chip").getBoundsInRoot()
        val dotsBounds = composeRule.onNodeWithTag("pin-dots-row").getBoundsInRoot()
        val key1Bounds = composeRule.onNodeWithTag("pin-key-1").getBoundsInRoot()
        val key3Bounds = composeRule.onNodeWithTag("pin-key-3").getBoundsInRoot()

        assertTrue(dotsBounds.top > chipBounds.bottom)
        assertTrue(key1Bounds.left > 500.dp)
        val keypadWidth = key3Bounds.right - key1Bounds.left
        // 3 * 76dp + 2 * 32dp = 292dp
        assertTrue(keypadWidth.value in 288f..296f)
        composeRule.onNodeWithText("Catatan dagang tokomu, rapi setiap hari.").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun lockoutHidesDotsKeypadAndOldAlertWhileKeepingForgotPinAndSwitchChip() {
        var switchClicks = 0
        var forgotClicks = 0

        composeRule.setContent {
            DagaraTheme {
                PinScreen(
                    state = PinUiState(
                        userName = "budi",
                        initials = "BU",
                        error = "Terlalu banyak percobaan · 00:30",
                        isLockedOut = true,
                        lockoutSecondsRemaining = 30L,
                        lockoutTotalSeconds = 30L,
                    ),
                    onDigit = {},
                    onBackspace = {},
                    onComplete = {},
                    onSwitchAccount = { switchClicks++ },
                    onForgotPin = { forgotClicks++ },
                )
            }
        }

        composeRule.onNodeWithText("PIN terkunci").assertIsDisplayed()
        composeRule.onNodeWithText("Terlalu banyak percobaan salah.").assertIsDisplayed()
        composeRule.onNodeWithText("Coba lagi dalam").assertIsDisplayed()
        composeRule.onNodeWithText("00:30").assertIsDisplayed()
        composeRule.onNodeWithText("Terlalu banyak percobaan · 00:30").assertDoesNotExist()
        composeRule.onNodeWithTag("pin-dots-row").assertDoesNotExist()
        composeRule.onNodeWithTag("pin-key-1").assertDoesNotExist()
        composeRule.onNodeWithTag("pin-key-backspace").assertDoesNotExist()
        composeRule.onNodeWithTag("pin-back-button").assertDoesNotExist()
        composeRule.onNodeWithTag("pin-lockout-progress").assertIsDisplayed()

        composeRule.onNodeWithTag("pin-locked-forgot-link").performClick()
        assertEquals(1, forgotClicks)

        composeRule.onNodeWithTag("pin-user-chip").performClick()
        composeRule.onNodeWithTag("pin-switch-account-option").performClick()
        composeRule.onNodeWithTag("pin-switch-account-confirm").performClick()
        assertEquals(1, switchClicks)
    }

    @Test
    @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun tabletLockoutUsesTwoColumnLayoutWithCountdownOnRightAndNoDotsOrKeypad() {
        var forgotClicks = 0

        composeRule.setContent {
            DagaraTheme {
                PinScreen(
                    state = PinUiState(
                        userName = "budi",
                        initials = "BU",
                        isLockedOut = true,
                        lockoutSecondsRemaining = 26L,
                        lockoutTotalSeconds = 30L,
                    ),
                    onDigit = {},
                    onBackspace = {},
                    onComplete = {},
                    onSwitchAccount = {},
                    onForgotPin = { forgotClicks++ },
                )
            }
        }

        val chipBounds = composeRule.onNodeWithTag("pin-user-chip").getBoundsInRoot()
        val lockedPanelBounds = composeRule.onNodeWithTag("pin-locked-panel").getBoundsInRoot()

        assertTrue(lockedPanelBounds.left > 500.dp)
        assertTrue(lockedPanelBounds.top >= chipBounds.bottom)

        composeRule.onNodeWithText("Catatan dagang tokomu, rapi setiap hari.").assertIsDisplayed()
        composeRule.onNodeWithText("PIN terkunci").assertIsDisplayed()
        composeRule.onNodeWithText("Terlalu banyak percobaan salah.").assertIsDisplayed()
        composeRule.onNodeWithText("Coba lagi dalam").assertIsDisplayed()
        composeRule.onNodeWithText("00:26").assertIsDisplayed()
        composeRule.onNodeWithTag("pin-dots-row").assertDoesNotExist()
        composeRule.onNodeWithTag("pin-key-1").assertDoesNotExist()

        composeRule.onNodeWithTag("pin-locked-forgot-link").performClick()
        assertEquals(1, forgotClicks)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun lockoutLiveRegionThrottlesTalkBackToFifteenSecondIntervalsAndShowsToastOnExpiry() {
        var state by mutableStateOf(
            PinUiState(
                userName = "budi",
                initials = "BU",
                isLockedOut = true,
                lockoutSecondsRemaining = 26L,
                lockoutTotalSeconds = 30L,
            ),
        )

        composeRule.setContent {
            DagaraTheme {
                PinScreen(
                    state = state,
                    onDigit = {},
                    onBackspace = {},
                    onComplete = {},
                    onSwitchAccount = {},
                )
            }
        }

        composeRule.onNodeWithTag("pin-lockout-live-region")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
        composeRule.onNodeWithContentDescription("PIN terkunci. Coba lagi dalam 26 detik.").assertExists()

        // Detik 20 tidak kelipatan 15 -> tetap 26 detik agar TalkBack tidak spam
        state = state.copy(lockoutSecondsRemaining = 20L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("00:20").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("PIN terkunci. Coba lagi dalam 26 detik.").assertExists()

        // Kelipatan 15 (15 detik) memperbarui pengumuman TalkBack
        state = state.copy(lockoutSecondsRemaining = 15L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("00:15").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("PIN terkunci. Coba lagi dalam 15 detik.").assertExists()

        // Saat habis: kembali ke Masukkan PIN dan tampil toast "Silakan coba lagi."
        state = state.copy(isLockedOut = false, lockoutSecondsRemaining = 0L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pin-dots-row").assertIsDisplayed()
        composeRule.onNodeWithTag("pin-key-1").assertIsDisplayed()
        composeRule.onNodeWithTag("pin-locked-panel").assertDoesNotExist()
        composeRule.onNodeWithText("Silakan coba lagi.").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp-mdpi")
    fun lockoutHandlesLongUsernameSmallScreenAndLargeFontScaleCleanly() {
        composeRule.setContent {
            DagaraTheme {
                val baseDensity = LocalDensity.current
                CompositionLocalProvider(
                    LocalDensity provides Density(baseDensity.density, fontScale = 1.8f),
                ) {
                    PinScreen(
                        state = PinUiState(
                            userName = "Kasir Cabang Utama Barokah Jaya Sejahtera",
                            initials = "KC",
                            isLockedOut = true,
                            lockoutSecondsRemaining = 26L,
                        ),
                        onDigit = {},
                        onBackspace = {},
                        onComplete = {},
                        onSwitchAccount = {},
                        showBackButton = true,
                        onBackClick = {},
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
    fun wrongPinDisplaysPolicyMessageAndClearsImmediatelyOnNextDigit() {
        var nextAttemptsLeft = 4
        val fakeRepo = object : AuthRepository {
            override suspend fun login(username: String, password: String): RepositoryResult<AuthenticatedSession> =
                error("unused")

            override suspend fun unlock(pin: String): RepositoryResult<PinUnlockResult> =
                RepositoryResult.Success(PinUnlockResult.Failed(message = "PIN salah", attemptsLeft = nextAttemptsLeft))

            override suspend fun resetPinWithPassword(currentPassword: String, newPin: String): RepositoryResult<Unit> =
                error("unused")

            override suspend fun getProfile(): RepositoryResult<UserProfile> = error("unused")
            override suspend fun changeMyPassword(oldPassword: String, newPassword: String): RepositoryResult<Unit> =
                error("unused")

            override suspend fun changeMyPin(oldPin: String, newPin: String): RepositoryResult<Unit> = error("unused")
        }
        val viewModel = AuthViewModel(fakeRepo)

        composeRule.setContent {
            DagaraTheme {
                PinScreen(
                    viewModel = viewModel,
                    userName = "Pemilik Toko",
                    onUnlockSuccess = {},
                    onBackToLogin = {},
                )
            }
        }

        // Sisa 4 percobaan -> "PIN salah."
        listOf("9", "9", "9", "9", "9", "9").forEach { d ->
            composeRule.onNodeWithTag("pin-key-$d").performClick()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("PIN salah.").assertIsDisplayed()

        // Menekan angka berikutnya langsung menghapus pesan salah
        composeRule.onNodeWithTag("pin-key-1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("PIN salah.").assertDoesNotExist()
        assertEquals(UnlockState.Idle, viewModel.unlockState.value)

        // Sisa <= 2 percobaan dari kebijakan -> tampil "PIN salah. Sisa 2 percobaan."
        nextAttemptsLeft = 2
        listOf("2", "3", "4", "5", "6").forEach { d ->
            composeRule.onNodeWithTag("pin-key-$d").performClick()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("PIN salah. Sisa 2 percobaan.").assertIsDisplayed()

        // Setelah 650ms titik kembali kosong namun pesan tetap terlihat sampai angka ditekan
        composeRule.mainClock.advanceTimeBy(650L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("PIN salah. Sisa 2 percobaan.").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("0 dari 6 digit terisi").assertIsDisplayed()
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
            DagaraTheme {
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
            override suspend fun ownerLogin(request: id.dagara.app.data.remote.dto.OwnerLoginRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.AuthDataDto>> = error("unused")
            override suspend fun cashierLogin(request: id.dagara.app.data.remote.dto.CashierLoginRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.AuthDataDto>> = error("unused")
            override suspend fun getOwnerTenants(): Response<ApiEnvelope<JsonElement>> = error("unused")
            override suspend fun switchTenant(request: id.dagara.app.data.remote.dto.SwitchTenantRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.AuthDataDto>> = error("unused")
            override suspend fun logout(request: id.dagara.app.data.remote.dto.LogoutRequestDto): Response<ApiEnvelope<JsonObject>> = error("unused")
            override suspend fun logoutAll(): Response<ApiEnvelope<JsonObject>> = error("unused")
            override suspend fun getMe(): Response<ApiEnvelope<id.dagara.app.data.remote.dto.MeDataDto>> = error("unused")
            override suspend fun unlock(request: UnlockRequestDto): Response<ApiEnvelope<UnlockDataDto>> {
                unlockApiCalls++
                throw ConnectException("offline")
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
            DagaraTheme {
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
        composeRule.onNodeWithText("Terlalu banyak percobaan salah.").assertIsDisplayed()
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
            DagaraTheme {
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

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun cashierForgotPinTriggersForgotPinCallback() {
        var forgotCalls = 0
        composeRule.setContent {
            DagaraTheme {
                PinScreen(
                    state = PinUiState(
                        userName = "Rani Putri",
                        userRoleLabel = "Kasir",
                        isOwner = false,
                        initials = "RP",
                    ),
                    onDigit = {},
                    onBackspace = {},
                    onComplete = {},
                    onSwitchAccount = {},
                    onForgotPin = { forgotCalls++ },
                )
            }
        }

        composeRule.onNodeWithTag("pin-forgot-link").performClick()
        composeRule.waitForIdle()
        assertEquals(1, forgotCalls)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun backButtonHiddenByDefaultAndVisibleWhenEnabled() {
        var backClicks = 0
        var showBack by mutableStateOf(false)
        composeRule.setContent {
            DagaraTheme {
                PinScreen(
                    state = PinUiState(),
                    onDigit = {},
                    onBackspace = {},
                    onComplete = {},
                    onSwitchAccount = {},
                    showBackButton = showBack,
                    onBackClick = { backClicks++ },
                )
            }
        }

        composeRule.onNodeWithTag("pin-back-button").assertDoesNotExist()

        showBack = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pin-back-button").assertIsDisplayed()
        composeRule.onNodeWithTag("pin-back-button").performClick()
        assertEquals(1, backClicks)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun longPressBackspaceForHalfSecondClearsAllDigits() {
        var state by mutableStateOf(PinUiState(pin = "1234"))
        composeRule.setContent {
            DagaraTheme {
                PinScreen(
                    state = state,
                    onDigit = { d -> state = state.copy(pin = state.pin + d) },
                    onBackspace = { state = state.copy(pin = state.pin.dropLast(1)) },
                    onClearAll = { state = state.copy(pin = "") },
                    onComplete = {},
                    onSwitchAccount = {},
                )
            }
        }

        composeRule.onNodeWithContentDescription("4 dari 6 digit terisi").assertIsDisplayed()
        composeRule.onNodeWithTag("pin-key-backspace").performTouchInput {
            down(center)
            advanceEventTime(560L)
            up()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("0 dari 6 digit terisi").assertIsDisplayed()
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun physicalKeyboardSupportsDigitsAndBackspaceOnTablet() {
        var state by mutableStateOf(PinUiState())
        composeRule.setContent {
            DagaraTheme {
                PinScreen(
                    state = state,
                    onDigit = { d -> state = state.copy(pin = state.pin + d) },
                    onBackspace = { state = state.copy(pin = state.pin.dropLast(1)) },
                    onComplete = {},
                    onSwitchAccount = {},
                )
            }
        }

        composeRule.onRoot().performKeyInput {
            pressKey(Key.One)
            pressKey(Key.Five)
            pressKey(Key.Backspace)
            pressKey(Key.Nine)
        }
        composeRule.waitForIdle()
        assertEquals("19", state.pin)
        composeRule.onNodeWithContentDescription("2 dari 6 digit terisi").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun switchAccountDialogDisplaysLogoutGuardWarningsAndRequiresConfirmation() {
        var switchedCount = 0
        composeRule.setContent {
            DagaraTheme {
                PinScreen(
                    state = PinUiState(
                        userName = "Rani Putri",
                        userRoleLabel = "Kasir",
                        isOwner = false,
                        initials = "RP",
                        logoutGuardInfo = PinLogoutGuardInfo(
                            openCashSessionsCount = 1,
                            unsyncedDataCount = 3,
                            hasTenantIsolationData = true,
                        ),
                    ),
                    onDigit = {},
                    onBackspace = {},
                    onComplete = {},
                    onSwitchAccount = { switchedCount++ },
                )
            }
        }

        composeRule.onNodeWithTag("pin-user-chip").performClick()
        composeRule.onNodeWithText("Ganti pengguna").assertIsDisplayed()
        composeRule.onNodeWithText("Rani Putri").assertIsDisplayed()
        composeRule.onNodeWithText("Kasir").assertIsDisplayed()

        composeRule.onNodeWithTag("pin-switch-account-option").performClick()
        composeRule.onNodeWithText("Keluar dan masuk dengan akun lain?").assertIsDisplayed()
        composeRule.onNodeWithText("1 shift kasir yang sedang terbuka", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Ada 3 data belum terkirim", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Data usaha ini tetap terpisah", substring = true).assertIsDisplayed()

        composeRule.onNodeWithTag("pin-switch-account-cancel").performClick()
        composeRule.onNodeWithText("Keluar dan masuk dengan akun lain?").assertDoesNotExist()
        assertEquals(0, switchedCount)

        composeRule.onNodeWithTag("pin-user-chip").performClick()
        composeRule.onNodeWithTag("pin-switch-account-option").performClick()
        composeRule.onNodeWithTag("pin-switch-account-confirm").performClick()
        assertEquals(1, switchedCount)
    }
}
