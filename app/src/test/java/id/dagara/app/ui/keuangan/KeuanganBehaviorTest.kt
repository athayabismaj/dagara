package id.dagara.app.ui.keuangan

import android.app.Application
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
class KeuanganBehaviorTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun summaryCardsDisplayAllStatesAndNavigateCorrectly() {
        var clicked: KeuanganActionId? = null
        var state by mutableStateOf(sampleKeuanganUiState())

        composeRule.setContent {
            KeuanganScreen(
                state = state,
                onAction = { clicked = it },
                colors = LightDagaraColors,
            )
        }

        // Shift buka + lewat tempo (kartu ringkasan memakai clearAndSetSemantics -> cek contentDescription)
        composeRule.onNodeWithContentDescription("Kas di laci, Rp 488.500, dari 2 shift yang buka").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Piutang, Rp 19,16 juta, 24 nota lewat tempo").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Hutang, Rp 68,81 juta, 3 nota lewat tempo").assertIsDisplayed()

        // Grup menu & baris baru (Laporan bukan "Laporan bisnis & penjualan")
        composeRule.onNode(hasText("Kas & laporan") and isHeading()).assertIsDisplayed()
        composeRule.onNode(hasText("Tagihan") and isHeading()).assertIsDisplayed()
        composeRule.onNodeWithText("Kas harian").assertIsDisplayed()
        composeRule.onNodeWithText("Laporan").assertIsDisplayed()
        composeRule.onNodeWithText("Piutang pelanggan").assertIsDisplayed()
        composeRule.onNodeWithText("Hutang supplier").assertIsDisplayed()
        composeRule.onNodeWithText("Laporan bisnis & penjualan").assertDoesNotExist()

        // Navigasi dari kartu ringkasan
        composeRule.onNodeWithTag("keuangan-kartu-kas").performClick()
        assertEquals(KeuanganActionId.DAILY_CASH, clicked)
        composeRule.onNodeWithTag("keuangan-kartu-piutang").performClick()
        assertEquals(KeuanganActionId.RECEIVABLES, clicked)
        composeRule.onNodeWithTag("keuangan-kartu-hutang").performClick()
        assertEquals(KeuanganActionId.SUPPLIER_DEBTS, clicked)
        composeRule.onNodeWithTag("keuangan-baris-REPORTS").performClick()
        assertEquals(KeuanganActionId.REPORTS, clicked)

        // Semua shift tutup + setoran terakhir, tidak ada lewat tempo
        state = state.copy(
            openShiftCount = 0,
            openCashTotal = 0L,
            hasAnyClosedShift = true,
            lastClosedDeposit = 418_500L,
            receivablesOverdueCount = 0L,
            payablesOutstanding = 0L,
            payablesOverdueCount = 0L,
        )
        composeRule.onNodeWithContentDescription("Kas di laci, semua shift tutup, setoran terakhir Rp 418.500").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Piutang, Rp 19,16 juta, belum ada yang lewat tempo").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Hutang, Rp 0, tidak ada tagihan").assertIsDisplayed()

        // Belum pernah ada shift
        state = state.copy(hasAnyClosedShift = false, lastClosedDeposit = null)
        composeRule.onNodeWithContentDescription("Kas di laci, semua shift tutup, belum ada setoran").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun loadingAndCapabilityFilteringWork() {
        composeRule.setContent {
            KeuanganScreen(
                state = sampleKeuanganUiState().copy(
                    hasLoadedCash = false,
                    hasLoadedDashboard = false,
                    loading = true,
                    capabilities = KeuanganCapabilities(
                        canViewCashSessions = true,
                        canViewReports = false,
                        canViewReceivables = false,
                        canViewPayables = false,
                    ),
                ),
                onAction = {},
                colors = LightDagaraColors,
            )
        }

        composeRule.onNodeWithContentDescription("Kas di laci, memuat").assertIsDisplayed()
        composeRule.onNodeWithTag("keuangan-kartu-piutang").assertDoesNotExist()
        composeRule.onNodeWithTag("keuangan-grup-tagihan").assertDoesNotExist()
        composeRule.onNodeWithTag("keuangan-baris-REPORTS").assertDoesNotExist()
        composeRule.onNodeWithTag("keuangan-baris-DAILY_CASH").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun accessibilityDescriptionMatchesCompactFormat() {
        composeRule.setContent {
            KeuanganScreen(
                state = sampleKeuanganUiState(),
                onAction = {},
                scrollState = ScrollState(0),
                colors = LightDagaraColors,
            )
        }
        composeRule.onNodeWithContentDescription("Piutang, Rp 19,16 juta, 24 nota lewat tempo").assertIsDisplayed()
    }

    @Test
    fun compactAndFullRupiahFormattingRules() {
        assertEquals("19,16", formatCompactRupiahParts(19_164_971L).number)
        assertEquals("jt", formatCompactRupiahParts(19_164_971L).unit)
        assertEquals("1,2", formatCompactRupiahParts(1_200_000L).number)
        assertEquals("418.500", formatCompactRupiahParts(418_500L).number)
        assertEquals("", formatCompactRupiahParts(418_500L).unit)
        assertEquals("Rp 418.500", formatRupiahFull(418_500L))
        assertEquals("−Rp 5.000", formatRupiahFull(-5_000L))
    }
}
