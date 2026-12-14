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
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import id.dagara.app.data.model.CashTransaction
import id.dagara.app.ui.cashdetail.CashReconciliationDetailUiState
import id.dagara.app.ui.theme.TbterminalappTheme
import java.math.BigDecimal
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
class OwnerCocokkanKasBehaviorTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun formatSignedCashDifferenceAndTransactionStatusesProduceExpectedLabels() {
        assertEquals("91a8b20c", formatShortSessionCode("ses-91a8b20c"))
        assertEquals("Rp 0", formatSignedCashDifference(BigDecimal.ZERO))
        assertEquals("+Rp 50.000", formatSignedCashDifference(BigDecimal("50000")))
        assertEquals("-Rp 25 rb", formatSignedCashDifference(BigDecimal("-25000"), compact = true))

        val baseTx = CashTransaction(
            id = "t1",
            receiptId = "TRX-1",
            sessionId = "s1",
            customerId = null,
            customerName = null,
            type = "SALE",
            status = "LUNAS",
            total = BigDecimal("10000"),
            paidAmount = BigDecimal("10000"),
            createdAt = "2026-12-02T01:00:00Z"
        )
        assertEquals("Lunas", resolveCashSessionTransactionStatus(baseTx).first)
        assertEquals("Dibatalkan", resolveCashSessionTransactionStatus(baseTx.copy(status = "VOIDED")).first)
        assertEquals("DP", resolveCashSessionTransactionStatus(baseTx.copy(status = "DP")).first)
        assertEquals("Belum lunas", resolveCashSessionTransactionStatus(baseTx.copy(status = "HUTANG")).first)
    }

    @Test
    @Config(qualifiers = "w390dp-h960dp-mdpi")
    fun phoneDetailShowsHeroSummaryInfoRowsExpensesTransactionsAndHistoryAction() {
        val sample = sampleReferenceOwnerCocokkanKasState()
        var backClicks = 0
        var historyClicks = 0

        composeRule.setContent {
            TbterminalappTheme {
                OwnerCocokkanKasRoute(
                    uiState = sample,
                    onOpenHistory = { historyClicks++ },
                    onRetry = {},
                    onLoadMore = {},
                    onRetryLoadMore = {},
                    onOpenCloseDialog = {},
                    onDismissCloseDialog = {},
                    onConfirmForceClose = { _, _ -> },
                    onDismissMessage = {},
                    onBack = { backClicks++ },
                    onDashboardClick = {},
                    onFinanceClick = {}
                )
            }
        }

        composeRule.onNodeWithTag("cash-detail-hero-cashier").assertTextEquals("Kasir Shift Siang")
        composeRule.onNodeWithTag("cash-detail-hero-status").assertTextEquals("Sesi selesai")
        composeRule.onNodeWithTag("cash-detail-hero-session-id").assertTextEquals("No. sesi 91a8b20c")
        composeRule.onNodeWithTag("cash-detail-hero-amount").assertTextEquals("3.125.000")
        composeRule.onNodeWithTag("cash-detail-diff", useUnmergedTree = true).assertTextEquals("-Rp 25.000")

        composeRule.onNodeWithTag("cash-detail-lazy-list").performScrollToNode(hasTestTag("cash-detail-expense-exp-1"))
        composeRule.onNodeWithTag("cash-detail-expense-exp-1").assertIsDisplayed()
        composeRule.onNodeWithTag("cash-detail-expense-icon-exp-1", useUnmergedTree = true).assertIsDisplayed()

        composeRule.onNodeWithTag("cash-detail-lazy-list").performScrollToNode(hasTestTag("cash-detail-tx-tx-1"))
        composeRule.onNodeWithTag("cash-detail-tx-tx-1").assertIsDisplayed()
        composeRule.onNodeWithTag("cash-detail-tx-icon-tx-1", useUnmergedTree = true).assertIsDisplayed()

        composeRule.onNodeWithTag("cash-detail-lazy-list").performScrollToNode(hasTestTag("cash-detail-footer"))
        composeRule.onNodeWithText("Semua transaksi sudah ditampilkan").assertIsDisplayed()

        composeRule.onNodeWithTag("cash-detail-lazy-list").performScrollToIndex(0)
        composeRule.onNodeWithTag("cash-detail-history-btn").performClick()
        composeRule.onNodeWithTag("cash-detail-back-btn").performClick()

        assertEquals(1, historyClicks)
        assertEquals(1, backClicks)
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun tabletDetailShowsNavRailAndOpenShiftForceCloseDialogFlow() {
        val base = sampleReferenceOwnerCocokkanKasState()
        val openSession = base.session!!.copy(
            status = "OPEN",
            closedAt = null,
            closingCash = null,
            difference = null,
            notes = null
        )
        var state by mutableStateOf(
            base.copy(
                session = openSession,
                showCloseDialog = false
            )
        )
        var confirmedAmount: BigDecimal? = null
        var confirmedNotes: String? = null

        composeRule.setContent {
            TbterminalappTheme {
                OwnerCocokkanKasRoute(
                    uiState = state,
                    onOpenHistory = {},
                    onRetry = {},
                    onLoadMore = {},
                    onRetryLoadMore = {},
                    onOpenCloseDialog = { state = state.copy(showCloseDialog = true) },
                    onDismissCloseDialog = { state = state.copy(showCloseDialog = false) },
                    onConfirmForceClose = { amount, notes ->
                        confirmedAmount = amount
                        confirmedNotes = notes
                    },
                    onDismissMessage = {},
                    onBack = {},
                    onDashboardClick = {},
                    onFinanceClick = {}
                )
            }
        }

        composeRule.onNodeWithTag("nav-FINANCE").assertIsDisplayed()
        composeRule.onNodeWithTag("cash-detail-open-banner").assertIsDisplayed()
        composeRule.onNodeWithTag("cash-detail-force-close-btn").performClick()

        composeRule.onNodeWithTag("cash-detail-close-dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("cash-detail-close-amount-input").performTextInput("3100000")
        composeRule.onNodeWithTag("cash-detail-close-notes-input").performTextInput("Ditutup owner")
        composeRule.onNodeWithTag("cash-detail-close-confirm-btn").performClick()

        assertEquals(BigDecimal("3100000"), confirmedAmount)
        assertEquals("Ditutup owner", confirmedNotes)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun blankSessionIdShowsHistoryPromptAndLazyLoadTriggersCallbacks() {
        var openedHistory = 0
        var loadMoreCalls = 0
        val retryPages = mutableListOf<Int>()
        val base = sampleReferenceOwnerCocokkanKasState()
        val page1Transactions = (1..10).map { index ->
            CashTransaction(
                id = "tx-$index",
                receiptId = "TRX-20261202-${index.toString().padStart(3, '0')}",
                sessionId = base.sessionId,
                customerId = null,
                customerName = "Pelanggan $index",
                type = "SALE",
                status = "LUNAS",
                total = BigDecimal("150000"),
                paidAmount = BigDecimal("150000"),
                createdAt = "2026-12-02T02:${index.toString().padStart(2, '0')}:00Z"
            )
        }
        val paged = base.copy(
            transactions = page1Transactions,
            page = 1,
            totalPages = 3,
            totalTransactions = 25
        )
        var uiState by mutableStateOf(CashReconciliationDetailUiState(sessionId = ""))

        composeRule.setContent {
            TbterminalappTheme {
                OwnerCocokkanKasRoute(
                    uiState = uiState,
                    onOpenHistory = { openedHistory++ },
                    onRetry = {},
                    onLoadMore = { loadMoreCalls++ },
                    onRetryLoadMore = { retryPages.add(it) },
                    onOpenCloseDialog = {},
                    onDismissCloseDialog = {},
                    onConfirmForceClose = { _, _ -> },
                    onDismissMessage = {},
                    onBack = {},
                    onDashboardClick = {},
                    onFinanceClick = {}
                )
            }
        }

        composeRule.onNodeWithTag("cash-detail-open-history-empty").performClick()
        assertEquals(1, openedHistory)

        uiState = paged
        composeRule.waitForIdle()
        assertEquals(0, loadMoreCalls)

        composeRule.onNodeWithTag("cash-detail-lazy-list").performScrollToNode(hasTestTag("cash-detail-tx-tx-9"))
        composeRule.waitForIdle()
        assertEquals(1, loadMoreCalls)

        uiState = paged.copy(loadMoreError = "Gagal memuat transaksi")
        composeRule.onNodeWithTag("cash-detail-lazy-list").performScrollToNode(hasTestTag("cash-detail-footer-retry"))
        composeRule.onNodeWithTag("cash-detail-footer-retry").performClick()
        assertEquals(listOf(2), retryPages)
    }
}
