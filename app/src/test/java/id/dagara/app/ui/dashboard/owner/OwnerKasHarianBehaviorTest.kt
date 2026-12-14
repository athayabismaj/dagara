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
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import id.dagara.app.data.model.CashSession
import id.dagara.app.ui.cashhistory.CashSessionHistoryUiState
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
class OwnerKasHarianBehaviorTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun summaryFilterSortAndStatusHelpersProduceExpectedResults() {
        val sample = sampleReferenceOwnerCashSessions()
        val summary = computeOwnerCashSessionSummary(
            displayedSessions = sample,
            totalLoadedSourceCount = sample.size,
            totalSessionsFromServer = 8L
        )
        assertEquals(BigDecimal("7465000"), summary.totalCash)
        assertEquals(8L, summary.totalSessions)
        assertEquals(1, summary.openCount)
        assertEquals(BigDecimal("345000"), summary.totalExpenses)
        assertEquals(BigDecimal("-25000"), summary.totalDifference)

        val openOnly = filterAndSortOwnerCashSessions(
            sessions = sample,
            searchQuery = "",
            statusFilter = "OPEN",
            cashierFilter = ALL_SESSION_CASHIERS,
            sortOrder = CashSessionSortOrder.NEWEST
        )
        assertEquals(listOf("ses-91a8b20c"), openOnly.map { it.id })

        val largestDiffFirst = filterAndSortOwnerCashSessions(
            sessions = sample,
            searchQuery = "",
            statusFilter = "Semua",
            cashierFilter = ALL_SESSION_CASHIERS,
            sortOrder = CashSessionSortOrder.LARGEST_DIFF
        )
        assertEquals(listOf("ses-74c2d11e", "ses-91a8b20c", "ses-55e0a81d"), largestDiffFirst.map { it.id })

