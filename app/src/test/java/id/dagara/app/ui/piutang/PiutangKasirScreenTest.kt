package id.dagara.app.ui.piutang

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureScreenRoboImage
import id.dagara.app.ui.common.LocalBusinessZone
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import java.io.File
import java.time.Instant
import java.time.ZoneId
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Yang hanya tampil untuk kasir di halaman piutang bersama. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h844dp-mdpi")
class PiutangKasirScreenTest {
    @get:Rule val composeRule = createComposeRule()

    private val loadedAt = Instant.parse("2026-12-27T07:30:00Z").toEpochMilli()
    private val cashier = PiutangCapabilities(isCashier = true)

    private fun show(name: String, content: @Composable () -> Unit) {
        composeRule.setContent { CompositionLocalProvider(LocalBusinessZone provides ZoneId.of("Asia/Jakarta"), content = content) }
        composeRule.waitForIdle()
        captureScreenRoboImage(File("build/roborazzi/kasir_piutang_$name.png"), roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
    }

    @Composable
    private fun Piutang(state: PiutangUiState, colors: DagaraColorTokens = LightDagaraColors) = PiutangScreen(
        state = state,
        onBack = {}, onSelectTab = {}, onOpenSearch = {}, onCloseSearch = {}, onQueryChange = {},
        onApplyTagihanFilter = {}, onRemoveTagihanChip = {}, onResetTagihanFilter = {},
        onApplyPaymentFilter = {}, onRemovePaymentChip = {}, onResetPaymentFilter = {}, onShowAllPaymentDates = {},
        onRetryAging = {}, onCustomerClick = {}, onPaymentClick = {}, onClosePaymentDetail = {},
        onRequestCancelPayment = {}, onDismissCancelDialog = {}, onConfirmCancelPayment = {},
        onPrintPaymentReceipt = {}, onOpenQuickBill = {}, onCloseQuickBill = {}, onLoadQuickBillCustomer = {},
        onAddAdjustment = {}, onAddOpeningBalance = {}, onShowFeedback = {}, onDismissFeedback = {},
        colors = colors,
    )

    @Test fun `data lama tetap tampil dengan waktunya`() {
        show("data_lama_hp_terang") { Piutang(samplePiutangUiState().copy(capabilities = cashier, tagihanError = "putus", customersLoadedAt = loadedAt)) }
        composeRule.onNodeWithTag("piutang-data-lama").assertIsDisplayed()
    }

    @Test @Config(qualifiers = "w820dp-h1180dp-night-mdpi")
    fun `detail tablet gelap`() {
        show("detail_data_lama_tablet_gelap") {
            PiutangDetailScreen(
                state = samplePiutangDetailUiState().copy(capabilities = cashier, isStale = true, cachedAtMillis = loadedAt),
                onBack = {}, onSelectSegment = {}, onPayAllClick = {}, onPaySingleNoteClick = {},
                onOpenWhatsApp = {}, onCloseWhatsApp = {}, onNoteClick = {}, onCloseNoteDetail = {},
                onPaymentClick = {}, onClosePaymentDetail = {}, onRequestCancelPayment = {},
                onDismissCancelDialog = {}, onConfirmCancelPayment = {}, onPrintPaymentReceipt = {},
                onShowFeedback = {}, onDismissFeedback = {}, onRetry = {}, colors = DarkDagaraColors,
            )
        }
        composeRule.onNodeWithTag("piutang-data-lama").assertIsDisplayed()
    }

    @Test fun `detail pembayaran menyebut siapa yang bisa membatalkan`() {
        show("detail_pembayaran_hp_terang") {
            Piutang(samplePiutangUiState(PiutangTab.PEMBAYARAN).copy(capabilities = cashier, selectedPayment = samplePiutangPayments().first()))
        }
        composeRule.onNodeWithTag("piutang-payment-cancel-btn", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag("piutang-payment-cancel-note", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
    }
}
