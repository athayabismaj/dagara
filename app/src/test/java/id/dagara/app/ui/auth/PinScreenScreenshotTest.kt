package id.dagara.app.ui.auth

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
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
class PinScreenScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun capturePinEmpty() {
        composeRule.setContent {
            PinEmptyDesignPreview()
        }
        val output = File("build/roborazzi/pin_empty.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun capturePinFilled3() {
        composeRule.setContent {
            PinFilled3DesignPreview()
        }
        val output = File("build/roborazzi/pin_filled_3.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun capturePinError() {
        composeRule.setContent {
            PinErrorDesignPreview()
        }
        composeRule.mainClock.advanceTimeBy(350)
        val output = File("build/roborazzi/pin_error.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun capturePinTablet() {
        composeRule.setContent {
            PinTabletDesignPreview()
        }
        val output = File("build/roborazzi/pin_tablet.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun capturePinAlertError() {
        composeRule.setContent {
            PinAlertErrorDesignPreview()
        }
        composeRule.mainClock.advanceTimeBy(300)
        val output = File("build/roborazzi/pin_alert.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun capturePinLockedPhone() {
        composeRule.setContent {
            PinLockedPhoneDesignPreview()
        }
        val output = File("build/roborazzi/pin_locked_phone.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun capturePinLockedTablet() {
        composeRule.setContent {
            PinLockedTabletDesignPreview()
        }
        val output = File("build/roborazzi/pin_locked_tablet.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w800dp-h1280dp-mdpi")
    fun capturePinLockedTabletPortrait() {
        composeRule.setContent {
            PinLockedTabletPortraitDesignPreview()
        }
        val output = File("build/roborazzi/pin_locked_tablet_portrait.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun capturePinLockedLongName() {
        composeRule.setContent {
            TbterminalappTheme {
                PinScreen(
                    state = PinUiState(
                        userName = "Kasir Cabang Utama Barokah Jaya Sejahtera",
                        initials = "KC",
                        isLockedOut = true,
                        lockoutSecondsRemaining = 26L
                    ),
                    onDigit = {},
                    onBackspace = {},
                    onComplete = {},
                    onSwitchAccount = {}
                )
            }
        }
        val output = File("build/roborazzi/pin_locked_long_name.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp-mdpi")
    fun capturePinLockedSmallPhoneLargeFont() {
        composeRule.setContent {
            TbterminalappTheme {
                val baseDensity = LocalDensity.current
                CompositionLocalProvider(
                    LocalDensity provides Density(baseDensity.density, fontScale = 1.8f)
                ) {
                    PinScreen(
                        state = PinUiState(
                            userName = "budi",
                            initials = "BU",
                            isLockedOut = true,
                            lockoutSecondsRemaining = 26L
                        ),
                        onDigit = {},
                        onBackspace = {},
                        onComplete = {},
                        onSwitchAccount = {}
                    )
                }
            }
        }
        val output = File("build/roborazzi/pin_locked_small_large_font.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }
}