        val searched = filterAndSortOwnerCashSessions(
            sessions = sample,
            searchQuery = "74c2d11e",
            statusFilter = "Semua",
            cashierFilter = ALL_SESSION_CASHIERS,
            sortOrder = CashSessionSortOrder.NEWEST
        )
        assertEquals(listOf("ses-74c2d11e"), searched.map { it.id })
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun phoneScreenShowsHeroSummarySessionRowsAndCallbacks() {
        val sample = sampleReferenceOwnerCashSessions()
        var backClicks = 0
        var searchClicks = 0
        var filterClicks = 0
        val detailClicks = mutableListOf<String>()

        composeRule.setContent {
            TbterminalappTheme {
                OwnerKasHarianRoute(
                    uiState = CashSessionHistoryUiState(
                        sessions = sample,
                        totalSessions = 8L,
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
                    onApplyFilter = { _, _, _, _ -> },
                    onRefresh = {},
                    onLoadNextPage = {},
                    onRetryLoadMore = {},
                    onShowDetail = { detailClicks.add(it) },
                    onBack = { backClicks++ },
                    onDashboardClick = {},
                    onFinanceClick = {},
                    onDismissError = {},
                    autoFocusSearch = false
                )
            }
        }

        composeRule.onNodeWithTag("cash-session-summary-total-amount").assertTextEquals("7.465.000")
        composeRule.onNodeWithTag("cash-session-summary-count").assertTextEquals("8 sesi")
        composeRule.onNodeWithTag("cash-session-summary-open").assertTextEquals("1 sesi")
        composeRule.onNodeWithTag("cash-session-row-ses-91a8b20c").assertIsDisplayed()
        composeRule.onNodeWithTag("cash-session-system-ses-91a8b20c", useUnmergedTree = true).assertTextEquals("Rp 3.150.000")
        composeRule.onNodeWithTag("cash-session-status-ses-91a8b20c", useUnmergedTree = true).assertTextEquals("Masih buka")
        composeRule.onNodeWithTag("cash-session-status-ses-74c2d11e", useUnmergedTree = true).assertTextEquals("Kurang Rp 25.000")
        composeRule.onNodeWithTag("cash-session-status-ses-55e0a81d", useUnmergedTree = true).assertTextEquals("Kas cocok")

        composeRule.onNodeWithTag("owner-kas-harian-lazy-list").performScrollToNode(hasTestTag("cash-session-list-footer"))
        composeRule.onNodeWithText("Semua sesi kas sudah ditampilkan").assertIsDisplayed()

        composeRule.onNodeWithTag("owner-kas-harian-lazy-list").performScrollToIndex(0)
        composeRule.onNodeWithTag("cash-session-back-btn").performClick()
        composeRule.onNodeWithTag("cash-session-toggle-search").performClick()
        composeRule.onNodeWithTag("cash-session-open-filters").performClick()
        composeRule.onNodeWithTag("cash-session-row-ses-74c2d11e").performClick()

        assertEquals(1, backClicks)
        assertEquals(1, searchClicks)
        assertEquals(1, filterClicks)
        assertEquals(listOf("ses-74c2d11e"), detailClicks)
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun tabletScreenShowsNavRailLazyLoadAndRetryCallback() {
        var loadMoreCalls = 0
        val retryPages = mutableListOf<Int>()
        val baseSessions = (1..15).map { index ->
            CashSession(
                id = "ses-$index",
                userId = "u$index",
                userName = "Kasir $index",
                openedAt = "2026-12-02T01:${(30 - index).toString().padStart(2, '0')}:00Z",
                closedAt = "2026-12-02T09:00:00Z",
                openingCash = BigDecimal("400000"),
                closingCash = BigDecimal("2000000"),
                systemCash = BigDecimal("2000000"),
                difference = BigDecimal.ZERO,
                totalExpenses = BigDecimal("50000"),
                notes = null,
                status = "CLOSED"
            )
        }
        var state by mutableStateOf(
            CashSessionHistoryUiState(
                sessions = baseSessions,
                totalSessions = 25L,
                page = 1,
                totalPages = 3,
                isLoading = false
            )
        )

        composeRule.setContent {
            TbterminalappTheme {
                OwnerKasHarianRoute(
                    uiState = state,
                    isSearchExpanded = false,
                    showFilterPopup = false,
                    onOpenSearch = {},
                    onCloseSearch = {},
                    onSearchChanged = {},
                    onOpenFilter = {},
                    onDismissFilter = {},
                    onApplyFilter = { _, _, _, _ -> },
                    onRefresh = {},
                    onLoadNextPage = { loadMoreCalls++ },
                    onRetryLoadMore = { retryPages.add(it) },
                    onShowDetail = {},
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
        composeRule.waitForIdle()
        assertEquals(0, loadMoreCalls)

        composeRule.onNodeWithTag("owner-kas-harian-lazy-list").performScrollToNode(hasTestTag("cash-session-row-ses-14"))
        composeRule.waitForIdle()
        assertEquals(1, loadMoreCalls)

        state = state.copy(loadMoreError = "Gagal memuat sesi kas")
        composeRule.onNodeWithTag("owner-kas-harian-lazy-list").performScrollToNode(hasTestTag("cash-session-footer-retry"))
        composeRule.onNodeWithTag("cash-session-footer-retry").performClick()
        assertEquals(listOf(2), retryPages)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun filterModalAppliesStatusPeriodSortCashierAndSearchWorks() {
        val sample = sampleReferenceOwnerCashSessions()
        var state by mutableStateOf(
            CashSessionHistoryUiState(
                sessions = sample,
                totalSessions = 3L,
                page = 1,
                totalPages = 1,
                isLoading = false
            )
        )
        var showFilter by mutableStateOf(true)
        var isSearchExpanded by mutableStateOf(false)

        composeRule.setContent {
            TbterminalappTheme {
                OwnerKasHarianRoute(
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
                    onApplyFilter = { status, start, end, preset ->
                        state = state.copy(
                            statusFilter = status,
                            startDate = start,
                            endDate = end,
                            selectedPreset = preset
                        )
                    },
                    onRefresh = {},
                    onLoadNextPage = {},
                    onRetryLoadMore = {},
                    onShowDetail = {},
                    onBack = {},
                    onDashboardClick = {},
                    onFinanceClick = {},
                    onDismissError = {},
                    autoFocusSearch = false
                )
            }
        }

        composeRule.onNodeWithTag("cash-session-filter-modal").assertIsDisplayed()
        composeRule.onNodeWithTag("cash-session-filter-period-all").performClick()
        composeRule.onNodeWithTag("cash-session-filter-status-closed").performClick()
        composeRule.onNodeWithTag("filter-sheet-scroll").performTouchInput { swipeUp() }
        composeRule.onNodeWithTag("cash-session-filter-sort-largest_diff").performClick()
        composeRule.onNodeWithTag("cash-session-filter-apply").performClick()

        composeRule.onNodeWithTag("cash-session-row-ses-74c2d11e").assertIsDisplayed()
        composeRule.onNodeWithTag("cash-session-row-ses-55e0a81d").assertIsDisplayed()
        composeRule.onNodeWithTag("cash-session-row-ses-91a8b20c").assertDoesNotExist()
        composeRule.onNodeWithTag("cash-session-sort-label", useUnmergedTree = true).assertTextEquals("Urut: Selisih terbesar")

        composeRule.onNodeWithTag("cash-session-toggle-search").performClick()
        composeRule.onNodeWithTag("cash-session-search-input").performTextInput("Andi")
        composeRule.onNodeWithTag("cash-session-row-ses-55e0a81d").assertIsDisplayed()
        composeRule.onNodeWithTag("cash-session-row-ses-74c2d11e").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun emptyTodayStateOffersViewAllActionAndTriggersAllPeriod() {
        var appliedStatus: String? = null
        var appliedPreset: String? = null
        var appliedStart: String? = "initial"

        composeRule.setContent {
            TbterminalappTheme {
                OwnerKasHarianRoute(
                    uiState = CashSessionHistoryUiState(
                        sessions = emptyList(),
                        totalSessions = 0L,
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
                    onApplyFilter = { status, start, _, preset ->
                        appliedStatus = status
                        appliedStart = start
                        appliedPreset = preset
                    },
                    onRefresh = {},
                    onLoadNextPage = {},
                    onRetryLoadMore = {},
                    onShowDetail = {},
                    onBack = {},
                    onDashboardClick = {},
                    onFinanceClick = {},
                    onDismissError = {},
                    autoFocusSearch = false
                )
            }
        }

        composeRule.onNodeWithTag("cash-session-empty-action").assertIsDisplayed()
        composeRule.onNodeWithTag("cash-session-empty-action").performClick()
        assertEquals("Semua", appliedStatus)
        assertEquals("Semua", appliedPreset)
        assertEquals(null, appliedStart)
    }
}
