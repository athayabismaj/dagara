package id.dagara.app.ui.dashboard.owner

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.ui.theme.TbterminalappTheme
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
class OwnerCocokkanKasScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w390dp-h1200dp-mdpi")
    fun captureOwnerCocokkanKasPhone() {
        composeRule.setContent {
            TbterminalappTheme {
                OwnerCocokkanKasRoute(
                    uiState = sampleReferenceOwnerCocokkanKasState(),
                    onOpenHistory = {},
                    onRetry = {},
                    onLoadMore = {},
                    onRetryLoadMore = {},
                    onOpenCloseDialog = {},
                    onDismissCloseDialog = {},
                    onConfirmForceClose = { _, _ -> },
                    onDismissMessage = {},
                    onBack = {},
                    onDashboardClick = {},
                    onFinanceClick = {}
                )
            }
        }
        val output = File("build/roborazzi/owner_cocokkan_kas_phone.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w1024dp-h840dp-mdpi")
    fun captureOwnerCocokkanKasTabletOpenShift() {
        val base = sampleReferenceOwnerCocokkanKasState()
        val openState = base.copy(
            session = base.session!!.copy(
                status = "OPEN",
                closedAt = null,
                closingCash = null,
                difference = null,
                notes = null
            )
        )
        composeRule.setContent {
            TbterminalappTheme {
                OwnerCocokkanKasRoute(
                    uiState = openState,
                    onOpenHistory = {},
                    onRetry = {},
                    onLoadMore = {},
                    onRetryLoadMore = {},
                    onOpenCloseDialog = {},
                    onDismissCloseDialog = {},
                    onConfirmForceClose = { _, _ -> },
                    onDismissMessage = {},
                    onBack = {},
                    onDashboardClick = {},
                    onFinanceClick = {}
                )
            }
        }
        val output = File("build/roborazzi/owner_cocokkan_kas_tablet.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }
}
