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
import id.dagara.app.data.model.SupplierPayable
import id.dagara.app.ui.payables.SupplierDebtDueFilter
import id.dagara.app.ui.payables.SupplierDebtSortOrder
import id.dagara.app.ui.payables.SupplierDebtStatusFilter
import id.dagara.app.ui.payables.SupplierDebtUiState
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
class OwnerHutangSupplierBehaviorTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun summaryAndSupplierGroupingSortHelpersComputeExpectedResults() {
        val today = LocalDate.of(2026, 12, 2)
        val sample = sampleReferenceOwnerSupplierPayables(today)
        val summary = computeOwnerSupplierDebtSummary(sample, today)
        assertEquals(BigDecimal("8200000"), summary.totalRemaining)
        assertEquals(3L, summary.supplierCount)
        assertEquals(4L, summary.activeInvoiceCount)
        assertEquals(1L, summary.overdueCount)

        val nearestGroups = buildOwnerSupplierPayableGroups(
            payables = sample,
            sortOrder = SupplierDebtSortOrder.NearestDueDate,
            today = today
        )
        assertEquals(listOf("sup-1", "sup-2", "sup-3", "sup-4"), nearestGroups.map { it.supplierId })
        assertEquals(BigDecimal("4800000"), nearestGroups.first().totalRemaining)
        assertEquals(1, nearestGroups.first().overdueCount)
        assertEquals(2, nearestGroups.first().activeInvoiceCount)

