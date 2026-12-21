package id.dagara.app.ui.piutang

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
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
class PiutangDetailBayarBehaviorTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun detailShowsSegmentsNoteDetailSheetAndWhatsAppFormatSwitch() {
        var state by mutableStateOf(samplePiutangDetailUiState())
        composeRule.setContent {
            PiutangDetailScreen(
                state = state,
                onBack = {},
                onSelectSegment = { state = state.copy(activeSegment = it) },
                onPayAllClick = {},
                onPaySingleNoteClick = {},
                onOpenWhatsApp = { state = state.copy(whatsAppOpen = true) },
                onCloseWhatsApp = { state = state.copy(whatsAppOpen = false) },
                onNoteClick = { state = state.copy(selectedNote = it) },
                onCloseNoteDetail = { state = state.copy(selectedNote = null) },
                onPaymentClick = {},
                onClosePaymentDetail = {},
                onRequestCancelPayment = {},
                onDismissCancelDialog = {},
                onConfirmCancelPayment = {},
                onPrintPaymentReceipt = {},
                onShowFeedback = {},
                onDismissFeedback = {},
                onRetry = {},
                colors = LightDagaraColors,
            )
        }

        // Segmen Nota aktif -> buka lembar Detail nota
        composeRule.onNodeWithTag("piutang-detail-hero").assertIsDisplayed()
        composeRule.onNodeWithTag("piutang-note-row-rec-1").performClick()
        composeRule.onNodeWithTag("piutang-note-detail-sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("piutang-note-pay-btn").assertIsDisplayed()
        composeRule.onNodeWithTag("piutang-note-detail-close").performClick()

        // Segmen Pembayaran
        composeRule.onNodeWithTag("piutang-detail-seg-PEMBAYARAN").performClick()
        composeRule.onNodeWithTag("piutang-payment-row-pay-1").assertIsDisplayed()

        // Lembar Tagih WhatsApp: pindah Ringkas -> Rincian nota
        composeRule.onNodeWithTag("piutang-detail-wa-btn").performClick()
        composeRule.onNodeWithTag("piutang-wa-sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("piutang-wa-format-RINCIAN_NOTA").performClick()
        composeRule.onNodeWithTag("piutang-wa-copy").assertIsDisplayed()
        composeRule.onNodeWithTag("piutang-wa-send").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun bayarShowsOfflineBannerAndDisablesSubmitAndPresetsWork() {
        var state by mutableStateOf(samplePiutangBayarUiState(isOnline = false, amountDigits = "500000"))
        var submitClicks = 0
        composeRule.setContent {
            PiutangBayarScreen(
                state = state,
                onBack = {},
                onAmountChanged = { state = state.copy(amountDigits = it) },
                onSelectPresetOverdue = {
                    val overdue = state.preview.overdueSelectedRemaining
                    state = state.copy(amountDigits = overdue.toString())
                },
                onSelectPresetFull = {
                    val full = state.preview.totalSelectedRemaining
                    state = state.copy(amountDigits = full.toString())
                },
                onMethodChanged = { state = state.copy(method = it) },
                onReferenceChanged = {},
                onNotesChanged = {},
                onToggleInvoice = {},
                onToggleSelectAll = {},
                onSubmit = { submitClicks++ },
                onRetryLoad = {},
                colors = LightDagaraColors,
            )
        }

        // Offline -> pesan wajib online & tombol Simpan mati
        composeRule.onNodeWithTag("piutang-bayar-offline-banner").assertIsDisplayed()
        composeRule.onNodeWithTag("piutang-bayar-submit-btn").assertIsNotEnabled()
        assertEquals(0, submitClicks)

        // Kembali online -> preset Lewat tempo & Lunasi semua
        state = state.copy(isOnline = true)
        composeRule.onNodeWithTag("piutang-bayar-preset-overdue").performClick()
        composeRule.onNodeWithTag("piutang-bayar-preset-full").performClick()
        composeRule.onNodeWithTag("piutang-bayar-remaining-after").assertTextEquals("Lunas")
        composeRule.onNodeWithTag("piutang-bayar-submit-btn").performClick()
        assertEquals(1, submitClicks)
    }
}
