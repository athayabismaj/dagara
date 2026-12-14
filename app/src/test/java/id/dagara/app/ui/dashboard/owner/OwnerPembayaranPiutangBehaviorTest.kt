package id.dagara.app.ui.dashboard.owner

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import id.dagara.app.data.model.ReceivablePaymentHistory
import id.dagara.app.ui.receivablepayments.ReceivablePaymentHistoryUiState
import id.dagara.app.ui.receivablepayments.ReceivablePaymentMethodFilter
import id.dagara.app.ui.receivablepayments.ReceivablePaymentStatusFilter
import id.dagara.app.ui.theme.TbterminalappTheme
import java.math.BigDecimal
import java.time.LocalDate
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
class OwnerPembayaranPiutangBehaviorTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun summaryAndFilterSortHelpersComputeExpectedResults() {
        val sample = sampleReferenceOwnerPembayaranPiutangState(LocalDate.of(2026, 12, 2)).payments
        val summary = computeOwnerPembayaranPiutangSummary(
            displayedPayments = sample,
            totalLoadedSourceCount = sample.size,
            totalPaymentsFromServer = 12L
        )
        assertEquals(BigDecimal("2650000"), summary.totalAmount)
        assertEquals(12L, summary.totalTransactions)
        assertEquals(2L, summary.paidCount)
        assertEquals(BigDecimal("1800000"), summary.nonCashTotal)

        val highest = filterAndSortOwnerReceivablePayments(
            payments = sample,
            searchQuery = "",
            methodFilter = ReceivablePaymentMethodFilter.All,
            statusFilter = ReceivablePaymentStatusFilter.All,
            receiverFilter = ALL_PAYMENT_RECEIVERS,
            sortOrder = PembayaranPiutangSortOrder.HIGHEST_AMOUNT
        )
        assertEquals(listOf("pay-101", "pay-102", "pay-103"), highest.map { it.id })

