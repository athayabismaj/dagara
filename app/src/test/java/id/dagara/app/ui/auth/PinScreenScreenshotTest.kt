package id.dagara.app.ui.auth

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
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
class PinScreenScreenshotTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun capturePin(
        name: String,
        darkTheme: Boolean,
        state: PinUiState,
        showBackButton: Boolean = false,
        initialShowSwitchConfirm: Boolean = false,
        fontScale: Float = 1.0f,
    ) {
        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(baseDensity.density, fontScale = fontScale),
            ) {
                DagaraTheme(darkTheme = darkTheme) {
                    PinScreen(
                        state = state,
                        onDigit = {},
                        onBackspace = {},
                        onComplete = {},
                        onSwitchAccount = {},
                        showBackButton = showBackButton,
                        onBackClick = if (showBackButton) ({}) else null,
                        initialShowSwitchConfirm = initialShowSwitchConfirm,
                    )
                }
            }
        }
        composeRule.waitForIdle()
        val output = File("build/roborazzi/$name.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
        )
    }

    private fun baseEntryState(pin: String = "123", error: String? = null) = PinUiState(
        userName = "Hendra Wijaya",
        userRoleLabel = "Pemilik",
        isOwner = true,
        initials = "HW",
        pin = pin,
        error = error,
    )

    private fun baseLockedState() = PinUiState(
        userName = "Rani Putri",
        userRoleLabel = "Kasir",
        isOwner = false,
        initials = "RP",
        isLockedOut = true,
        lockoutSecondsRemaining = 45L,
        lockoutTotalSeconds = 60L,
    )

    // --- HP (< 600dp) ---

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun capturePinHpMasukkanTerang() = capturePin(
        name = "pin_hp_masukkan_terang",
        darkTheme = false,
        state = baseEntryState(pin = "123"),
    )

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun capturePinHpMasukkanGelap() = capturePin(
        name = "pin_hp_masukkan_gelap",
        darkTheme = true,
        state = baseEntryState(pin = "123"),
    )

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun capturePinHpSalahTerang() = capturePin(
        name = "pin_hp_salah_terang",
        darkTheme = false,
        state = baseEntryState(pin = "", error = "PIN salah. Sisa 2 percobaan."),
    )

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun capturePinHpSalahGelap() = capturePin(
        name = "pin_hp_salah_gelap",
        darkTheme = true,
        state = baseEntryState(pin = "", error = "PIN salah. Sisa 2 percobaan."),
    )

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun capturePinHpMemeriksaGelap() = capturePin(
        name = "pin_hp_memeriksa_gelap",
        darkTheme = true,
        state = baseEntryState(pin = "123456").copy(isLoading = true),
    )

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun capturePinHpBerhasilGelap() = capturePin(
        name = "pin_hp_berhasil_gelap",
        darkTheme = true,
        state = baseEntryState(pin = "123456").copy(isSuccess = true),
    )

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun capturePinHpTerkunciTerang() = capturePin(
        name = "pin_hp_terkunci_terang",
        darkTheme = false,
        state = baseLockedState(),
    )

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun capturePinHpTerkunciGelap() = capturePin(
        name = "pin_hp_terkunci_gelap",
        darkTheme = true,
        state = baseLockedState(),
    )

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun capturePinHpDenganTombolKembali() = capturePin(
        name = "pin_hp_kembali_terang",
        darkTheme = false,
        state = baseEntryState(pin = "12"),
        showBackButton = true,
    )

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun capturePinHpAlertError() = capturePin(
        name = "pin_hp_alert_error",
        darkTheme = false,
        state = baseEntryState(pin = "").copy(
            alert = LoginAlertState(
                type = AlertType.Error,
                title = "Tidak dapat terhubung",
                message = "Periksa koneksi internet.",
                actionLabel = "Coba lagi",
            ),
        ),
    )

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun capturePinLockedLongName() = capturePin(
        name = "pin_locked_long_name",
        darkTheme = false,
        state = PinUiState(
            userName = "Kasir Cabang Utama Barokah Jaya Sejahtera",
            userRoleLabel = "Kasir",
            isOwner = false,
            initials = "KC",
            isLockedOut = true,
            lockoutSecondsRemaining = 45L,
            lockoutTotalSeconds = 60L,
        ),
    )

    @Test
    @Config(qualifiers = "w320dp-h568dp-mdpi")
    fun capturePinLockedSmallPhoneLargeFont() = capturePin(
        name = "pin_locked_small_phone_large_font",
        darkTheme = false,
        state = baseLockedState(),
        fontScale = 1.8f,
    )

    // --- Tablet Tegak (Portrait >= 600dp) ---

    @Test
    @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun capturePinTabletTegakMasukkanTerang() = capturePin(
        name = "pin_tablet_tegak_masukkan_terang",
        darkTheme = false,
        state = baseEntryState(pin = "123"),
    )

    @Test
    @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun capturePinTabletTegakMasukkanGelap() = capturePin(
        name = "pin_tablet_tegak_masukkan_gelap",
        darkTheme = true,
        state = baseEntryState(pin = "123"),
    )

    @Test
    @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun capturePinTabletTegakSalahTerang() = capturePin(
        name = "pin_tablet_tegak_salah_terang",
        darkTheme = false,
        state = baseEntryState(pin = "", error = "PIN salah. Sisa 2 percobaan."),
    )

    @Test
    @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun capturePinTabletTegakSalahGelap() = capturePin(
        name = "pin_tablet_tegak_salah_gelap",
        darkTheme = true,
        state = baseEntryState(pin = "", error = "PIN salah. Sisa 2 percobaan."),
    )

    @Test
    @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun capturePinTabletTegakTerkunciTerang() = capturePin(
        name = "pin_tablet_tegak_terkunci_terang",
        darkTheme = false,
        state = baseLockedState(),
    )

    @Test
    @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun capturePinTabletTegakTerkunciGelap() = capturePin(
        name = "pin_tablet_tegak_terkunci_gelap",
        darkTheme = true,
        state = baseLockedState(),
    )

    // --- Tablet Mendatar (Landscape >= 600dp) ---

    @Test
    @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun capturePinTabletMendatarMasukkanTerang() = capturePin(
        name = "pin_tablet_mendatar_masukkan_terang",
        darkTheme = false,
        state = baseEntryState(pin = "123"),
    )

    @Test
    @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun capturePinTabletMendatarMasukkanGelap() = capturePin(
        name = "pin_tablet_mendatar_masukkan_gelap",
        darkTheme = true,
        state = baseEntryState(pin = "123"),
    )

    @Test
    @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun capturePinTabletMendatarSalahTerang() = capturePin(
        name = "pin_tablet_mendatar_salah_terang",
        darkTheme = false,
        state = baseEntryState(pin = "", error = "PIN salah. Sisa 2 percobaan."),
    )

    @Test
    @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun capturePinTabletMendatarSalahGelap() = capturePin(
        name = "pin_tablet_mendatar_salah_gelap",
        darkTheme = true,
        state = baseEntryState(pin = "", error = "PIN salah. Sisa 2 percobaan."),
    )

    @Test
    @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun capturePinTabletMendatarTerkunciTerang() = capturePin(
        name = "pin_tablet_mendatar_terkunci_terang",
        darkTheme = false,
        state = baseLockedState(),
    )

    @Test
    @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun capturePinTabletMendatarTerkunciGelap() = capturePin(
        name = "pin_tablet_mendatar_terkunci_gelap",
        darkTheme = true,
        state = baseLockedState(),
    )
}
