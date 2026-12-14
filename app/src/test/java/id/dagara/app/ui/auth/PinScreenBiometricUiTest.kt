package id.dagara.app.ui.auth

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import id.dagara.app.ui.theme.TbterminalappTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class PinScreenBiometricUiTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun pinScreen_showsBiometricButtonOnlyWhenEnabledAndNotLockedOut_andBackHandlerBlocksDismiss() {
        var biometricClicks = 0
        var switchedAccount = false
        var uiState by mutableStateOf(PinUiState(userName = "Owner Toko", isLockedOut = false))
        var biometricCallback by mutableStateOf<(() -> Unit)?>( { biometricClicks += 1 } )

        composeRule.setContent {
            TbterminalappTheme {
                PinScreen(
                    state = uiState,
                    onDigit = {},
                    onBackspace = {},
                    onComplete = {},
                    onSwitchAccount = { switchedAccount = true },
                    onBiometricClick = biometricCallback,
                )
            }
        }

        composeRule.onNodeWithTag("pin-biometric-button").assertIsDisplayed()
        composeRule.onNodeWithTag("pin-biometric-button").performClick()
        assertEquals(1, biometricClicks)

        // System back press must be intercepted by BackHandler and NOT switch account
        composeRule.activityRule.scenario.onActivity { activity ->
            activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
        assertFalse(switchedAccount)

        // When locked out -> biometric button hidden
        uiState = uiState.copy(isLockedOut = true, lockoutSecondsRemaining = 60L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pin-biometric-button").assertDoesNotExist()

        // When not locked out but callback null (e.g. cashier or disabled) -> hidden
        uiState = uiState.copy(isLockedOut = false, lockoutSecondsRemaining = 0L)
        biometricCallback = null
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pin-biometric-button").assertDoesNotExist()
    }
}