        val byCustomer = filterAndSortOwnerReceivablePayments(
            payments = sample,
            searchQuery = "",
            methodFilter = ReceivablePaymentMethodFilter.All,
            statusFilter = ReceivablePaymentStatusFilter.All,
            receiverFilter = ALL_PAYMENT_RECEIVERS,
            sortOrder = PembayaranPiutangSortOrder.CUSTOMER_NAME_ASC
        )
        assertEquals(listOf("pay-102", "pay-103", "pay-101"), byCustomer.map { it.id })
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun phoneScreenShowsHeroRowsDetailAndReversalFlow() {
        val sample = sampleReferenceOwnerPembayaranPiutangState()
        var backClicks = 0
        var reversalSubmits = 0
        var state by mutableStateOf(sample)

        composeRule.setContent {
            TbterminalappTheme {
                OwnerPembayaranPiutangRoute(
                    uiState = state,
                    canReverse = true,
                    isSearchExpanded = false,
                    showFilterPopup = false,
                    onOpenSearch = {},
                    onCloseSearch = {},
                    onSearchChanged = {},
                    onOpenFilter = {},
                    onDismissFilter = {},
                    onApplyFilter = { _, _, _, _, _ -> },
                    onRefresh = {},
                    onLoadNextPage = {},
                    onRetryLoadMore = {},
                    onShowDetail = { payment -> state = state.copy(selectedPayment = payment) },
                    onDismissDetail = { state = state.copy(selectedPayment = null) },
                    onOpenReversal = { payment ->
                        state = state.copy(paymentToReverse = payment, reversalReason = "")
                    },
                    onReversalReasonChanged = { reason -> state = state.copy(reversalReason = reason) },
                    onDismissReversal = { state = state.copy(paymentToReverse = null) },
                    onSubmitReversal = { reversalSubmits++ },
                    onDismissReversalReceipt = {},
                    onBack = { backClicks++ },
                    onDashboardClick = {},
                    onFinanceClick = {},
                    onDismissFeedback = {},
                    autoFocusSearch = false
                )
            }
        }

        composeRule.onNodeWithTag("payment-history-summary-total").assertTextEquals("2.650.000")
        composeRule.onNodeWithTag("payment-history-summary-count").assertTextEquals("3 bukti")
        composeRule.onNodeWithTag("payment-history-summary-paid").assertTextEquals("2 nota")
        composeRule.onNodeWithTag("payment-history-summary-noncash").assertTextEquals("Rp 1,8 jt")

        composeRule.onNodeWithTag("payment-history-row-pay-101").assertIsDisplayed()
        composeRule.onNodeWithTag("payment-history-amount-pay-101", useUnmergedTree = true).assertTextEquals("Rp 1.250.000")
        composeRule.onNodeWithTag("payment-history-status-pay-101", useUnmergedTree = true).assertTextEquals("Sebagian")

        composeRule.onNodeWithTag("owner-pembayaran-piutang-lazy-list")
            .performScrollToNode(hasTestTag("payment-history-list-footer"))
        composeRule.onNodeWithText("Semua pembayaran sudah ditampilkan").assertIsDisplayed()

        composeRule.onNodeWithTag("owner-pembayaran-piutang-lazy-list").performScrollToIndex(0)
        composeRule.onNodeWithTag("payment-history-row-pay-101").performClick()
        composeRule.onNodeWithTag("payment-detail-dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("payment-detail-reversal-btn").performClick()

        composeRule.onNodeWithTag("payment-reversal-dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("payment-reversal-reason-input").performTextInput("Nominal salah input")
        composeRule.onNodeWithTag("payment-reversal-submit-btn").performClick()
        assertEquals(1, reversalSubmits)

        composeRule.onNodeWithTag("payment-reversal-cancel-btn").performClick()
        composeRule.onNodeWithTag("payment-history-back-btn").performClick()
        assertEquals(1, backClicks)
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun tabletScreenShowsNavRailLazyLoadAndRetryCallback() {
        val today = LocalDate.of(2026, 12, 2)
        var loadMoreCalls = 0
        val retryPages = mutableListOf<Int>()
        val pagedPayments = (1..15).map { index ->
            ReceivablePaymentHistory(
                id = "pay-$index",
                paymentNumber = "PAY-20261202-${index.toString().padStart(3, '0')}",
                receivableId = "rcv-$index",
                customerId = "cust-$index",
                customerName = "Pelanggan ${index.toString().padStart(2, '0')}",
                transactionId = "TRX-$index",
                source = "SALE",
                amount = BigDecimal("500000"),
                method = "tunai",
                reference = null,
                notes = null,
                paidAt = "${today}T10:${(10 + index).toString().padStart(2, '0')}:00+07:00",
                paymentDate = today.toString(),
                entryType = "PAYMENT",
                reversedPaymentId = null,
                receivedBy = "u-1",
                receivedByName = "Budi Santoso",
                balanceBefore = BigDecimal("500000"),
                balanceAfter = BigDecimal.ZERO,
                isReversed = false,
                receivableStatus = "PAID",
                receivableRemainingAmount = BigDecimal.ZERO
            )
        }
        var state by mutableStateOf(
            ReceivablePaymentHistoryUiState(
                payments = pagedPayments,
                page = 1,
                totalPages = 2,
                totalPayments = 30L,
                isLoading = false
            )
        )

        composeRule.setContent {
            TbterminalappTheme {
                OwnerPembayaranPiutangRoute(
                    uiState = state,
                    canReverse = false,
                    isSearchExpanded = false,
                    showFilterPopup = false,
                    onOpenSearch = {},
                    onCloseSearch = {},
                    onSearchChanged = {},
                    onOpenFilter = {},
                    onDismissFilter = {},
                    onApplyFilter = { _, _, _, _, _ -> },
                    onRefresh = {},
                    onLoadNextPage = { loadMoreCalls++ },
                    onRetryLoadMore = { retryPages.add(it) },
                    onShowDetail = {},
                    onDismissDetail = {},
                    onOpenReversal = {},
                    onReversalReasonChanged = {},
                    onDismissReversal = {},
                    onSubmitReversal = {},
                    onDismissReversalReceipt = {},
                    onBack = {},
                    onDashboardClick = {},
                    onFinanceClick = {},
                    onDismissFeedback = {},
                    autoFocusSearch = false
                )
            }
        }

        composeRule.onNodeWithTag("nav-HOME").assertIsDisplayed()
        composeRule.onNodeWithTag("nav-FINANCE").assertIsDisplayed()
        composeRule.waitForIdle()
        assertEquals(0, loadMoreCalls)

        composeRule.onNodeWithTag("owner-pembayaran-piutang-lazy-list")
            .performScrollToNode(hasTestTag("payment-history-row-pay-1"))
        composeRule.waitForIdle()
        assertEquals(1, loadMoreCalls)

        state = state.copy(loadMoreError = "Gagal memuat pembayaran")
        composeRule.onNodeWithTag("owner-pembayaran-piutang-lazy-list")
            .performScrollToNode(hasTestTag("payment-history-footer-retry"))
        composeRule.onNodeWithTag("payment-history-footer-retry").performClick()
        assertEquals(listOf(2), retryPages)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun filterModalAppliesMethodStatusSortAndSearchAndEmptyReset() {
        var state by mutableStateOf(sampleReferenceOwnerPembayaranPiutangState())
        var showFilter by mutableStateOf(true)
        var isSearchExpanded by mutableStateOf(false)

        composeRule.setContent {
            TbterminalappTheme {
                OwnerPembayaranPiutangRoute(
                    uiState = state,
                    canReverse = true,
                    isSearchExpanded = isSearchExpanded,
                    showFilterPopup = showFilter,
                    onOpenSearch = { isSearchExpanded = true },
                    onCloseSearch = {
                        isSearchExpanded = false
                        state = state.copy(searchQuery = "")
                    },
                    onSearchChanged = { q -> state = state.copy(searchQuery = q) },
                    onOpenFilter = { showFilter = true },
                    onDismissFilter = { showFilter = false },
                    onApplyFilter = { method, status, preset, dateFrom, dateTo ->
                        state = state.copy(
                            methodFilter = method,
                            statusFilter = status,
                            selectedPreset = preset,
                            dateFrom = dateFrom.orEmpty(),
                            dateTo = dateTo.orEmpty()
                        )
                    },
                    onRefresh = {},
                    onLoadNextPage = {},
                    onRetryLoadMore = {},
                    onShowDetail = {},
                    onDismissDetail = {},
                    onOpenReversal = {},
                    onReversalReasonChanged = {},
                    onDismissReversal = {},
                    onSubmitReversal = {},
                    onDismissReversalReceipt = {},
                    onBack = {},
                    onDashboardClick = {},
                    onFinanceClick = {},
                    onDismissFeedback = {},
                    autoFocusSearch = false
                )
            }
        }

        composeRule.onNodeWithTag("payment-history-filter-modal").assertIsDisplayed()
        composeRule.onNodeWithTag("payment-history-filter-method-transfer").performScrollTo().performClick()
        composeRule.onNodeWithTag("payment-history-filter-status-partial").performScrollTo().performClick()
        composeRule.onNodeWithTag("payment-history-filter-sort-highest_amount").performScrollTo().performClick()
        composeRule.onNodeWithTag("payment-history-filter-apply").performClick()

        composeRule.onNodeWithTag("payment-history-row-pay-101").assertIsDisplayed()
        composeRule.onNodeWithTag("payment-history-row-pay-102").assertDoesNotExist()
        composeRule.onNodeWithTag("payment-history-sort-label", useUnmergedTree = true)
            .assertTextEquals("Urut: Nominal terbesar")

        composeRule.onNodeWithTag("payment-history-toggle-search").performClick()
        composeRule.onNodeWithTag("payment-history-search-input").performTextInput("Karya")
        composeRule.onNodeWithText("\"Karya\" tidak ditemukan").assertIsDisplayed()

        composeRule.onNodeWithTag("payment-history-search-clear").performClick()
        composeRule.onNodeWithTag("payment-history-search-back").performClick()
        state = state.copy(payments = emptyList())
        composeRule.onNodeWithTag("payment-history-empty-action").assertIsDisplayed().performClick()
        assertEquals(ReceivablePaymentMethodFilter.All, state.methodFilter)
        assertEquals(ReceivablePaymentStatusFilter.All, state.statusFilter)
    }
}
