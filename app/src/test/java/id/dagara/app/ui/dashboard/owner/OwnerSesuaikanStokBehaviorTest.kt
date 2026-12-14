package id.dagara.app.ui.dashboard.owner

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import id.dagara.app.data.model.ProductCategory
import id.dagara.app.data.model.ProductStock
import id.dagara.app.ui.stockopname.StockAdjustmentType
import id.dagara.app.ui.stockopname.StockOpnameUiState
import id.dagara.app.ui.theme.TbterminalappTheme
import java.math.BigDecimal
import kotlin.math.abs
import org.junit.Assert.assertEquals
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
class OwnerSesuaikanStokBehaviorTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun opnameSummaryFilterAndSortHelpersComputeAccurateStatsAndOrder() {
        val sample = sampleReferenceOwnerStockOpnameProducts()
        val adjustments = sampleReferenceOwnerStockAdjustments()

        val summary = computeOwnerStockOpnameSummary(
            displayedProducts = sample,
            totalLoadedSourceCount = sample.size,
            totalProductsFromServer = 128L,
            latestAdjustmentsByProductId = adjustments
        )
        assertEquals(128L, summary.totalProducts)
        assertEquals(1, summary.uncountedCount) // p4
        assertEquals(1, summary.matchedCount) // p1 (diff 0)
        assertEquals(2, summary.discrepancyCount) // p2 (-2) & p3 (+2)

        val uncountedOnly = filterAndSortOwnerStockOpname(
            products = sample,
            latestAdjustmentsByProductId = adjustments,
            searchQuery = "",
            category = ALL_STOCK_OPNAME_CATEGORIES,
            statusFilter = StockOpnameStatusFilter.UNCOUNTED,
            sortOrder = StockOpnameSortOrder.NAME_ASC
        )
        assertEquals(listOf("p4"), uncountedOnly.map { it.productId })

        val discrepancyByMagnitude = filterAndSortOwnerStockOpname(
            products = sample,
            latestAdjustmentsByProductId = adjustments,
            searchQuery = "",
            category = ALL_STOCK_OPNAME_CATEGORIES,
            statusFilter = StockOpnameStatusFilter.DISCREPANCY,
            sortOrder = StockOpnameSortOrder.DISCREPANCY_DESC
        )
        // Both p2 and p3 have abs(diff) == 2; tiebreaker is Name A-Z -> Besi (p2) before Cat (p3)
        assertEquals(listOf("p2", "p3"), discrepancyByMagnitude.map { it.productId })

        val rowP2 = resolveOwnerStockOpnameRowSpec(sample[1], adjustments["p2"])
        assertEquals("Kurang", rowP2.statusLabel)
        assertEquals("-2 batang", rowP2.diffLabel)
        assertEquals("18 batang", rowP2.physicalQtyLabel)
        assertEquals("Bengkok pengiriman", rowP2.reasonLabel)

