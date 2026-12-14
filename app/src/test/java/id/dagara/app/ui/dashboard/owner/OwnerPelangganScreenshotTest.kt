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
class OwnerPelangganScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureOwnerPelangganEmptyPhone() {
        composeRule.setContent {
            OwnerPelangganEmptyPhonePreview()
        }
        val output = File("build/roborazzi/owner_pelanggan_empty_phone.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun captureOwnerPelangganEmptyTablet() {
        composeRule.setContent {
            OwnerPelangganEmptyTabletPreview()
        }
        val output = File("build/roborazzi/owner_pelanggan_empty_tablet.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureOwnerPelangganSearchNotFoundPhone() {
        composeRule.setContent {
            OwnerPelangganSearchNotFoundPhonePreview()
        }
        val output = File("build/roborazzi/owner_pelanggan_search_not_found_phone.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun captureOwnerPelangganDataPhone() {
        composeRule.setContent {
            OwnerPelangganDataPhonePreview()
        }
        val output = File("build/roborazzi/owner_pelanggan_data_phone.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun captureOwnerPelangganDataPhoneScrolled() {
        composeRule.setContent {
            OwnerPelangganDataPhoneScrolledPreview()
        }
        composeRule.mainClock.advanceTimeBy(300)
        composeRule.waitForIdle()
        val output = File("build/roborazzi/owner_pelanggan_data_phone_scrolled.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun captureOwnerPelangganDataTablet() {
        composeRule.setContent {
            OwnerPelangganDataTabletPreview()
        }
        val output = File("build/roborazzi/owner_pelanggan_data_tablet.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }
}
