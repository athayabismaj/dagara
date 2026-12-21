package id.dagara.app.ui.kasharian

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import id.dagara.app.ui.theme.LightDagaraColors
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class KasHarianBehaviorTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun tabsDayGroupingFilterAndDetailSheetsWork() {
        var state by mutableStateOf(sampleKasHarianUiState())
        var forceCloseRequestedFor: String? = null

        composeRule.setContent {
            KasHarianScreen(
                state = state,
                onBack = {},
                onSelectTab = { state = state.copy(activeTab = it) },
                onOpenSearch = { state = state.copy(searchOpen = true) },
                onCloseSearch = { state = state.copy(searchOpen = false, query = "") },
                onQueryChange = { state = state.copy(query = it) },
                onApplyShiftFilter = { state = state.copy(shiftFilter = it) },
                onApplyExpenseFilter = { state = state.copy(expenseFilter = it) },
                onRemoveShiftChip = {},
                onRemoveExpenseChip = {},
                onResetActiveFilter = {},
                onShowAllDates = {},
                onShiftClick = { state = state.copy(selectedShift = it) },
                onExpenseClick = { state = state.copy(selectedExpense = it) },
                onOpenShiftById = {},
                onOpenExpensesForShift = {},
                onCloseDetailSheets = { state = state.copy(selectedShift = null, selectedExpense = null) },
                onRequestForceClose = { forceCloseRequestedFor = it.id },
                onDismissForceClose = {},
                onConfirmForceClose = { _, _ -> },
                onPrintShiftReport = {},
                onDismissFeedback = {},
                colors = LightDagaraColors,
            )
        }

        // Shift tab: ringkasan 1 baris + satu kartu daftar dengan kotak tanggal (tanpa judul per hari)
        composeRule.onNodeWithText("Total kas").assertIsDisplayed()
        composeRule.onNodeWithText("Shift 02 · sejak 07.40").assertIsDisplayed()
        composeRule.onNodeWithText("Hari ini").assertDoesNotExist()
        composeRule.onNodeWithTag("shift-row-s-open-2").assertIsDisplayed()

        // Buka detail shift OPEN → tombol Tutup paksa shift tampil & Penjualan menampilkan data bersih
        composeRule.onNodeWithTag("shift-row-s-open-2").performClick()
        composeRule.onNodeWithText("Detail shift").assertIsDisplayed()
        composeRule.onNodeWithText("Kas di laci saat ini").assertIsDisplayed()
        composeRule.onNodeWithText("3 transaksi").assertIsDisplayed()
        composeRule.onNodeWithText("Non-tunai").assertIsDisplayed()
        composeRule.onNodeWithTag("detail-shift-force-close-btn").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("detail-shift-force-close-btn").performClick()
        assertEquals("s-open-2", forceCloseRequestedFor)

        // Tutup detail, buka shift tutup dengan voidedCount > 0 & netCashSales != totalCashSales
        composeRule.onNodeWithTag("detail-shift-close").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("shift-row-s-closed-09").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("detail-shift-scroll", useUnmergedTree = true).performScrollToNode(hasText("23 transaksi · 2 dibatalkan"))
        composeRule.onNodeWithText("23 transaksi · 2 dibatalkan").assertIsDisplayed()
        composeRule.onNodeWithTag("detail-shift-scroll", useUnmergedTree = true).performScrollToNode(hasText("Rp 752.000"))
        composeRule.onNodeWithText("Rp 752.000").assertIsDisplayed()
        composeRule.onNodeWithTag("detail-shift-scroll", useUnmergedTree = true).performScrollToNode(hasText("Rp 437.000"))
        composeRule.onNodeWithText("Rp 437.000").assertIsDisplayed()
        composeRule.onNodeWithTag("detail-shift-scroll", useUnmergedTree = true).performScrollToNode(hasText("Rp 315.000"))
        composeRule.onNodeWithText("Rp 315.000").assertIsDisplayed()
        // Hitungan kas tetap memakai totalCashSales (Rp 487.000), bukan netCashSales
        composeRule.onNodeWithTag("detail-shift-scroll", useUnmergedTree = true).performScrollToNode(hasText("Rp 487.000"))
        composeRule.onNodeWithText("Rp 487.000").assertIsDisplayed()

        // Tutup detail dan buka tab Pengeluaran
        composeRule.onNodeWithTag("detail-shift-close").performClick()
        composeRule.onNodeWithTag("kas-harian-tab-pengeluaran").performClick()
        composeRule.onNodeWithText("Total pengeluaran").assertIsDisplayed()
        composeRule.onNodeWithText("Ongkos kuli angkut semen dari truk").assertIsDisplayed()
        composeRule.onNodeWithText("Transport · Rina Kartika").assertIsDisplayed()
        composeRule.onNodeWithText("Hari ini").assertDoesNotExist()

        // Buka detail pengeluaran
        composeRule.onNodeWithTag("expense-row-exp-1").performClick()
        composeRule.onNodeWithText("Detail pengeluaran").assertIsDisplayed()
        composeRule.onNodeWithText("Tidak ada foto").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun filterSheetShowsCountOnlyWhenFullyLoaded() {
        val partialState = sampleKasHarianUiState().copy(
            shiftFullyLoaded = false,
            shiftTotalFromServer = 250L,
        )
        composeRule.setContent {
            KasHarianScreen(
                state = partialState,
                onBack = {}, onSelectTab = {}, onOpenSearch = {}, onCloseSearch = {}, onQueryChange = {},
                onApplyShiftFilter = {}, onApplyExpenseFilter = {}, onRemoveShiftChip = {}, onRemoveExpenseChip = {},
                onResetActiveFilter = {}, onShowAllDates = {}, onShiftClick = {}, onExpenseClick = {},
                onOpenShiftById = {}, onOpenExpensesForShift = {}, onCloseDetailSheets = {},
                onRequestForceClose = {}, onDismissForceClose = {}, onConfirmForceClose = { _, _ -> },
                onPrintShiftReport = {}, onDismissFeedback = {}, colors = LightDagaraColors,
            )
        }

        composeRule.onNodeWithTag("kas-harian-filter-btn").performClick()
        composeRule.onNodeWithText("Filter shift").assertIsDisplayed()
        // Saat parsial, tombol pakai "Terapkan filter", bukan "Tampilkan N shift"
        composeRule.onNodeWithText("Terapkan filter").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun emptyAndLoadingStatesDisplay() {
        composeRule.setContent {
            KasHarianScreen(
                state = sampleKasHarianUiState().copy(
                    allPeriodShifts = emptyList(),
                    shiftTotalFromServer = 0L,
                    shiftLoading = false,
                ),
                onBack = {}, onSelectTab = {}, onOpenSearch = {}, onCloseSearch = {}, onQueryChange = {},
                onApplyShiftFilter = {}, onApplyExpenseFilter = {}, onRemoveShiftChip = {}, onRemoveExpenseChip = {},
                onResetActiveFilter = {}, onShowAllDates = {}, onShiftClick = {}, onExpenseClick = {},
                onOpenShiftById = {}, onOpenExpensesForShift = {}, onCloseDetailSheets = {},
                onRequestForceClose = {}, onDismissForceClose = {}, onConfirmForceClose = { _, _ -> },
                onPrintShiftReport = {}, onDismissFeedback = {}, colors = LightDagaraColors,
            )
        }

        composeRule.onNodeWithText("Belum ada shift").assertIsDisplayed()
        composeRule.onNodeWithText("Lihat semua tanggal").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun detailShiftHidesSalesSectionWhenNullableFieldsAreNull() {
        val shiftWithoutSales = sampleShifts().first { it.id == "s-closed-10" }
        composeRule.setContent {
            KasHarianScreen(
                state = sampleKasHarianUiState().copy(selectedShift = shiftWithoutSales),
                onBack = {}, onSelectTab = {}, onOpenSearch = {}, onCloseSearch = {}, onQueryChange = {},
                onApplyShiftFilter = {}, onApplyExpenseFilter = {}, onRemoveShiftChip = {}, onRemoveExpenseChip = {},
                onResetActiveFilter = {}, onShowAllDates = {}, onShiftClick = {}, onExpenseClick = {},
                onOpenShiftById = {}, onOpenExpensesForShift = {}, onCloseDetailSheets = {},
                onRequestForceClose = {}, onDismissForceClose = {}, onConfirmForceClose = { _, _ -> },
                onPrintShiftReport = {}, onDismissFeedback = {}, colors = LightDagaraColors,
            )
        }

        composeRule.onNodeWithText("Detail shift").assertIsDisplayed()
        composeRule.onNodeWithText("Penjualan").assertDoesNotExist()
        composeRule.onNodeWithText("Transaksi").assertDoesNotExist()
        composeRule.onNodeWithText("Total penjualan").assertDoesNotExist()
        composeRule.onNodeWithText("Non-tunai").assertDoesNotExist()
    }
}