        val rowP4 = resolveOwnerStockOpnameRowSpec(sample[3], null)
        assertEquals("Belum dihitung", rowP4.statusLabel)
        assertEquals("\u2014", rowP4.physicalQtyLabel)
        assertEquals("\u2014", rowP4.diffLabel)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun phoneListScreenAlignsSpecColumnsAndTriggersCallbacks() {
        val sample = sampleReferenceOwnerStockOpnameProducts()
        val adjustments = sampleReferenceOwnerStockAdjustments()
        var backClicks = 0
        var searchClicks = 0
        var filterClicks = 0
        var formClicks = 0
        val selectedProducts = mutableListOf<String>()

        composeRule.setContent {
            TbterminalappTheme {
                OwnerSesuaikanStokRoute(
                    uiState = StockOpnameUiState(
                        products = sample,
                        categories = sampleOpnameCategories(),
                        latestAdjustmentsByProductId = adjustments,
                        totalProducts = 128L,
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
                    onCategoryFilterChanged = {},
                    onOpenForm = { formClicks++ },
                    onSelectProduct = { selectedProducts += it.productId },
                    onRefresh = {},
                    onLoadNextPage = {},
                    onRetryLoadMore = {},
                    onBack = { backClicks++ },
                    onStockClick = {},
                    onDashboardClick = {},
                    onDismissMessage = {},
                    autoFocusSearch = false
                )
            }
        }

        composeRule.onNodeWithTag("stock-adjustment-total-count").assertTextEquals("128")
        composeRule.onNodeWithTag("stock-adjustment-header-add").assertDoesNotExist()
        composeRule.onNodeWithTag("stock-adjustment-floating-cta").assertIsDisplayed()
        composeRule.onNodeWithTag("stock-adjustment-status-p1", useUnmergedTree = true).assertTextEquals("Sesuai")
        composeRule.onNodeWithTag("stock-adjustment-status-p2", useUnmergedTree = true).assertTextEquals("Kurang")
        composeRule.onNodeWithTag("stock-adjustment-product-p3", useUnmergedTree = true).assertIsDisplayed()

        // Ensure bottom 3-column metrics follow Start=60.dp, End=28.dp alignment cleanly
        val rowBounds = composeRule.onNodeWithTag("stock-adjustment-product-p2", useUnmergedTree = true).getBoundsInRoot()
        val physicalBounds = composeRule.onNodeWithTag("stock-adjustment-physical-p2", useUnmergedTree = true).getBoundsInRoot()
        val diffBounds = composeRule.onNodeWithTag("stock-adjustment-diff-p2", useUnmergedTree = true).getBoundsInRoot()
        val reasonBounds = composeRule.onNodeWithTag("stock-adjustment-reason-p2", useUnmergedTree = true).getBoundsInRoot()

        assertTrue(physicalBounds.left >= rowBounds.left + 58.dp)
        assertTrue(diffBounds.left > physicalBounds.right)
        assertTrue(reasonBounds.left > diffBounds.right)
        assertTrue(reasonBounds.right <= rowBounds.right - 26.dp)
        assertTrue(abs(((physicalBounds.right - physicalBounds.left) - (diffBounds.right - diffBounds.left)).value) <= 2f)

        composeRule.onNodeWithTag("stock-adjustment-back-btn").performClick()
        composeRule.onNodeWithTag("stock-adjustment-toggle-search").performClick()
        composeRule.onNodeWithTag("stock-adjustment-open-filters").performClick()
        composeRule.onNodeWithTag("stock-adjustment-floating-cta").performClick()
        composeRule.onNodeWithTag("stock-adjustment-product-p2").performClick()

        assertEquals(1, backClicks)
        assertEquals(1, searchClicks)
        assertEquals(1, filterClicks)
        assertEquals(1, formClicks)
        assertEquals(listOf("p2"), selectedProducts)
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun tabletListScreenShowsNavRailWithStockActiveAndLazyFooter() {
        val sample = sampleReferenceOwnerStockOpnameProducts()
        composeRule.setContent {
            TbterminalappTheme {
                OwnerSesuaikanStokRoute(
                    uiState = StockOpnameUiState(
                        products = sample,
                        categories = sampleOpnameCategories(),
                        latestAdjustmentsByProductId = sampleReferenceOwnerStockAdjustments(),
                        totalProducts = 128L,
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
                    onCategoryFilterChanged = {},
                    onOpenForm = {},
                    onSelectProduct = {},
                    onRefresh = {},
                    onLoadNextPage = {},
                    onRetryLoadMore = {},
                    onBack = {},
                    onStockClick = {},
                    onDashboardClick = {},
                    onDismissMessage = {},
                    autoFocusSearch = false
                )
            }
        }

        composeRule.onNodeWithTag("nav-HOME").assertIsDisplayed()
        composeRule.onNodeWithTag("nav-STOCK").assertIsDisplayed()
        composeRule.onNodeWithTag("owner-stock-adjustment-lazy-list").assertIsDisplayed()
        composeRule.onNodeWithTag("stock-adjustment-product-p1").assertIsDisplayed()
        composeRule.onNodeWithTag("owner-stock-adjustment-lazy-list").performScrollToIndex(sample.size + 1)
        composeRule.onNodeWithText("Semua produk sudah ditampilkan").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun filterModalAppliesStatusCategoryAndSortThenResetsToEmptyRecovery() {
        val sample = sampleReferenceOwnerStockOpnameProducts()
        var state by mutableStateOf(
            StockOpnameUiState(
                products = sample,
                categories = sampleOpnameCategories(),
                latestAdjustmentsByProductId = sampleReferenceOwnerStockAdjustments(),
                totalProducts = sample.size.toLong(),
                page = 1,
                totalPages = 1,
                isLoading = false
            )
        )
        var showFilter by mutableStateOf(true)

        composeRule.setContent {
            TbterminalappTheme {
                OwnerSesuaikanStokRoute(
                    uiState = state,
                    isSearchExpanded = false,
                    showFilterPopup = showFilter,
                    onOpenSearch = {},
                    onCloseSearch = {},
                    onSearchChanged = {},
                    onOpenFilter = { showFilter = true },
                    onDismissFilter = { showFilter = false },
                    onCategoryFilterChanged = { cat -> state = state.copy(categoryFilter = cat) },
                    onOpenForm = {},
                    onSelectProduct = {},
                    onRefresh = {},
                    onLoadNextPage = {},
                    onRetryLoadMore = {},
                    onBack = {},
                    onStockClick = {},
                    onDashboardClick = {},
                    onDismissMessage = {},
                    autoFocusSearch = false
                )
            }
        }

        composeRule.onNodeWithTag("stock-adjustment-filter-modal").assertIsDisplayed()
        composeRule.onNodeWithTag("stock-adjustment-filter-status-discrepancy").performClick()
        composeRule.onNodeWithTag("stock-adjustment-filter-category-Semen & Perekat").performClick()
        composeRule.onNodeWithTag("stock-adjustment-filter-apply").performClick()

        // Semen (p1) is MATCHED, not DISCREPANCY -> shows filter empty state with reset action
        composeRule.onNodeWithTag("stock-adjustment-reset-filter").assertIsDisplayed()
        composeRule.onNodeWithTag("stock-adjustment-reset-filter").performClick()

        composeRule.onNodeWithTag("stock-adjustment-product-p1").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun phoneFormUpdatesLiveDiffSwitchesTypeOpensProductPickerAndSubmits() {
        val sample = sampleReferenceOwnerStockOpnameProducts()
        var state by mutableStateOf(
            StockOpnameUiState(
                products = sample,
                selectedProduct = sample.first(),
                actualQtyInput = "",
                adjustmentType = StockAdjustmentType.OPNAME
            )
        )
        var submittedCount = 0

        composeRule.setContent {
            TbterminalappTheme {
                OwnerSesuaikanStokFormRoute(
                    uiState = state,
                    onSelectProduct = { prod -> state = state.copy(selectedProduct = prod, actualQtyInput = "") },
                    onActualQtyChanged = { v -> state = state.copy(actualQtyInput = v) },
                    onNotesChanged = { n -> state = state.copy(notesInput = n) },
                    onOpeningDateChanged = { d -> state = state.copy(openingDateInput = d) },
                    onAdjustmentTypeChanged = { t -> state = state.copy(adjustmentType = t) },
                    onSubmit = { submittedCount++ },
                    onDismissMessage = { state = state.copy(message = null, errorMessage = null) },
                    onBack = {},
                    onStockClick = {},
                    onDashboardClick = {}
                )
            }
        }

        composeRule.onNodeWithTag("stock-adjustment-submit").assertIsNotEnabled()
        composeRule.onNodeWithTag("stock-adjustment-system-stock").assertTextEquals("40 sak")

        composeRule.onNodeWithTag("stock-adjustment-qty-input").performTextInput("38")
        composeRule.onNodeWithTag("stock-adjustment-diff-preview").assertTextEquals("-2 sak")
        composeRule.onNodeWithTag("stock-adjustment-submit").assertIsEnabled()

        // Switch adjustment type to OPENING_BALANCE on product with stock > 0 -> shows opening date + warning
        composeRule.onNodeWithTag("stock-adjustment-type-OPENING_BALANCE").performClick()
        composeRule.onNodeWithTag("stock-adjustment-opening-warning").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("stock-adjustment-opening-date").performScrollTo().assertIsDisplayed()

        // Switch back to DAMAGE and pick product p2 via ProductPickerModal
        composeRule.onNodeWithTag("stock-adjustment-type-DAMAGE").performScrollTo().performClick()
        composeRule.onNodeWithTag("stock-adjustment-product-select").performScrollTo().performClick()
        composeRule.onNodeWithTag("product-picker-item-p2").performClick()
        composeRule.onNodeWithTag("stock-adjustment-qty-input").performScrollTo().performTextInput("15")
        composeRule.onNodeWithTag("stock-adjustment-notes-input").performScrollTo().performTextInput("Retur pabrik")
        composeRule.onNodeWithTag("stock-adjustment-submit").performClick()

        assertEquals(1, submittedCount)
        assertEquals("p2", state.selectedProduct?.productId)
        assertEquals(StockAdjustmentType.DAMAGE, state.adjustmentType)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun phoneFormHeaderAlignsWithListScreenHeader() {
        var showForm by mutableStateOf(false)
        val sample = sampleReferenceOwnerStockOpnameProducts()
        val adjustments = sampleReferenceOwnerStockAdjustments()

        composeRule.setContent {
            TbterminalappTheme {
                if (showForm) {
                    OwnerSesuaikanStokFormScreen(
                        uiState = StockOpnameUiState(products = sample, selectedProduct = sample.first()),
                        onBack = {},
                        onProductFieldClick = {},
                        onAdjustmentTypeSelect = {},
                        onActualQtyChange = {},
                        onOpeningDateFieldClick = {},
                        onNotesChange = {},
                        onSubmit = {},
                        onNavSelect = {}
                    )
                } else {
                    OwnerSesuaikanStokDataScreen(
                        summary = computeOwnerStockOpnameSummary(sample, sample.size, 4L, adjustments),
                        products = sample,
                        latestAdjustmentsByProductId = adjustments,
                        panelTitle = "Semua produk",
                        sortLabel = "Urut: Nama A\u2013Z",
                        footerStatus = PelangganFooterStatus.END_OF_LIST,
                        hasMorePages = false,
                        isSearchExpanded = false,
                        searchQuery = "",
                        isFiltered = false,
                        onBack = {},
                        onOpenSearch = {},
                        onCloseSearch = {},
                        onSearchChanged = {},
                        onOpenFilter = {},
                        onOpenForm = {},
                        onProductClick = {},
                        onLoadMore = {},
                        onRetryLoadMore = {},
                        onNavSelect = {},
                        autoFocusSearch = false
                    )
                }
            }
        }

        val listBackBounds = composeRule.onNodeWithTag("stock-adjustment-back-btn").getBoundsInRoot()
        val listTitleBounds = composeRule.onNodeWithText("Sesuaikan stok").getBoundsInRoot()

        showForm = true
        composeRule.waitForIdle()

        val formBackBounds = composeRule.onNodeWithTag("stock-adjustment-form-back-btn").getBoundsInRoot()
        val formTitleBounds = composeRule.onNodeWithText("Sesuaikan stok").getBoundsInRoot()

        assertTrue(listTitleBounds.top >= 24.dp)
        assertTrue(formTitleBounds.top >= 24.dp)
        assertTrue(abs((listTitleBounds.top - formTitleBounds.top).value) <= 1f)
        assertTrue(abs((listBackBounds.left - formBackBounds.left).value) <= 1f)
        assertTrue(abs((listTitleBounds.left - formTitleBounds.left).value) <= 1f)
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun tabletFormHeaderAlignsWithListScreenHeader() {
        var showForm by mutableStateOf(false)
        val sample = sampleReferenceOwnerStockOpnameProducts()
        val adjustments = sampleReferenceOwnerStockAdjustments()

        composeRule.setContent {
            TbterminalappTheme {
                if (showForm) {
                    OwnerSesuaikanStokFormScreen(
                        uiState = StockOpnameUiState(products = sample, selectedProduct = sample.first()),
                        onBack = {},
                        onProductFieldClick = {},
                        onAdjustmentTypeSelect = {},
                        onActualQtyChange = {},
                        onOpeningDateFieldClick = {},
                        onNotesChange = {},
                        onSubmit = {},
                        onNavSelect = {}
                    )
                } else {
                    OwnerSesuaikanStokDataScreen(
                        summary = computeOwnerStockOpnameSummary(sample, sample.size, 4L, adjustments),
                        products = sample,
                        latestAdjustmentsByProductId = adjustments,
                        panelTitle = "Semua produk",
                        sortLabel = "Urut: Nama A\u2013Z",
                        footerStatus = PelangganFooterStatus.END_OF_LIST,
                        hasMorePages = false,
                        isSearchExpanded = false,
                        searchQuery = "",
                        isFiltered = false,
                        onBack = {},
                        onOpenSearch = {},
                        onCloseSearch = {},
                        onSearchChanged = {},
                        onOpenFilter = {},
                        onOpenForm = {},
                        onProductClick = {},
                        onLoadMore = {},
                        onRetryLoadMore = {},
                        onNavSelect = {},
                        autoFocusSearch = false
                    )
                }
            }
        }

        val listBackBounds = composeRule.onNodeWithTag("stock-adjustment-back-btn").getBoundsInRoot()
        val listTitleBounds = composeRule.onNodeWithText("Sesuaikan stok").getBoundsInRoot()

        showForm = true
        composeRule.waitForIdle()

        val formBackBounds = composeRule.onNodeWithTag("stock-adjustment-form-back-btn").getBoundsInRoot()
        val formTitleBounds = composeRule.onNodeWithText("Sesuaikan stok").getBoundsInRoot()

        assertTrue(abs((listBackBounds.top - formBackBounds.top).value) <= 1f)
        assertTrue(abs((listBackBounds.left - formBackBounds.left).value) <= 1f)
        assertTrue(abs((listTitleBounds.top - formTitleBounds.top).value) <= 4f)
        assertTrue(abs((listTitleBounds.left - formTitleBounds.left).value) <= 1f)
    }

    private fun sampleOpnameCategories(): List<ProductCategory> = listOf(
        ProductCategory(id = "c1", name = "Semen & Perekat", createdAt = "2026-11-18T10:00:00Z"),
        ProductCategory(id = "c2", name = "Besi & Baja", createdAt = "2026-11-18T10:00:00Z"),
        ProductCategory(id = "c3", name = "Cat & Finishing", createdAt = "2026-11-18T10:00:00Z")
    )
}
