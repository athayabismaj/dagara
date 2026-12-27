package id.dagara.app.ui.auth

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.data.local.isolation.ParkedOrders
import id.dagara.app.data.local.isolation.TenantIsolationResult
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.theme.LocalDagaraColors
import java.io.File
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
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h800dp-mdpi")
class TenantIsolationBlockedDialogTest {
    @get:Rule
    val composeRule = createComposeRule()

    private var sends = 0
    private var dismissals = 0

    private fun show(unsent: Int, colors: DagaraColorTokens = LightDagaraColors) {
        val blocked = TenantIsolationResult.Blocked(
            currentTenantId = "t-1", currentTenantName = "Toko Lama", pendingSyncCount = unsent, failedSyncCount = 0,
            inReviewSyncCount = 0, pendingSubmissionsCount = 0, openCashSessionsCount = 0,
            parkedOrders = listOf(ParkedOrders("Andi", 2), ParkedOrders("Siti", 1)),
        )
        composeRule.setContent {
            CompositionLocalProvider(LocalDagaraColors provides colors) {
                TenantIsolationBlockedDialog(blocked, onSyncFirstClick = { sends++ }, onExportAndClearClick = {}, onDismiss = { dismissals++ })
            }
        }
        composeRule.waitForIdle()
    }

    private fun capture(name: String) = composeRule.onNodeWithTag("tenant-dialog").captureRoboImage(
        file = File("build/roborazzi/pindah_usaha_$name.png").apply { parentFile?.mkdirs() },
        roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
    )

    @Test
    fun parkedOrdersAlone_haveNothingToSend() {
        show(unsent = 0)
        composeRule.onNodeWithText("Masih ada transaksi diparkir").assertIsDisplayed()
        composeRule.onNodeWithText("3 transaksi diparkir (Andi 2, Siti 1)", substring = true).assertIsDisplayed()
        composeRule.onAllNodesWithText("Kirim dulu").assertCountEquals(0)
        composeRule.onNodeWithTag("tenant-dialog-confirm").performClick()
        assertEquals(0 to 1, sends to dismissals)
    }

    @Test
    fun unsentDataCanStillBeSentFirst() {
        show(unsent = 2)
        composeRule.onNodeWithText("2 data belum terkirim dan 3 transaksi diparkir", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("tenant-dialog-confirm").performClick()
        assertEquals(1, sends)
    }

    @Test fun parkirTerang() { show(unsent = 0); capture("terang") }
    @Test fun parkirGelap() { show(unsent = 0, colors = DarkDagaraColors); capture("gelap") }
}
