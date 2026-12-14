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
class OwnerTransaksiScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun captureTransaksiSalesPhone() {
        composeRule.setContent {
            OwnerTransaksiSalesPhonePreview()
        }
        val output = File("build/roborazzi/transaksi_penjualan_ponsel.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun captureTransaksiPurchasePhone() {
        composeRule.setContent {
            OwnerTransaksiPurchasePhonePreview()
        }
        val output = File("build/roborazzi/transaksi_pembelian_ponsel.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun captureTransaksiSalesPhoneScrolled() {
        composeRule.setContent {
            OwnerTransaksiSalesPhoneScrolledPreview()
        }
        composeRule.mainClock.advanceTimeBy(300)
        composeRule.waitForIdle()
        val output = File("build/roborazzi/transaksi_saat_discroll_ponsel.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun captureTransaksiPurchasePhoneScrolled() {
        composeRule.setContent {
            OwnerTransaksiPurchasePhoneScrolledPreview()
        }
        composeRule.mainClock.advanceTimeBy(300)
        composeRule.waitForIdle()
        val output = File("build/roborazzi/transaksi_pembelian_saat_discroll_ponsel.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun captureTransaksiSalesTablet() {
        composeRule.setContent {
            OwnerTransaksiSalesTabletPreview()
        }
        val output = File("build/roborazzi/transaksi_penjualan_tablet.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun captureTransaksiPurchaseTablet() {
        composeRule.setContent {
            OwnerTransaksiPurchaseTabletPreview()
        }
        val output = File("build/roborazzi/transaksi_pembelian_tablet.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }
}
