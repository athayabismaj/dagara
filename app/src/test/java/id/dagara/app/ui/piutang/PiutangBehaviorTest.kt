package id.dagara.app.ui.piutang

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import id.dagara.app.navigation.AppRoute
import id.dagara.app.navigation.AppRouteAccessPolicy
import id.dagara.app.navigation.ServerCapability
import id.dagara.app.data.session.SessionUser
import id.dagara.app.ui.piutang.batal.InstallmentCancelState
import id.dagara.app.ui.theme.LightDagaraColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class PiutangBehaviorTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun tabSwitchSearchAndSummaryWorkForOwnerAndCashier() {
        var state by mutableStateOf(samplePiutangUiState(PiutangTab.TAGIHAN))
        composeRule.setContent {
            PiutangScreen(
                state = state,
                autoFocusSearch = false,
                onBack = {},
                onSelectTab = { state = state.copy(activeTab = it) },
                onOpenSearch = { state = state.copy(searchOpen = true) },
                onCloseSearch = { state = state.copy(searchOpen = false, query = "") },
                onQueryChange = { state = state.copy(query = it) },
                onApplyTagihanFilter = { state = state.copy(tagihanFilter = it) },
                onRemoveTagihanChip = {},
                onResetTagihanFilter = { state = state.copy(tagihanFilter = PiutangTagihanFilterState()) },
                onApplyPaymentFilter = { state = state.copy(paymentFilter = it) },
                onRemovePaymentChip = {},
                onResetPaymentFilter = {},
                onShowAllPaymentDates = {},
                onRetryAging = {},
                onCustomerClick = {},
                onPaymentClick = { state = state.copy(selectedPayment = it) },
                onClosePaymentDetail = { state = state.copy(selectedPayment = null) },
                onRequestCancelPayment = { state = state.copy(cancel = InstallmentCancelState(it)) },
                onDismissCancelDialog = { state = state.copy(cancel = null) },
                onConfirmCancelPayment = {},
                onPrintPaymentReceipt = {},
                onOpenQuickBill = { state = state.copy(quickBillOpen = true) },
                onCloseQuickBill = { state = state.copy(quickBillOpen = false) },
                onLoadQuickBillCustomer = {},
                onAddAdjustment = {},
                onAddOpeningBalance = {},
                onShowFeedback = {},
                onDismissFeedback = {},
                colors = LightDagaraColors,
            )
        }

        // Desain 21 Des: Umur tagihan dipindah ke Laporan; tab Tagihan langsung SummaryOneRow
        composeRule.onNodeWithTag("piutang-aging-card").assertDoesNotExist()
        composeRule.onNodeWithText("Umur tagihan").assertDoesNotExist()
        // Ringkasan Tagihan memakai pola SummaryOneRow tanpa label urutan di halaman
        composeRule.onNodeWithTag("piutang-tagihan-summary").assertIsDisplayed()
        composeRule.onNodeWithText("Total piutang").assertIsDisplayed()
        composeRule.onNodeWithText("Posisi 19 Des 2026").assertIsDisplayed()
        composeRule.onNodeWithText("Rp 3.525.715").assertIsDisplayed()
        composeRule.onNodeWithText("12 nota · 4 pelanggan").assertIsDisplayed()
        composeRule.onNodeWithText("Tempo terdekat").assertDoesNotExist()
        composeRule.onNodeWithTag("piutang-sort-toggle").assertDoesNotExist()

        // Cari pelanggan
        composeRule.onNodeWithTag("piutang-search-open").performClick()
        composeRule.onNodeWithTag("piutang-search-input").performTextInput("Sinar")
        composeRule.onNodeWithText("UD Sinar Abadi").assertIsDisplayed()
        composeRule.onNodeWithTag("piutang-customer-row-cust-2").assertDoesNotExist()
        composeRule.onNodeWithTag("piutang-search-close").performClick()

        // Pindah ke tab Pembayaran — batch tampil sebagai 1 baris "3 nota" yang tidak terpotong
        composeRule.onNodeWithTag("piutang-tab-pembayaran").performClick()
        composeRule.onNodeWithTag("piutang-pembayaran-summary").assertIsDisplayed()
        composeRule.onNodeWithText("Total diterima").assertIsDisplayed()
        val batchRowId = samplePiutangPayments().first().id
        composeRule.onNodeWithTag("piutang-payment-row-$batchRowId-nota", useUnmergedTree = true)
            .assertIsDisplayed()
        composeRule.onNodeWithText(" · 3 nota", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun ownerFabShowsThreeOptions_andPaymentDetailShowsCancelButton() {
        val samplePay = samplePiutangPayments().first()
        var adjustmentClicks = 0
        var openingClicks = 0
        var quickBillClicks = 0
        var state by mutableStateOf(samplePiutangUiState(PiutangTab.PEMBAYARAN).copy(selectedPayment = samplePay))
        composeRule.setContent {
            PiutangScreen(
                state = state,
                onBack = {}, onSelectTab = {}, onOpenSearch = {}, onCloseSearch = {}, onQueryChange = {},
                onApplyTagihanFilter = {}, onRemoveTagihanChip = {}, onResetTagihanFilter = {},
                onApplyPaymentFilter = {}, onRemovePaymentChip = {}, onResetPaymentFilter = {}, onShowAllPaymentDates = {},
                onRetryAging = {}, onCustomerClick = {}, onPaymentClick = {}, onClosePaymentDetail = { state = state.copy(selectedPayment = null) },
                onRequestCancelPayment = { state = state.copy(cancel = InstallmentCancelState(it)) },
                onDismissCancelDialog = { state = state.copy(cancel = null) },
                onConfirmCancelPayment = {},
                onPrintPaymentReceipt = {},
                onOpenQuickBill = { quickBillClicks++ },
                onCloseQuickBill = {}, onLoadQuickBillCustomer = {},
                onAddAdjustment = { adjustmentClicks++ },
                onAddOpeningBalance = { openingClicks++ },
                onShowFeedback = {}, onDismissFeedback = {},
                colors = LightDagaraColors,
            )
        }

        // Tombol Batalkan tampil untuk pemilik (gulir ke bawah karena ada 3 alokasi nota)
        composeRule.onNodeWithTag("piutang-payment-detail-scroll", useUnmergedTree = true).performTouchInput {
            swipeUp()
            swipeUp()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("piutang-payment-cancel-btn").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("piutang-cancel-dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("piutang-cancel-back-btn").performClick()
        composeRule.onNodeWithTag("piutang-payment-detail-close").performClick()

        // Speed dial pemilik berisi Tagih cepat, Penyesuaian, Saldo awal
        composeRule.onNodeWithTag("piutang-fab").performClick()
        composeRule.onNodeWithTag("piutang-fab-quick-bill").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("piutang-fab").performClick()
        composeRule.onNodeWithTag("piutang-fab-adjustment").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("piutang-fab").performClick()
        composeRule.onNodeWithTag("piutang-fab-opening-balance").assertIsDisplayed().performClick()

        assertEquals(1, quickBillClicks)
        assertEquals(1, adjustmentClicks)
        assertEquals(1, openingClicks)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun cashierHidesCancelAdjustmentAndOpeningBalance() {
        val samplePay = samplePiutangPayments().first()
        var quickBillClicks = 0
        val cashierCaps = PiutangCapabilities(
            canViewReceivables = true,
            canPayReceivables = true,
            canViewPaymentsTab = true,
            canManageReceivables = false,
        )
        composeRule.setContent {
            PiutangScreen(
                state = samplePiutangUiState(PiutangTab.PEMBAYARAN, cashierCaps).copy(selectedPayment = samplePay),
                onBack = {}, onSelectTab = {}, onOpenSearch = {}, onCloseSearch = {}, onQueryChange = {},
                onApplyTagihanFilter = {}, onRemoveTagihanChip = {}, onResetTagihanFilter = {},
                onApplyPaymentFilter = {}, onRemovePaymentChip = {}, onResetPaymentFilter = {}, onShowAllPaymentDates = {},
                onRetryAging = {}, onCustomerClick = {}, onPaymentClick = {}, onClosePaymentDetail = {},
                onRequestCancelPayment = {}, onDismissCancelDialog = {}, onConfirmCancelPayment = {},
                onPrintPaymentReceipt = {},
                onOpenQuickBill = { quickBillClicks++ },
                onCloseQuickBill = {}, onLoadQuickBillCustomer = {},
                onAddAdjustment = {}, onAddOpeningBalance = {},
                onShowFeedback = {}, onDismissFeedback = {},
                colors = LightDagaraColors,
            )
        }

        // Tidak ada tombol Batalkan untuk kasir
        composeRule.onNodeWithTag("piutang-payment-cancel-btn").assertDoesNotExist()
        // FAB kasir langsung Tagih cepat tanpa speed dial
        composeRule.onNodeWithTag("piutang-fab").performClick()
        composeRule.onNodeWithTag("piutang-fab-adjustment").assertDoesNotExist()
        composeRule.onNodeWithTag("piutang-fab-opening-balance").assertDoesNotExist()
    }

    @Test
    fun routeAccessPolicyMatchesOwnerVsCashierCapabilities() {
        val owner = SessionUser(userId = "o1", name = "Pemilik", role = "OWNER", isActive = true, capabilities = ServerCapability.OWNER_DEFAULT_SET)
        val cashier = SessionUser(userId = "k1", name = "Kasir", role = "KASIR", isActive = true, capabilities = ServerCapability.KASIR_DEFAULT_SET)

        assertTrue(AppRouteAccessPolicy.isAllowed(AppRoute.Receivables.tagihanRoute, owner))
        assertTrue(AppRouteAccessPolicy.isAllowed(AppRoute.Receivables.pembayaranRoute, owner))
        assertTrue(AppRouteAccessPolicy.isAllowed(AppRoute.ReceivablePayments.route, owner))
        assertTrue(AppRouteAccessPolicy.isAllowed(AppRoute.ReceivablePaymentForm.createRoute("c1"), owner))
        assertTrue(AppRouteAccessPolicy.isAllowed(AppRoute.OpeningReceivableForm.createRoute(), owner))
        assertTrue(AppRouteAccessPolicy.isAllowed(AppRoute.AdjustmentReceivableForm.createRoute(), owner))

        assertTrue(AppRouteAccessPolicy.isAllowed(AppRoute.Receivables.tagihanRoute, cashier))
        assertTrue(AppRouteAccessPolicy.isAllowed(AppRoute.Receivables.pembayaranRoute, cashier))
        assertTrue(AppRouteAccessPolicy.isAllowed(AppRoute.ReceivablePayments.route, cashier))
        assertTrue(AppRouteAccessPolicy.isAllowed(AppRoute.ReceivablePaymentForm.createRoute("c1"), cashier))
        assertFalse(AppRouteAccessPolicy.isAllowed(AppRoute.OpeningReceivableForm.createRoute(), cashier))
        assertFalse(AppRouteAccessPolicy.isAllowed(AppRoute.AdjustmentReceivableForm.createRoute(), cashier))
    }
}
