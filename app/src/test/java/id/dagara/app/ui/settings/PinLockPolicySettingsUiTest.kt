package id.dagara.app.ui.settings

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import id.dagara.app.ui.theme.TbterminalappTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class PinLockPolicySettingsUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun deviceSettings_renders4PresetChips_andOwnerBiometricToggleDisabledWhenMati() {
        composeRule.setContent {
            TbterminalappTheme {
                SharedSettingsScreen(
                    role = "OWNER",
                    selectedPage = SettingsPage.DEVICE,
                    onPageSelected = {},
                    onPageBack = {},
                    uiState = SettingsUiState(autoLockMinutes = "0", ownerBiometricUnlock = false),
                    onReload = {},
                    onSaveStoreSettings = {},
                    onSaveLocalPreferences = {},
                    onStoreNameChanged = {},
                    onAddressChanged = {},
                    onPhoneChanged = {},
                    onReceiptHeaderChanged = {},
                    onReceiptFooterChanged = {},
                    onPrinterSizeChanged = {},
                    onCashToleranceChanged = {},
                    onAutoLockMinutesChanged = {},
                    onAutoPrintReceiptChanged = {},
                    onSelectPrinter = {},
                    isDeviceBiometricAvailable = true,
                )
            }
        }

        listOf("0", "1", "5", "15").forEach { value ->
            composeRule.onNodeWithTag("settings-autolock-$value")
                .performScrollTo()
                .assertIsDisplayed()
        }
        composeRule.onNodeWithText("Mati").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("1 menit").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("5 menit").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("15 menit").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings-owner-biometric-toggle")
            .performScrollTo()
            .assertIsDisplayed()
            .assertIsNotEnabled()
        composeRule.onNodeWithText("Semua sidik jari/wajah yang terdaftar di HP ini dapat membuka aplikasi.")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun deviceSettings_hidesBiometricToggleForCashier() {
        composeRule.setContent {
            TbterminalappTheme {
                SharedSettingsScreen(
                    role = "KASIR",
                    selectedPage = SettingsPage.DEVICE,
                    onPageSelected = {},
                    onPageBack = {},
                    uiState = SettingsUiState(autoLockMinutes = "5"),
                    onReload = {},
                    onSaveStoreSettings = {},
                    onSaveLocalPreferences = {},
                    onStoreNameChanged = {},
                    onAddressChanged = {},
                    onPhoneChanged = {},
                    onReceiptHeaderChanged = {},
                    onReceiptFooterChanged = {},
                    onPrinterSizeChanged = {},
                    onCashToleranceChanged = {},
                    onAutoLockMinutesChanged = {},
                    onAutoPrintReceiptChanged = {},
                    onSelectPrinter = {},
                    isDeviceBiometricAvailable = true,
                )
            }
        }

        composeRule.onNodeWithTag("settings-owner-biometric-toggle").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun deviceSettings_ownerBiometricToggleIsEnabledWhenAutoLockPositive() {
        composeRule.setContent {
            TbterminalappTheme {
                SharedSettingsScreen(
                    role = "OWNER",
                    selectedPage = SettingsPage.DEVICE,
                    onPageSelected = {},
                    onPageBack = {},
                    uiState = SettingsUiState(autoLockMinutes = "5", ownerBiometricUnlock = true),
                    onReload = {},
                    onSaveStoreSettings = {},
                    onSaveLocalPreferences = {},
                    onStoreNameChanged = {},
                    onAddressChanged = {},
                    onPhoneChanged = {},
                    onReceiptHeaderChanged = {},
                    onReceiptFooterChanged = {},
                    onPrinterSizeChanged = {},
                    onCashToleranceChanged = {},
                    onAutoLockMinutesChanged = {},
                    onAutoPrintReceiptChanged = {},
                    onSelectPrinter = {},
                    isDeviceBiometricAvailable = true,
                )
            }
        }

        composeRule.onNodeWithTag("settings-owner-biometric-toggle").assertIsEnabled()
    }
}