        val byName = buildOwnerSupplierPayableGroups(
            payables = sample,
            sortOrder = SupplierDebtSortOrder.SupplierNameAsc,
            today = today
        )
        assertEquals(listOf("sup-2", "sup-4", "sup-1", "sup-3"), byName.map { it.supplierId })
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun phoneScreenShowsHeroSupplierRowsActionsAndCallbacks() {
        val today = LocalDate.of(2026, 12, 2)
        val sample = sampleReferenceOwnerSupplierPayables(today)
        var backClicks = 0
        var openingClicks = 0
        var adjustmentClicks = 0
        val supplierClicks = mutableListOf<String>()

        composeRule.setContent {
            TbterminalappTheme {
                OwnerHutangSupplierRoute(
                    uiState = SupplierDebtUiState(
                        payables = sample,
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
                    onSupplierDetailClick = { supplierClicks.add(it) },
                    onBack = { backClicks++ },
                    onDashboardClick = {},
                    onDismissMessage = {},
                    today = today,
                    autoFocusSearch = false
                )
            }
        }

        composeRule.onNodeWithTag("supplier-debt-summary-metric").assertTextEquals("8.200.000")
        composeRule.onNodeWithTag("supplier-debt-summary-suppliers").assertTextEquals("3 supplier")
        composeRule.onNodeWithTag("supplier-debt-summary-invoices").assertTextEquals("4 nota")
        composeRule.onNodeWithTag("supplier-debt-summary-overdue").assertTextEquals("1 nota")

        composeRule.onNodeWithTag("supplier-debt-row-sup-1").assertIsDisplayed()
        composeRule.onNodeWithTag("supplier-debt-amount-sup-1", useUnmergedTree = true).assertTextEquals("Rp 4.800.000")
        composeRule.onNodeWithTag("supplier-debt-status-sup-1", useUnmergedTree = true).assertTextEquals("Lewat tempo")
        composeRule.onNodeWithTag("supplier-debt-status-sup-2", useUnmergedTree = true).assertTextEquals("Tempo hari ini")
        composeRule.onNodeWithTag("supplier-debt-status-sup-3", useUnmergedTree = true).assertTextEquals("Belum lunas")

        composeRule.onNodeWithTag("owner-hutang-supplier-lazy-list")
            .performScrollToNode(hasTestTag("supplier-debt-row-sup-4"))
        composeRule.onNodeWithTag("supplier-debt-status-sup-4", useUnmergedTree = true).assertTextEquals("Sudah lunas")
        composeRule.onNodeWithTag("owner-hutang-supplier-lazy-list")
            .performScrollToNode(hasTestTag("supplier-debt-list-footer"))
        composeRule.onNodeWithText("Semua hutang supplier sudah ditampilkan").assertIsDisplayed()

        composeRule.onNodeWithTag("owner-hutang-supplier-lazy-list").performScrollToIndex(0)
        composeRule.onNodeWithTag("supplier-debt-btn-opening-balance").assertDoesNotExist()
        composeRule.onNodeWithTag("supplier-debt-btn-adjustment").assertDoesNotExist()
        composeRule.onNodeWithTag("supplier-debt-speed-dial-fab").performClick()
        composeRule.onNodeWithTag("supplier-debt-speed-dial-opening-balance").performClick()
        composeRule.onNodeWithTag("supplier-debt-speed-dial-fab").performClick()
        composeRule.onNodeWithTag("supplier-debt-speed-dial-adjustment").performClick()
        composeRule.onNodeWithTag("supplier-debt-row-sup-1").performClick()
        composeRule.onNodeWithTag("supplier-debt-back-btn").performClick()

        assertEquals(1, openingClicks)
        assertEquals(1, adjustmentClicks)
        assertEquals(listOf("sup-1"), supplierClicks)
        assertEquals(1, backClicks)
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun tabletScreenShowsNavRailLazyLoadAndRetryCallback() {
        val today = LocalDate.now()
        var loadMoreCalls = 0
        val retryPages = mutableListOf<Int>()
        val pagedPayables = (1..15).map { index ->
            SupplierPayable(
                id = "sp-$index",
                supplierId = "sup-$index",
                supplierName = "Supplier ${index.toString().padStart(2, '0')}",
                purchaseId = "PO-$index",
                amount = BigDecimal("1000000"),
                paidAmount = BigDecimal.ZERO,
                remainingAmount = BigDecimal("1000000"),
                dueDate = today.plusDays(index.toLong()).toString(),
                status = "belum_lunas",
                createdAt = "2026-12-01T10:00:00Z"
            )
        }
        var state by mutableStateOf(
            SupplierDebtUiState(
                payables = pagedPayables,
                total = 30L,
                page = 1,
                totalPages = 2,
                isLoading = false
            )
        )

        composeRule.setContent {
            TbterminalappTheme {
                OwnerHutangSupplierRoute(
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
                    onSupplierDetailClick = {},
                    onBack = {},
                    onDashboardClick = {},
                    onDismissMessage = {},
                    autoFocusSearch = false
                )
            }
        }

        composeRule.onNodeWithTag("nav-HOME").assertIsDisplayed()
        composeRule.onNodeWithTag("nav-FINANCE").assertIsDisplayed()
        composeRule.onNodeWithTag("supplier-debt-btn-adjustment").assertDoesNotExist()
        composeRule.waitForIdle()
        assertEquals(0, loadMoreCalls)

        composeRule.onNodeWithTag("owner-hutang-supplier-lazy-list")
            .performScrollToNode(hasTestTag("supplier-debt-row-sup-15"))
        composeRule.waitForIdle()
        assertEquals(1, loadMoreCalls)

        state = state.copy(loadMoreError = "Gagal memuat hutang supplier")
        composeRule.onNodeWithTag("owner-hutang-supplier-lazy-list")
            .performScrollToNode(hasTestTag("supplier-debt-footer-retry"))
        composeRule.onNodeWithTag("supplier-debt-footer-retry").performClick()
        assertEquals(listOf(2), retryPages)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun filterModalAppliesStatusDueSortAndSearchAndEmptyAction() {
        val today = LocalDate.of(2026, 12, 2)
        val sample = sampleReferenceOwnerSupplierPayables(today)
        var state by mutableStateOf(
            SupplierDebtUiState(
                payables = sample,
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
                OwnerHutangSupplierRoute(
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
                    onSupplierDetailClick = {},
                    onBack = {},
                    onDashboardClick = {},
                    onDismissMessage = {},
                    today = today,
                    autoFocusSearch = false
                )
            }
        }

        composeRule.onNodeWithTag("supplier-debt-filter-modal").assertIsDisplayed()
        composeRule.onNodeWithTag("supplier-debt-filter-status-partial").performClick()
        composeRule.onNodeWithTag("supplier-debt-filter-due-overdue").performClick()
        composeRule.onNodeWithTag("supplier-debt-filter-sort-highest").performClick()
        composeRule.onNodeWithTag("supplier-debt-filter-apply").performClick()

        composeRule.onNodeWithTag("supplier-debt-row-sup-1").assertIsDisplayed()
        composeRule.onNodeWithTag("supplier-debt-row-sup-2").assertDoesNotExist()
        composeRule.onNodeWithTag("supplier-debt-sort-label", useUnmergedTree = true)
            .assertTextEquals("Urut: Nominal terbesar")

        composeRule.onNodeWithTag("supplier-debt-toggle-search").performClick()
        composeRule.onNodeWithTag("supplier-debt-search-input").performTextInput("Baja")
        composeRule.onNodeWithText("\"Baja\" tidak ditemukan").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun emptyStateOffersOpeningBalanceAction() {
        var openingClicks = 0

        composeRule.setContent {
            TbterminalappTheme {
                OwnerHutangSupplierRoute(
                    uiState = SupplierDebtUiState(
                        payables = emptyList(),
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
                    onSupplierDetailClick = {},
                    onBack = {},
                    onDashboardClick = {},
                    onDismissMessage = {},
                    autoFocusSearch = false
                )
            }
        }

        composeRule.onNodeWithTag("supplier-debt-empty-action").assertIsDisplayed().performClick()
        assertEquals(1, openingClicks)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun phoneScrollUsesSpeedDialWhenCanAdjustAndSingleFloatingPillWhenReadOnlyAdjust() {
        val today = LocalDate.of(2026, 12, 2)
        val sample = (1..12).map { index ->
            SupplierPayable(
                id = "pay-$index",
                purchaseId = "PO-%03d".format(index),
                supplierId = "sup-$index",
                supplierName = "Supplier $index",
                amount = BigDecimal("800000"),
                paidAmount = BigDecimal.ZERO,
                remainingAmount = BigDecimal("800000"),
                dueDate = today.plusDays(index.toLong()).toString(),
                status = "belum_lunas",
                createdAt = "2026-12-01T10:00:00Z"
            )
        }
        var canAdjust by mutableStateOf(true)
        var openingClicks = 0
        var adjustmentClicks = 0

        composeRule.setContent {
            TbterminalappTheme {
                OwnerHutangSupplierRoute(
                    uiState = SupplierDebtUiState(
                        payables = sample,
                        total = sample.size.toLong(),
                        page = 1,
                        totalPages = 1,
                        isLoading = false
                    ),
                    canAdjust = canAdjust,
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
                    onSupplierDetailClick = {},
                    onBack = {},
                    onDashboardClick = {},
                    onDismissMessage = {},
                    autoFocusSearch = false
                )
            }
        }

        composeRule.onRoot().performTouchInput {
            swipeUp(startY = 640f, endY = 340f, durationMillis = 120)
        }
        composeRule.mainClock.advanceTimeBy(600)
        composeRule.waitForIdle()

        // 2 aksi -> FAB Speed Dial
        composeRule.onNodeWithTag("supplier-debt-speed-dial-fab").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("supplier-debt-speed-dial-adjustment").assertIsDisplayed().performClick()
        assertEquals(1, adjustmentClicks)

        // 1 aksi -> langsung Floating Pill tunggal tanpa Speed Dial
        canAdjust = false
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("supplier-debt-speed-dial-fab").assertDoesNotExist()
        composeRule.onNodeWithTag("supplier-debt-speed-dial-opening-balance").assertIsDisplayed().performClick()
        assertEquals(1, openingClicks)
    }
}
