package id.dagara.app.ui.dashboard.owner

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import id.dagara.app.data.model.QuotationStatus
import id.dagara.app.ui.quotations.QuotationsUiState
import id.dagara.app.ui.theme.TbterminalappTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.math.BigDecimal
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class OwnerPenawaranBehaviorTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun computeOwnerQuotationSummaryExcludesCancelledFromTotalAmount() {
        val sample = sampleReferenceQuotations()
        val summary = computeOwnerQuotationSummary(sample, totalFromServer = 4L)

        // q-1 (14.850.000) + q-2 (3.420.000) + q-3 (8.750.000) = 27.020.000 (q-4 CANCELLED excluded)
        assertEquals(0, BigDecimal("27020000").compareTo(summary.totalAmount))
        assertEquals(4L, summary.totalDocuments)
        assertEquals(2, summary.activeCount)
        assertEquals(1, summary.convertedCount)
    }

    @Test
    fun resolveOwnerQuotationRowStyleMarksExpiredDraftOrSentAsOverdue() {
        val today = LocalDate.of(2026, 12, 4)
        val overdue = resolveOwnerQuotationRowStyle(
            status = QuotationStatus.SENT,
            validUntilIso = "2026-12-01T10:00:00+07:00",
            today = today
        )
        assertTrue(overdue.isOverdue)
        assertTrue(overdue.statusLabel.contains("Kadaluarsa"))

        val converted = resolveOwnerQuotationRowStyle(
            status = QuotationStatus.CONVERTED,
            validUntilIso = "2026-12-01T10:00:00+07:00",
            today = today
        )
        assertFalse(converted.isOverdue)
        assertEquals("Jadi Transaksi", converted.statusLabel)
    }

    @Test
    fun sortQuotationsOrdersByHighestAmountAndOldest() {
        val sample = sampleReferenceQuotations()
        val highest = sortQuotations(sample, QuotationSortOrder.HIGHEST_AMOUNT)
        assertEquals(listOf("q-1", "q-3", "q-2", "q-4"), highest.map { it.id })

        val oldest = sortQuotations(sample, QuotationSortOrder.OLDEST)
        assertEquals(listOf("q-4", "q-3", "q-2", "q-1"), oldest.map { it.id })
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp")
    fun phoneDisplaysHeroSummaryRowsTouchTargetsAndDetailModal() {
        val sample = sampleReferenceQuotations()
        val detail = sampleReferenceQuotationDetail()
        var openedId: String? = null
        var cancelledId: String? = null

        composeRule.setContent {
            TbterminalappTheme {
                OwnerPenawaranRoute(
                    uiState = QuotationsUiState(
                        quotations = sample,
                        total = 4L,
                        page = 1,
                        totalPages = 1,
                        selectedDetail = detail
                    ),
                    storeName = "TB Maju Jaya",
                    canConvertToPos = false,
                    isSearchExpanded = false,
                    showFilterPopup = false,
                    onOpenSearch = {},
                    onCloseSearch = {},
                    onSearchChanged = {},
                    onOpenFilter = {},
                    onDismissFilter = {},
                    onApplyFilter = { _, _, _, _ -> },
                    onResetFilters = {},
                    onOpenDetail = { openedId = it },
                    onDismissDetail = {},
                    onUpdateStatus = { id, status ->
                        if (status == QuotationStatus.CANCELLED) cancelledId = id
                    },
                    onConvertToTransaction = {},
                    onRefresh = {},
                    onLoadNextPage = {},
                    onRetryLoadMore = {},
                    onBack = {},
                    onDismissMessage = {},
                    autoFocusSearch = false
                )
            }
        }

        composeRule.onNodeWithTag("owner-quotations-screen").assertIsDisplayed()
        composeRule.onNodeWithTag("quotations-summary-total").assertIsDisplayed()
        composeRule.onNodeWithTag("quotations-stat-total").assertIsDisplayed()
        composeRule.onNodeWithTag("quotations-stat-active").assertIsDisplayed()
        composeRule.onNodeWithTag("quotations-stat-converted").assertIsDisplayed()

        // Touch target check
        val backBounds = composeRule.onNodeWithTag("quotations-back-btn").getBoundsInRoot()
        assertTrue((backBounds.bottom - backBounds.top) >= 48.dp)
        assertTrue((backBounds.right - backBounds.left) >= 48.dp)

        // Detail modal displays items, totals, and actions (without POS conversion for Owner)
        composeRule.onNodeWithTag("quotation-detail-sheet").assertIsDisplayed()
        composeRule.onNodeWithText("Detail penawaran").assertIsDisplayed()
        composeRule.onNodeWithText("Besi Beton Polos 10mm").assertIsDisplayed()
        composeRule.onNodeWithTag("quotation-detail-convert").assertDoesNotExist()
        composeRule.onNodeWithTag("quotation-detail-share").assertIsDisplayed()
        composeRule.onNodeWithTag("quotation-detail-print").assertIsDisplayed()
        composeRule.onNodeWithTag("quotation-detail-cancel").performClick()

        assertEquals("q-1", cancelledId)
        assertEquals(null, openedId)
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp")
    fun tabletFilterModalAppliesPeriodStatusAndSort() {
        var appliedStatus = ""
        var appliedPreset = ""
        var appliedSort: QuotationSortOrder? = null

        composeRule.setContent {
            TbterminalappTheme {
                OwnerPenawaranFilterModal(
                    state = QuotationsUiState(),
                    selectedSort = QuotationSortOrder.NEWEST,
                    onDismiss = {},
                    onApplyFilter = { status, preset, _, _, sort ->
                        appliedStatus = status
                        appliedPreset = preset
                        appliedSort = sort
                    }
                )
            }
        }

        composeRule.onNodeWithTag("quotation-filter-sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("quotation-filter-period-Minggu ini").performClick()
        composeRule.onNodeWithTag("quotation-filter-option-DRAFT").performClick()
        composeRule.onNodeWithTag("quotation-filter-sort-HIGHEST_AMOUNT").performClick()
        composeRule.onNodeWithTag("quotation-filter-apply").performClick()

        assertEquals(QuotationStatus.DRAFT.name, appliedStatus)
        assertEquals("Minggu ini", appliedPreset)
        assertEquals(QuotationSortOrder.HIGHEST_AMOUNT, appliedSort)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp")
    fun filteredEmptyStateShowsResetButtonAndSearchInputUpdatesQuery() {
        var resetCalled = false
        var searchQueryOut = ""

        composeRule.setContent {
            TbterminalappTheme {
                OwnerPenawaranScreen(
                    summary = OwnerQuotationSummaryUiState(),
                    periodPillLabel = "Minggu ini",
                    quotations = emptyList(),
                    panelTitle = "Minggu ini",
                    sortLabel = "Urut: Terbaru",
                    footerStatus = PelangganFooterStatus.NONE,
                    hasMorePages = false,
                    isLoading = false,
                    errorMessage = null,
                    isSearchExpanded = true,
                    searchQuery = "",
                    isFiltered = true,
                    onBack = {},
                    onOpenSearch = {},
                    onCloseSearch = {},
                    onSearchChanged = { searchQueryOut = it },
                    onOpenFilter = {},
                    onResetFilters = { resetCalled = true },
                    onRetry = {},
                    onQuotationClick = {},
                    onLoadMore = {},
                    onRetryLoadMore = {},
                    onNavSelect = {},
                    autoFocusSearch = false
                )
            }
        }

        composeRule.onNodeWithText("Penawaran tidak ditemukan").assertIsDisplayed()
        composeRule.onNodeWithTag("quotations-empty-reset").performClick()
        assertTrue(resetCalled)

        composeRule.onNodeWithTag("quotations-search-field").performTextInput("Karya")
        assertEquals("Karya", searchQueryOut)
    }
}
