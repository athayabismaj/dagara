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
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import id.dagara.app.data.model.Product
import id.dagara.app.data.model.ProductCategory
import id.dagara.app.data.model.ProductPriceTier
import id.dagara.app.data.model.ProductStock
import id.dagara.app.domain.pricing.PricingSettings
import id.dagara.app.domain.pricing.TaxMode
import id.dagara.app.ui.pricemanagement.ALL_PRICE_CATEGORIES
import id.dagara.app.ui.pricemanagement.PriceManagementUiState
import id.dagara.app.ui.theme.DagaraTheme
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
class OwnerHargaProdukBehaviorTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun priceFilterAndSummaryHelpersComputeMarginsAndCounts() {
        val sample = sampleReferenceOwnerPriceProducts()
        val summary = computeOwnerPriceSummary(
            displayedProducts = sample,
            totalLoadedSourceCount = sample.size,
            totalProductsFromServer = 128L
        )
        assertEquals(128L, summary.totalProducts)
        assertEquals(5, summary.withHppCount)
        assertEquals(1, summary.withoutHppCount)
        assertEquals(15, summary.averageMarginPercent)

        val includeTax = PricingSettings(taxEnabled = true, taxRate = BigDecimal("11"), taxMode = TaxMode.INCLUDE)
        val withTax = computeOwnerPriceSummary(sample, sample.size, 128L, includeTax)
        assertTrue(withTax.averageMarginPercent!! < summary.averageMarginPercent!!)
        val byMargin = { order: PriceSortOrder ->
            filterAndSortOwnerPriceProducts(
                products = sample,
                searchQuery = "",
                category = ALL_PRICE_CATEGORIES,
                conditionFilter = PriceConditionFilter.ALL,
                promoFilter = PricePromoFilter.ALL,
                sortOrder = order,
            ).map { it.productId }
        }
        assertEquals("p5", byMargin(PriceSortOrder.MARGIN_ASC).last())
        assertEquals("p5", byMargin(PriceSortOrder.MARGIN_DESC).last())

        val noHppOnly = filterAndSortOwnerPriceProducts(
            products = sample,
            searchQuery = "",
            category = ALL_PRICE_CATEGORIES,
            conditionFilter = PriceConditionFilter.NO_HPP,
            promoFilter = PricePromoFilter.ALL,
            sortOrder = PriceSortOrder.NAME_ASC
        )
        assertEquals(listOf("p5"), noHppOnly.map { it.productId })

        val promoTiersOnly = filterAndSortOwnerPriceProducts(
            products = sample,
            searchQuery = "",
            category = ALL_PRICE_CATEGORIES,
            conditionFilter = PriceConditionFilter.ALL,
            promoFilter = PricePromoFilter.HAS_TIERS,
            sortOrder = PriceSortOrder.NAME_ASC
        )
        assertEquals(listOf("p1"), promoTiersOnly.map { it.productId })

