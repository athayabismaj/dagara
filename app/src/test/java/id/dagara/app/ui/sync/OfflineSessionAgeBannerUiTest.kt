package id.dagara.app.ui.sync

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import id.dagara.app.data.sync.OfflineSessionAgePolicy
import id.dagara.app.ui.kasir.shift.KasShiftPage
import id.dagara.app.ui.kasir.shift.KasShiftScreen
import id.dagara.app.ui.kasir.shift.KasShiftUiState
import id.dagara.app.ui.theme.DagaraTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class OfflineSessionAgeBannerUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun kasShiftScreen_displays48hWarningBanner() {
        val openedAt = 1_700_000_000_000L
        val hourMs = OfflineSessionAgePolicy.MILLIS_PER_HOUR
        val warningAlert = OfflineSessionAgePolicy.evaluateOpenedAt(openedAt, openedAt + 48 * hourMs)!!

        composeRule.setContent {
            DagaraTheme {
                KasShiftScreen(KasShiftUiState(page = KasShiftPage.Closed(last = null), ageAlert = warningAlert), onAction = {})
            }
        }

        composeRule.onNodeWithTag("offline-session-age-warning-banner").assertIsDisplayed()
        composeRule.onNodeWithText(warningAlert.message).assertIsDisplayed()
        composeRule.onNodeWithText("Segera sambungkan internet supaya transaksinya terkirim", substring = true)
            .assertIsDisplayed()
    }

    @Test
    fun kasShiftScreen_displays66hCriticalBanner() {
        val openedAt = 1_700_000_000_000L
        val hourMs = OfflineSessionAgePolicy.MILLIS_PER_HOUR
        val criticalAlert = OfflineSessionAgePolicy.evaluateOpenedAt(openedAt, openedAt + 66 * hourMs)!!

        composeRule.setContent {
            DagaraTheme {
                KasShiftScreen(KasShiftUiState(page = KasShiftPage.Closed(last = null), ageAlert = criticalAlert), onAction = {})
            }
        }

        composeRule.onNodeWithTag("offline-session-age-critical-banner").assertIsDisplayed()
        composeRule.onNodeWithText(criticalAlert.message).assertIsDisplayed()
        composeRule.onNodeWithText("Segera sambungkan internet supaya transaksinya terkirim", substring = true)
            .assertIsDisplayed()
    }
}
