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
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import id.dagara.app.data.model.Receivable
import id.dagara.app.ui.receivables.ReceivableDueFilter
import id.dagara.app.ui.receivables.ReceivableSortOrder
import id.dagara.app.ui.receivables.ReceivableStatusFilter
import id.dagara.app.ui.receivables.ReceivableUiState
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
class OwnerPiutangPelangganBehaviorTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun summaryAndCustomerGroupingSortHelpersComputeExpectedResults() {
        val today = LocalDate.now()
        val sample = sampleReferenceOwnerReceivables(today)
        val summary = computeOwnerReceivablesSummary(sample, today)
        assertEquals(BigDecimal("5750000"), summary.totalRemaining)
        assertEquals(3L, summary.customerCount)
        assertEquals(4L, summary.activeInvoiceCount)
        assertEquals(1L, summary.overdueCount)

        val nearestGroups = buildOwnerCustomerReceivableGroups(
            receivables = sample,
            sortOrder = ReceivableSortOrder.NearestDueDate,
            today = today
        )
        assertEquals(listOf("cust-1", "cust-2", "cust-3", "cust-4"), nearestGroups.map { it.customerId })
        assertEquals(BigDecimal("2950000"), nearestGroups.first().totalRemaining)
        assertEquals(1, nearestGroups.first().overdueCount)
        assertEquals(2, nearestGroups.first().activeInvoiceCount)