        val sortedByRetailDesc = filterAndSortOwnerPriceProducts(
            products = sample,
            searchQuery = "",
            category = ALL_PRICE_CATEGORIES,
            conditionFilter = PriceConditionFilter.ALL,
            promoFilter = PricePromoFilter.ALL,
            sortOrder = PriceSortOrder.RETAIL_DESC
        )
        assertEquals("p3", sortedByRetailDesc.first().productId)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun routeDisplaysHeroStatsRowsAndSupportsSearchAndFilter() {
        val sample = sampleReferenceOwnerPriceProducts()
        var uiState by mutableStateOf(
            PriceManagementUiState(
                products = sample,
                categories = samplePriceCategories(),
                isLoading = false,
                currentPage = 1,
                totalPages = 1,
                totalProducts = 128L
            )
        )
        var isSearchExpanded by mutableStateOf(false)
        var showFilterPopup by mutableStateOf(false)
        var clickedProduct: ProductStock? = null

        composeRule.setContent {
            DagaraTheme {
                OwnerHargaProdukRoute(
                    uiState = uiState,
                    isSearchExpanded = isSearchExpanded,
                    showFilterPopup = showFilterPopup,
                    onOpenSearch = { isSearchExpanded = true },
                    onCloseSearch = {
                        isSearchExpanded = false
                        uiState = uiState.copy(searchQuery = "")
                    },
                    onSearchChanged = { q -> uiState = uiState.copy(searchQuery = q) },
                    onOpenFilter = { showFilterPopup = true },
                    onDismissFilter = { showFilterPopup = false },
                    onCategorySelected = { cat -> uiState = uiState.copy(selectedCategory = cat) },
                    onProductClick = { clickedProduct = it },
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

        composeRule.onNodeWithTag("price-total-count").assertTextEquals("128")
        composeRule.onNodeWithTag("price-sort-label").assertTextEquals("Urut: Nama A\u2013Z")
        composeRule.onNodeWithText("Daftar harga").assertIsDisplayed()
        composeRule.onNodeWithText("Besi Beton Ulir 10mm").assertIsDisplayed()
        composeRule.onNodeWithText("Rp 85.000").assertIsDisplayed()

        composeRule.onNodeWithTag("owner-price-lazy-list")
            .performScrollToNode(hasTestTag("price-product-card-p1"))
        composeRule.onNodeWithText("Semen Gresik 50kg").assertIsDisplayed()
        composeRule.onNodeWithText("Rp 63.000").assertIsDisplayed()
        composeRule.onNodeWithText("Rp 54.000").assertIsDisplayed()
        composeRule.onNodeWithText("Rp 60.000").assertIsDisplayed()
        composeRule.onNodeWithText("2 tingkat").assertIsDisplayed()

        // Tap item opens product edit callback
        composeRule.onNodeWithTag("price-product-card-p1").performClick()
        assertEquals("p1", clickedProduct?.productId)

        // Scroll back to header bar and open filter modal to select "Tanpa HPP"
        composeRule.onNodeWithTag("owner-price-lazy-list").performScrollToIndex(0)
        composeRule.onNodeWithTag("price-open-filters").performClick()
        composeRule.onNodeWithTag("price-filter-modal").assertIsDisplayed()
        composeRule.onNodeWithTag("price-filter-condition-no_hpp").performClick()
        composeRule.onNodeWithTag("price-filter-apply").performClick()

        composeRule.onNodeWithText("Keramik Lantai 40x40 Putih").assertIsDisplayed()
        composeRule.onNodeWithTag("price-product-card-p1").assertDoesNotExist()

        // Reset via filter modal and search
        composeRule.onNodeWithTag("price-open-filters").performClick()
        composeRule.onNodeWithTag("price-filter-reset").performClick()
        composeRule.onNodeWithTag("price-filter-apply").performClick()

        composeRule.onNodeWithTag("price-toggle-search").performClick()
        composeRule.onNodeWithTag("price-product-search").performTextInput("Dulux")
        composeRule.onNodeWithText("Cat Tembok Dulux 5kg").assertIsDisplayed()
        composeRule.onNodeWithTag("price-product-card-p1").assertDoesNotExist()

        composeRule.onNodeWithTag("price-search-clear").performClick()
        composeRule.onNodeWithTag("price-search-back").performClick()
        composeRule.onNodeWithText("Besi Beton Ulir 10mm").assertIsDisplayed()
        composeRule.onNodeWithTag("owner-price-lazy-list")
            .performScrollToNode(hasTestTag("price-product-card-p1"))
        composeRule.onNodeWithText("Semen Gresik 50kg").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun routeSupportsInfiniteScrollAndPaginationRetry() {
        val page1 = (1..20).map { i ->
            ProductStock(
                productId = "p$i",
                sku = "SKU-${i.toString().padStart(2, '0')}",
                productName = "Produk Harga $i",
                categoryName = "Semen & Perekat",
                unitName = "Sak",
                quantity = BigDecimal("10"),
                minStock = BigDecimal("2"),
                priceBuy = BigDecimal("40000"),
                priceRetail = BigDecimal("50000"),
                priceContractor = BigDecimal("47000"),
                discount = BigDecimal.ZERO,
                isActive = true
            )
        }
        val page2 = (21..25).map { i ->
            ProductStock(
                productId = "p$i",
                sku = "SKU-${i.toString().padStart(2, '0')}",
                productName = "Produk Harga $i",
                categoryName = "Besi & Baja",
                unitName = "Btg",
                quantity = BigDecimal("10"),
                minStock = BigDecimal("2"),
                priceBuy = BigDecimal("60000"),
                priceRetail = BigDecimal("72000"),
                priceContractor = BigDecimal("69000"),
                discount = BigDecimal.ZERO,
                isActive = true
            )
        }

        var uiState by mutableStateOf(
            PriceManagementUiState(
                products = page1,
                categories = samplePriceCategories(),
                isLoading = false,
                currentPage = 1,
                totalPages = 2,
                hasMorePages = true,
                totalProducts = 25L
            )
        )
        var loadNextCount = 0
        var retryPage = 0

        composeRule.setContent {
            DagaraTheme {
                OwnerHargaProdukRoute(
                    uiState = uiState,
                    isSearchExpanded = false,
                    showFilterPopup = false,
                    onOpenSearch = {},
                    onCloseSearch = {},
                    onSearchChanged = {},
                    onOpenFilter = {},
                    onDismissFilter = {},
                    onCategorySelected = {},
                    onProductClick = {},
                    onRefresh = {},
                    onLoadNextPage = {
                        loadNextCount++
                        uiState = uiState.copy(isLoading = true, currentPage = 2)
                    },
                    onRetryLoadMore = { p ->
                        retryPage = p
                        uiState = uiState.copy(isLoading = false, error = null, products = page2, currentPage = 2)
                    },
                    onBack = {},
                    onStockClick = {},
                    onDashboardClick = {},
                    onDismissMessage = {},
                    autoFocusSearch = false
                )
            }
        }

        composeRule.onNodeWithTag("owner-price-lazy-list").performScrollToIndex(19)
        composeRule.waitUntil(3_000) { loadNextCount > 0 }

        uiState = uiState.copy(isLoading = false, error = "Timeout", currentPage = 1, totalPages = 2)
        composeRule.onNodeWithTag("owner-price-lazy-list").performScrollToIndex(20)
        composeRule.onNodeWithTag("price-footer-retry").assertIsDisplayed().performClick()
        assertTrue(retryPage >= 2)
        composeRule.onNodeWithTag("owner-price-lazy-list").performScrollToIndex(25)
        composeRule.onNodeWithText("Semua harga produk sudah ditampilkan").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun ownerEditHargaScreenCalculatesLiveMarginsManagesTiersAndSubmits() {
        val stock = sampleReferenceOwnerPriceProducts().first()
        val detail = Product(
            id = stock.productId,
            categoryId = "k1",
            baseUnitId = "u1",
            sku = stock.sku,
            name = stock.productName,
            priceBuy = BigDecimal("50000"),
            priceRetail = BigDecimal("60000"),
            priceContractor = BigDecimal("57000"),
            discount = BigDecimal.ZERO,
            minStock = stock.minStock,
            isActive = true,
            priceTiers = emptyList()
        )
        var savedArgs: Triple<BigDecimal, BigDecimal, List<ProductPriceTier>>? = null
        var backCalls = 0

        composeRule.setContent {
            DagaraTheme {
                OwnerEditHargaRoute(
                    uiState = PriceManagementUiState(
                        products = listOf(stock),
                        isLoading = false,
                        selectedProductStock = stock,
                        selectedProductDetail = detail,
                        isDetailLoading = false
                    ),
                    onSave = { buy, retail, _, _, tiers ->
                        savedArgs = Triple(buy, retail, tiers)
                    },
                    onBack = { backCalls++ },
                    onStockClick = {},
                    onDashboardClick = {},
                    onClearError = {}
                )
            }
        }

        composeRule.onNodeWithTag("owner-edit-harga-screen").assertIsDisplayed()
        composeRule.onNodeWithText("Edit harga").assertIsDisplayed()
        composeRule.onNodeWithText("Margin +17%").assertIsDisplayed()

        composeRule.onNodeWithTag("price-edit-retail").performTextClearance()
        composeRule.onNodeWithTag("price-edit-retail").performTextInput("75000")
        composeRule.onNodeWithText("Margin +33%").assertIsDisplayed()

        // Back while dirty shows discard confirmation dialog
        composeRule.onNodeWithTag("price-edit-back-btn").performClick()
        composeRule.onNodeWithTag("discard-price-dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("discard-price-continue").performClick()
        composeRule.onNodeWithTag("discard-price-dialog").assertDoesNotExist()
        assertEquals(0, backCalls)

        // Add wholesale tier and trigger validation first
        composeRule.onNodeWithTag("price-edit-add-tier").performScrollTo().performClick()
        composeRule.onNodeWithTag("price-edit-save").assertIsNotEnabled()

        composeRule.onNodeWithTag("price-edit-tier-qty-0").performScrollTo().performTextInput("10")
        composeRule.onNodeWithTag("price-edit-tier-price-0").performScrollTo().performTextInput("70000")
        composeRule.onNodeWithTag("price-edit-save").assertIsEnabled().performClick()

        val saved = savedArgs
        assertTrue(saved != null)
        assertEquals(BigDecimal("50000"), saved!!.first)
        assertEquals(BigDecimal("75000"), saved.second)
        assertEquals(1, saved.third.size)
        assertEquals(BigDecimal("10"), saved.third.first().minQty)
        assertEquals(BigDecimal("70000"), saved.third.first().unitPrice)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun routeUpdatesListPricesImmediatelyAfterEdit() {
        val sample = sampleReferenceOwnerPriceProducts()
        var uiState by mutableStateOf(
            PriceManagementUiState(
                products = sample,
                categories = samplePriceCategories(),
                isLoading = false,
                currentPage = 1,
                totalPages = 1,
                totalProducts = sample.size.toLong()
            )
        )

        composeRule.setContent {
            DagaraTheme {
                OwnerHargaProdukRoute(
                    uiState = uiState,
                    isSearchExpanded = false,
                    showFilterPopup = false,
                    onOpenSearch = {},
                    onCloseSearch = {},
                    onSearchChanged = {},
                    onOpenFilter = {},
                    onDismissFilter = {},
                    onCategorySelected = {},
                    onProductClick = {},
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

        composeRule.onNodeWithTag("owner-price-lazy-list")
            .performScrollToNode(hasTestTag("price-product-card-p1"))
        composeRule.onNodeWithText("Rp 63.000").assertIsDisplayed()
        uiState = uiState.copy(
            lastUpdatedProduct = Product(
                id = "p1",
                categoryId = "k1",
                baseUnitId = "u1",
                sku = "SMN-50",
                name = "Semen Gresik 50kg",
                priceBuy = BigDecimal("54000"),
                priceRetail = BigDecimal("69000"),
                priceContractor = BigDecimal("65000"),
                discount = BigDecimal.ZERO,
                minStock = BigDecimal("10"),
                isActive = true,
                priceTiers = emptyList()
            )
        )
        composeRule.onNodeWithText("Rp 69.000").assertIsDisplayed()
        composeRule.onNodeWithText("Rp 65.000").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun buyContractorAndDiscountColumnsAlignEvenlyWithTitleColumn() {
        val sample = sampleReferenceOwnerPriceProducts()
        composeRule.setContent {
            DagaraTheme {
                OwnerHargaProdukDataScreen(
                    summary = computeOwnerPriceSummary(
                        displayedProducts = sample,
                        totalLoadedSourceCount = sample.size,
                        totalProductsFromServer = sample.size.toLong()
                    ),
                    products = sample,
                    panelTitle = "Daftar harga",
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
                    onProductClick = {},
                    onLoadMore = {},
                    onRetryLoadMore = {},
                    onNavSelect = {},
                    autoFocusSearch = false
                )
            }
        }

        val cardBounds = composeRule.onNodeWithTag("price-product-card-p2").getBoundsInRoot()
        val buyBounds = composeRule.onNodeWithTag("price-spec-buy-p2", useUnmergedTree = true).getBoundsInRoot()
        val contractorBounds = composeRule.onNodeWithTag("price-spec-contractor-p2", useUnmergedTree = true).getBoundsInRoot()
        val promoBounds = composeRule.onNodeWithTag("price-spec-promo-p2", useUnmergedTree = true).getBoundsInRoot()

        assertTrue(buyBounds.left >= cardBounds.left + 58.dp)
        assertTrue(contractorBounds.left > buyBounds.right)
        assertTrue(promoBounds.left > contractorBounds.right)
        assertTrue(promoBounds.right <= cardBounds.right - 26.dp)

        val buyWidth = buyBounds.right - buyBounds.left
        val contractorWidth = contractorBounds.right - contractorBounds.left
        val promoWidth = promoBounds.right - promoBounds.left
        assertTrue(kotlin.math.abs((buyWidth - contractorWidth).value) <= 2f)
        assertTrue(kotlin.math.abs((contractorWidth - promoWidth).value) <= 2f)
    }

    private fun samplePriceCategories(): List<ProductCategory> = listOf(
        ProductCategory("k1", "Semen & Perekat", "2026-11-18T10:00:00Z"),
        ProductCategory("k2", "Besi & Baja", "2026-11-18T10:00:00Z"),
        ProductCategory("k3", "Cat & Pelapis", "2026-11-18T10:00:00Z"),
        ProductCategory("k4", "Pipa & Sanitasi", "2026-11-18T10:00:00Z"),
        ProductCategory("k5", "Keramik & Granit", "2026-11-18T10:00:00Z")
    )
}
