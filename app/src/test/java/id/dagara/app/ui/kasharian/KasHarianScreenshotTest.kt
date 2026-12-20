package id.dagara.app.ui.kasharian

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Screenshot Roborazzi halaman Kas harian: `app/build/roborazzi/kas_harian_*.png`. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class KasHarianScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val options = RoborazziOptions(taskType = RoborazziTaskType.Record)

    private fun output(name: String) = File("build/roborazzi/$name.png").apply { parentFile?.mkdirs() }

    private fun capture(name: String, content: @Composable () -> Unit) {
        composeRule.setContent(content)
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(file = output(name), roborazziOptions = options)
    }

    @Composable
    private fun KasHarian(colors: DagaraColorTokens, state: KasHarianUiState = sampleKasHarianUiState()) {
        KasHarianScreen(
            state = state,
            onBack = {}, onSelectTab = {}, onOpenSearch = {}, onCloseSearch = {}, onQueryChange = {},
            onApplyShiftFilter = {}, onApplyExpenseFilter = {}, onRemoveShiftChip = {}, onRemoveExpenseChip = {},
            onResetActiveFilter = {}, onShowAllDates = {}, onShiftClick = {}, onExpenseClick = {},
            onOpenShiftById = {}, onOpenExpensesForShift = {}, onCloseDetailSheets = {},
            onRequestForceClose = {}, onDismissForceClose = {}, onConfirmForceClose = { _, _ -> },
            onPrintShiftReport = {}, onDismissFeedback = {}, colors = colors,
        )
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun hpTerangShift() = capture("kas_harian_hp_terang_shift") { KasHarian(LightDagaraColors) }

    @Test
    @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun hpGelapShift() = capture("kas_harian_hp_gelap_shift") { KasHarian(DarkDagaraColors) }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun hpTerangPengeluaran() = capture("kas_harian_hp_terang_pengeluaran") {
        KasHarian(LightDagaraColors, sampleKasHarianUiState().copy(activeTab = KasHarianTab.PENGELUARAN))
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun hpGelapPengeluaran() = capture("kas_harian_hp_gelap_pengeluaran") {
        KasHarian(DarkDagaraColors, sampleKasHarianUiState().copy(activeTab = KasHarianTab.PENGELUARAN))
    }

    @Test
    @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun tabletTegakTerang() = capture("kas_harian_tablet_tegak_terang") { KasHarian(LightDagaraColors) }

    @Test
    @Config(qualifiers = "w820dp-h1180dp-night-mdpi")
    fun tabletTegakGelap() = capture("kas_harian_tablet_tegak_gelap") { KasHarian(DarkDagaraColors) }

    @Test
    @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun tabletMendatarTerang() = capture("kas_harian_tablet_mendatar_terang") { KasHarian(LightDagaraColors) }

    @Test
    @Config(qualifiers = "w1180dp-h820dp-night-mdpi")
    fun tabletMendatarGelap() = capture("kas_harian_tablet_mendatar_gelap") { KasHarian(DarkDagaraColors) }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun detailShiftHpTerang() = capture("kas_harian_detail_shift_hp_terang") {
        KasHarian(
            LightDagaraColors,
            sampleKasHarianUiState().copy(selectedShift = sampleShifts().first { it.id == "s-closed-09" }),
        )
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun detailShiftHpGelap() = capture("kas_harian_detail_shift_hp_gelap") {
        KasHarian(
            DarkDagaraColors,
            sampleKasHarianUiState().copy(selectedShift = sampleShifts().first { it.id == "s-closed-09" }),
        )
    }

    @Test
    @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun detailShiftTabletTerang() = capture("kas_harian_detail_shift_tablet_terang") {
        KasHarian(
            LightDagaraColors,
            sampleKasHarianUiState().copy(selectedShift = sampleShifts().first { it.id == "s-closed-09" }),
        )
    }
}
