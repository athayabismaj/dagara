package id.dagara.app.ui.piutang

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import id.dagara.app.ui.common.LocalBusinessZone
import id.dagara.app.ui.theme.LightDagaraColors
import java.time.LocalDate
import java.time.ZoneId
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** HP memakai jam New York, usahanya di Jayapura: tanggal dan jam piutang mengikuti usahanya. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h844dp-mdpi")
class PiutangBusinessZoneTest {
    @get:Rule val composeRule = createComposeRule()

    private val phoneZone = TimeZone.getDefault()
    private val today = LocalDate.of(2026, 12, 19)

    // 19 Des 01.30 di Jayapura, masih 18 Des 11.30 di New York.
    private val payment = samplePiutangPayments().first { it.id == "pay-2" }.copy(paidAt = "2026-12-18T16:30:00Z")

    @Before fun setUp() = TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))
    @After fun tearDown() = TimeZone.setDefault(phoneZone)

    private fun show(state: PiutangDetailUiState) = composeRule.setContent {
        CompositionLocalProvider(LocalBusinessZone provides ZoneId.of("Asia/Jayapura")) {
            PiutangDetailScreen(
                state = state,
                onBack = {}, onSelectSegment = {}, onPayAllClick = {}, onPaySingleNoteClick = {},
                onOpenWhatsApp = {}, onCloseWhatsApp = {}, onNoteClick = {}, onCloseNoteDetail = {},
                onPaymentClick = {}, onClosePaymentDetail = {}, onRequestCancelPayment = {},
                onDismissCancelDialog = {}, onConfirmCancelPayment = {}, onPrintPaymentReceipt = {},
                onShowFeedback = {}, onDismissFeedback = {}, onRetry = {}, colors = LightDagaraColors,
            )
        }
    }

    @Test fun `jam pembayaran di daftar mengikuti zona waktu usaha`() {
        show(samplePiutangDetailUiState().copy(payments = listOf(payment), activeSegment = PiutangDetailSegment.PEMBAYARAN, today = today))
        composeRule.onNodeWithText("01.30", substring = true, useUnmergedTree = true).assertIsDisplayed()
    }

    @Test fun `detail pembayaran menyebut hari ini menurut zona waktu usaha`() {
        show(samplePiutangDetailUiState().copy(selectedPayment = payment, today = today))
        composeRule.onNodeWithText("Pembayaran piutang · Hari ini, 01.30").assertIsDisplayed()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun `tanggal hari ini ikut berganti saat datanya dimuat ulang`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        try {
            var now = today
            val server = ReceivableTestServer(1)
            val list = PiutangViewModel(server.repository, null, todayProvider = { now })
            val detail = PiutangDetailViewModel("cust-1", server.repository, todayProvider = { now })
            val pay = PiutangBayarViewModel("cust-1", receivableRepository = server.repository, todayProvider = { now })
            advanceUntilIdle()
            now = today.plusDays(1)
            list.refresh(); detail.load(); pay.loadInvoices()
            advanceUntilIdle()
            assertEquals(List(3) { now }, listOf(list.uiState.value.today, detail.uiState.value.today, pay.uiState.value.today))
        } finally {
            Dispatchers.resetMain()
        }
    }
}
