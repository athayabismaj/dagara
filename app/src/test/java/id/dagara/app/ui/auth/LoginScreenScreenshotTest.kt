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
class LoginScreenScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun capture(name: String, advanceMs: Long = 0L, content: @androidx.compose.runtime.Composable () -> Unit) {
        composeRule.setContent { content() }
        if (advanceMs > 0L) {
            composeRule.mainClock.advanceTimeBy(advanceMs)
        }
        val output = File("build/roborazzi/$name.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
        )
    }

    // --- HP (< 600dp) ---

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureHpBiasa() = capture("login_hp_biasa") {
        DagaraTheme {
            LoginContent(
                state = LoginUiState(loginMode = LoginMode.CASHIER, initialTenantCode = "demo"),
                onLogin = { _, _ -> },
                onForgot = {},
            )
        }
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureHpSalahIsi() = capture("login_hp_salah_isi") {
        DagaraTheme {
            LoginContent(
                state = LoginUiState(
                    loginMode = LoginMode.OWNER,
                    initialUsername = "owner@usaha",
                    initialPassword = "",
                    usernameError = LoginValidatorAndErrorMapper.ERROR_INVALID_EMAIL,
                    passwordError = LoginValidatorAndErrorMapper.ERROR_REQUIRED,
                ),
                onLogin = { _, _ -> },
                onForgot = {},
            )
        }
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureHpGagal() = capture("login_hp_gagal", advanceMs = 200L) {
        DagaraTheme {
            LoginContent(
                state = LoginUiState(
                    loginMode = LoginMode.OWNER,
                    initialUsername = "owner@usaha.id",
                    initialPassword = "salah",
                    failureMessage = LoginValidatorAndErrorMapper.FAILURE_OWNER_CREDENTIALS,
                ),
                onLogin = { _, _ -> },
                onForgot = {},
            )
        }
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureHpMemuat() = capture("login_hp_memuat") {
        DagaraTheme {
            LoginContent(
                state = LoginUiState(
                    loginMode = LoginMode.OWNER,
                    initialUsername = "owner@usaha.id",
                    initialPassword = "rahasia123",
                    isLoading = true,
                ),
                onLogin = { _, _ -> },
                onForgot = {},
            )
        }
    }

    // --- Tablet Tegak (>= 600dp, portrait) ---

    @Test
    @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun captureTabletTegakBiasa() = capture("login_tablet_tegak_biasa") {
        DagaraTheme {
            LoginContent(
                state = LoginUiState(loginMode = LoginMode.OWNER),
                onLogin = { _, _ -> },
                onForgot = {},
            )
        }
    }

    @Test
    @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun captureTabletTegakSalahIsi() = capture("login_tablet_tegak_salah_isi") {
        DagaraTheme {
            LoginContent(
                state = LoginUiState(
                    loginMode = LoginMode.CASHIER,
                    initialTenantCode = "",
                    initialUsername = "kasir1",
                    initialPassword = "",
                    tenantCodeError = LoginValidatorAndErrorMapper.ERROR_REQUIRED,
                    passwordError = LoginValidatorAndErrorMapper.ERROR_REQUIRED,
                ),
                onLogin = { _, _ -> },
                onForgot = {},
            )
        }
    }

    @Test
    @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun captureTabletTegakGagal() = capture("login_tablet_tegak_gagal", advanceMs = 200L) {
        DagaraTheme {
            LoginContent(
                state = LoginUiState(
                    loginMode = LoginMode.CASHIER,
                    initialTenantCode = "demo",
                    initialUsername = "kasir1",
                    initialPassword = "salah",
                    failureMessage = LoginValidatorAndErrorMapper.FAILURE_CASHIER_CREDENTIALS,
                ),
                onLogin = { _, _ -> },
                onForgot = {},
            )
        }
    }

    @Test
    @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun captureTabletTegakMemuat() = capture("login_tablet_tegak_memuat") {
        DagaraTheme {
            LoginContent(
                state = LoginUiState(
                    loginMode = LoginMode.CASHIER,
                    initialTenantCode = "demo",
                    initialUsername = "kasir1",
                    initialPassword = "rahasia123",
                    isLoading = true,
                ),
                onLogin = { _, _ -> },
                onForgot = {},
            )
        }
    }

    // --- Tablet Mendatar (>= 600dp, landscape) ---

    @Test
    @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun captureTabletMendatarBiasa() = capture("login_tablet_mendatar_biasa") {
        DagaraTheme {
            LoginContent(
                state = LoginUiState(loginMode = LoginMode.OWNER),
                onLogin = { _, _ -> },
                onForgot = {},
            )
        }
    }

    @Test
    @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun captureTabletMendatarSalahIsi() = capture("login_tablet_mendatar_salah_isi") {
        DagaraTheme {
            LoginContent(
                state = LoginUiState(
                    loginMode = LoginMode.OWNER,
                    initialUsername = "owner@usaha",
                    initialPassword = "",
                    usernameError = LoginValidatorAndErrorMapper.ERROR_INVALID_EMAIL,
                    passwordError = LoginValidatorAndErrorMapper.ERROR_REQUIRED,
                ),
                onLogin = { _, _ -> },
                onForgot = {},
            )
        }
    }

    @Test
    @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun captureTabletMendatarGagal() = capture("login_tablet_mendatar_gagal", advanceMs = 200L) {
        DagaraTheme {
            LoginContent(
                state = LoginUiState(
                    loginMode = LoginMode.OWNER,
                    initialUsername = "owner@usaha.id",
                    initialPassword = "salah",
                    failureMessage = LoginValidatorAndErrorMapper.FAILURE_OWNER_CREDENTIALS,
                ),
                onLogin = { _, _ -> },
                onForgot = {},
            )
        }
    }

    @Test
    @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun captureTabletMendatarMemuat() = capture("login_tablet_mendatar_memuat") {
        DagaraTheme {
            LoginContent(
                state = LoginUiState(
                    loginMode = LoginMode.OWNER,
                    initialUsername = "owner@usaha.id",
                    initialPassword = "rahasia123",
                    isLoading = true,
                ),
                onLogin = { _, _ -> },
                onForgot = {},
            )
        }
    }

    // --- Dark mode (system night theme) & Forgot Password ---

    @Test
    @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun captureHpDarkTheme() = capture("login_hp_gelap") {
        DagaraTheme {
            LoginContent(
                state = LoginUiState(loginMode = LoginMode.CASHIER, initialTenantCode = "demo"),
                onLogin = { _, _ -> },
                onForgot = {},
            )
        }
    }

    @Test
    @Config(qualifiers = "w820dp-h1180dp-night-mdpi")
    fun captureTabletTegakDarkTheme() = capture("login_tablet_tegak_gelap") {
        DagaraTheme {
            LoginContent(
                state = LoginUiState(loginMode = LoginMode.OWNER),
                onLogin = { _, _ -> },
                onForgot = {},
            )
        }
    }

    @Test
    @Config(qualifiers = "w1180dp-h820dp-night-mdpi")
    fun captureTabletMendatarDarkTheme() = capture("login_tablet_mendatar_gelap") {
        DagaraTheme {
            LoginContent(
                state = LoginUiState(loginMode = LoginMode.OWNER),
                onLogin = { _, _ -> },
                onForgot = {},
            )
        }
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureForgotPasswordHp() = capture("forgot_password_hp") {
        DagaraTheme {
            ForgotPasswordContent(
                state = ForgotPasswordUiState(step = ForgotPasswordStep.EMAIL),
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

    @Test
    @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun captureForgotPasswordHpDark() = capture("forgot_password_hp_gelap") {
        DagaraTheme {
            ForgotPasswordContent(
                state = ForgotPasswordUiState(step = ForgotPasswordStep.EMAIL),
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
}
