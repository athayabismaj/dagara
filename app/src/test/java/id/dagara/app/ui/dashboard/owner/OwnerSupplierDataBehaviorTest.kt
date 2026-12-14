package id.dagara.app.ui.dashboard.owner

import android.app.Application
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasParent
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import id.dagara.app.data.model.Supplier
import id.dagara.app.ui.suppliers.SupplierFilterSheet
import id.dagara.app.ui.suppliers.SupplierSortOrder
import id.dagara.app.ui.suppliers.SupplierStatusFilter
import id.dagara.app.ui.suppliers.SupplierUiState
import id.dagara.app.ui.theme.TbterminalappTheme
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
class OwnerSupplierDataBehaviorTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w390dp-h1064dp-mdpi")
    fun dataListRendersRowsTermsStatusesAndClickingRowNavigatesToDetail() {
        var detailSupplierId: String? = null
        val sample = sampleReferenceSuppliers()

        composeRule.setContent {
            TbterminalappTheme {
                OwnerSupplierRoute(
                    uiState = SupplierUiState(
                        suppliers = sample,
                        totalSuppliers = 3L,
                        isLoading = false
                    ),
                    canManage = true,
                    isSearchExpanded = false,
                    sortOrder = SupplierSortOrder.NAME_ASC,
                    onOpenSearch = {},
                    onCloseSearch = {},
                    onSearchChanged = {},
                    onOpenFilter = {},
                    onAddSupplierClick = {},
                    onSupplierDetailClick = { detailSupplierId = it },
                    onRefresh = {},
                    onLoadNextPage = {},
                    onRetryLoadMore = {},
                    onBack = {},
                    onDashboardClick = {},
                    onDismissMessage = {},
                    loadingContent = {}
                )
            }
        }

        // Hero & 2-column stats + section header & CTA
        composeRule.onNodeWithText("Total supplier").assertIsDisplayed()
        composeRule.onNodeWithTag("supplier-total-count").assertTextEquals("3")
        composeRule.onNodeWithText("2 aktif").assertIsDisplayed()
        composeRule.onNodeWithText("Aktif").assertIsDisplayed()
        composeRule.onNodeWithTag("supplier-stat-active").assertIsDisplayed()
        composeRule.onNode(hasText("2") and hasParent(hasTestTag("supplier-stat-active"))).assertIsDisplayed()
        composeRule.onNodeWithTag("supplier-stat-inactive").assertIsDisplayed()
        composeRule.onNode(hasText("Nonaktif") and hasParent(hasTestTag("supplier-stat-inactive"))).assertIsDisplayed()
        composeRule.onNode(hasText("1") and hasParent(hasTestTag("supplier-stat-inactive"))).assertIsDisplayed()
        composeRule.onNodeWithTag("supplier-add").assertDoesNotExist()
        composeRule.onNodeWithTag("supplier-floating-cta").assertIsDisplayed()
        composeRule.onNodeWithText("Semua supplier").assertIsDisplayed()
        composeRule.onNodeWithText("Urut: Nama A\u2013Z").assertIsDisplayed()

        // Row formatting matching Pelanggan list rows
        composeRule.onNodeWithText("PT Semen Nusantara Tbk").assertIsDisplayed()
        composeRule.onNodeWithText("0812-3456-7890 \u00B7 Jl. Industri Raya No. 12").assertIsDisplayed()
        composeRule.onNodeWithText("30 hari").assertIsDisplayed()
        composeRule.onNodeWithText("Tanpa nomor HP").assertIsDisplayed()
        composeRule.onNodeWithText("Tunai").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("PT Semen Nusantara Tbk, aktif").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("UD Sumber Keramik, nonaktif").assertIsDisplayed()
        composeRule.onNodeWithText("Semua supplier sudah ditampilkan").assertIsDisplayed()

        // Touch target >= 72dp and click routes to supplier detail
        val rowBounds = composeRule.onNodeWithTag("supplier-row-s1").getBoundsInRoot()
        assertTrue((rowBounds.bottom - rowBounds.top) >= 72.dp)

        composeRule.onNodeWithTag("supplier-row-s1").performClick()
        assertEquals("s1", detailSupplierId)

        composeRule.onNodeWithTag("supplier-row-s3").performClick()
        assertEquals("s3", detailSupplierId)

        // Filter & sort helper
        val sortedByTerm = filterAndSortOwnerSuppliers(
            suppliers = sample,
            searchQuery = "",
            statusFilter = SupplierStatusFilter.ACTIVE,
            sortOrder = SupplierSortOrder.TERM_DESC
        )
        assertEquals(listOf("PT Semen Nusantara Tbk", "CV Besi Jaya"), sortedByTerm.map { it.name })
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun tabletDataLayoutKeepsNavRailAndLazyList() {
        composeRule.setContent {
            TbterminalappTheme {
                OwnerSupplierDataScreen(
                    summary = SupplierEmptySummaryUiState(totalSuppliers = 3L, activeCount = 2, inactiveCount = 1),
                    suppliers = sampleReferenceSuppliers(),
                    sortLabel = SupplierSortOrder.NAME_ASC.label,
                    footerStatus = PelangganFooterStatus.END_OF_LIST,
                    hasMorePages = false,
                    canManage = true,
                    isSearchExpanded = false,
                    searchQuery = "",
                    isFiltered = false,
                    onBack = {},
                    onOpenSearch = {},
                    onCloseSearch = {},
                    onSearchChanged = {},
                    onOpenFilter = {},
                    onAddSupplierClick = {},
                    onSupplierClick = {},
                    onLoadMore = {},
                    onRetryLoadMore = {},
                    onNavSelect = {}
                )
            }
        }

        composeRule.onNodeWithTag("nav-HOME").assertIsDisplayed()
        composeRule.onNodeWithTag("nav-MENU").assertIsDisplayed()
        composeRule.onNodeWithTag("owner-supplier-lazy-list").assertIsDisplayed()
        composeRule.onNodeWithText("PT Semen Nusantara Tbk").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w390dp-h880dp-mdpi")
    fun supplierFilterSheetMatchesPelangganLayoutAndActions() {
        var appliedStatus = SupplierStatusFilter.ALL
        var appliedSort = SupplierSortOrder.NAME_ASC
        var dismissCount = 0

        composeRule.setContent {
            TbterminalappTheme {
                SupplierFilterSheet(
                    statusFilter = appliedStatus,
                    onApplyFilter = { appliedStatus = it },
                    onDismiss = { dismissCount++ },
                    sortOrder = appliedSort,
                    onSortApply = { appliedSort = it }
                )
            }
        }

        composeRule.onNodeWithText("Filter supplier").assertIsDisplayed()
        composeRule.onNodeWithText("Atur status dan urutan supplier").assertDoesNotExist()
        composeRule.onNodeWithText("Status supplier").assertIsDisplayed()
        composeRule.onNodeWithText("Urutkan").assertIsDisplayed()

        val sheetBounds = composeRule.onNodeWithTag("supplier-filter-sheet").getBoundsInRoot()
        assertTrue((sheetBounds.bottom - sheetBounds.top) <= 588.dp)

        // Horizontal pill cards (matching unified filter modal style)
        composeRule.onNodeWithTag("supplier-status-option-ALL").assertIsDisplayed()
        composeRule.onNodeWithTag("supplier-status-option-ACTIVE").assertIsDisplayed()
        composeRule.onNodeWithTag("supplier-status-option-INACTIVE").assertIsDisplayed()
        composeRule.onNodeWithTag("supplier-sort-option-NAME_ASC").assertIsDisplayed()
        composeRule.onNodeWithTag("supplier-sort-option-NAME_DESC").assertIsDisplayed()
        composeRule.onNodeWithTag("supplier-sort-option-TERM_DESC").assertIsDisplayed()

        // Verify status pills sit on the same horizontal row
        val allBounds = composeRule.onNodeWithTag("supplier-status-option-ALL").getBoundsInRoot()
        val inactiveBounds = composeRule.onNodeWithTag("supplier-status-option-INACTIVE").getBoundsInRoot()
        assertEquals(allBounds.top.value, inactiveBounds.top.value, 2f)

        composeRule.onNodeWithTag("supplier-status-option-INACTIVE").performClick()
        composeRule.onNodeWithTag("supplier-sort-option-TERM_DESC").performClick()
        composeRule.onNodeWithTag("supplier-filter-done").performClick()

        assertEquals(SupplierStatusFilter.INACTIVE, appliedStatus)
        assertEquals(SupplierSortOrder.TERM_DESC, appliedSort)
        assertEquals(1, dismissCount)

        composeRule.onNodeWithTag("supplier-filter-reset").performClick()
        assertEquals(SupplierStatusFilter.ALL, appliedStatus)
        assertEquals(SupplierSortOrder.NAME_ASC, appliedSort)
        assertEquals(2, dismissCount)
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun phoneScrollCollapsesHeroAndMovesAddButtonIntoPinnedBar() {
        var addClicks = 0
        val base = sampleReferenceSuppliers()
        val suppliers = base + (4..9).map { idx ->
            base.first().copy(
                id = "s$idx",
                name = "Supplier Mitra $idx"
            )
        }

        composeRule.setContent {
            val listState = rememberLazyListState()
            TbterminalappTheme {
                OwnerSupplierDataScreen(
                    summary = SupplierEmptySummaryUiState(
                        totalSuppliers = suppliers.size.toLong(),
                        activeCount = 8,
                        inactiveCount = 1
                    ),
                    suppliers = suppliers,
                    sortLabel = SupplierSortOrder.NAME_ASC.label,
                    footerStatus = PelangganFooterStatus.END_OF_LIST,
                    hasMorePages = false,
                    canManage = true,
                    isSearchExpanded = false,
                    searchQuery = "",
                    isFiltered = false,
                    onBack = {},
                    onOpenSearch = {},
                    onCloseSearch = {},
                    onSearchChanged = {},
                    onOpenFilter = {},
                    onAddSupplierClick = { addClicks++ },
                    onSupplierClick = {},
                    onLoadMore = {},
                    onRetryLoadMore = {},
                    onNavSelect = {},
                    listState = listState
                )
            }
        }

        composeRule.onNodeWithText("Total supplier").assertIsDisplayed()
        composeRule.onNodeWithTag("supplier-stat-active").assertIsDisplayed()
        composeRule.onNodeWithTag("supplier-add").assertDoesNotExist()
        composeRule.onNodeWithTag("supplier-collapsed-cta").assertDoesNotExist()
        composeRule.onNodeWithTag("supplier-floating-cta").assertIsDisplayed()

        val rootBounds = composeRule.onRoot().getBoundsInRoot()
        val expandedSearchBounds = composeRule.onNodeWithTag("supplier-toggle-search").getBoundsInRoot()
        val expandedFilterBounds = composeRule.onNodeWithTag("supplier-open-filter").getBoundsInRoot()

        composeRule.onRoot().performTouchInput {
            swipeUp(startY = 640f, endY = 360f, durationMillis = 120)
        }
        composeRule.mainClock.advanceTimeBy(600)
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Total supplier").assertDoesNotExist()
        composeRule.onNodeWithTag("supplier-stat-active").assertDoesNotExist()
        composeRule.onNodeWithTag("supplier-add").assertDoesNotExist()
        composeRule.onNodeWithTag("supplier-collapsed-cta").assertDoesNotExist()
        composeRule.onNodeWithTag("supplier-floating-cta").assertIsDisplayed()
        composeRule.onNodeWithTag("supplier-toggle-search").assertIsDisplayed()
        composeRule.onNodeWithTag("supplier-open-filter").assertIsDisplayed()

        val ctaBounds = composeRule.onNodeWithTag("supplier-floating-cta").getBoundsInRoot()
        val collapsedSearchBounds = composeRule.onNodeWithTag("supplier-toggle-search").getBoundsInRoot()
        val collapsedFilterBounds = composeRule.onNodeWithTag("supplier-open-filter").getBoundsInRoot()
        assertEquals(expandedSearchBounds.left.value, collapsedSearchBounds.left.value, 0.5f)
        assertEquals(expandedFilterBounds.left.value, collapsedFilterBounds.left.value, 0.5f)
        assertTrue(ctaBounds.left >= (rootBounds.right - rootBounds.left) / 2f)
        assertTrue(ctaBounds.top >= (rootBounds.bottom - rootBounds.top) / 2f)
        assertTrue((ctaBounds.bottom - ctaBounds.top) >= 48.dp)

        composeRule.onNodeWithTag("supplier-floating-cta").performClick()
        assertEquals(1, addClicks)

        composeRule.onRoot().performTouchInput {
            swipeDown(startY = 420f, endY = 720f, durationMillis = 150)
        }
        composeRule.mainClock.advanceTimeBy(600)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Total supplier").assertIsDisplayed()
        composeRule.onNodeWithTag("supplier-add").assertDoesNotExist()
        composeRule.onNodeWithTag("supplier-floating-cta").assertIsDisplayed()
    }
}
