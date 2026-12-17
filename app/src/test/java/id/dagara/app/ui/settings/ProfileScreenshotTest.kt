package id.dagara.app.ui.settings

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
class ProfileScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun capture(name: String, content: @androidx.compose.runtime.Composable () -> Unit) {
        composeRule.setContent(content)
        val output = File("build/roborazzi/$name.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
        )
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureOwnerDetailPhoneLight() = capture("profil_pemilik_hp_terang") {
        DagaraTheme(darkTheme = false) {
            ProfileScreen(
                model = ownerSample(),
                onBack = {},
                onEditProfileClick = {},
                onCopyUserId = {},
                onChangePasswordClick = {},
                onChangePinClick = {},
                onLogoutClick = {},
                showOwnerSidebar = false,
            )
        }
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun captureOwnerDetailPhoneDark() = capture("profil_pemilik_hp_gelap") {
        DagaraTheme(darkTheme = true) {
            ProfileScreen(
                model = ownerSample(),
                onBack = {},
                onEditProfileClick = {},
                onCopyUserId = {},
                onChangePasswordClick = {},
                onChangePinClick = {},
                onLogoutClick = {},
                showOwnerSidebar = false,
            )
        }
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureCashierDetailPhoneLight() = capture("profil_kasir_hp_terang") {
        DagaraTheme(darkTheme = false) {
            ProfileScreen(
                model = cashierSample(),
                onBack = {},
                onEditProfileClick = null,
                onCopyUserId = {},
                onChangePasswordClick = {},
                onChangePinClick = {},
                onLogoutClick = {},
                showOwnerSidebar = false,
            )
        }
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun captureCashierDetailPhoneDark() = capture("profil_kasir_hp_gelap") {
        DagaraTheme(darkTheme = true) {
            ProfileScreen(
                model = cashierSample(),
                onBack = {},
                onEditProfileClick = null,
                onCopyUserId = {},
                onChangePasswordClick = {},
                onChangePinClick = {},
                onLogoutClick = {},
                showOwnerSidebar = false,
            )
        }
    }

    @Test
    @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun captureOwnerDetailTabletLandscapeLight() = capture("profil_pemilik_tablet_mendatar_terang") {
        DagaraTheme(darkTheme = false) {
            ProfileScreen(
                model = ownerSample(),
                onBack = {},
                onEditProfileClick = {},
                onCopyUserId = {},
                onChangePasswordClick = {},
                onChangePinClick = {},
                onLogoutClick = {},
            )
        }
    }

    @Test
    @Config(qualifiers = "w1180dp-h820dp-night-mdpi")
    fun captureOwnerDetailTabletLandscapeDark() = capture("profil_pemilik_tablet_mendatar_gelap") {
        DagaraTheme(darkTheme = true) {
            ProfileScreen(
                model = ownerSample(),
                onBack = {},
                onEditProfileClick = {},
                onCopyUserId = {},
                onChangePasswordClick = {},
                onChangePinClick = {},
                onLogoutClick = {},
            )
        }
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureEditProfilePhoneLight() = capture("profil_ubah_hp_terang") {
        DagaraTheme(darkTheme = false) {
            EditProfileScreen(
                name = "Hendra Wijaya",
                initialName = "Hendra Wijaya",
                email = "hendra@usaha.id",
                storeName = "Toko Barokah Jaya",
                onNameChange = {},
                onSaveClick = {},
                onBack = {},
                showOwnerSidebar = false,
            )
        }
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-night-mdpi")
    fun captureEditProfileTabletDark() = capture("profil_ubah_tablet_gelap") {
        DagaraTheme(darkTheme = true) {
            EditProfileScreen(
                name = "Hendra W.",
                initialName = "Hendra Wijaya",
                email = "hendra@usaha.id",
                storeName = "Toko Barokah Jaya",
                onNameChange = {},
                onSaveClick = {},
                onBack = {},
            )
        }
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureChangePasswordPhoneLight() = capture("profil_sandi_hp_terang") {
        DagaraTheme(darkTheme = false) {
            val colors = id.dagara.app.ui.theme.rememberDagaraColors()
            ProfileChangePasswordSheet(
                isTablet = false,
                isSaving = false,
                errorMessage = null,
                isCurrentPasswordError = false,
                colors = colors,
                onInputChanged = {},
                onDismiss = {},
                onForgotPasswordClick = {},
                onSubmit = { _, _, _ -> },
            )
        }
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-night-mdpi")
    fun captureChangePinTabletDark() = capture("profil_pin_tablet_gelap") {
        DagaraTheme(darkTheme = true) {
            val colors = id.dagara.app.ui.theme.rememberDagaraColors()
            ProfileChangePinSheet(
                isTablet = true,
                isSaving = false,
                serverErrorMessage = null,
                pinRejectedAtStep1 = false,
                pinLockedTriggered = false,
                forceLogoutTriggered = false,
                colors = colors,
                onInputChanged = {},
                onConsumeOutcomes = {},
                onDismiss = {},
                onVerifyCurrentPin = { _, _ -> },
                onSubmitPinChange = { _, _, _ -> },
                onForgotPinClick = {},
                onPinLocked = {},
                onForceLogout = {},
            )
        }
    }

    private fun ownerSample() = ProfileScreenUiModel(
        userName = "Hendra Wijaya",
        role = "OWNER",
        email = "hendra@usaha.id",
        userId = "OWN-540",
        storeName = "Toko Barokah Jaya",
    )

    private fun cashierSample() = ProfileScreenUiModel(
        userName = "Sari Lestari",
        role = "KASIR",
        username = "sari",
        userId = "KSR-213",
        storeName = "Toko Barokah Jaya",
    )
}
