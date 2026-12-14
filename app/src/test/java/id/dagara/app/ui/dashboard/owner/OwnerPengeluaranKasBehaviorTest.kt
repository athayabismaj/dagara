package id.dagara.app.ui.dashboard.owner

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import id.dagara.app.ui.cashexpenses.CashExpenseHistoryUiState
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
class OwnerPengeluaranKasBehaviorTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun expenseSummaryFilterAndSortHelpersComputeAccurateStatsAndOrder() {
        val sample = sampleReferenceOwnerCashExpenses()
        val summary = computeOwnerCashExpenseSummary(
            displayedExpenses = sample,
            totalLoadedSourceCount = sample.size,
            totalExpensesFromServer = 12L
        )
        assertEquals(BigDecimal("445000"), summary.totalAmount)
        assertEquals(12L, summary.totalNotes)
        assertEquals(BigDecimal("111250"), summary.averageAmount)
        assertEquals(2, summary.sessionCount)

        val highestFirst = filterAndSortOwnerCashExpenses(
            expenses = sample,
            searchQuery = "",
            cashierFilter = ALL_EXPENSE_CASHIERS,
            sortOrder = CashExpenseSortOrder.HIGHEST_AMOUNT
        )
        assertEquals(listOf("exp-1", "exp-3", "exp-4", "exp-2"), highestFirst.map { it.id })

        val sitiOnly = filterAndSortOwnerCashExpenses(
            expenses = sample,
            searchQuery = "",
            cashierFilter = "Siti Rahma",
            sortOrder = CashExpenseSortOrder.NEWEST
        )
        assertEquals(listOf("exp-4", "exp-3"), sitiOnly.map { it.id })

