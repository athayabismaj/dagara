package id.dagara.app.ui.auth

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import id.dagara.app.data.sync.OfflineStatus
import id.dagara.app.ui.components.notifications.LocalOfflineStatus
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.theme.LocalDagaraColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class LogoutConfirmationTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val events = mutableListOf<String>()
    private var isOpen by mutableStateOf(true)

    private fun show(status: OfflineStatus = OfflineStatus()) = composeRule.setContent {
        CompositionLocalProvider(
            LocalDagaraColors provides LightDagaraColors,
            LocalOfflineStatus provides status,
            LocalSignOut provides { events += "keluar" },
        ) {
            if (isOpen) LogoutConfirmation(onDismiss = { isOpen = false }, onLogout = { events += "keluar-cadangan" })
        }
    }

    @Test
    fun signingOutWarnsAboutUnsentDataIncludingOtherCashiersAndUsesTheSharedPath() {
        show(OfflineStatus(pendingSyncCount = 2, otherUsersPendingSyncCount = 3))

        composeRule.onNodeWithText("• Ada 5 data belum terkirim. Data tetap tersimpan aman di perangkat ini.").assertIsDisplayed()
        assertTrue(events.isEmpty())

        composeRule.onNodeWithTag("account-confirm-logout").performClick()
        assertEquals(listOf("keluar"), events)
    }

    @Test
    fun cancellingSignOutKeepsTheSession() {
        show()

        composeRule.onNodeWithTag("profile-logout-cancel").performClick()

        assertTrue(events.isEmpty())
        composeRule.onNodeWithTag("account-confirm-logout").assertDoesNotExist()
    }
}
