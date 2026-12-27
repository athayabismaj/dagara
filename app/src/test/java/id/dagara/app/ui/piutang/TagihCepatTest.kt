package id.dagara.app.ui.piutang

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureScreenRoboImage
import id.dagara.app.ui.piutang.components.PiutangWhatsAppSheet
import id.dagara.app.ui.piutang.components.PiutangWhatsAppTarget
import id.dagara.app.ui.theme.LightDagaraColors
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
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h1400dp-mdpi")
class TagihCepatTest {
    @get:Rule val composeRule = createComposeRule()

    private val target = PiutangWhatsAppTarget("cust-1", "Pak Budi", "0812", totalRemaining = 250_000, unpaidCount = 3, nearestDueDate = "2026-12-30", unpaidInvoices = emptyList())

    @Test fun `pesan ringkas menyebut jumlah nota yang benar walau rinciannya belum dimuat`() {
        composeRule.setContent { PiutangWhatsAppSheet(listOf(target), today = samplePiutangToday(), isTablet = false, colors = LightDagaraColors, onDismiss = {}) }
        composeRule.onNodeWithText("3 nota belum lunas", substring = true).assertIsDisplayed()
    }

    @Test fun `pelanggan yang dipilih tidak berganti saat rincian notanya selesai dimuat`() {
        val second = target.copy(customerId = "cust-2", customerName = "Bu Sari", totalRemaining = 90_000, unpaidCount = 1)
        var targets by mutableStateOf(listOf(target, second))
        composeRule.setContent { PiutangWhatsAppSheet(targets, today = samplePiutangToday(), isTablet = false, colors = LightDagaraColors, onDismiss = {}) }
        composeRule.onNodeWithTag("piutang-wa-pick-cust-2").performClick()
        composeRule.runOnIdle { targets = listOf(target, second.copy(unpaidInvoices = samplePiutangInvoices().take(1))) }
        composeRule.onNodeWithText("Halo Bapak/Ibu Bu Sari", substring = true).assertIsDisplayed()
    }

    private fun show(target: PiutangWhatsAppTarget, hasProblem: Boolean = false, isLoading: Boolean = false, phoneHint: String? = null, onSelect: (String) -> Unit = {}) = composeRule.setContent {
        PiutangWhatsAppSheet(
            listOf(target), today = samplePiutangToday(), isTablet = false, isLoadingInvoices = isLoading, hasInvoiceProblem = hasProblem, phoneHint = phoneHint,
            colors = LightDagaraColors, onSelectCustomer = onSelect, onDismiss = {},
        )
    }

    @Test fun `rincian yang belum termuat tidak bisa dikirim kosong dan bisa dicoba lagi`() {
        val requested = mutableListOf<String>()
        show(target, hasProblem = true, onSelect = { requested += it })
        composeRule.onNodeWithTag("piutang-wa-format-RINCIAN_NOTA").performClick()
        composeRule.onNodeWithText("Rincian nota belum bisa dimuat.").assertIsDisplayed()
        composeRule.onNodeWithTag("piutang-wa-send").assertIsNotEnabled()
        composeRule.onNodeWithTag("piutang-wa-coba-lagi").performClick()
        assertEquals(listOf("cust-1", "cust-1"), requested)
        composeRule.onNodeWithTag("piutang-wa-format-RINGKAS").performClick()
        composeRule.onNodeWithTag("piutang-wa-send").assertIsEnabled()
    }

    @Test fun `pelanggan tanpa nomor diberi petunjuk dan pesannya tetap bisa disalin`() {
        show(target.copy(customerPhone = null), phoneHint = MISSING_PHONE_HINT)
        composeRule.waitForIdle()
        captureScreenRoboImage(File("build/roborazzi/kasir_tagih_tanpa_nomor.png"), roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        composeRule.onNodeWithTag("piutang-wa-tanpa-nomor", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("piutang-wa-copy").assertIsEnabled()
    }

    @Test fun `pelanggan bernomor tidak diberi petunjuk`() {
        show(target.copy(customerPhone = "0812-3456-7890"), phoneHint = MISSING_PHONE_HINT)
        composeRule.onNodeWithTag("piutang-wa-tanpa-nomor", useUnmergedTree = true).assertDoesNotExist()
        assertEquals(listOf("6281234567890", null, null), listOf("0812-3456-7890", "0812", "").map(::whatsAppDigits))
    }
}
