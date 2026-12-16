package id.dagara.app.ui.auth

import android.app.Application
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import id.dagara.app.data.model.AuthenticatedSession
import id.dagara.app.data.model.UserProfile
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.repository.AuthRepository
import id.dagara.app.data.repository.ForgotPinChallenge
import id.dagara.app.data.repository.PinResetVerification
import id.dagara.app.data.repository.PinUnlockResult
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.theme.DagaraTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class ForgotPinBehaviorTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun ownerForgotPinFlowCompletesAndReturnsToPinWithToast() {
        val repo = UiStubForgotPinRepository(
            forgotResult = RepositoryResult.Success(
                ForgotPinChallenge(maskedEmail = "h•••@usaha.id", recipient = "SELF", resendAfterSeconds = 59)
            )
        )
        val authVm = AuthViewModel(repo)
        val forgotVm = ForgotPinViewModel(repo, isOnlineProvider = { true })
        var onResetScreen by mutableStateOf(false)

        composeRule.setContent {
            val forgotState by forgotVm.uiState.collectAsState()
            val entryState by forgotVm.entryState.collectAsState()
            LaunchedEffect(forgotState.shouldNavigateToResetScreen) {
                if (forgotState.shouldNavigateToResetScreen) {
                    forgotVm.consumeNavigationToResetScreen()
                    onResetScreen = true
                }
            }
            DagaraTheme {
                if (onResetScreen) {
                    ResetPinScreen(
                        viewModel = forgotVm,
                        onResetSuccess = {
                            authVm.notifyPinResetSuccess()
                            forgotVm.resetState()
                            onResetScreen = false
                        },
                        onBackToPin = {
                            forgotVm.cancelFlow()
                            onResetScreen = false
                        },
                    )
                } else {
                    PinScreen(
                        viewModel = authVm,
                        userName = "Hendra Wijaya",
                        userRoleLabel = "Pemilik",
                        isOwner = true,
                        forgotPinEntryState = entryState,
                        onConsumeForgotPinNotice = forgotVm::consumeEntryNotice,
                        onUnlockSuccess = {},
                        onBackToLogin = {},
                        onForgotPin = { forgotVm.requestStartForgotPin() },
                    )
                }
            }
        }

        // Tap Lupa PIN? directly calls /pin/forgot and opens Step 1
        composeRule.onNodeWithTag("pin-forgot-link").performClick()
        composeRule.waitForIdle()
        assertEquals(1, repo.forgotCalls)
        assertTrue(onResetScreen)

        composeRule.onNodeWithText("Langkah 1 dari 2").assertIsDisplayed()
        composeRule.onNodeWithText("Masukkan kode").assertIsDisplayed()
        composeRule.onNodeWithText("Dikirim ke h•••@usaha.id.").assertIsDisplayed()
        composeRule.onNodeWithText("Kirim ulang kode dalam 0:59").assertIsDisplayed()
        composeRule.onNodeWithTag("pin-back-button").assertDoesNotExist()
        composeRule.onNodeWithTag("pin-user-chip").assertDoesNotExist()

        // Enter 6 digits -> auto-verifies via /pin/verify-code and advances to Step 2
        composeRule.onNodeWithTag("forgot-pin-otp-0").performTextInput("246810")
        composeRule.waitForIdle()
        assertEquals(1, repo.verifyCalls)
        assertEquals("246810", repo.lastVerifiedCode)

        composeRule.onNodeWithText("Langkah 2 dari 2").assertIsDisplayed()
        composeRule.onNodeWithText("Buat PIN baru").assertIsDisplayed()
        composeRule.onNodeWithText("6 angka yang mudah kamu ingat.").assertIsDisplayed()
        composeRule.onNodeWithText("Tampilkan").assertIsDisplayed()

        // Toggle visibility changes label to Sembunyikan
        composeRule.onNodeWithTag("forgot-pin-toggle-visibility").performClick()
        composeRule.onNodeWithText("Sembunyikan").assertIsDisplayed()

        // Typing 6 digits into PIN baru moves focus to first box of Ulangi PIN baru
        composeRule.onNodeWithTag("forgot-pin-new-0").performTextInput("246810")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("forgot-pin-confirm-0").assertIsFocused()

        // Mismatch shows "PIN tidak sama."
        composeRule.onNodeWithTag("forgot-pin-confirm-0").performTextInput("246819")
        composeRule.onNodeWithTag("forgot-pin-submit").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("PIN tidak sama.").assertIsDisplayed()
        assertEquals(0, repo.resetCalls)

        // Matching strong PIN saves and returns to PinScreen with toast "PIN baru tersimpan."
        composeRule.onNodeWithTag("forgot-pin-confirm-0").performTextInput("246810")
        composeRule.onNodeWithTag("forgot-pin-submit").performClick()
        composeRule.waitForIdle()
        assertEquals(1, repo.resetCalls)
        assertEquals("246810", repo.lastNewPin)
        assertFalse(onResetScreen)
        composeRule.onNodeWithText("Masukkan PIN").assertIsDisplayed()
        composeRule.onNodeWithText("PIN baru tersimpan.").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun cashierStep1DisplaysOwnerMaskedEmailNoticeAndMapsCodeErrors() {
        val repo = UiStubForgotPinRepository(
            forgotResult = RepositoryResult.Success(
                ForgotPinChallenge(maskedEmail = "h•••@usaha.id", recipient = "OWNER", resendAfterSeconds = 0)
            )
        )
        val forgotVm = ForgotPinViewModel(repo, isOnlineProvider = { true })
        forgotVm.requestStartForgotPin()
        composeRule.waitForIdle()

        composeRule.setContent {
            DagaraTheme {
                ResetPinScreen(
                    viewModel = forgotVm,
                    onResetSuccess = {},
                    onBackToPin = {},
                )
            }
        }

        composeRule.onNodeWithText("Dikirim ke email pemilik, h•••@usaha.id. Minta kodenya ke pemilik.").assertIsDisplayed()
        composeRule.onNodeWithTag("forgot-pin-resend-button").assertIsDisplayed()

        // PIN_RESET_CODE_INVALID
        repo.verifyResult = RepositoryResult.Error(ApiErrorCodes.PIN_RESET_CODE_INVALID, "invalid")
        composeRule.onNodeWithTag("forgot-pin-otp-0").performTextInput("111222")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Kode salah. Periksa lagi emailmu.").assertIsDisplayed()

        // PIN_RESET_CODE_EXPIRED
        repo.verifyResult = RepositoryResult.Error(ApiErrorCodes.PIN_RESET_CODE_EXPIRED, "expired")
        composeRule.onNodeWithTag("forgot-pin-otp-0").performTextInput("246810")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Kode sudah kedaluwarsa. Kirim ulang kode.").assertIsDisplayed()

        // PIN_RESET_CODE_EXHAUSTED
        repo.verifyResult = RepositoryResult.Error(ApiErrorCodes.PIN_RESET_CODE_EXHAUSTED, "exhausted")
        composeRule.onNodeWithTag("forgot-pin-code-submit").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Kode sudah terlalu sering salah. Kirim ulang kode.").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun offlineAndLockedBackToCountdownWorkAsSpecified() {
        val repo = UiStubForgotPinRepository(
            forgotResult = RepositoryResult.Success(
                ForgotPinChallenge(maskedEmail = "h•••@usaha.id", recipient = "OWNER", resendAfterSeconds = 59)
            )
        )
        var online by mutableStateOf(false)
        val forgotVm = ForgotPinViewModel(repo, isOnlineProvider = { online })
        var onResetScreen by mutableStateOf(false)
        var lockedOut by mutableStateOf(true)

        composeRule.setContent {
            val forgotState by forgotVm.uiState.collectAsState()
            val entryState by forgotVm.entryState.collectAsState()
            LaunchedEffect(forgotState.shouldNavigateToResetScreen) {
                if (forgotState.shouldNavigateToResetScreen) {
                    forgotVm.consumeNavigationToResetScreen()
                    onResetScreen = true
                }
            }
            DagaraTheme {
                if (onResetScreen) {
                    ResetPinScreen(
                        viewModel = forgotVm,
                        onResetSuccess = {},
                        onBackToPin = {
                            forgotVm.cancelFlow()
                            onResetScreen = false
                        },
                    )
                } else {
                    PinScreen(
                        state = PinUiState(
                            userName = "Sari Lestari",
                            userRoleLabel = "Kasir",
                            isOwner = false,
                            initials = "SL",
                            isLockedOut = lockedOut,
                            lockoutSecondsRemaining = 42L,
                            lockoutTotalSeconds = 60L,
                            isSendingForgotPin = entryState.isRequestingCode,
                            forgotPinCooldownSeconds = entryState.cooldownRemainingSeconds.toLong(),
                        ),
                        onDigit = {},
                        onBackspace = {},
                        onComplete = {},
                        onSwitchAccount = {},
                        onForgotPin = { forgotVm.requestStartForgotPin(isOnline = online) },
                        externalNotice = entryState.noticeMessage,
                        externalNoticeKey = "${entryState.noticeId}:${entryState.noticeMessage}",
                        onConsumeExternalNotice = forgotVm::consumeEntryNotice,
                    )
                }
            }
        }

        // Offline from PIN terkunci: does not call server, displays internet notice, stays on countdown
        composeRule.onNodeWithTag("pin-locked-forgot-link").performClick()
        composeRule.waitForIdle()
        assertEquals(0, repo.forgotCalls)
        assertFalse(onResetScreen)
        composeRule.onNodeWithText("PIN terkunci").assertIsDisplayed()
        composeRule.onNodeWithText("00:42").assertIsDisplayed()
        composeRule.onNodeWithText(ForgotPinValidatorAndErrorMapper.FAILURE_OFFLINE).assertIsDisplayed()

        // Online: enters Step 1, then tapping "Kembali ke PIN" returns to countdown 00:42
        online = true
        composeRule.onNodeWithTag("pin-locked-forgot-link").performClick()
        composeRule.waitForIdle()
        assertEquals(1, repo.forgotCalls)
        assertTrue(onResetScreen)

        composeRule.onNodeWithTag("forgot-pin-back").performClick()
        composeRule.waitForIdle()
        assertFalse(onResetScreen)
        composeRule.onNodeWithText("PIN terkunci").assertIsDisplayed()
        composeRule.onNodeWithText("00:42").assertIsDisplayed()
    }
}

private class UiStubForgotPinRepository(
    var forgotResult: RepositoryResult<ForgotPinChallenge>,
    var verifyResult: RepositoryResult<PinResetVerification> = RepositoryResult.Success(PinResetVerification("rst-1")),
    var resetResult: RepositoryResult<Unit> = RepositoryResult.Success(Unit),
) : AuthRepository {
    var forgotCalls = 0
    var verifyCalls = 0
    var resetCalls = 0
    var lastVerifiedCode: String? = null
    var lastNewPin: String? = null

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
        lastVerifiedCode = code
        return verifyResult
    }

    override suspend fun resetPinWithCode(resetToken: String, newPin: String): RepositoryResult<Unit> {
        resetCalls++
        lastNewPin = newPin
        return resetResult
    }
}
