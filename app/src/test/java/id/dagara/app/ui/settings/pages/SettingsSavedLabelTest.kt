package id.dagara.app.ui.settings.pages

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.rememberDagaraColors
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h844dp-mdpi")
class SettingsSavedLabelTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun saveButtonSaysSavedBrieflyThenReturns() {
        var isSaved by mutableStateOf(false)
        composeRule.setContent {
            DagaraTheme {
                val colors = rememberDagaraColors()
                SettingsPageFrame(
                    title = "Pajak",
                    sidebar = null,
                    colors = colors,
                    onBack = {},
                    isSaved = isSaved,
                    onSavedShown = { isSaved = false },
                ) {
                    SettingsSaveButton(false, false, {}, colors, "save")
                }
            }
        }
        composeRule.onNodeWithText("Simpan").assertExists()

        composeRule.runOnIdle { isSaved = true }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Tersimpan").assertExists()
        composeRule.runOnIdle { assertFalse(isSaved) }

        composeRule.mainClock.advanceTimeBy(1_600)
        composeRule.onNodeWithText("Tersimpan").assertDoesNotExist()
        composeRule.onNodeWithText("Simpan").assertExists()
    }
}
