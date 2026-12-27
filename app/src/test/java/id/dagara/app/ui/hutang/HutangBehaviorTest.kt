package id.dagara.app.ui.hutang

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
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import id.dagara.app.ui.hutang.batal.SupplierCancelState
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
class HutangBehaviorTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun tagihanTabShowsSummarySearchAndSpeedDialFab() {
        var state by mutableStateOf(sampleHutangUiState(HutangTab.TAGIHAN))
        var recordBillClicks = 0
        var adjustmentClicks = 0

        composeRule.setContent {
            HutangScreen(
                state = state,
                onBack = {},
                onSelectTab = { state = state.copy(activeTab = it) },
                onOpenSearch = { state = state.copy(searchOpen = true) },
                onCloseSearch = { state = state.copy(searchOpen = false, query = "") },
                onQueryChange = { state = state.copy(query = it) },
                onApplyTagihanFilter = { state = state.copy(tagihanFilter = it) },
                onRemoveTagihanChip = {},
                onResetTagihanFilter = {},
                onApplyPaymentFilter = { state = state.copy(paymentFilter = it) },
                onRemovePaymentChip = {},
                onResetPaymentFilter = {},
                onShowAllPaymentDates = {},
                onRetryAging = {},
                onRetryTagihan = {},
                onSupplierClick = {},
                onPaymentClick = { state = state.copy(selectedPayment = it) },
                onClosePaymentDetail = { state = state.copy(selectedPayment = null) },
                onRequestCancelPayment = { state = state.copy(cancel = SupplierCancelState(it)) },
                onDismissCancelDialog = { state = state.copy(cancel = null) },
                onConfirmCancelPayment = {},
                onPrintPaymentReceipt = {},
                onRecordBillClick = { recordBillClicks++ },
                onAdjustmentClick = { adjustmentClicks++ },
                onDismissFeedback = {},
                autoFocusSearch = false,
                colors = LightDagaraColors,
            )
        }

        // Desain 21 Des: Umur tagihan dipindah ke Laporan; tab Tagihan langsung SummaryOneRow
        composeRule.onNodeWithTag("hutang-aging-card").assertDoesNotExist()
        composeRule.onNodeWithText("Umur tagihan").assertDoesNotExist()
        composeRule.onNodeWithTag("hutang-tagihan-summary").assertIsDisplayed()
        composeRule.onNodeWithText("Total hutang").assertIsDisplayed()
        composeRule.onNodeWithText("Posisi 19 Des 2026").assertIsDisplayed()
        composeRule.onNodeWithText("Rp 68.806.800").assertIsDisplayed()
        composeRule.onNodeWithText("9 nota · 3 supplier").assertIsDisplayed()
        composeRule.onNodeWithText("Tempo terdekat").assertDoesNotExist()
        composeRule.onNodeWithTag("hutang-sort-toggle").assertDoesNotExist()
        composeRule.onNodeWithTag("hutang-supplier-row-sup-1").assertIsDisplayed()

        // Cari supplier
        composeRule.onNodeWithTag("hutang-search-open").performClick()
        composeRule.onNodeWithTag("hutang-search-input").performTextInput("Baja")
        composeRule.onNodeWithTag("hutang-supplier-row-sup-2").assertIsDisplayed()
        composeRule.onNodeWithTag("hutang-supplier-row-sup-1").assertDoesNotExist()
        composeRule.onNodeWithTag("hutang-search-close").performClick()

        // Tab pembayaran: " · 3 nota" tetap tampil di layar HP sempit
        composeRule.onNodeWithTag("hutang-tab-pembayaran").performClick()
        composeRule.onNodeWithTag("hutang-payment-row-sp-batch-1-nota", useUnmergedTree = true)
            .assertIsDisplayed()
        composeRule.onNodeWithText(" · 3 nota", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("hutang-tab-tagihan").performClick()

        // Speed dial HP: Catat tagihan & Penyesuaian
        composeRule.onNodeWithTag("hutang-fab").performClick()
        composeRule.onNodeWithTag("hutang-fab-record-bill").assertIsDisplayed().performClick()
        assertEquals(1, recordBillClicks)

        composeRule.onNodeWithTag("hutang-fab").performClick()
        composeRule.onNodeWithTag("hutang-fab-adjustment").assertIsDisplayed().performClick()
        assertEquals(1, adjustmentClicks)
    }

    @Test
    @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun tabletHeaderHasRecordBillAndMoreAdjustmentMenu() {
        var recordBillClicks = 0
        var adjustmentClicks = 0
        var state by mutableStateOf(sampleHutangUiState(HutangTab.PEMBAYARAN))

        composeRule.setContent {
            HutangScreen(
                state = state,
                onBack = {},
                onSelectTab = { state = state.copy(activeTab = it) },
                onOpenSearch = {}, onCloseSearch = {}, onQueryChange = {},
                onApplyTagihanFilter = {}, onRemoveTagihanChip = {}, onResetTagihanFilter = {},
                onApplyPaymentFilter = {}, onRemovePaymentChip = {}, onResetPaymentFilter = {}, onShowAllPaymentDates = {},
                onRetryAging = {}, onRetryTagihan = {}, onSupplierClick = {},
                onPaymentClick = { state = state.copy(selectedPayment = it) },
                onClosePaymentDetail = { state = state.copy(selectedPayment = null) },
                onRequestCancelPayment = { state = state.copy(cancel = SupplierCancelState(it)) },
                onDismissCancelDialog = { state = state.copy(cancel = null) },
                onConfirmCancelPayment = {},
                onPrintPaymentReceipt = {},
                onRecordBillClick = { recordBillClicks++ },
                onAdjustmentClick = { adjustmentClicks++ },
                onDismissFeedback = {},
                colors = LightDagaraColors,
            )
        }

        // Tab pembayaran: Total dibayar & 1 baris batch "3 nota"
        composeRule.onNodeWithText("Total dibayar").assertIsDisplayed()
        composeRule.onNodeWithText("2 pembayaran · 1 dibatalkan").assertIsDisplayed()
        composeRule.onNodeWithTag("hutang-payment-row-sp-batch-1-nota", useUnmergedTree = true)
            .assertIsDisplayed()
        composeRule.onNodeWithText(" · 3 nota", useUnmergedTree = true).assertIsDisplayed()

        // Tombol header tablet
        composeRule.onNodeWithTag("hutang-header-record-bill").assertIsDisplayed().performClick()
        assertEquals(1, recordBillClicks)
        composeRule.onNodeWithTag("hutang-header-more").performClick()
        composeRule.onNodeWithTag("hutang-menu-adjustment").assertIsDisplayed().performClick()
        assertEquals(1, adjustmentClicks)

        // Detail pembayaran & dialog batalkan (alasan wajib)
        composeRule.onNodeWithTag("hutang-payment-row-sp-batch-1").performClick()
        composeRule.onNodeWithTag("hutang-payment-detail-sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("hutang-payment-print-btn").assertIsDisplayed()
        composeRule.onNodeWithTag("hutang-payment-detail-scroll", useUnmergedTree = true).performTouchInput {
            swipeUp()
            swipeUp()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hutang-payment-cancel-btn").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("hutang-cancel-dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("hutang-cancel-confirm-btn").assertIsNotEnabled()
        composeRule.onNodeWithTag("hutang-cancel-reason-input").performTextInput("Salah transfer")
        composeRule.onNodeWithTag("hutang-cancel-confirm-btn").assertIsEnabled()
    }
}
