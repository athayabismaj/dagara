package id.dagara.app.ui.piutang

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h844dp-mdpi")
class PiutangBayarKasirScreenTest {
    @get:Rule val composeRule = createComposeRule()

    private var opened = 0
    private val cash = samplePiutangBayarUiState(amountDigits = "200000").copy(method = PiutangPaymentMethod.TUNAI, reference = "", shift = ReceivingShift.OPEN)
    private val noShift = cash.copy(shift = ReceivingShift.CLOSED)

    @Composable
    private fun Bayar(state: PiutangBayarUiState, colors: DagaraColorTokens) = PiutangBayarScreen(
        state = state,
        onBack = {}, onAmountChanged = {}, onSelectPresetOverdue = {}, onSelectPresetFull = {},
        onMethodChanged = {}, onReferenceChanged = {}, onNotesChanged = {},
        onToggleInvoice = {}, onToggleSelectAll = {}, onSubmit = {}, onRetryLoad = {},
        onOpenShift = { opened++ }, colors = colors,
    )

    private fun show(name: String, state: PiutangBayarUiState, colors: DagaraColorTokens = LightDagaraColors, fontScale: Float = 1f) {
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) { Bayar(state, colors) }
        }
        composeRule.onRoot().captureRoboImage(File("build/roborazzi/kasir_bayar_piutang_$name.png"), roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
    }

    @Test fun `tunai yang ditahan menyebut sebabnya dan bisa dicoba lagi`() {
        var checked = 0
        composeRule.setContent {
            PiutangBayarScreen(
                state = cash.copy(shift = ReceivingShift.UNKNOWN),
                onBack = {}, onAmountChanged = {}, onSelectPresetOverdue = {}, onSelectPresetFull = {},
                onMethodChanged = {}, onReferenceChanged = {}, onNotesChanged = {},
                onToggleInvoice = {}, onToggleSelectAll = {}, onSubmit = {}, onRetryLoad = {},
                onCheckShift = { checked++ },
            )
        }
        composeRule.onNodeWithTag("piutang-bayar-submit-btn").assertIsNotEnabled()
        composeRule.onNodeWithText("Cicilan tunai ditahan karena belum diketahui shift mana yang menerima uangnya.", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Coba lagi").assertIsDisplayed().performClick()
        assertEquals(1, checked)
    }

    private fun top(tag: String) = composeRule.onNodeWithTag(tag).fetchSemanticsNode().positionInRoot.y

    @Test fun `tanpa shift diberi tahu di atas isian dan tombolnya membuka shift`() {
        show("tanpa_shift_hp_terang", noShift)
        composeRule.onNodeWithTag("piutang-bayar-tanpa-shift").assertIsDisplayed()
        assertTrue(top("piutang-bayar-tanpa-shift") < composeRule.onNodeWithText("Pembayaran").fetchSemanticsNode().positionInRoot.y)
        composeRule.onNodeWithTag("piutang-bayar-submit-btn").assertIsNotEnabled()
        composeRule.onNodeWithText("Buka shift").assertIsDisplayed().performClick()
        assertEquals(1, opened)
    }

    @Test fun `transfer tanpa shift tidak diberi peringatan`() {
        show("transfer_hp_terang", noShift.copy(method = PiutangPaymentMethod.TRANSFER))
        composeRule.onNodeWithTag("piutang-bayar-tanpa-shift").assertDoesNotExist()
    }

    @Test @Config(qualifiers = "w390dp-h1100dp-mdpi")
    fun `akibat dan tujuan uang terbaca di bawah isian`() {
        show("tunai_hp_terang", cash)
        composeRule.onNodeWithTag("piutang-bayar-akibat").assertExists()
        composeRule.onNodeWithTag("piutang-bayar-tujuan").assertExists()
    }

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun `tanpa shift hp gelap`() = show("tanpa_shift_hp_gelap", noShift.copy(remainingChange = RemainingChange(900_000, 749_751)), DarkDagaraColors)

    @Test fun `shift belum terkirim`() = show("shift_belum_terkirim_hp_terang", cash.copy(shift = ReceivingShift.NOT_SENT))

    @Test @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun `tablet mendatar terang`() = show("tunai_tablet_mendatar_terang", cash)

    @Test @Config(qualifiers = "w820dp-h1180dp-night-mdpi")
    fun `tablet tegak gelap`() = show("tunai_tablet_tegak_gelap", cash, DarkDagaraColors)

    @Test @Config(qualifiers = "w390dp-h1800dp-mdpi")
    fun `huruf 200 persen`() = show("tanpa_shift_huruf_200", noShift, fontScale = 2f)
}
