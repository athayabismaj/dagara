package id.dagara.app.ui.dashboard.owner

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import id.dagara.app.data.model.ProductCategory
import id.dagara.app.data.model.ProductStock
import id.dagara.app.data.model.StockMovement
import id.dagara.app.ui.stockreport.StockMovementPeriod
import id.dagara.app.ui.stockreport.StockReportUiState
import id.dagara.app.ui.theme.DagaraTheme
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
class OwnerKartuStokBehaviorTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun movementLabelsAreIndonesianForEveryServerType() {
        val labels = listOf("PURCHASE_VOID", "REFUND", "OPNAME", "COST_ADJUSTMENT", "LEGACY_IMPORT").map(::stockMovementTypeLabel)
        assertEquals(
            listOf("Pembatalan pembelian", "Refund", "Opname", "Koreksi harga beli", "Impor data lama"),
            labels,
        )
        assertEquals("Pembatalan pembelian", stockMovementReferenceLabel("PURCHASE_VOID"))
        assertEquals("Penyesuaian stok", stockMovementReferenceLabel("STOCK_ADJUSTMENT"))
    }

    @Test
    fun stockCardFilterAndSummaryHelpersComputeAccurateStatsAndOrder() {
        val sample = sampleReferenceOwnerStockCardProducts()
        val summary = computeOwnerStockCardSummary(
            displayedStocks = sample,
            totalLoadedSourceCount = sample.size,
            totalProductsFromServer = 128L
        )
        assertEquals(128L, summary.totalProducts)
        assertEquals(2, summary.lowStockCount) // p2 (4 <= 15) and p4 (2 <= 12)
        assertEquals(1, summary.outOfStockCount) // p6 (0 <= 0)
        assertTrue(summary.totalStockValue > BigDecimal.ZERO)

        val lowOnly = filterAndSortOwnerStockCards(
            stocks = sample,
            searchQuery = "",
            category = ALL_STOCK_CARD_CATEGORIES,
            conditionFilter = StockCardConditionFilter.LOW_STOCK,
            sortOrder = StockCardSortOrder.STOCK_ASC
        )
        assertEquals(listOf("p4", "p2"), lowOnly.map { it.productId })

        val outOnly = filterAndSortOwnerStockCards(
            stocks = sample,
            searchQuery = "",
            category = ALL_STOCK_CARD_CATEGORIES,
            conditionFilter = StockCardConditionFilter.OUT_OF_STOCK,
            sortOrder = StockCardSortOrder.NAME_ASC
        )
        assertEquals(listOf("p6"), outOnly.map { it.productId })

        val valueDesc = filterAndSortOwnerStockCards(
            stocks = sample,
            searchQuery = "",
            category = ALL_STOCK_CARD_CATEGORIES,
            conditionFilter = StockCardConditionFilter.ALL,
            sortOrder = StockCardSortOrder.VALUE_DESC
        )
        assertEquals("p1", valueDesc.first().productId)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun phoneDataScreenMatchesOwnerLayoutAndAlignsSpecColumns() {
        val sample = sampleReferenceOwnerStockCardProducts()
        var backClicks = 0
        var searchClicks = 0
        var filterClicks = 0
        val selectedProductIds = mutableListOf<String>()

        composeRule.setContent {
            DagaraTheme {
                OwnerKartuStokRoute(
                    uiState = StockReportUiState(
                        stocks = sample,
                        categories = sampleCategories(),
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
                    onCategoryChanged = {},
                    onProductSelected = { selectedProductIds.add(it) },
                    onClearSelectedProduct = {},
                    onMovementPeriodSelected = {},
                    onMovementDateSelected = {},
                    onRefresh = {},
                    onLoadNextPage = {},
                    onRetryLoadMore = {},
                    onBack = { backClicks++ },
                    onStockClick = {},
                    onDashboardClick = {},
                    onDismissError = {},
                    autoFocusSearch = false
                )
            }
        }

        // Secondary page hides bottom nav on phone
        composeRule.onNodeWithTag("nav-HOME").assertDoesNotExist()
        composeRule.onNodeWithTag("nav-STOCK").assertDoesNotExist()

        composeRule.onNodeWithText("Kartu stok").assertIsDisplayed()
        composeRule.onNodeWithText("Total produk").assertIsDisplayed()
        composeRule.onNodeWithTag("stock-card-total-count").assertTextEquals("128")
        composeRule.onNodeWithText("Semua stok").assertIsDisplayed()
        composeRule.onNodeWithTag("stock-card-sort-label").assertTextEquals("Urut: Nama A\u2013Z")

        composeRule.onNodeWithTag("owner-stock-card-lazy-list").assertIsDisplayed()
        composeRule.onNodeWithText("Besi Beton Ulir 10mm").assertIsDisplayed()
        composeRule.onNodeWithText("4 Btg").assertIsDisplayed()
        composeRule.onNodeWithTag("stock-card-status-p2", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("Menipis")

        // Verify 3 spec columns align evenly with the title column and before chevron
        val rowBounds = composeRule.onNodeWithTag("stock-card-row-p2").getBoundsInRoot()
        val minBounds = composeRule.onNodeWithTag("stock-card-min-p2", useUnmergedTree = true).getBoundsInRoot()
        val hppBounds = composeRule.onNodeWithTag("stock-card-hpp-p2", useUnmergedTree = true).getBoundsInRoot()
        val valBounds = composeRule.onNodeWithTag("stock-card-value-p2", useUnmergedTree = true).getBoundsInRoot()

        assertTrue(minBounds.left >= rowBounds.left + 58.dp)
        assertTrue(hppBounds.left > minBounds.right)
        assertTrue(valBounds.left > hppBounds.right)
        assertTrue(valBounds.right <= rowBounds.right - 26.dp)
        assertTrue(abs(((minBounds.right - minBounds.left) - (hppBounds.right - hppBounds.left)).value) <= 2f)
        assertTrue(abs(((hppBounds.right - hppBounds.left) - (valBounds.right - valBounds.left)).value) <= 2f)

        composeRule.onNodeWithTag("stock-card-back-btn").performClick()
        composeRule.onNodeWithTag("stock-card-toggle-search").performClick()
        composeRule.onNodeWithTag("stock-card-open-filters").performClick()
        composeRule.onNodeWithTag("stock-card-row-p2").performClick()

        assertEquals(1, backClicks)
        assertEquals(1, searchClicks)
        assertEquals(1, filterClicks)
        assertEquals(listOf("p2"), selectedProductIds)
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun tabletDataScreenShowsNavRailWithStockActiveAndInfiniteList() {
        val sample = sampleReferenceOwnerStockCardProducts()
        composeRule.setContent {
            DagaraTheme {
                OwnerKartuStokRoute(
                    uiState = StockReportUiState(
                        stocks = sample,
                        categories = sampleCategories(),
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
                    onCategoryChanged = {},
                    onProductSelected = {},
                    onClearSelectedProduct = {},
                    onMovementPeriodSelected = {},
                    onMovementDateSelected = {},
                    onRefresh = {},
                    onLoadNextPage = {},
                    onRetryLoadMore = {},
                    onBack = {},
                    onStockClick = {},
                    onDashboardClick = {},
                    onDismissError = {},
                    autoFocusSearch = false
                )
            }
        }

        composeRule.onNodeWithTag("nav-HOME").assertIsDisplayed()
        composeRule.onNodeWithTag("nav-STOCK").assertIsDisplayed()
        composeRule.onNodeWithTag("nav-MENU").assertDoesNotExist()
        composeRule.onNodeWithTag("owner-stock-card-lazy-list").assertIsDisplayed()
        composeRule.onNodeWithTag("stock-card-row-p1").assertIsDisplayed()
        composeRule.onNodeWithTag("owner-stock-card-lazy-list").performScrollToIndex(sample.size + 1)
        composeRule.onNodeWithText("Semua produk sudah ditampilkan").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun filterModalAppliesConditionPeriodCategoryAndSortThenUpdatesList() {
        val sample = sampleReferenceOwnerStockCardProducts()
        var state by mutableStateOf(
            StockReportUiState(
                stocks = sample,
                categories = sampleCategories(),
                totalProducts = sample.size.toLong(),
                page = 1,
                totalPages = 1,
                isLoading = false
            )
        )
        var showFilter by mutableStateOf(true)

        composeRule.setContent {
            DagaraTheme {
                OwnerKartuStokRoute(
                    uiState = state,
                    isSearchExpanded = false,
                    showFilterPopup = showFilter,
                    onOpenSearch = {},
                    onCloseSearch = {},
                    onSearchChanged = {},
                    onOpenFilter = { showFilter = true },
                    onDismissFilter = { showFilter = false },
                    onCategoryChanged = { cat -> state = state.copy(categoryFilter = cat) },
                    onProductSelected = {},
                    onClearSelectedProduct = {},
                    onMovementPeriodSelected = { p -> state = state.copy(movementPeriod = p, customMovementDate = null) },
                    onMovementDateSelected = { d -> state = state.copy(movementPeriod = StockMovementPeriod.DATE, customMovementDate = d) },
                    onRefresh = {},
                    onLoadNextPage = {},
                    onRetryLoadMore = {},
                    onBack = {},
                    onStockClick = {},
                    onDashboardClick = {},
                    onDismissError = {},
                    autoFocusSearch = false
                )
            }
        }

        composeRule.onNodeWithTag("stock-card-filter-modal").assertIsDisplayed()
        composeRule.onNodeWithTag("stock-card-filter-condition-low_stock").performClick()
        composeRule.onNodeWithTag("stock-card-filter-period-week").performClick()
        composeRule.onNodeWithTag("filter-sheet-scroll").performTouchInput { swipeUp() }
        composeRule.onNodeWithTag("stock-card-filter-sort-stock_asc").performClick()
        composeRule.onNodeWithTag("stock-card-filter-apply").performClick()

        composeRule.onNodeWithTag("stock-card-filter-modal").assertDoesNotExist()
        composeRule.onNodeWithText("Stok menipis").assertIsDisplayed()
        composeRule.onNodeWithTag("stock-card-sort-label").assertTextEquals("Urut: Stok terendah")
        composeRule.onNodeWithTag("stock-card-row-p4").assertIsDisplayed()
        composeRule.onNodeWithTag("stock-card-row-p2").assertIsDisplayed()
        composeRule.onNodeWithTag("stock-card-row-p1").assertDoesNotExist()
        assertEquals(StockMovementPeriod.WEEK, state.movementPeriod)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun tappingProductOpensMovementDetailScreenAndSupportsPeriodSwitchAndBack() {
        val sample = sampleReferenceOwnerStockCardProducts()
        val movements = listOf(
            StockMovement(
                id = "m1",
                productId = "p2",
                sku = "BSI-10",
                productName = "Besi Beton Ulir 10mm",
                unitName = "Btg",
                type = "SALE",
                balanceBefore = BigDecimal("10"),
                qtyIn = BigDecimal.ZERO,
                qtyOut = BigDecimal("6"),
                balanceAfter = BigDecimal("4"),
                referenceType = "SALE",
                referenceNumber = "TRX-20261202-001",
                occurredAt = "2026-12-02T09:30:00Z"
            ),
            StockMovement(
                id = "m2",
                productId = "p2",
                sku = "BSI-10",
                productName = "Besi Beton Ulir 10mm",
                unitName = "Btg",
                type = "PURCHASE",
                balanceBefore = BigDecimal("0"),
                qtyIn = BigDecimal("10"),
                qtyOut = BigDecimal.ZERO,
                balanceAfter = BigDecimal("10"),
                referenceType = "INCOMING_GOODS",
                referenceNumber = "BM-20261201-004",
                occurredAt = "2026-12-01T14:15:00Z"
            )
        )
        var state by mutableStateOf(
            StockReportUiState(
                stocks = sample,
                categories = sampleCategories(),
                totalProducts = sample.size.toLong(),
                page = 1,
                totalPages = 1,
                isLoading = false
            )
        )

        composeRule.setContent {
            DagaraTheme {
                OwnerKartuStokRoute(
                    uiState = state,
                    isSearchExpanded = false,
                    showFilterPopup = false,
                    onOpenSearch = {},
                    onCloseSearch = {},
                    onSearchChanged = {},
                    onOpenFilter = {},
                    onDismissFilter = {},
                    onCategoryChanged = {},
                    onProductSelected = { id ->
                        state = state.copy(
                            selectedProductId = id,
                            stockMovements = movements,
                            isCardLoading = false,
                            cardReconciled = true
                        )
                    },
                    onClearSelectedProduct = {
                        state = state.copy(selectedProductId = null, stockMovements = emptyList())
                    },
                    onMovementPeriodSelected = { p -> state = state.copy(movementPeriod = p) },
                    onMovementDateSelected = {},
                    onRefresh = {},
                    onLoadNextPage = {},
                    onRetryLoadMore = {},
                    onBack = {},
                    onStockClick = {},
                    onDashboardClick = {},
                    onDismissError = {},
                    autoFocusSearch = false
                )
            }
        }

        composeRule.onNodeWithTag("stock-card-row-p2").performClick()

        composeRule.onNodeWithTag("owner-stock-card-detail-screen").assertIsDisplayed()
        composeRule.onNodeWithTag("stock-card-detail-name").assertTextEquals("Besi Beton Ulir 10mm")
        composeRule.onNodeWithTag("stock-card-detail-reconciled-pill").assertTextEquals("Rekonsiliasi sesuai")
        composeRule.onNodeWithTag("stock-card-movement-row-m1").assertIsDisplayed()
        composeRule.onNodeWithText("Penjualan").assertIsDisplayed()
        composeRule.onNodeWithText("-6 Btg").assertIsDisplayed()
        composeRule.onNodeWithText("10 \u2192 4 Btg").assertIsDisplayed()

        composeRule.onNodeWithTag("stock-card-detail-period-month").performClick()
        assertEquals(StockMovementPeriod.MONTH, state.movementPeriod)

        composeRule.onNodeWithTag("stock-card-detail-back-btn").performClick()
        composeRule.onNodeWithTag("owner-stock-card-lazy-list").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun lazyLoadingAccumulatesPagesOnScrollAndSupportsRetryOnLoadMoreError() {
        val page1 = (1..10).map { i ->
            ProductStock(
                productId = "p$i",
                sku = "SKU-%03d".format(i),
                productName = "Barang %03d".format(i),
                categoryName = "Semen & Perekat",
                unitName = "Sak",
                quantity = BigDecimal("20"),
                minStock = BigDecimal("5"),
                priceBuy = BigDecimal("50000"),
                priceRetail = BigDecimal("60000"),
                priceContractor = BigDecimal("58000"),
                discount = BigDecimal.ZERO,
                isActive = true
            )
        }
        val page2 = listOf(
            ProductStock(
                productId = "p11",
                sku = "SKU-011",
                productName = "Barang 011",
                categoryName = "Besi & Baja",
                unitName = "Btg",
                quantity = BigDecimal("3"),
                minStock = BigDecimal("10"),
                priceBuy = BigDecimal("70000"),
                priceRetail = BigDecimal("85000"),
                priceContractor = BigDecimal("82000"),
                discount = BigDecimal.ZERO,
                isActive = true
            )
        )

        var state by mutableStateOf(
            StockReportUiState(
                stocks = page1,
                categories = sampleCategories(),
                page = 1,
                totalPages = 2,
                totalProducts = 11L,
                isLoading = false
            )
        )
        var loadNextCount = 0
        val retryPages = mutableListOf<Int>()

        composeRule.setContent {
            DagaraTheme {
                OwnerKartuStokRoute(
                    uiState = state,
                    isSearchExpanded = false,
                    showFilterPopup = false,
                    onOpenSearch = {},
                    onCloseSearch = {},
                    onSearchChanged = {},
                    onOpenFilter = {},
                    onDismissFilter = {},
                    onCategoryChanged = {},
                    onProductSelected = {},
                    onClearSelectedProduct = {},
                    onMovementPeriodSelected = {},
                    onMovementDateSelected = {},
                    onRefresh = {},
                    onLoadNextPage = { loadNextCount++ },
                    onRetryLoadMore = { retryPages.add(it) },
                    onBack = {},
                    onStockClick = {},
                    onDashboardClick = {},
                    onDismissError = {},
                    autoFocusSearch = false
                )
            }
        }

        composeRule.onNodeWithTag("owner-stock-card-lazy-list").performScrollToIndex(9)
        composeRule.waitForIdle()
        assertEquals(1, loadNextCount)

        state = state.copy(isLoading = false, errorMessage = "Koneksi terputus")
        composeRule.onNodeWithTag("owner-stock-card-lazy-list").performScrollToIndex(10)
        composeRule.onNodeWithTag("stock-card-footer-retry").assertIsDisplayed().performClick()
        assertEquals(listOf(2), retryPages)

        state = state.copy(isLoading = true, errorMessage = null)
        composeRule.onNodeWithTag("owner-stock-card-lazy-list").performScrollToIndex(10)
        composeRule.onNodeWithText("Memuat data stok lainnya\u2026").assertIsDisplayed()

        state = state.copy(stocks = page2, page = 2, isLoading = false, errorMessage = null)
        composeRule.onNodeWithTag("owner-stock-card-lazy-list").performScrollToIndex(11)
        composeRule.onNodeWithTag("stock-card-row-p11").assertIsDisplayed()
        composeRule.onNodeWithText("Semua produk sudah ditampilkan").assertIsDisplayed()
        composeRule.onNodeWithTag("owner-stock-card-lazy-list").performScrollToIndex(0)
        composeRule.onNode(hasTestTag("stock-card-row-p1")).assertIsDisplayed()
    }

    private fun sampleCategories(): List<ProductCategory> = listOf(
        ProductCategory("k1", "Semen & Perekat", "2026-11-18T10:00:00Z"),
        ProductCategory("k2", "Besi & Baja", "2026-11-18T10:00:00Z"),
        ProductCategory("k3", "Cat & Pelapis", "2026-11-18T10:00:00Z"),
        ProductCategory("k4", "Pipa & Sanitasi", "2026-11-18T10:00:00Z"),
        ProductCategory("k5", "Keramik & Granit", "2026-11-18T10:00:00Z"),
        ProductCategory("k6", "Kayu & Triplex", "2026-11-18T10:00:00Z")
    )
}
