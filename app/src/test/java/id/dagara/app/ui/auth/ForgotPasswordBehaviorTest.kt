package id.dagara.app.ui.auth

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.model.AuthenticatedSession
import id.dagara.app.data.model.UserProfile
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.repository.AuthRepository
import id.dagara.app.data.repository.PinUnlockResult
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.components.notifications.LocalNotifCenter
import id.dagara.app.ui.components.notifications.NotifCenter
import id.dagara.app.ui.theme.DagaraTheme
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h844dp-mdpi")
class ForgotPasswordBehaviorTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun resetCodeInvalidFromStep3BouncesToStep2HighlightsAllSixBoxesRedAndPreservesTypedPasswords() {
        val repo = ProgrammableBehaviorAuthRepository()
        val viewModel = AuthViewModel(repo)
        viewModel.startForgotPasswordFlow("owner@usaha.id")
        var backToLoginCalled = false

        composeRule.setContent {
            DagaraTheme {
                ForgotPasswordScreen(
                    viewModel = viewModel,
                    onBackToLogin = { backToLoginCalled = true },
                )
            }
        }

        // Langkah 1 -> Langkah 2
        composeRule.onNodeWithTag("forgot-password-request-otp").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Langkah 2 dari 3").assertIsDisplayed()

        // Isi 6 digit -> otomatis pindah ke Langkah 3
        listOf("1", "1", "1", "1", "1", "1").forEachIndexed { index, digit ->
            composeRule.onNodeWithTag("forgot-password-otp-$index").performTextInput(digit)
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Langkah 3 dari 3").assertIsDisplayed()

        // Ketik sandi baru lalu server balas RESET_CODE_INVALID
        composeRule.onNodeWithTag("forgot-password-new").performTextInput("Rahasia123")
        composeRule.onNodeWithTag("forgot-password-confirm").performTextInput("Rahasia123")
        repo.resetResult = RepositoryResult.Error(
            code = ApiErrorCodes.RESET_CODE_INVALID,
            message = "Kode salah",
        )
        composeRule.onNodeWithTag("forgot-password-reset-submit").performClick()
        composeRule.waitForIdle()

        // Kembali ke Langkah 2 dengan seluruh 6 kotak berstatus error merah & pesan sesuai spec
        composeRule.onNodeWithText("Langkah 2 dari 3").assertIsDisplayed()
        composeRule.onNodeWithTag("forgot-password-otp-error").assertIsDisplayed()
        composeRule.onNodeWithText(ForgotPasswordValidatorAndErrorMapper.ERROR_CODE_INVALID_OR_EXPIRED)
            .assertIsDisplayed()
        for (index in 0 until 6) {
            composeRule.onNodeWithTag("forgot-password-otp-$index")
                .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Error))
        }

        // Ganti kode dengan yang valid lewat UI (paste 6 angka di kotak pertama -> lanjut otomatis ke Langkah 3)
        // dan pastikan sandi sebelumnya masih tersimpan di memori
        repo.resetResult = RepositoryResult.Success(Unit)
        composeRule.onNodeWithTag("forgot-password-otp-0").performTextReplacement("482916")
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Langkah 3 dari 3").assertIsDisplayed()
        composeRule.onNodeWithTag("forgot-password-reset-submit").performClick()
        composeRule.waitForIdle()

        assertTrue(backToLoginCalled)
        assertEquals(1, repo.resetCalls.count { it.code == "482916" && it.newPassword == "Rahasia123" })
    }

    @Test
    fun resendCooldownAllowsResendAfterTimerClearsBoxesAndRestartsCountdown() {
        var fakeElapsedMillis = 1_000L
        val repo = ProgrammableBehaviorAuthRepository()
        val viewModel = AuthViewModel(
            authRepository = repo,
            tickIntervalMillis = 1_000L,
            elapsedRealtimeMillis = { fakeElapsedMillis },
        )
        viewModel.startForgotPasswordFlow("owner@usaha.id")

        composeRule.setContent {
            DagaraTheme {
                ForgotPasswordScreen(
                    viewModel = viewModel,
                    onBackToLogin = {},
                )
            }
        }

        composeRule.onNodeWithTag("forgot-password-request-otp").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("forgot-password-resend-countdown").assertIsDisplayed()
        composeRule.onNodeWithText("Kirim ulang kode dalam 0:59").assertIsDisplayed()

        // Isi sebagian kotak sebelum mengirim ulang
        composeRule.onNodeWithTag("forgot-password-otp-0").performTextInput("4")
        composeRule.onNodeWithTag("forgot-password-otp-1").performTextInput("8")
        composeRule.waitForIdle()

        // Majukan waktu melampaui 59 detik agar tombol "Kirim ulang" muncul
        fakeElapsedMillis += 60_000L
        shadowOf(android.os.Looper.getMainLooper()).idleFor(1_100L, TimeUnit.MILLISECONDS)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("forgot-password-resend-button").assertIsDisplayed()
        composeRule.onNodeWithTag("forgot-password-resend-button").performClick()
        composeRule.waitForIdle()

        assertEquals(2, repo.forgotCalls.size)
        assertEquals(listOf("", "", "", "", "", ""), viewModel.forgotPasswordState.value.codeDigits)
        composeRule.onNodeWithTag("forgot-password-resend-countdown").assertIsDisplayed()
        composeRule.onNodeWithText("Kirim ulang kode dalam 0:59").assertIsDisplayed()
    }

    @Test
    fun eightCharPasswordWithoutDigitsDisplaysFairMeterSuggestionWithoutBlockingSubmit() {
        val repo = ProgrammableBehaviorAuthRepository()
        val viewModel = AuthViewModel(repo)
        viewModel.startForgotPasswordFlow("owner@usaha.id")
        var backToLoginCalled = false

        composeRule.setContent {
            DagaraTheme {
                ForgotPasswordScreen(
                    viewModel = viewModel,
                    onBackToLogin = { backToLoginCalled = true },
                )
            }
        }

        composeRule.onNodeWithTag("forgot-password-request-otp").performClick()
        composeRule.waitForIdle()
        viewModel.onForgotCodeDigitsChanged(listOf("4", "8", "2", "9", "1", "6"))
        composeRule.onNodeWithTag("forgot-password-code-submit").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("forgot-password-new").performTextInput("katasandi")
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("forgot-password-strength-meter").assertIsDisplayed()
        composeRule.onNodeWithTag("forgot-password-strength-label").assertTextEquals("Cukup")
        composeRule.onNodeWithTag("forgot-password-strength-tip").assertIsDisplayed()

        composeRule.onNodeWithTag("forgot-password-confirm").performTextInput("katasandi")
        composeRule.onNodeWithTag("forgot-password-reset-submit").performClick()
        composeRule.waitForIdle()

        assertTrue(backToLoginCalled)
        assertEquals(listOf(ResetCall("owner@usaha.id", "482916", "katasandi")), repo.resetCalls)
    }

    @Test
    fun completingPasswordResetReturnsToLoginAndPostsNotif() {
        val repo = ProgrammableBehaviorAuthRepository()
        val viewModel = AuthViewModel(repo)
        viewModel.startForgotPasswordFlow("owner@usaha.id")

        val center = NotifCenter(CoroutineScope(Dispatchers.Unconfined))

        composeRule.setContent {
            CompositionLocalProvider(LocalNotifCenter provides center) { DagaraTheme {
                var showForgot by remember { mutableStateOf(true) }
                if (showForgot) {
                    ForgotPasswordScreen(
                        viewModel = viewModel,
                        onBackToLogin = {
                            viewModel.resetForgotPasswordState()
                            showForgot = false
                        },
                    )
                } else {
                    LoginScreen(
                        viewModel = viewModel,
                        onLoginSuccess = { _, _ -> },
                        onNavigateToForgotPassword = {},
                    )
                }
            } }
        }

        composeRule.onNodeWithTag("forgot-password-request-otp").performClick()
        composeRule.waitForIdle()
        viewModel.onForgotCodeDigitsChanged(listOf("4", "8", "2", "9", "1", "6"))
        composeRule.onNodeWithTag("forgot-password-code-submit").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("forgot-password-new").performTextInput("Rahasia123")
        composeRule.onNodeWithTag("forgot-password-confirm").performTextInput("Rahasia123")
        composeRule.onNodeWithText("Setelah diganti, HP lain harus masuk lagi.").assertIsDisplayed()
        composeRule.onNodeWithTag("forgot-password-reset-submit").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("login-submit-button").assertIsDisplayed()
        assertEquals(PASSWORD_CHANGED_NOTIF, center.current.value?.notif)
    }
}

