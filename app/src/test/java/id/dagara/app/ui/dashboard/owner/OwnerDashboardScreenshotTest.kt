package id.dagara.app.ui.dashboard.owner

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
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
class OwnerDashboardScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w390dp-h1320dp-mdpi")
    fun captureOwnerDashboardPhone() {
        composeRule.setContent {
            OwnerDashboardPhoneReferencePreview()
        }
        val output = File("build/roborazzi/owner_dashboard_phone.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun captureOwnerDashboardPhoneExpanded() {
        composeRule.setContent {
            OwnerDashboardPhoneExpandedPreview()
        }
        val output = File("build/roborazzi/owner_dashboard_phone_expanded.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun captureOwnerDashboardPhoneScrolled() {
        composeRule.setContent {
            OwnerDashboardPhoneScrolledPreview()
        }
        composeRule.mainClock.advanceTimeBy(300)
        composeRule.waitForIdle()
        val output = File("build/roborazzi/owner_dashboard_phone_scrolled.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun captureOwnerDashboardTablet() {
        composeRule.setContent {
            OwnerDashboardTabletReferencePreview()
        }
        val output = File("build/roborazzi/owner_dashboard_tablet.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureOwnerDashboardPeriodOpenPhone() {
        composeRule.setContent {
            OwnerDashboardPeriodOpenPhonePreview()
        }
        val output = File("build/roborazzi/owner_dashboard_period_open_phone.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun captureOwnerDashboardPeriodOpenTablet() {
        composeRule.setContent {
            OwnerDashboardPeriodOpenTabletPreview()
        }
        val output = File("build/roborazzi/owner_dashboard_period_open_tablet.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }
}
