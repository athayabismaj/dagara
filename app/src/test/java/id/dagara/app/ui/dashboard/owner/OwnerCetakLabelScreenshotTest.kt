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
import java.math.BigDecimal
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
class OwnerCetakLabelScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureOwnerCetakLabelPhone() {
        composeRule.setContent {
            TbterminalappTheme {
                OwnerCetakLabelModal(
                    productName = "Besi Beton Ulir 10mm",
                    sku = "BSI-10",
                    barcode = "BSI-10",
                    price = BigDecimal("85000"),
                    unitName = "Btg",
                    onDismissRequest = {}
                )
            }
        }
        val output = File("build/roborazzi/owner_cetak_label_phone.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun captureOwnerCetakLabelTablet() {
        composeRule.setContent {
            TbterminalappTheme {
                OwnerCetakLabelModal(
                    productName = "Besi Beton Ulir 10mm",
                    sku = "BSI-10",
                    barcode = "BSI-10",
                    price = BigDecimal("85000"),
                    unitName = "Btg",
                    onDismissRequest = {}
                )
            }
        }
        val output = File("build/roborazzi/owner_cetak_label_tablet.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }
}
