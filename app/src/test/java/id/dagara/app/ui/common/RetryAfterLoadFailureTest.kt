package id.dagara.app.ui.common

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import id.dagara.app.ui.hutang.HutangScreen
import id.dagara.app.ui.hutang.HutangTab
import id.dagara.app.ui.hutang.HutangUiState
import id.dagara.app.ui.piutang.PiutangScreen
import id.dagara.app.ui.piutang.PiutangTab
import id.dagara.app.ui.piutang.PiutangUiState
import id.dagara.app.ui.theme.LightDagaraColors
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** "Coba lagi" pada daftar yang gagal dimuat harus benar-benar memuat ulang. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h844dp-mdpi")
class RetryAfterLoadFailureTest {
    @get:Rule
    val composeRule = createComposeRule()
    private var reloads = 0

    @Test
    fun receivableListAndPayments_reload() {
        var state by mutableStateOf(PiutangUiState(tagihanError = "Gangguan server.", paymentsError = "Gangguan server."))
        composeRule.setContent {
            PiutangScreen(
                state = state,
                onBack = {}, onSelectTab = {}, onOpenSearch = {}, onCloseSearch = {}, onQueryChange = {},
                onApplyTagihanFilter = {}, onRemoveTagihanChip = {}, onResetTagihanFilter = {},
                onApplyPaymentFilter = {}, onRemovePaymentChip = {}, onResetPaymentFilter = {}, onShowAllPaymentDates = {},
                onRetryAging = {}, onCustomerClick = {}, onPaymentClick = {}, onClosePaymentDetail = {},
                onRequestCancelPayment = {}, onDismissCancelDialog = {}, onConfirmCancelPayment = {}, onPrintPaymentReceipt = {},
                onOpenQuickBill = {}, onCloseQuickBill = {}, onLoadQuickBillCustomer = {},
                onAddAdjustment = {}, onAddOpeningBalance = {}, onShowFeedback = {}, onDismissFeedback = {},
                onRefresh = { reloads++ },
                colors = LightDagaraColors,
            )
        }
        composeRule.onNodeWithTag("piutang-empty-action").performClick()
        assertEquals(1, reloads)
        state = state.copy(activeTab = PiutangTab.PEMBAYARAN)
        composeRule.onNodeWithTag("piutang-empty-action").performClick()
        assertEquals(2, reloads)
    }

    @Test
    fun supplierPayments_reload() {
        composeRule.setContent {
            HutangScreen(
                state = HutangUiState(activeTab = HutangTab.PEMBAYARAN, paymentsError = "Gangguan server."),
                onBack = {}, onSelectTab = {}, onOpenSearch = {}, onCloseSearch = {}, onQueryChange = {},
                onApplyTagihanFilter = {}, onRemoveTagihanChip = {}, onResetTagihanFilter = {},
                onApplyPaymentFilter = {}, onRemovePaymentChip = {}, onResetPaymentFilter = {}, onShowAllPaymentDates = {},
                onRetryAging = {}, onRetryTagihan = {}, onSupplierClick = {}, onPaymentClick = {},
                onClosePaymentDetail = {}, onRequestCancelPayment = {}, onDismissCancelDialog = {},
                onConfirmCancelPayment = {}, onPrintPaymentReceipt = {}, onRecordBillClick = {},
                onAdjustmentClick = {}, onDismissFeedback = {},
                onRefresh = { reloads++ },
                colors = LightDagaraColors,
            )
        }
        composeRule.onNodeWithTag("hutang-empty-action").performClick()
        assertEquals(1, reloads)
    }
}
