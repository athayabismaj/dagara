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
class ForgotPinScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun capture(
        name: String,
        advanceMs: Long = 0L,
        state: ForgotPinUiState,
    ) {
        composeRule.setContent {
            DagaraTheme {
                ForgotPinContent(
                    state = state,
                    onCodeDigitsChanged = {},
                    onSubmitCode = {},
                    onResendCode = {},
                    onNewPinDigitsChanged = {},
                    onConfirmPinDigitsChanged = {},
                    onSubmitNewPin = {},
                    onBackToPin = {},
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

    // --- Langkah 1 (Masukkan kode): HP, Tablet Tegak, Tablet Mendatar, Terang & Gelap ---

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureStep1OwnerHpTerang() = capture(
        name = "lupa_pin_1_hp_terang",
        state = ForgotPinUiState(
            isActive = true,
            step = ForgotPinStep.CODE,
            maskedEmail = "h•••@usaha.id",
            recipient = "SELF",
            codeDigits = listOf("2", "4", "6", "", "", ""),
            resendRemainingSeconds = 59,
        ),
    )

    @Test
    @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun captureStep1KasirHpGelap() = capture(
        name = "lupa_pin_1_kasir_hp_gelap",
        state = ForgotPinUiState(
            isActive = true,
            step = ForgotPinStep.CODE,
            maskedEmail = "h•••@usaha.id",
            recipient = "OWNER",
            codeDigits = listOf("2", "4", "6", "8", "1", "0"),
            resendRemainingSeconds = 0,
        ),
    )

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureStep1HpKodeSalah() = capture(
        name = "lupa_pin_1_hp_salah",
        state = ForgotPinUiState(
            isActive = true,
            step = ForgotPinStep.CODE,
            maskedEmail = "h•••@usaha.id",
            recipient = "SELF",
            codeDigits = listOf("1", "3", "5", "7", "9", "1"),
            codeError = ForgotPinValidatorAndErrorMapper.ERROR_CODE_INVALID,
            resendRemainingSeconds = 0,
        ),
    )

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureStep1HpKedaluwarsa() = capture(
        name = "lupa_pin_1_hp_kedaluwarsa",
        advanceMs = 200L,
        state = ForgotPinUiState(
            isActive = true,
            step = ForgotPinStep.CODE,
            maskedEmail = "h•••@usaha.id",
            recipient = "SELF",
            codeDigits = listOf("2", "4", "6", "8", "1", "0"),
            failureMessage = ForgotPinValidatorAndErrorMapper.ERROR_CODE_EXPIRED,
            resendRemainingSeconds = 0,
        ),
    )

    @Test
    @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun captureStep1TabletTegakTerang() = capture(
        name = "lupa_pin_1_tablet_tegak_terang",
        state = ForgotPinUiState(
            isActive = true,
            step = ForgotPinStep.CODE,
            maskedEmail = "h•••@usaha.id",
            recipient = "SELF",
            codeDigits = listOf("2", "4", "6", "", "", ""),
            resendRemainingSeconds = 59,
        ),
    )

    @Test
    @Config(qualifiers = "w820dp-h1180dp-night-mdpi")
    fun captureStep1TabletTegakGelap() = capture(
        name = "lupa_pin_1_tablet_tegak_gelap",
        state = ForgotPinUiState(
            isActive = true,
            step = ForgotPinStep.CODE,
            maskedEmail = "h•••@usaha.id",
            recipient = "OWNER",
            codeDigits = listOf("2", "4", "6", "", "", ""),
            resendRemainingSeconds = 59,
        ),
    )

    @Test
    @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun captureStep1TabletMendatarTerang() = capture(
        name = "lupa_pin_1_tablet_mendatar_terang",
        state = ForgotPinUiState(
            isActive = true,
            step = ForgotPinStep.CODE,
            maskedEmail = "h•••@usaha.id",
            recipient = "SELF",
            codeDigits = listOf("2", "4", "6", "", "", ""),
            resendRemainingSeconds = 59,
        ),
    )

    @Test
    @Config(qualifiers = "w1180dp-h820dp-night-mdpi")
    fun captureStep1TabletMendatarGelap() = capture(
        name = "lupa_pin_1_tablet_mendatar_gelap",
        state = ForgotPinUiState(
            isActive = true,
            step = ForgotPinStep.CODE,
            maskedEmail = "h•••@usaha.id",
            recipient = "OWNER",
            codeDigits = listOf("2", "4", "6", "", "", ""),
            resendRemainingSeconds = 59,
        ),
    )

    // --- Langkah 2 (Buat PIN baru): HP, Tablet Tegak, Tablet Mendatar, Terang & Gelap ---

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureStep2HpTerang() = capture(
        name = "lupa_pin_2_hp_terang",
        state = ForgotPinUiState(
            isActive = true,
            step = ForgotPinStep.NEW_PIN,
            newPinDigits = listOf("1", "3", "5", "7", "9", "0"),
            confirmPinDigits = listOf("1", "3", "", "", "", ""),
        ),
    )

    @Test
    @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun captureStep2HpGelap() = capture(
        name = "lupa_pin_2_hp_gelap",
        state = ForgotPinUiState(
            isActive = true,
            step = ForgotPinStep.NEW_PIN,
            newPinDigits = listOf("1", "3", "5", "7", "9", "0"),
            confirmPinDigits = listOf("1", "3", "5", "7", "9", "0"),
        ),
    )

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureStep2HpSalahLemahDanTidakSama() = capture(
        name = "lupa_pin_2_hp_salah",
        state = ForgotPinUiState(
            isActive = true,
            step = ForgotPinStep.NEW_PIN,
            newPinDigits = listOf("1", "1", "1", "1", "1", "1"),
            confirmPinDigits = listOf("1", "1", "1", "1", "1", "2"),
            newPinError = ForgotPinValidatorAndErrorMapper.ERROR_PIN_WEAK,
            confirmPinError = ForgotPinValidatorAndErrorMapper.ERROR_PIN_MISMATCH,
        ),
    )

    @Test
    @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun captureStep2TabletTegakTerang() = capture(
        name = "lupa_pin_2_tablet_tegak_terang",
        state = ForgotPinUiState(
            isActive = true,
            step = ForgotPinStep.NEW_PIN,
            newPinDigits = listOf("1", "3", "5", "7", "9", "0"),
            confirmPinDigits = listOf("1", "3", "5", "7", "9", "0"),
        ),
    )

    @Test
    @Config(qualifiers = "w820dp-h1180dp-night-mdpi")
    fun captureStep2TabletTegakGelap() = capture(
        name = "lupa_pin_2_tablet_tegak_gelap",
        state = ForgotPinUiState(
            isActive = true,
            step = ForgotPinStep.NEW_PIN,
            newPinDigits = listOf("1", "3", "5", "7", "9", "0"),
            confirmPinDigits = listOf("1", "3", "5", "7", "9", "0"),
        ),
    )

    @Test
    @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun captureStep2TabletMendatarTerang() = capture(
        name = "lupa_pin_2_tablet_mendatar_terang",
        state = ForgotPinUiState(
            isActive = true,
            step = ForgotPinStep.NEW_PIN,
            newPinDigits = listOf("1", "3", "5", "7", "9", "0"),
            confirmPinDigits = listOf("1", "3", "5", "7", "9", "0"),
        ),
    )

    @Test
    @Config(qualifiers = "w1180dp-h820dp-night-mdpi")
    fun captureStep2TabletMendatarGelap() = capture(
        name = "lupa_pin_2_tablet_mendatar_gelap",
        state = ForgotPinUiState(
            isActive = true,
            step = ForgotPinStep.NEW_PIN,
            newPinDigits = listOf("1", "3", "5", "7", "9", "0"),
            confirmPinDigits = listOf("1", "3", "5", "7", "9", "0"),
        ),
    )
}
