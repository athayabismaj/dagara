package id.dagara.app.ui.kasharian

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import java.math.BigDecimal
import id.dagara.app.data.model.CashEntryCancellation
import id.dagara.app.data.model.OverdrawnExpense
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

    private val overdrawnShift = sampleShifts().first { it.isOpenShift() }.copy(
        totalManualCashIn = BigDecimal(150_000), systemCash = BigDecimal(326_500),
        overdrawnExpenses = listOf(OverdrawnExpense("EXP-19122026-001", BigDecimal(150_000), BigDecimal(50_000))),
    )
    private val cancelledExpense = sampleExpenses()[1].copy(id = "batal", cancellation = CashEntryCancellation("Salah nominal", "2026-12-10T10:30:00+07:00", "Bambang Setiawan"))
    private val cancelledState = sampleKasHarianUiState().let { it.copy(activeTab = KasHarianTab.PENGELUARAN, allPeriodExpenses = it.allPeriodExpenses + cancelledExpense) }

    @Test
    @Config(qualifiers = "w390dp-h1200dp-mdpi")
    fun kasKeluarMelebihiLaciTerang() = capture("kas_harian_melebihi_laci_hp_terang") { KasHarian(LightDagaraColors, sampleKasHarianUiState().copy(selectedShift = overdrawnShift)) }

    @Test
    @Config(qualifiers = "w820dp-h1180dp-night-mdpi")
    fun kasKeluarMelebihiLaciTabletGelap() = capture("kas_harian_melebihi_laci_tablet_gelap") { KasHarian(DarkDagaraColors, sampleKasHarianUiState().copy(selectedShift = overdrawnShift)) }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun pengeluaranBatalTerang() = capture("kas_harian_batal_hp_terang") { KasHarian(LightDagaraColors, cancelledState) }

    @Test
    @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun detailPengeluaranBatalGelap() = capture("kas_harian_batal_detail_hp_gelap") { KasHarian(DarkDagaraColors, cancelledState.copy(selectedExpense = cancelledExpense)) }

    private val recoveredState = sampleKasHarianUiState().let { it.copy(allPeriodShifts = listOf(sampleRecoveredShift()) + it.allPeriodShifts) }
    private val changedShift = sampleShifts().first { it.id == "s-closed-09" }.copy(adjustmentsAfterClose = sampleShiftChanges())

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun shiftSusulanDaftarHpTerang() = capture("kas_harian_shift_susulan_daftar_hp_terang") { KasHarian(LightDagaraColors, recoveredState) }

    @Test
    @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun shiftSusulanDaftarHpGelap() = capture("kas_harian_shift_susulan_daftar_hp_gelap") { KasHarian(DarkDagaraColors, recoveredState) }

    @Test
    @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun shiftSusulanDaftarTabletTerang() = capture("kas_harian_shift_susulan_daftar_tablet_terang") { KasHarian(LightDagaraColors, recoveredState) }

    @Test
    @Config(qualifiers = "w390dp-h1500dp-mdpi")
    fun shiftSusulanDetailHpTerang() = capture("kas_harian_shift_susulan_detail_hp_terang") {
        KasHarian(LightDagaraColors, recoveredState.copy(selectedShift = sampleRecoveredShift()))
    }

    @Test
    @Config(qualifiers = "w390dp-h1500dp-night-mdpi")
    fun shiftBerubahDetailHpGelap() = capture("kas_harian_shift_berubah_detail_hp_gelap") {
        KasHarian(DarkDagaraColors, recoveredState.copy(selectedShift = changedShift))
    }

    @Test
    @Config(qualifiers = "w820dp-h1400dp-night-mdpi")
    fun shiftSusulanDetailTabletGelap() = capture("kas_harian_shift_susulan_detail_tablet_gelap") {
        KasHarian(DarkDagaraColors, recoveredState.copy(selectedShift = sampleRecoveredShift()))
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