        val searched = filterAndSortOwnerCashExpenses(
            expenses = sample,
            searchQuery = "solar",
            cashierFilter = ALL_EXPENSE_CASHIERS,
            sortOrder = CashExpenseSortOrder.NEWEST
        )
        assertEquals(listOf("exp-1"), searched.map { it.id })
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun phoneDataScreenDisplaysHeroMetricsRowsAndCallbacks() {
        val sample = sampleReferenceOwnerCashExpenses()
        var backClicks = 0
        var searchClicks = 0
        var filterClicks = 0
        val sessionClicks = mutableListOf<String>()

        composeRule.setContent {
            TbterminalappTheme {
                OwnerPengeluaranKasRoute(
                    uiState = CashExpenseHistoryUiState(
                        expenses = sample,
                        totalExpenses = 12L,
                        page = 1,
                        totalPages = 1,
                        isLoading = false
                    ),
                    isSearchExpanded = false,
                    showFilterPopup = false,
                    onOpenSearch = { searchClicks++ },
                    onCloseSearch = {},
                    onSearchChanged = {},
                    onOpenFilter = { filterClicks++ },
                    onDismissFilter = {},
                    onApplyDateFilter = { _, _, _ -> },
                    onRefresh = {},
                    onLoadNextPage = {},
                    onRetryLoadMore = {},
                    onShowSessionDetail = { sessionClicks += it },
                    onBack = { backClicks++ },
                    onDashboardClick = {},
                    onFinanceClick = {},
                    onDismissError = {},
                    autoFocusSearch = false
                )
            }
        }

        composeRule.onNodeWithTag("expense-summary-total-amount").assertTextEquals("445.000")
        composeRule.onNodeWithTag("expense-summary-count").assertTextEquals("12 catatan")
        composeRule.onNodeWithTag("expense-summary-sessions").assertTextEquals("2 sesi")
        composeRule.onNodeWithTag("expense-row-exp-1").assertIsDisplayed()
        composeRule.onNodeWithTag("expense-amount-exp-1", useUnmergedTree = true).assertTextEquals("Rp 180.000")

        composeRule.onNodeWithTag("expense-back-btn").performClick()
        composeRule.onNodeWithTag("expense-toggle-search").performClick()
        composeRule.onNodeWithTag("expense-open-filters").performClick()
        composeRule.onNodeWithTag("expense-row-exp-3").performClick()

        assertEquals(1, backClicks)
        assertEquals(1, searchClicks)
        assertEquals(1, filterClicks)
        assertEquals(listOf("ses-74c2d11e"), sessionClicks)
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun tabletDataScreenShowsNavRailWithKeuanganActiveAndFooter() {
        val sample = sampleReferenceOwnerCashExpenses()
        composeRule.setContent {
            TbterminalappTheme {
                OwnerPengeluaranKasRoute(
                    uiState = CashExpenseHistoryUiState(
                        expenses = sample,
                        totalExpenses = 12L,
                        page = 1,
                        totalPages = 1,
                        isLoading = false
                    ),
                    isSearchExpanded = false,
                    showFilterPopup = false,
                    onOpenSearch = {},
                    onCloseSearch = {},
                    onSearchChanged = {},
                    onOpenFilter = {},
                    onDismissFilter = {},
                    onApplyDateFilter = { _, _, _ -> },
                    onRefresh = {},
                    onLoadNextPage = {},
                    onRetryLoadMore = {},
                    onShowSessionDetail = {},
                    onBack = {},
                    onDashboardClick = {},
                    onFinanceClick = {},
                    onDismissError = {},
                    autoFocusSearch = false
                )
            }
        }

        composeRule.onNodeWithTag("nav-HOME").assertIsDisplayed()
        composeRule.onNodeWithTag("nav-FINANCE").assertIsDisplayed()
        composeRule.onNodeWithTag("owner-cash-expenses-lazy-list").assertIsDisplayed()
        composeRule.onNodeWithTag("expense-row-exp-1").assertIsDisplayed()
        composeRule.onNodeWithTag("owner-cash-expenses-lazy-list").performScrollToIndex(sample.size + 1)
        composeRule.onNodeWithText("Semua pengeluaran sudah ditampilkan").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun filterModalAppliesPeriodCashierAndSortThenUpdatesListAndSearchWorks() {
        val sample = sampleReferenceOwnerCashExpenses()
        var state by mutableStateOf(
            CashExpenseHistoryUiState(
                expenses = sample,
                totalExpenses = sample.size.toLong(),
                page = 1,
                totalPages = 1,
                isLoading = false
            )
        )
        var showFilter by mutableStateOf(true)
        var isSearchExpanded by mutableStateOf(false)

        composeRule.setContent {
            TbterminalappTheme {
                OwnerPengeluaranKasRoute(
                    uiState = state,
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
                    onApplyDateFilter = { preset, start, end ->
                        state = state.copy(selectedPreset = preset, startDate = start, endDate = end)
                    },
                    onRefresh = {},
                    onLoadNextPage = {},
                    onRetryLoadMore = {},
                    onShowSessionDetail = {},
                    onBack = {},
                    onDashboardClick = {},
                    onFinanceClick = {},
                    onDismissError = {},
                    autoFocusSearch = false
                )
            }
        }

        composeRule.onNodeWithTag("expense-filter-modal").assertIsDisplayed()
        composeRule.onNodeWithTag("expense-filter-period-all").performClick()
        composeRule.onNodeWithTag("expense-filter-sort-highest_amount").performClick()
        composeRule.onNodeWithTag("expense-filter-cashier-Kasir Shift Siang").performClick()
        composeRule.onNodeWithTag("expense-filter-apply").performClick()

        composeRule.onNodeWithTag("expense-row-exp-1").assertIsDisplayed()
        composeRule.onNodeWithTag("expense-row-exp-2").assertIsDisplayed()
        composeRule.onNodeWithTag("expense-row-exp-3").assertDoesNotExist()
        composeRule.onNodeWithTag("expense-sort-label", useUnmergedTree = true).assertTextEquals("Urut: Nominal terbesar")

        composeRule.onNodeWithTag("expense-toggle-search").performClick()
        composeRule.onNodeWithTag("expense-search-input").performTextInput("solar")
        composeRule.onNodeWithTag("expense-row-exp-1").assertIsDisplayed()
        composeRule.onNodeWithTag("expense-row-exp-2").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun emptyTodayStateOffersViewAllActionAndTriggersAllPeriod() {
        var appliedPreset: String? = null
        var appliedStart: String? = "initial"

        composeRule.setContent {
            TbterminalappTheme {
                OwnerPengeluaranKasRoute(
                    uiState = CashExpenseHistoryUiState(
                        expenses = emptyList(),
                        totalExpenses = 0L,
                        isLoading = false,
                        selectedPreset = "Hari ini"
                    ),
                    isSearchExpanded = false,
                    showFilterPopup = false,
                    onOpenSearch = {},
                    onCloseSearch = {},
                    onSearchChanged = {},
                    onOpenFilter = {},
                    onDismissFilter = {},
                    onApplyDateFilter = { preset, start, _ ->
                        appliedPreset = preset
                        appliedStart = start
                    },
                    onRefresh = {},
                    onLoadNextPage = {},
                    onRetryLoadMore = {},
                    onShowSessionDetail = {},
                    onBack = {},
                    onDashboardClick = {},
                    onFinanceClick = {},
                    onDismissError = {},
                    autoFocusSearch = false
                )
            }
        }

        composeRule.onNodeWithTag("expense-empty-action").assertIsDisplayed()
        composeRule.onNodeWithTag("expense-empty-action").performClick()
        assertEquals("Semua", appliedPreset)
        assertEquals(null, appliedStart)
    }
}
