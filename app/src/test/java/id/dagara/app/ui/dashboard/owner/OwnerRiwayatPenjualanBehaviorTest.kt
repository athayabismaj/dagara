package id.dagara.app.ui.dashboard.owner

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import id.dagara.app.data.model.CashTransaction
import id.dagara.app.ui.salestransactions.AdminTransactionHistoryUiState
import id.dagara.app.ui.salestransactions.SalesSortOrder
import id.dagara.app.ui.theme.TbterminalappTheme
import java.math.BigDecimal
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
class OwnerRiwayatPenjualanBehaviorTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun compactAndHeroFormattersMatchDesignSpec() {
        assertEquals("0", formatSalesHeroAmount(BigDecimal.ZERO))
        assertEquals("12.500.000", formatSalesHeroAmount(BigDecimal("12500000")))
        assertEquals("Rp 0", formatSalesColumnCompactRupiah(BigDecimal.ZERO))
        assertEquals("Rp 850 rb", formatSalesColumnCompactRupiah(BigDecimal("850000")))
        assertEquals("Rp 12,5 jt", formatSalesColumnCompactRupiah(BigDecimal("12500000")))
        assertEquals("Rp 1,2 M", formatSalesColumnCompactRupiah(BigDecimal("1200000000")))
        assertEquals("0 transaksi", formatSalesCountLabel(0L))
        assertEquals("23 Nov, 18:32", formatSalesShortDateTime("2026-11-23T11:32:00Z", currentYear = 2026))
        assertEquals("23 Nov 2025, 18:32", formatSalesShortDateTime("2025-11-23T11:32:00Z", currentYear = 2026))
    }

    @Test
    fun salesSummaryMaintainsTotalEqualsPaidPlusDebtDo() {
        val state = AdminTransactionHistoryUiState(
            transactions = listOf(
                CashTransaction(
                    id = "1",
                    receiptId = "TRX-001",
                    sessionId = "s1",
                    customerId = null,
                    customerName = null,
                    type = "SALE",
                    status = "Lunas",
                    total = BigDecimal("850000"),
                    paidAmount = BigDecimal("850000"),
                    remainingAmount = BigDecimal.ZERO,
                    createdAt = "2026-11-23T08:00:00Z"
                ),
                CashTransaction(
                    id = "2",
                    receiptId = "TRX-002",
                    sessionId = "s1",
                    customerId = "c1",
                    customerName = "Pak Budi",
                    type = "SALE",
                    status = "DP",
                    total = BigDecimal("1000000"),
                    paidAmount = BigDecimal("400000"),
                    remainingAmount = BigDecimal("600000"),
                    createdAt = "2026-11-23T09:00:00Z"
                ),
                CashTransaction(
                    id = "3",
                    receiptId = "TRX-003",
                    sessionId = "s1",
                    customerId = "c2",
                    customerName = "CV Maju",
                    type = "SALE",
                    status = "Voided",
                    total = BigDecimal("500000"),
                    paidAmount = BigDecimal.ZERO,
                    remainingAmount = BigDecimal.ZERO,
                    createdAt = "2026-11-23T09:30:00Z"
                )
            ),
            total = 2L
        )

        val summary = state.toOwnerSalesSummary()
        assertEquals(BigDecimal("1850000"), summary.totalSales)
        assertEquals(BigDecimal("1250000"), summary.paidTotal)
        assertEquals(BigDecimal("600000"), summary.debtDoTotal)
        assertEquals(summary.totalSales, summary.paidTotal.add(summary.debtDoTotal))
        assertEquals(2L, summary.totalTransactions)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun phoneFilteredEmptyStateMatchesSpecAndHasNoBottomNavSummaryOrResetButton() {
        var backClicks = 0
        var searchClicks = 0
        var filterClicks = 0

        composeRule.setContent {
            TbterminalappTheme {
                OwnerRiwayatPenjualanRoute(
                    uiState = AdminTransactionHistoryUiState(
                        transactions = emptyList(),
                        isLoading = false,
                        statusFilter = "Hutang",
                        total = 0L
                    ),
                    isSearchExpanded = false,
                    showFilterPopup = false,
                    onOpenSearch = { searchClicks++ },
                    onCloseSearch = {},
                    onSearchChanged = {},
                    onOpenFilter = { filterClicks++ },
                    onDismissFilter = {},
                    onApplyFilter = { _, _, _, _, _, _ -> },
                    onResetAllFilters = {},
                    onSyncClick = {},
                    onSyncAllClick = {},
                    onRefresh = {},
                    onLoadNextPage = {},
                    onRetryLoadMore = {},
                    onReceiptClick = {},
                    onBack = { backClicks++ },
                    onDashboardClick = {},
                    onProductsClick = {},
                    onReceivablesClick = {},
                    onSettingsClick = {},
                    onDismissError = {}
                )
            }
        }

        // Secondary page hides bottom nav
        composeRule.onNodeWithTag("nav-HOME").assertDoesNotExist()
        composeRule.onNodeWithTag("nav-TRANSACTIONS").assertDoesNotExist()

        // Exact header, summary, and empty result copy
        composeRule.onNodeWithText("Riwayat Penjualan").assertIsDisplayed()
        composeRule.onNodeWithText("Total penjualan").assertIsDisplayed()
        composeRule.onNodeWithTag("sales-summary-total-amount").assertTextEquals("0")
        composeRule.onNodeWithTag("sales-summary-count").assertTextEquals("0 transaksi")
        composeRule.onNodeWithTag("sales-summary-paid").assertTextEquals("Rp 0")
        composeRule.onNodeWithTag("sales-summary-debt").assertTextEquals("Rp 0")
        composeRule.onNodeWithText("Daftar transaksi").assertIsDisplayed()
        composeRule.onNodeWithTag("sales-history-sort-label").assertTextEquals("Urut: Terbaru")
        composeRule.onNodeWithText("Transaksi tidak ditemukan").assertIsDisplayed()
        composeRule.onNodeWithText("Tidak ada transaksi yang cocok dengan filter atau kata kunci saat ini.").assertIsDisplayed()
        composeRule.onNodeWithText("Reset filter").assertDoesNotExist()
        composeRule.onNodeWithText("Reset Filter").assertDoesNotExist()
        composeRule.onNodeWithTag("sales-history-report-btn").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Laporan penjualan").assertDoesNotExist()

        // Verify touch target dimensions (48x48 back & action buttons)
        val backBounds = composeRule.onNodeWithTag("sales-history-back-btn").getBoundsInRoot()
        assertEquals(48.dp, backBounds.right - backBounds.left)
        assertEquals(48.dp, backBounds.bottom - backBounds.top)

        listOf(
            "sales-history-toggle-search",
            "sales-history-open-filters"
        ).forEach { tag ->
            val bounds = composeRule.onNodeWithTag(tag).getBoundsInRoot()
            assertEquals(48.dp, bounds.right - bounds.left)
            assertEquals(48.dp, bounds.bottom - bounds.top)
        }

        composeRule.onNodeWithTag("sales-history-back-btn").performClick()
        composeRule.onNodeWithTag("sales-history-toggle-search").performClick()
        composeRule.onNodeWithTag("sales-history-open-filters").performClick()

        assertEquals(1, backClicks)
        assertEquals(1, searchClicks)
        assertEquals(1, filterClicks)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun unfilteredEmptyStateShowsPlaceholderEmptyTextWithoutButtons() {
        composeRule.setContent {
            TbterminalappTheme {
                OwnerRiwayatPenjualanRoute(
                    uiState = AdminTransactionHistoryUiState(
                        transactions = emptyList(),
                        isLoading = false,
                        query = "",
                        statusFilter = "Semua",
                        paymentMethodFilter = "Semua",
                        selectedPreset = "Hari ini",
                        total = 0L
                    ),
                    isSearchExpanded = false,
                    showFilterPopup = false,
                    onOpenSearch = {},
                    onCloseSearch = {},
                    onSearchChanged = {},
                    onOpenFilter = {},
                    onDismissFilter = {},
                    onApplyFilter = { _, _, _, _, _, _ -> },
                    onResetAllFilters = {},
                    onSyncClick = {},
                    onSyncAllClick = {},
                    onRefresh = {},
                    onLoadNextPage = {},
                    onRetryLoadMore = {},
                    onReceiptClick = {},
                    onBack = {},
                    onDashboardClick = {},
                    onProductsClick = {},
                    onReceivablesClick = {},
                    onSettingsClick = {},
                    onDismissError = {}
                )
            }
        }

        composeRule.onNodeWithText("Belum ada transaksi penjualan").assertIsDisplayed()
        composeRule.onNodeWithText("Transaksi penjualan yang tercatat akan muncul di sini.").assertIsDisplayed()
        composeRule.onNodeWithText("Transaksi tidak ditemukan").assertDoesNotExist()
        composeRule.onNodeWithText("Reset filter").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun tabletEmptyStateKeepsNavRailWithTransaksiActive() {
        val navSelections = mutableListOf<DashboardNavDestination>()
        composeRule.setContent {
            TbterminalappTheme {
                OwnerRiwayatPenjualanScreen(
                    summary = OwnerSalesSummaryUiState(
                        totalSales = BigDecimal("12500000"),
                        totalTransactions = 14L,
                        paidTotal = BigDecimal("10000000"),
                        debtDoTotal = BigDecimal("2500000")
                    ),
                    sortLabel = salesSortOrderShortLabel(SalesSortOrder.HighestAmount),
                    isSearchExpanded = false,
                    searchQuery = "",
                    isLoading = false,
                    errorMessage = null,
                    transactions = emptyList(),
                    emptyTitle = "Transaksi tidak ditemukan",
                    emptyDescription = "Tidak ada transaksi yang cocok dengan filter atau kata kunci saat ini.",
                    onBack = {},
                    onOpenSearch = {},
                    onCloseSearch = {},
                    onSearchChanged = {},
                    onOpenFilter = {},
                    onNavSelect = { navSelections.add(it) },
                    autoFocusSearch = false
                )
            }
        }

        composeRule.onNodeWithTag("nav-TRANSACTIONS").assertIsDisplayed()
        composeRule.onNodeWithTag("nav-HOME").assertIsDisplayed()
        composeRule.onNodeWithTag("sales-summary-total-amount").assertTextEquals("12.500.000")
        composeRule.onNodeWithTag("sales-summary-count").assertTextEquals("14 transaksi")
        composeRule.onNodeWithTag("sales-summary-paid").assertTextEquals("Rp 10 jt")
        composeRule.onNodeWithTag("sales-summary-debt").assertTextEquals("Rp 2,5 jt")
        composeRule.onNodeWithTag("sales-history-sort-label").assertTextEquals("Urut: Terbesar")
        composeRule.onNodeWithTag("sales-history-report-btn").assertDoesNotExist()

        composeRule.onNodeWithTag("nav-HOME").performClick()
        assertEquals(listOf(DashboardNavDestination.BERANDA), navSelections)
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun tabletDataStateRendersPurchaseStyleLazyListWithoutPageButtonsOrSummaryIcon() {
        val clickedIds = mutableListOf<String>()
        composeRule.setContent {
            TbterminalappTheme {
                OwnerRiwayatPenjualanRoute(
                    uiState = AdminTransactionHistoryUiState(
                        transactions = sampleReferenceSalesTransactions(),
                        selectedPreset = "Semua",
                        startDate = null,
                        endDate = null,
                        page = 1,
                        totalPages = 1,
                        total = 6L,
                        isLoading = false
                    ),
                    isSearchExpanded = false,
                    showFilterPopup = false,
                    onOpenSearch = {},
                    onCloseSearch = {},
                    onSearchChanged = {},
                    onOpenFilter = {},
                    onDismissFilter = {},
                    onApplyFilter = { _, _, _, _, _, _ -> },
                    onResetAllFilters = {},
                    onSyncClick = {},
                    onSyncAllClick = {},
                    onRefresh = {},
                    onLoadNextPage = {},
                    onRetryLoadMore = {},
                    onReceiptClick = { clickedIds.add(it) },
                    onBack = {},
                    onDashboardClick = {},
                    onProductsClick = {},
                    onReceivablesClick = {},
                    onSettingsClick = {},
                    onDismissError = {}
                )
            }
        }

        composeRule.onNodeWithTag("nav-TRANSACTIONS").assertIsDisplayed()
        composeRule.onNodeWithTag("sales-history-report-btn").assertDoesNotExist()
        composeRule.onNodeWithTag("owner-sales-lazy-list").assertIsDisplayed()
        composeRule.onNodeWithTag("sales-row-t1").assertIsDisplayed()
        composeRule.onNodeWithTag("sales-row-t2").assertIsDisplayed()
        composeRule.onNodeWithText("Pak Hendra").assertIsDisplayed()
        composeRule.onNodeWithText("CV Karya Mandiri").assertIsDisplayed()
        composeRule.onNodeWithText("TRX-20261123-001 \u00B7 Lunas").assertIsDisplayed()
        composeRule.onNodeWithText("TRX-20261122-003 \u00B7 DP").assertIsDisplayed()
        composeRule.onNodeWithText("TRX-20261121-001 \u00B7 Hutang").assertIsDisplayed()
        composeRule.onNodeWithText("TRX-20261119-001 \u00B7 Dibatalkan").assertIsDisplayed()
        composeRule.onNodeWithText("Rp 380.000").assertIsDisplayed()
        composeRule.onNodeWithText("23 Nov, 18:32").assertIsDisplayed()
        composeRule.onNodeWithText("Semua transaksi sudah ditampilkan").assertIsDisplayed()
        composeRule.onNodeWithText("Sebelumnya").assertDoesNotExist()
        composeRule.onNodeWithText("Berikutnya").assertDoesNotExist()
        composeRule.onNodeWithTag("sales-history-table").assertDoesNotExist()

        composeRule.onNodeWithTag("sales-row-t2").performClick()
        assertEquals(listOf("t2"), clickedIds)
    }

    @Test
    @Config(qualifiers = "w360dp-h800dp-mdpi")
    fun edgeCasesLongCustomerMissingCustomerRefundedAndOfflineLabelRenderCleanly() {
        val edgeTransactions = listOf(
            CashTransaction(
                id = "e1",
                receiptId = "TRX-20261123-001",
                sessionId = "s1",
                customerId = "c1",
                customerName = "PT Konstruksi Graha Bangunan Nusantara Sejahtera Abadi Tbk",
                type = "SALE",
                status = "Lunas",
                total = BigDecimal("125000000"),
                paidAmount = BigDecimal("125000000"),
                remainingAmount = BigDecimal.ZERO,
                createdAt = "2026-11-23T11:32:00Z"
            ),
            CashTransaction(
                id = "e2",
                receiptId = "TRX-20251201-009",
                sessionId = "s1",
                customerId = null,
                customerName = null,
                type = "SALE",
                status = "Refunded",
                total = BigDecimal("450000"),
                paidAmount = BigDecimal("450000"),
                remainingAmount = BigDecimal.ZERO,
                createdAt = "2025-12-01T04:15:00Z"
            )
        )
        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 1.4f)
            ) {
                TbterminalappTheme {
                    OwnerRiwayatPenjualanDataScreen(
                        summary = computeOwnerSalesSummary(
                            displayedTransactions = edgeTransactions,
                            totalTransactionsFromServer = 2L
                        ),
                        transactions = edgeTransactions,
                        sortLabel = "Urut: Terbaru",
                        footerStatus = PelangganFooterStatus.END_OF_LIST,
                        hasMorePages = false,
                        isSearchExpanded = false,
                        searchQuery = "",
                        offlineDataLabel = "Data offline per 29 Nov 10:15",
                        onBack = {},
                        onOpenSearch = {},
                        onCloseSearch = {},
                        onSearchChanged = {},
                        onOpenFilter = {},
                        onTransactionClick = {},
                        onLoadMore = {},
                        onRetryLoadMore = {},
                        onNavSelect = {},
                        autoFocusSearch = false
                    )
                }
            }
        }

        composeRule.onNodeWithText("Pelanggan Umum").assertIsDisplayed()
        composeRule.onNodeWithText("Rp 125.000.000").assertIsDisplayed()
        composeRule.onNodeWithText("TRX-20261123-001 \u00B7 Lunas").assertIsDisplayed()
        composeRule.onNodeWithText("TRX-20251201-009 \u00B7 Dikembalikan").assertIsDisplayed()
        composeRule.onAllNodesWithText(",00", substring = true).assertCountEquals(0)
        composeRule.onNodeWithContentDescription("Lunas", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithContentDescription("Dikembalikan", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("sales-history-offline-label").assertIsDisplayed()
        composeRule.onNodeWithText("Data offline per 29 Nov 10:15").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun lazyLoadingAccumulatesPagesOnScrollAndSupportsRetryOnLoadMoreError() {
        val page1 = (1..10).map { i ->
            CashTransaction(
                id = "t$i",
                receiptId = "TRX-00$i",
                sessionId = "s1",
                customerId = "c$i",
                customerName = "Pelanggan $i",
                type = "SALE",
                status = "Lunas",
                total = BigDecimal("100000"),
                paidAmount = BigDecimal("100000"),
                remainingAmount = BigDecimal.ZERO,
                createdAt = "2026-11-23T0${(9 - (i % 10)).coerceAtLeast(0)}:00:00Z"
            )
        }
        val page2 = listOf(
            CashTransaction(
                id = "t11",
                receiptId = "TRX-011",
                sessionId = "s1",
                customerId = "c11",
                customerName = "Pelanggan Sebelas",
                type = "SALE",
                status = "DP",
                total = BigDecimal("250000"),
                paidAmount = BigDecimal("100000"),
                remainingAmount = BigDecimal("150000"),
                createdAt = "2026-11-22T08:00:00Z"
            )
        )

        var state by mutableStateOf(
            AdminTransactionHistoryUiState(
                transactions = page1,
                selectedPreset = "Semua",
                startDate = null,
                endDate = null,
                page = 1,
                totalPages = 2,
                total = 11L,
                isLoading = false
            )
        )
        var loadNextCount = 0
        val retryPages = mutableListOf<Int>()

        composeRule.setContent {
            TbterminalappTheme {
                OwnerRiwayatPenjualanRoute(
                    uiState = state,
                    isSearchExpanded = false,
                    showFilterPopup = false,
                    onOpenSearch = {},
                    onCloseSearch = {},
                    onSearchChanged = {},
                    onOpenFilter = {},
                    onDismissFilter = {},
                    onApplyFilter = { _, _, _, _, _, _ -> },
                    onResetAllFilters = {},
                    onSyncClick = {},
                    onSyncAllClick = {},
                    onRefresh = {},
                    onLoadNextPage = { loadNextCount++ },
                    onRetryLoadMore = { retryPages.add(it) },
                    onReceiptClick = {},
                    onBack = {},
                    onDashboardClick = {},
                    onProductsClick = {},
                    onReceivablesClick = {},
                    onSettingsClick = {},
                    onDismissError = {}
                )
            }
        }

        composeRule.onNodeWithTag("owner-sales-lazy-list").performScrollToIndex(9)
        composeRule.waitForIdle()
        assertEquals(1, loadNextCount)

        // Simulate page 2 load error (AdminTransactionHistoryViewModel keeps page = 1 on error)
        state = state.copy(page = 1, isLoading = false, error = "Koneksi terputus")
        composeRule.onNodeWithTag("owner-sales-lazy-list").performScrollToIndex(10)
        composeRule.onNodeWithTag("sales-footer-retry").assertIsDisplayed().performClick()
        assertEquals(listOf(2), retryPages)

        // Simulate page 2 success -> both page 1 and page 2 accumulated & end footer displayed
        state = state.copy(transactions = page2, page = 2, isLoading = false, error = null)
        composeRule.onNodeWithTag("owner-sales-lazy-list").performScrollToIndex(11)
        composeRule.onNodeWithTag("sales-row-t11").assertIsDisplayed()
        composeRule.onNodeWithText("Semua transaksi sudah ditampilkan").assertIsDisplayed()
        composeRule.onNodeWithTag("owner-sales-lazy-list").performScrollToIndex(0)
        composeRule.onNode(hasTestTag("sales-row-t1")).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w360dp-h800dp-mdpi")
    fun narrow360AndLargeFontKeepTitleAndHeroNumbersSingleLine() {
        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 1.4f)
            ) {
                TbterminalappTheme {
                    OwnerRiwayatPenjualanScreen(
                        summary = OwnerSalesSummaryUiState(
                            totalSales = BigDecimal("12500000000"),
                            totalTransactions = 999L,
                            paidTotal = BigDecimal("11250000000"),
                            debtDoTotal = BigDecimal("1250000000")
                        ),
                        sortLabel = "Urut: Terbaru",
                        isSearchExpanded = false,
                        searchQuery = "",
                        isLoading = false,
                        errorMessage = null,
                        transactions = emptyList(),
                        emptyTitle = "Transaksi tidak ditemukan",
                        emptyDescription = "Tidak ada transaksi yang cocok dengan filter atau kata kunci saat ini.",
                        onBack = {},
                        onOpenSearch = {},
                        onCloseSearch = {},
                        onSearchChanged = {},
                        onOpenFilter = {},
                        onNavSelect = {},
                        autoFocusSearch = false
                    )
                }
            }
        }

        val titleBounds = composeRule.onNodeWithText("Riwayat Penjualan").getBoundsInRoot()
        assertTrue(titleBounds.top >= 24.dp)
        assertTrue((titleBounds.bottom - titleBounds.top) < 42.dp)

        val heroBounds = composeRule.onNodeWithTag("sales-summary-total-amount").getBoundsInRoot()
        assertTrue((heroBounds.bottom - heroBounds.top) < 64.dp)

        val paidBounds = composeRule.onNodeWithTag("sales-summary-paid").getBoundsInRoot()
        assertTrue((paidBounds.bottom - paidBounds.top) < 36.dp)
    }
}