        val byName = buildOwnerCustomerReceivableGroups(
            receivables = sample,
            sortOrder = ReceivableSortOrder.CustomerNameAsc,
            today = today
        )
        assertEquals(listOf("cust-2", "cust-4", "cust-3", "cust-1"), byName.map { it.customerId })
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun phoneScreenShowsHeroCustomerRowsActionsAndCallbacks() {
        val sample = sampleReferenceOwnerReceivables()
        var backClicks = 0
        var openingClicks = 0
        var adjustmentClicks = 0
        var quickBillClicks = 0
        val customerClicks = mutableListOf<String>()

        composeRule.setContent {
            TbterminalappTheme {
                OwnerPiutangPelangganRoute(
                    uiState = ReceivableUiState(
                        receivables = sample,
                        total = sample.size.toLong(),
                        page = 1,
                        totalPages = 1,
                        isLoading = false
                    ),
                    canAdjust = true,
                    isSearchExpanded = false,
                    showFilterPopup = false,
                    onOpenSearch = {},
                    onCloseSearch = {},
                    onSearchChanged = {},
                    onOpenFilter = {},
                    onDismissFilter = {},
                    onApplyFilter = { _, _, _ -> },
                    onRefresh = {},
                    onLoadNextPage = {},
                    onRetryLoadMore = {},
                    onAddOpeningBalance = { openingClicks++ },
                    onAddAdjustment = { adjustmentClicks++ },
                    onQuickBillClick = { quickBillClicks++ },
                    onCustomerDetailClick = { customerClicks.add(it) },
                    onBack = { backClicks++ },
                    onDashboardClick = {},
                    onDismissMessage = {},
                    autoFocusSearch = false
                )
            }
        }

        composeRule.onNodeWithTag("receivable-summary-metric").assertTextEquals("5.750.000")
        composeRule.onNodeWithTag("receivable-summary-customers").assertTextEquals("3 pelanggan")
        composeRule.onNodeWithTag("receivable-summary-invoices").assertTextEquals("4 nota")
        composeRule.onNodeWithTag("receivable-summary-overdue").assertTextEquals("1 nota")

        composeRule.onNodeWithTag("receivable-customer-row-cust-1").assertIsDisplayed()
        composeRule.onNodeWithTag("receivable-customer-amount-cust-1", useUnmergedTree = true).assertTextEquals("Rp 2.950.000")
        composeRule.onNodeWithTag("receivable-customer-status-cust-1", useUnmergedTree = true).assertTextEquals("Lewat tempo")
        composeRule.onNodeWithTag("receivable-customer-status-cust-2", useUnmergedTree = true).assertTextEquals("Tempo hari ini")
        composeRule.onNodeWithTag("receivable-customer-status-cust-3", useUnmergedTree = true).assertTextEquals("Belum lunas")

        composeRule.onNodeWithTag("owner-piutang-lazy-list").performScrollToNode(hasTestTag("receivable-customer-row-cust-4"))
        composeRule.onNodeWithTag("receivable-customer-status-cust-4", useUnmergedTree = true).assertTextEquals("Sudah lunas")
        composeRule.onNodeWithTag("owner-piutang-lazy-list").performScrollToNode(hasTestTag("receivable-list-footer"))
        composeRule.onNodeWithText("Semua piutang sudah ditampilkan").assertIsDisplayed()

        composeRule.onNodeWithTag("owner-piutang-lazy-list").performScrollToIndex(0)
        composeRule.onNodeWithTag("receivable-btn-opening-balance").assertDoesNotExist()
        composeRule.onNodeWithTag("receivable-btn-adjustment").assertDoesNotExist()
        composeRule.onNodeWithTag("receivable-btn-quick-bill").assertDoesNotExist()
        composeRule.onNodeWithTag("receivable-speed-dial-fab").performClick()
        composeRule.onNodeWithTag("receivable-speed-dial-opening-balance").performClick()
        composeRule.onNodeWithTag("receivable-speed-dial-fab").performClick()
        composeRule.onNodeWithTag("receivable-speed-dial-adjustment").performClick()
        composeRule.onNodeWithTag("receivable-speed-dial-fab").performClick()
        composeRule.onNodeWithTag("receivable-speed-dial-quick-bill").performClick()
        composeRule.onNodeWithTag("receivable-customer-row-cust-1").performClick()
        composeRule.onNodeWithTag("receivable-back-btn").performClick()

        assertEquals(1, openingClicks)
        assertEquals(1, adjustmentClicks)
        assertEquals(1, quickBillClicks)
        assertEquals(listOf("cust-1"), customerClicks)
        assertEquals(1, backClicks)
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun tabletScreenShowsNavRailLazyLoadAndRetryCallback() {
        val today = LocalDate.now()
        var loadMoreCalls = 0
        val retryPages = mutableListOf<Int>()
        val pagedReceivables = (1..15).map { index ->
            Receivable(
                id = "rcv-$index",
                customerId = "cust-$index",
                customerName = "Pelanggan ${index.toString().padStart(2, '0')}",
                transactionId = "TRX-$index",
                source = "SALE",
                amount = BigDecimal("1000000"),
                paidAmount = BigDecimal.ZERO,
                remainingAmount = BigDecimal("1000000"),
                debtDate = today.minusDays(5).toString(),
                dueDate = today.plusDays(index.toLong()).toString(),
                status = "UNPAID",
                legacyInvoiceNumber = null,
                notes = null,
                createdBy = "owner-1",
                isActive = true,
                createdAt = "2026-12-01T10:00:00Z"
            )
        }
        var state by mutableStateOf(
            ReceivableUiState(
                receivables = pagedReceivables,
                total = 30L,
                page = 1,
                totalPages = 2,
                isLoading = false
            )
        )

        composeRule.setContent {
            TbterminalappTheme {
                OwnerPiutangPelangganRoute(
                    uiState = state,
                    canAdjust = false,
                    isSearchExpanded = false,
                    showFilterPopup = false,
                    onOpenSearch = {},
                    onCloseSearch = {},
                    onSearchChanged = {},
                    onOpenFilter = {},
                    onDismissFilter = {},
                    onApplyFilter = { _, _, _ -> },
                    onRefresh = {},
                    onLoadNextPage = { loadMoreCalls++ },
                    onRetryLoadMore = { retryPages.add(it) },
                    onAddOpeningBalance = {},
                    onAddAdjustment = {},
                    onQuickBillClick = {},
                    onCustomerDetailClick = {},
                    onBack = {},
                    onDashboardClick = {},
                    onDismissMessage = {},
                    autoFocusSearch = false
                )
            }
        }

        composeRule.onNodeWithTag("nav-HOME").assertIsDisplayed()
        composeRule.onNodeWithTag("nav-FINANCE").assertIsDisplayed()
        composeRule.onNodeWithTag("receivable-btn-adjustment").assertDoesNotExist()
        composeRule.waitForIdle()
        assertEquals(0, loadMoreCalls)

        composeRule.onNodeWithTag("owner-piutang-lazy-list").performScrollToNode(hasTestTag("receivable-customer-row-cust-14"))
        composeRule.waitForIdle()
        assertEquals(1, loadMoreCalls)

        state = state.copy(loadMoreError = "Gagal memuat piutang")
        composeRule.onNodeWithTag("owner-piutang-lazy-list").performScrollToNode(hasTestTag("receivable-footer-retry"))
        composeRule.onNodeWithTag("receivable-footer-retry").performClick()
        assertEquals(listOf(2), retryPages)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun filterModalAppliesStatusDueSortAndSearchFiltersCustomerRows() {
        val sample = sampleReferenceOwnerReceivables()
        var state by mutableStateOf(
            ReceivableUiState(
                receivables = sample,
                total = sample.size.toLong(),
                page = 1,
                totalPages = 1,
                isLoading = false
            )
        )
        var showFilter by mutableStateOf(true)
        var isSearchExpanded by mutableStateOf(false)

        composeRule.setContent {
            TbterminalappTheme {
                OwnerPiutangPelangganRoute(
                    uiState = state,
                    canAdjust = true,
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
                    onApplyFilter = { status, due, sort ->
                        state = state.copy(statusFilter = status, dueFilter = due, sortOrder = sort)
                    },
                    onRefresh = {},
                    onLoadNextPage = {},
                    onRetryLoadMore = {},
                    onAddOpeningBalance = {},
                    onAddAdjustment = {},
                    onQuickBillClick = {},
                    onCustomerDetailClick = {},
                    onBack = {},
                    onDashboardClick = {},
                    onDismissMessage = {},
                    autoFocusSearch = false
                )
            }
        }

        composeRule.onNodeWithTag("receivable-filter-modal").assertIsDisplayed()
        composeRule.onNodeWithTag("receivable-filter-status-partial").performClick()
        composeRule.onNodeWithTag("receivable-filter-due-overdue").performClick()
        composeRule.onNodeWithTag("receivable-filter-sort-highest").performClick()
        composeRule.onNodeWithTag("receivable-filter-apply").performClick()

        composeRule.onNodeWithTag("receivable-customer-row-cust-1").assertIsDisplayed()
        composeRule.onNodeWithTag("receivable-customer-row-cust-2").assertDoesNotExist()
        composeRule.onNodeWithTag("receivable-sort-label", useUnmergedTree = true).assertTextEquals("Urut: Nominal terbesar")

        composeRule.onNodeWithTag("receivable-toggle-search").performClick()
        composeRule.onNodeWithTag("receivable-search-input").performTextInput("Karya")
        composeRule.onNodeWithText("\"Karya\" tidak ditemukan").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun emptyStateOffersOpeningBalanceAction() {
        var openingClicks = 0

        composeRule.setContent {
            TbterminalappTheme {
                OwnerPiutangPelangganRoute(
                    uiState = ReceivableUiState(
                        receivables = emptyList(),
                        total = 0L,
                        isLoading = false
                    ),
                    canAdjust = true,
                    isSearchExpanded = false,
                    showFilterPopup = false,
                    onOpenSearch = {},
                    onCloseSearch = {},
                    onSearchChanged = {},
                    onOpenFilter = {},
                    onDismissFilter = {},
                    onApplyFilter = { _, _, _ -> },
                    onRefresh = {},
                    onLoadNextPage = {},
                    onRetryLoadMore = {},
                    onAddOpeningBalance = { openingClicks++ },
                    onAddAdjustment = {},
                    onQuickBillClick = {},
                    onCustomerDetailClick = {},
                    onBack = {},
                    onDashboardClick = {},
                    onDismissMessage = {},
                    autoFocusSearch = false
                )
            }
        }

        composeRule.onNodeWithTag("receivable-empty-action").assertIsDisplayed()
        composeRule.onNodeWithTag("receivable-empty-action").performClick()
        assertEquals(1, openingClicks)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun phoneScrollShowsReceivableSpeedDialWithOpeningAdjustmentAndQuickBill() {
        val today = LocalDate.of(2026, 12, 2)
        val sample = (1..12).map { index ->
            Receivable(
                id = "rec-$index",
                customerId = "cust-$index",
                customerName = "Pelanggan $index",
                transactionId = "TRX-$index",
                source = "SALE",
                amount = BigDecimal("500000"),
                paidAmount = BigDecimal.ZERO,
                remainingAmount = BigDecimal("500000"),
                debtDate = today.minusDays(5).toString(),
                dueDate = today.plusDays(index.toLong()).toString(),
                status = "UNPAID",
                legacyInvoiceNumber = "INV-%03d".format(index),
                notes = null,
                createdBy = "owner-1",
                isActive = true,
                createdAt = "2026-12-01T10:00:00Z"
            )
        }
        var quickBillClicks = 0
        var adjustmentClicks = 0
        var openingClicks = 0

        composeRule.setContent {
            TbterminalappTheme {
                OwnerPiutangPelangganRoute(
                    uiState = ReceivableUiState(
                        receivables = sample,
                        total = sample.size.toLong(),
                        page = 1,
                        totalPages = 1,
                        isLoading = false
                    ),
                    canAdjust = true,
                    isSearchExpanded = false,
                    showFilterPopup = false,
                    onOpenSearch = {},
                    onCloseSearch = {},
                    onSearchChanged = {},
                    onOpenFilter = {},
                    onDismissFilter = {},
                    onApplyFilter = { _, _, _ -> },
                    onRefresh = {},
                    onLoadNextPage = {},
                    onRetryLoadMore = {},
                    onAddOpeningBalance = { openingClicks++ },
                    onAddAdjustment = { adjustmentClicks++ },
                    onQuickBillClick = { quickBillClicks++ },
                    onCustomerDetailClick = {},
                    onBack = {},
                    onDashboardClick = {},
                    onDismissMessage = {},
                    autoFocusSearch = false
                )
            }
        }

        composeRule.onNodeWithTag("receivable-btn-opening-balance").assertDoesNotExist()
        composeRule.onNodeWithTag("receivable-speed-dial-fab").assertIsDisplayed()

        composeRule.onRoot().performTouchInput {
            swipeUp(startY = 640f, endY = 340f, durationMillis = 120)
        }
        composeRule.mainClock.advanceTimeBy(600)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("receivable-speed-dial-fab").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("receivable-speed-dial-opening-balance").assertIsDisplayed()
        composeRule.onNodeWithTag("receivable-speed-dial-adjustment").assertIsDisplayed()
        composeRule.onNodeWithTag("receivable-speed-dial-quick-bill").assertIsDisplayed().performClick()
        assertEquals(1, quickBillClicks)

        composeRule.onNodeWithTag("receivable-speed-dial-fab").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("receivable-speed-dial-adjustment").performClick()
        assertEquals(1, adjustmentClicks)

        composeRule.onNodeWithTag("receivable-speed-dial-fab").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("receivable-speed-dial-opening-balance").performClick()
        assertEquals(1, openingClicks)
    }
}
