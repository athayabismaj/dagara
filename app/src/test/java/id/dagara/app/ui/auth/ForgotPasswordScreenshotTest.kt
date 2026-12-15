package id.dagara.app.ui.auth

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.ui.theme.DagaraTheme
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class ForgotPasswordScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun capture(
        name: String,
        advanceMs: Long = 0L,
        state: ForgotPasswordUiState,
    ) {
        composeRule.setContent {
            DagaraTheme {
                ForgotPasswordContent(
                    state = state,
                    onEmailChanged = {},
                    onSubmitEmail = {},
                    onCodeDigitsChanged = {},
                    onSubmitCode = {},
                    onChangeEmailClick = {},
                    onResendCode = {},
                    onNewPasswordChanged = {},
                    onConfirmPasswordChanged = {},
                    onSubmitNewPassword = {},
                    onBackToLogin = {},
                )
            }
        }
        if (advanceMs > 0L) {
            composeRule.mainClock.advanceTimeBy(advanceMs)
        }
        val output = File("build/roborazzi/$name.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
        )
    }

    // --- Langkah 1 (Email): HP, Tablet Tegak, Tablet Mendatar, Terang & Gelap, semua status ---

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureStep1HpBiasa() = capture(
        name = "lupa1_hp_biasa",
        state = ForgotPasswordUiState(step = ForgotPasswordStep.EMAIL),
    )

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureStep1HpSalahIsi() = capture(
        name = "lupa1_hp_salah_isi",
        state = ForgotPasswordUiState(
            step = ForgotPasswordStep.EMAIL,
            email = "owner@usaha",
            emailError = ForgotPasswordValidatorAndErrorMapper.ERROR_INVALID_EMAIL,
        ),
    )

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureStep1HpGagal() = capture(
        name = "lupa1_hp_gagal",
        advanceMs = 200L,
        state = ForgotPasswordUiState(
            step = ForgotPasswordStep.EMAIL,
            email = "owner@usaha.id",
            failureMessage = ForgotPasswordValidatorAndErrorMapper.FAILURE_SEND_CODE,
        ),
    )

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureStep1HpMemuat() = capture(
        name = "lupa1_hp_memuat",
        state = ForgotPasswordUiState(
            step = ForgotPasswordStep.EMAIL,
            email = "owner@usaha.id",
            isLoading = true,
        ),
    )

    @Test
    @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun captureStep1HpGelap() = capture(
        name = "lupa1_hp_gelap",
        state = ForgotPasswordUiState(step = ForgotPasswordStep.EMAIL, email = "owner@usaha.id"),
    )

    @Test
    @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun captureStep1TabletTegak() = capture(
        name = "lupa1_tablet_tegak",
        state = ForgotPasswordUiState(step = ForgotPasswordStep.EMAIL, email = "owner@usaha.id"),
    )

    @Test
    @Config(qualifiers = "w1180dp-h820dp-night-mdpi")
    fun captureStep1TabletMendatarGelap() = capture(
        name = "lupa1_tablet_mendatar_gelap",
        state = ForgotPasswordUiState(step = ForgotPasswordStep.EMAIL, email = "owner@usaha.id"),
    )

    // --- Langkah 2 (Kode 6 angka): HP & Tablet, Terang & Gelap, semua status ---

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureStep2HpBiasa() = capture(
        name = "lupa2_hp_biasa",
        state = ForgotPasswordUiState(
            step = ForgotPasswordStep.CODE,
            email = "owner@usaha.id",
            codeDigits = listOf("4", "8", "2", "", "", ""),
            resendRemainingSeconds = 59,
        ),
    )

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureStep2HpSalahIsi() = capture(
        name = "lupa2_hp_salah_isi",
        state = ForgotPasswordUiState(
            step = ForgotPasswordStep.CODE,
            email = "owner@usaha.id",
            codeDigits = listOf("4", "8", "2", "9", "1", "3"),
            codeError = ForgotPasswordValidatorAndErrorMapper.ERROR_CODE_INVALID_OR_EXPIRED,
            resendRemainingSeconds = 0,
        ),
    )

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureStep2HpGagal() = capture(
        name = "lupa2_hp_gagal",
        advanceMs = 200L,
        state = ForgotPasswordUiState(
            step = ForgotPasswordStep.CODE,
            email = "owner@usaha.id",
            codeDigits = listOf("4", "8", "2", "9", "1", "3"),
            failureMessage = ForgotPasswordValidatorAndErrorMapper.FAILURE_SEND_CODE,
            resendRemainingSeconds = 0,
        ),
    )

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureStep2HpMemuat() = capture(
        name = "lupa2_hp_memuat",
        state = ForgotPasswordUiState(
            step = ForgotPasswordStep.CODE,
            email = "owner@usaha.id",
            codeDigits = listOf("4", "8", "2", "9", "1", "6"),
            isLoading = true,
            resendRemainingSeconds = 42,
        ),
    )

    @Test
    @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun captureStep2HpGelap() = capture(
        name = "lupa2_hp_gelap",
        state = ForgotPasswordUiState(
            step = ForgotPasswordStep.CODE,
            email = "owner@usaha.id",
            codeDigits = listOf("4", "8", "2", "9", "1", "6"),
            resendRemainingSeconds = 59,
        ),
    )

    @Test
    @Config(qualifiers = "w820dp-h1180dp-night-mdpi")
    fun captureStep2TabletTegakGelap() = capture(
        name = "lupa2_tablet_tegak_gelap",
        state = ForgotPasswordUiState(
            step = ForgotPasswordStep.CODE,
            email = "owner@usaha.id",
            codeDigits = listOf("4", "8", "2", "", "", ""),
            resendRemainingSeconds = 59,
        ),
    )

    @Test
    @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun captureStep2TabletMendatar() = capture(
        name = "lupa2_tablet_mendatar",
        state = ForgotPasswordUiState(
            step = ForgotPasswordStep.CODE,
            email = "owner@usaha.id",
            codeDigits = listOf("4", "8", "2", "", "", ""),
            resendRemainingSeconds = 59,
        ),
    )

    // --- Langkah 3 (Kata sandi baru): HP & Tablet, Terang & Gelap, semua status ---

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureStep3HpBiasa() = capture(
        name = "lupa3_hp_biasa",
        state = ForgotPasswordUiState(
            step = ForgotPasswordStep.NEW_PASSWORD,
            email = "owner@usaha.id",
            newPassword = "Tokoku2026",
            confirmPassword = "Tokoku2026",
        ),
    )

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureStep3HpSalahIsi() = capture(
        name = "lupa3_hp_salah_isi",
        state = ForgotPasswordUiState(
            step = ForgotPasswordStep.NEW_PASSWORD,
            email = "owner@usaha.id",
            newPassword = "toko",
            confirmPassword = "toko1",
            newPasswordError = ForgotPasswordValidatorAndErrorMapper.ERROR_PASSWORD_MIN,
            confirmPasswordError = ForgotPasswordValidatorAndErrorMapper.ERROR_PASSWORD_MISMATCH,
        ),
    )

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureStep3HpGagal() = capture(
        name = "lupa3_hp_gagal",
        advanceMs = 200L,
        state = ForgotPasswordUiState(
            step = ForgotPasswordStep.NEW_PASSWORD,
            email = "owner@usaha.id",
            newPassword = "Tokoku2026",
            confirmPassword = "Tokoku2026",
            failureMessage = ForgotPasswordValidatorAndErrorMapper.FAILURE_SAVE_PASSWORD,
        ),
    )

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureStep3HpMemuat() = capture(
        name = "lupa3_hp_memuat",
        state = ForgotPasswordUiState(
            step = ForgotPasswordStep.NEW_PASSWORD,
            email = "owner@usaha.id",
            newPassword = "Tokoku2026",
            confirmPassword = "Tokoku2026",
            isLoading = true,
        ),
    )

    @Test
    @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun captureStep3HpGelap() = capture(
        name = "lupa3_hp_gelap",
        state = ForgotPasswordUiState(
            step = ForgotPasswordStep.NEW_PASSWORD,
            email = "owner@usaha.id",
            newPassword = "Tokoku2026",
            confirmPassword = "Tokoku2026",
        ),
    )

    @Test
    @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun captureStep3TabletTegak() = capture(
        name = "lupa3_tablet_tegak",
        state = ForgotPasswordUiState(
            step = ForgotPasswordStep.NEW_PASSWORD,
            email = "owner@usaha.id",
            newPassword = "Tokoku2026",
            confirmPassword = "Tokoku2026",
        ),
    )

    @Test
    @Config(qualifiers = "w1180dp-h820dp-night-mdpi")
    fun captureStep3TabletMendatarGelap() = capture(
        name = "lupa3_tablet_mendatar_gelap",
        state = ForgotPasswordUiState(
            step = ForgotPasswordStep.NEW_PASSWORD,
            email = "owner@usaha.id",
            newPassword = "Tokoku2026",
            confirmPassword = "Tokoku2026",
        ),
    )
}
