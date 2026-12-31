package id.dagara.app.ui.kasharian

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.OutsideHoursPermit
import id.dagara.app.ui.kasharian.components.KasHarianFilterSheet
import id.dagara.app.ui.kasharian.components.ShiftDetailSheet
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.theme.LocalDagaraColors
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val PHONE = "w390dp-h1100dp-mdpi"
private const val TABLET = "w1180dp-h820dp-mdpi"

@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = PHONE)
class ShiftHoursTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val samples = sampleShifts()
    private val normal = samples[0]
    private val withoutPermit = samples[1].copy(openedOutsideHours = true, outsideHoursTransactionCount = 4)
    private val withPermit = samples[2].copy(openedOutsideHours = true, outsideHoursPermit = OutsideHoursPermit("p1", "Budi"))
    private val soldLate = samples[3].copy(outsideHoursTransactionCount = 3)
    private val all = listOf(normal, withoutPermit, withPermit, soldLate)

    @Test
    fun `tiga label dibedakan dan shift biasa tanpa label`() {
        assertNull(shiftHoursText(normal))
        assertEquals("Dibuka di luar jam tanpa izin", shiftHoursText(withoutPermit))
        assertEquals("Dibuka di luar jam, diizinkan Budi", shiftHoursText(withPermit))
        assertEquals("Jualan lewat jam tutup", shiftHoursText(soldLate))
    }

    @Test
    fun `saringan jam buka tidak mencampur jualan lewat tutup dengan tanpa izin`() {
        fun shown(hours: ShiftHoursFilter) = filterShifts(all, ShiftFilterState(hours = hours), "").map(CashSession::id).toSet()

        assertEquals(all.map { it.id }.toSet(), shown(ShiftHoursFilter.SEMUA))
        assertEquals(setOf(withoutPermit.id), shown(ShiftHoursFilter.TANPA_IZIN))
        assertEquals(setOf(withPermit.id), shown(ShiftHoursFilter.DENGAN_IZIN))
        assertEquals(setOf(soldLate.id), shown(ShiftHoursFilter.LEWAT_TUTUP))
        assertFalse(ShiftFilterState().hasActiveChips())
        assertTrue(ShiftFilterState(hours = ShiftHoursFilter.LEWAT_TUTUP).hasActiveChips())
        assertTrue(ShiftFilterState(hours = ShiftHoursFilter.LEWAT_TUTUP).isDirty())
    }

    @Test
    fun `memilih saringan di lembar filter`() {
        var applied: ShiftFilterState? = null
        showFilter(LightDagaraColors, isTablet = false) { applied = it }

        composeRule.onNodeWithTag("filter-hours-LEWAT_TUTUP", useUnmergedTree = true).performScrollTo().performClick()
        composeRule.onNodeWithTag("filter-apply-btn").performClick()

        assertEquals(ShiftHoursFilter.LEWAT_TUTUP, applied?.hours)
    }

    @Test
    fun `detail menjelaskan jualan lewat jam tutup sebagai hal biasa`() {
        showDetail(soldLate, LightDagaraColors, isTablet = false)

        composeRule.onNodeWithText("3 nota dibuat setelah jam tutup. Biasa terjadi bila masih ada pembeli.", useUnmergedTree = true)
            .performScrollTo().assertIsDisplayed()
        composeRule.onAllNodesWithText("Dibuka di luar jam tanpa izin").assertCountEquals(0)
    }

    private fun showFilter(colors: DagaraColorTokens, isTablet: Boolean, onApply: (ShiftFilterState) -> Unit = {}) = show(colors) {
        KasHarianFilterSheet(
            isShiftTab = true,
            today = sampleKasHarianToday(),
            isTablet = isTablet,
            initialShiftFilter = sampleKasHarianUiState().shiftFilter,
            initialExpenseFilter = sampleKasHarianUiState().expenseFilter,
            allShifts = all,
            allExpenses = emptyList(),
            shiftFullyLoaded = true,
            expenseFullyLoaded = true,
            cashiers = sampleKasirs(),
            colors = colors,
            onDismiss = {},
            onApplyShift = onApply,
            onApplyExpense = {},
        )
    }

    private fun showDetail(session: CashSession, colors: DagaraColorTokens, isTablet: Boolean) = show(colors) {
        ShiftDetailSheet(session, sampleKasHarianToday(), isTablet, false, colors, {}, {}, {}, {})
    }

    private fun showList(colors: DagaraColorTokens) = show(colors) {
        KasHarianScreen(
            state = sampleKasHarianUiState().copy(allPeriodShifts = all),
            onBack = {}, onSelectTab = {}, onOpenSearch = {}, onCloseSearch = {}, onQueryChange = {},
            onApplyShiftFilter = {}, onApplyExpenseFilter = {}, onRemoveShiftChip = {}, onRemoveExpenseChip = {},
            onResetActiveFilter = {}, onShowAllDates = {}, onShiftClick = {}, onExpenseClick = {}, onOpenShiftById = {},
            onOpenExpensesForShift = {}, onCloseDetailSheets = {}, onRequestForceClose = {}, onConfirmForceClose = { _, _ -> },
            onDismissForceClose = {}, onPrintShiftReport = {}, onDismissFeedback = {},
        )
    }

    private fun show(colors: DagaraColorTokens, content: @androidx.compose.runtime.Composable () -> Unit) {
        composeRule.setContent { CompositionLocalProvider(LocalDagaraColors provides colors, content = content) }
        composeRule.waitForIdle()
    }

    private fun capture(name: String) = composeRule.onAllNodes(isRoot()).onLast().captureRoboImage(
        file = File("build/roborazzi/jam_buka_kas_harian_$name.png").apply { parentFile?.mkdirs() },
        roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
    )

    @Test fun daftarHpTerang() { showList(LightDagaraColors); capture("daftar_hp_terang") }
    @Test fun daftarHpGelap() { showList(DarkDagaraColors); capture("daftar_hp_gelap") }
    @Test @Config(qualifiers = TABLET) fun daftarTablet() { showList(LightDagaraColors); capture("daftar_tablet_terang") }
    @Test @Config(qualifiers = TABLET) fun daftarTabletGelap() { showList(DarkDagaraColors); capture("daftar_tablet_gelap") }
    @Test fun saringanHpTerang() { showFilter(LightDagaraColors, false); capture("saringan_hp_terang") }
    @Test fun saringanHpGelap() { showFilter(DarkDagaraColors, false); capture("saringan_hp_gelap") }
    @Test @Config(qualifiers = TABLET) fun saringanTablet() { showFilter(LightDagaraColors, true); capture("saringan_tablet_terang") }
    @Test fun detailHpTerang() {
        showDetail(soldLate, LightDagaraColors, false)
        composeRule.onNodeWithTag("shift-hours-${soldLate.id}", useUnmergedTree = true).performScrollTo()
        capture("detail_hp_terang")
    }
    @Test @Config(qualifiers = TABLET) fun detailTabletGelap() {
        showDetail(withoutPermit, DarkDagaraColors, true)
        composeRule.onNodeWithTag("shift-hours-${withoutPermit.id}", useUnmergedTree = true).performScrollTo()
        capture("detail_tablet_gelap")
    }
}
