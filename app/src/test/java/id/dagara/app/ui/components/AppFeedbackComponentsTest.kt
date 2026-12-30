package id.dagara.app.ui.components

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import id.dagara.app.data.sync.BackendStatus
import id.dagara.app.data.sync.OfflineStatus
import id.dagara.app.ui.components.notifications.InlineAlert
import id.dagara.app.ui.components.notifications.sanitizeNotificationCopy
import id.dagara.app.ui.dashboard.resolveRoleStatusBadge
import id.dagara.app.ui.theme.DagaraTheme
import org.junit.Assert.assertEquals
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
class AppFeedbackComponentsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun inlineAlert_hasNoCloseButton_andShowsLoadingStateDuringRetry_revertsOnFailure() {
        var retrying by mutableStateOf(false)

        composeRule.setContent {
            DagaraTheme {
                InlineAlert(
                    title = "Gagal memuat data",
                    description = "Server sedang gangguan.",
                    isRetrying = retrying,
                    onRetry = { retrying = true },
                )
            }
        }

        composeRule.onNodeWithTag("inline-alert").assertIsDisplayed()
        composeRule.onNodeWithText("Coba lagi").assertIsDisplayed()
        composeRule.onNodeWithTag("toast-dismiss").assertDoesNotExist()

        composeRule.onNodeWithTag("inline-alert-action").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Mencoba…").assertIsDisplayed()

        retrying = false
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Coba lagi").assertIsDisplayed()
    }

    @Test
    fun sanitizeNotificationCopy_stripsExclamationAndApology() {
        assertEquals("Pelanggan disimpan", sanitizeNotificationCopy("pelanggan disimpan!"))
        assertEquals("Server tidak merespons", sanitizeNotificationCopy("Maaf, server tidak merespons!"))
        assertEquals("Gagal memuat data", sanitizeNotificationCopy("Mohon maaf - gagal memuat data!"))
    }

    @Test
    fun roleStatusBadge_reflectsRealConnectionAndSyncState() {
        assertEquals(
            "Online",
            resolveRoleStatusBadge(
                OfflineStatus(isInternetOnline = true, backendStatus = BackendStatus.CONNECTED),
                onlineLabel = "Online",
            ).text,
        )
        assertEquals(
            "Server Terputus",
            resolveRoleStatusBadge(
                OfflineStatus(isInternetOnline = true, backendStatus = BackendStatus.UNREACHABLE),
                onlineLabel = "Online",
            ).text,
        )
        assertEquals(
            "Offline · Mode lokal",
            resolveRoleStatusBadge(
                OfflineStatus(isInternetOnline = false, backendStatus = BackendStatus.UNREACHABLE),
                onlineLabel = "Online",
            ).text,
        )
        assertEquals(
            "Sync Gagal (3)",
            resolveRoleStatusBadge(
                OfflineStatus(isInternetOnline = true, backendStatus = BackendStatus.CONNECTED, failedSyncCount = 3),
                onlineLabel = "Online",
            ).text,
        )
    }
}