private data class ResetCall(
    val email: String,
    val code: String,
    val newPassword: String,
)

private class ProgrammableBehaviorAuthRepository : AuthRepository {
    val forgotCalls = mutableListOf<String>()
    val resetCalls = mutableListOf<ResetCall>()
    var forgotResult: RepositoryResult<String> = RepositoryResult.Success("Jika email terdaftar, kode dikirim.")
    var resetResult: RepositoryResult<Unit> = RepositoryResult.Success(Unit)

    override suspend fun login(username: String, password: String): RepositoryResult<AuthenticatedSession> =
        RepositoryResult.Error(code = "UNIMPLEMENTED", message = "unused")

    override suspend fun forgotPassword(email: String): RepositoryResult<String> {
        forgotCalls += email
        return forgotResult
    }

    override suspend fun resetPasswordWithOtp(
        email: String,
        code: String,
        newPassword: String,
    ): RepositoryResult<Unit> {
        resetCalls += ResetCall(email = email, code = code, newPassword = newPassword)
        return resetResult
    }

    override suspend fun unlock(pin: String): RepositoryResult<PinUnlockResult> = error("unused")
    override suspend fun resetPinWithPassword(currentPassword: String, newPin: String): RepositoryResult<Unit> =
        error("unused")
    override suspend fun getProfile(): RepositoryResult<UserProfile> = error("unused")
    override suspend fun changeMyPassword(oldPassword: String, newPassword: String): RepositoryResult<Unit> =
        error("unused")
    override suspend fun changeMyPin(oldPin: String, newPin: String): RepositoryResult<Unit> = error("unused")
}
