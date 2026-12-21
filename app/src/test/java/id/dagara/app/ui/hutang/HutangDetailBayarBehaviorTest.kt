package id.dagara.app.ui.hutang

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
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
class HutangDetailBayarBehaviorTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun detailHutangShowsSinglePayButtonAndNoteSheet() {
        var state by mutableStateOf(sampleHutangDetailUiState())
        var paySingleId: String? = null
        var payAllClicks = 0

        composeRule.setContent {
            HutangDetailScreen(
                state = state,
                onBack = {},
                onSelectSegment = { state = state.copy(activeSegment = it) },
                onPayAllClick = { payAllClicks++ },
                onPaySingleNoteClick = { paySingleId = it.id },
                onNoteClick = { state = state.copy(selectedNote = it) },
                onCloseNoteDetail = { state = state.copy(selectedNote = null) },
                onPaymentClick = { state = state.copy(selectedPayment = it) },
                onClosePaymentDetail = { state = state.copy(selectedPayment = null) },
                onRequestCancelPayment = {},
                onDismissCancelDialog = {},
                onConfirmCancelPayment = {},
                onPrintPaymentReceipt = {},
                onDismissFeedback = {},
                onRetry = {},
                colors = LightDagaraColors,
            )
        }

        composeRule.onNodeWithTag("hutang-detail-hero").assertIsDisplayed()
        composeRule.onNodeWithText("Sisa hutang").assertIsDisplayed()
        composeRule.onNodeWithTag("hutang-detail-pay-btn").assertIsDisplayed().performClick()
        assertEquals(1, payAllClicks)
        // Tidak ada tombol WhatsApp di Detail hutang
        composeRule.onNodeWithText("Tagih WhatsApp").assertDoesNotExist()

        // Buka lembar Detail nota -> Bayar nota ini
        composeRule.onNodeWithTag("hutang-note-row-pay-1").performClick()
        composeRule.onNodeWithTag("hutang-note-detail-sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("hutang-note-pay-btn").performClick()
        assertEquals("pay-1", paySingleId)

        // Pindah ke segmen Pembayaran
        composeRule.onNodeWithTag("hutang-detail-seg-PEMBAYARAN").performClick()
        composeRule.onNodeWithTag("hutang-payment-row-sp-batch-1").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun bayarHutangShowsOfflineBannerAndDisablesSubmit() {
        composeRule.setContent {
            HutangBayarScreen(
                state = sampleHutangBayarUiState(isOnline = false),
                onBack = {},
                onAmountChanged = {},
                onSelectPresetOverdue = {},
                onSelectPresetFull = {},
                onMethodChanged = {},
                onReferenceChanged = {},
                onNotesChanged = {},
                onToggleInvoice = {},
                onToggleSelectAll = {},
                onSubmit = {},
                onRetryLoad = {},
                colors = LightDagaraColors,
            )
        }

        composeRule.onNodeWithTag("hutang-bayar-offline-banner").assertIsDisplayed()
        composeRule.onNodeWithTag("hutang-bayar-submit-btn").assertIsNotEnabled()
    }
}
