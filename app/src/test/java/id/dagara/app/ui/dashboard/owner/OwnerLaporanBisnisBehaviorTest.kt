package id.dagara.app.ui.dashboard.owner

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import id.dagara.app.data.model.CashTransaction
import id.dagara.app.data.remote.SalesReportTotalsDto
import id.dagara.app.data.remote.TopProductSalesDto
import id.dagara.app.ui.reports.AdminReportsUiState
import id.dagara.app.ui.theme.TbterminalappTheme
import java.math.BigDecimal
import java.time.LocalDate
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
class OwnerLaporanBisnisBehaviorTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w390dp-h844dp")
    fun phoneRendersBusinessSummaryCardsTabsAndSalesLazyLoading() {
        var clickedTxId: String? = null
        var nextPageLoads = 0
        var uiState by mutableStateOf(
            sampleReferenceLaporanBisnisState().copy(
                transactionPage = 1,
                transactionTotalPages = 2
            )
        )

        composeRule.setContent {
            TbterminalappTheme {
                OwnerLaporanBisnisScreen(
                    uiState = uiState,
                    onDateRangeChanged = { _, _ -> },
                    onRefresh = {},
                    onRetry = {},
                    onSalesReportRetry = {},
                    onTransactionsRetry = {},
                    onPreviousTransactionPage = {},
                    onNextTransactionPage = { nextPageLoads++ },
                    onExportCsv = {},
                    onDashboardClick = {},
                    onSalesTransactionsClick = {},
                    onTransactionClick = { clickedTxId = it }
                )
            }
        }

        composeRule.onNodeWithTag("owner-laporan-bisnis-screen").assertIsDisplayed()
        composeRule.onNodeWithTag("reports-hero-amount").assertIsDisplayed()
        composeRule.onNodeWithText("Penjualan bersih").assertIsDisplayed()
        composeRule.onNodeWithText("Laba kotor dihitung sebelum biaya operasional").assertIsDisplayed()
        composeRule.onNodeWithTag("reports-cached-timestamp").assertDoesNotExist()
        composeRule.onNodeWithText("Kondisi toko saat ini").assertDoesNotExist()
        composeRule.onNodeWithTag("reports-tab-ringkasan").assertIsDisplayed()
        composeRule.onNodeWithTag("reports-tab-produk-kasir").assertIsDisplayed()
        composeRule.onNodeWithTag("reports-tab-transaksi").assertIsDisplayed()
        composeRule.onNodeWithTag("reports-segmented-control").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Bagian laporan bisnis").assertIsDisplayed()
        composeRule.onNodeWithTag("reports-tab-ringkasan")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
            .assertIsSelected()
        composeRule.onNodeWithTag("reports-tab-produk-kasir")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
            .assertIsNotSelected()
        composeRule.onNodeWithTag("reports-tab-transaksi")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
            .assertIsNotSelected()
        composeRule.onNodeWithText("Sorotan periode").assertIsDisplayed()
        composeRule.onNodeWithTag("reports-kpi-profit").assertIsDisplayed()
        composeRule.onNodeWithTag("reports-kpi-aov").assertIsDisplayed()
        composeRule.onNodeWithTag("reports-lazy-list")
            .performScrollToNode(hasText("Metode pembayaran"))
        composeRule.onNodeWithText("Metode pembayaran").assertIsDisplayed()
        composeRule.onNodeWithTag("reports-lazy-list")
            .performScrollToNode(hasText("Tren penjualan harian"))
        composeRule.onNodeWithText("Tren penjualan harian").assertIsDisplayed()

        composeRule.onNodeWithTag("reports-tab-produk-kasir").assertIsDisplayed()
        composeRule.onNodeWithTag("reports-tab-produk-kasir").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reports-tab-produk-kasir").assertIsSelected()
        composeRule.onNodeWithText("Produk terlaris").assertIsDisplayed()
        composeRule.onNodeWithTag("reports-lazy-list")
            .performScrollToNode(hasText("Performa kasir"))
        composeRule.onNodeWithText("Performa kasir").assertIsDisplayed()

        composeRule.onNodeWithTag("reports-tab-transaksi").assertIsDisplayed()
        composeRule.onNodeWithTag("reports-tab-transaksi").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reports-tab-transaksi").assertIsSelected()

        composeRule.onNodeWithText("Daftar transaksi").assertIsDisplayed()
        composeRule.onNodeWithTag("reports-tx-row-tx-1").assertIsDisplayed()
        composeRule.onNodeWithText("TRX-201126-01-024").assertIsDisplayed()
        composeRule.onNodeWithTag("reports-tx-row-tx-2").assertIsDisplayed()
        composeRule.onNodeWithTag("reports-tx-row-tx-1").performClick()
        assertEquals("tx-1", clickedTxId)
        assertTrue("Expected infinite scroll to trigger next page load", nextPageLoads >= 1)

        uiState = uiState.copy(
            transactions = listOf(
                CashTransaction(
                    id = "tx-3",
                    receiptId = "TRX-201126-01-022",
                    sessionId = "s1",
                    customerId = null,
                    customerName = "Pelanggan Tetap",
                    type = "SALE",
                    status = "PAID",
                    total = BigDecimal("95000"),
                    paidAmount = BigDecimal("95000"),
                    remainingAmount = BigDecimal.ZERO,
                    createdAt = "2026-11-20T08:40:00+07:00"
                )
            ),
            transactionPage = 2,
            transactionTotalPages = 2
        )
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("reports-tx-row-tx-1").assertIsDisplayed()
        composeRule.onNodeWithTag("reports-tx-row-tx-3").assertIsDisplayed()
        composeRule.onNodeWithText("Semua transaksi sudah ditampilkan").assertIsDisplayed()

        composeRule.onNodeWithTag("reports-open-export").assertDoesNotExist()

        listOf(
            "reports-back-btn",
            "reports-tab-ringkasan",
            "reports-tab-produk-kasir",
            "reports-tab-transaksi"
        ).forEach { tag ->
            val bounds = composeRule.onNodeWithTag(tag).getBoundsInRoot()
            assertTrue(
                "Expected $tag height >= 48.dp, got ${bounds.bottom - bounds.top}",
                (bounds.bottom - bounds.top) >= 48.dp
            )
        }
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp")
    fun summaryShowsDeductionsAndExpandableTopProducts() {
        val base = sampleReferenceLaporanBisnisState()
        val manyProducts = (1..7).map { idx ->
            TopProductSalesDto(
                productId = "p$idx",
                productName = "Produk Bangunan $idx",
                qtySold = BigDecimal(20 - idx),
                revenue = BigDecimal((8 - idx) * 100_000),
                grossProfit = BigDecimal((8 - idx) * 20_000)
            )
        }
        val stateWithDeductions = base.copy(
            salesReport = base.salesReport?.copy(
                totals = SalesReportTotalsDto(
                    transactionCount = 74,
                    grossRevenue = BigDecimal("7800000"),
                    discountAmount = BigDecimal("240000"),
                    paidAmount = BigDecimal("6910000"),
                    outstandingAmount = BigDecimal("550000"),
                    grossProfit = BigDecimal("1790000"),
                    refundAmount = BigDecimal("100000"),
                    netRevenue = BigDecimal("7460000")
                ),
                topProducts = manyProducts
            )
        )

        composeRule.setContent {
            TbterminalappTheme {
                OwnerLaporanBisnisScreen(
                    uiState = stateWithDeductions,
                    onDateRangeChanged = { _, _ -> },
                    onRefresh = {},
                    onRetry = {},
                    onSalesReportRetry = {},
                    onTransactionsRetry = {},
                    onPreviousTransactionPage = {},
                    onNextTransactionPage = {},
                    onExportCsv = {},
                    onDashboardClick = {},
                    onSalesTransactionsClick = {}
                )
            }
        }

        composeRule.onNodeWithTag("reports-lazy-list")
            .performScrollToNode(hasTestTag("reports-net-revenue-row"))
        composeRule.onNodeWithTag("reports-net-revenue-row").assertIsDisplayed()
        composeRule.onNodeWithText("Potongan / diskon").assertIsDisplayed()
        composeRule.onNodeWithText("Retur / refund").assertIsDisplayed()

        composeRule.onNodeWithTag("reports-tab-produk-kasir").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reports-lazy-list")
            .performScrollToNode(hasTestTag("reports-products-expand-btn"))
        composeRule.onNodeWithTag("reports-products-expand-btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reports-lazy-list")
            .performScrollToNode(hasText("Produk Bangunan 7"))
        composeRule.onNodeWithText("Produk Bangunan 7").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp")
    fun filterModalInvokesCallbacksIncludingCustomRangeDialogWithoutExportAction() {
        var pickedRange: Pair<LocalDate, LocalDate>? = null

        composeRule.setContent {
            TbterminalappTheme {
                OwnerLaporanBisnisScreen(
                    uiState = sampleReferenceLaporanBisnisState(),
                    onDateRangeChanged = { s, e -> pickedRange = s to e },
                    onRefresh = {},
                    onRetry = {},
                    onSalesReportRetry = {},
                    onTransactionsRetry = {},
                    onPreviousTransactionPage = {},
                    onNextTransactionPage = {},
                    onExportCsv = {},
                    onDashboardClick = {},
                    onSalesTransactionsClick = {}
                )
            }
        }

        composeRule.onNodeWithTag("reports-open-export").assertDoesNotExist()

        composeRule.onNodeWithTag("reports-open-filter").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reports-control-sheet").assertIsDisplayed()
        val sheetBounds = composeRule.onNodeWithTag("reports-control-sheet").getBoundsInRoot()
        assertTrue((sheetBounds.bottom - sheetBounds.top) <= 564.dp)
        composeRule.onNodeWithTag("reports-preset-BULAN_INI").assertIsDisplayed()
        composeRule.onNodeWithTag("reports-preset-TIGA_PULUH_HARI").performClick()
        val today = LocalDate.now()
        assertEquals(today.minusDays(29) to today, pickedRange)

        composeRule.onNodeWithTag("reports-open-filter").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reports-preset-KUSTOM").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reports-custom-range-dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("reports-custom-range-apply").performClick()
        composeRule.waitForIdle()
        assertEquals(LocalDate.of(2026, 11, 14) to LocalDate.of(2026, 11, 20), pickedRange)
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp")
    fun tabletRendersNavRailGreenHeroAndErrorRetry() {
        var retried = false
        composeRule.setContent {
            TbterminalappTheme {
                OwnerLaporanBisnisScreen(
                    uiState = AdminReportsUiState(
                        isLoading = false,
                        dashboardMetrics = null,
                        error = "Gagal memuat data laporan"
                    ),
                    onDateRangeChanged = { _, _ -> },
                    onRefresh = {},
                    onRetry = { retried = true },
                    onSalesReportRetry = {},
                    onTransactionsRetry = {},
                    onPreviousTransactionPage = {},
                    onNextTransactionPage = {},
                    onExportCsv = {},
                    onDashboardClick = {},
                    onSalesTransactionsClick = {}
                )
            }
        }

        composeRule.onNodeWithTag("reports-open-export").assertDoesNotExist()
        composeRule.onNodeWithTag("reports-retry-btn").performClick()
        assertTrue(retried)
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp")
    fun tabletRendersSegmentedTabsInGreenPanelAndSwitchesContent() {
        composeRule.setContent {
            TbterminalappTheme {
                OwnerLaporanBisnisScreen(
                    uiState = sampleReferenceLaporanBisnisState(),
                    onDateRangeChanged = { _, _ -> },
                    onRefresh = {},
                    onRetry = {},
                    onSalesReportRetry = {},
                    onTransactionsRetry = {},
                    onPreviousTransactionPage = {},
                    onNextTransactionPage = {},
                    onExportCsv = {},
                    onDashboardClick = {},
                    onSalesTransactionsClick = {}
                )
            }
        }

        composeRule.onNodeWithTag("reports-segmented-control").assertIsDisplayed()
        composeRule.onNodeWithTag("reports-tab-ringkasan").assertIsDisplayed().assertIsSelected()
        composeRule.onNodeWithTag("reports-tab-produk-kasir").assertIsDisplayed().assertIsNotSelected()
        composeRule.onNodeWithTag("reports-tab-transaksi").assertIsDisplayed().assertIsNotSelected()
        composeRule.onNodeWithText("Sorotan periode").assertIsDisplayed()

        composeRule.onNodeWithTag("reports-tab-produk-kasir").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reports-tab-produk-kasir").assertIsSelected()
        composeRule.onNodeWithText("Produk terlaris").assertIsDisplayed()

        composeRule.onNodeWithTag("reports-tab-transaksi").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reports-tab-transaksi").assertIsSelected()
        composeRule.onNodeWithText("Daftar transaksi").assertIsDisplayed()
        composeRule.onNodeWithTag("reports-tx-row-tx-1").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp")
    fun heroMetricInfoModalAndCachedTimestampDisplayCorrectly() {
        composeRule.setContent {
            TbterminalappTheme {
                OwnerLaporanBisnisScreen(
                    uiState = sampleReferenceLaporanBisnisState().copy(
                        cachedDataTimestampMillis = System.currentTimeMillis() - 120_000L
                    ),
                    onDateRangeChanged = { _, _ -> },
                    onRefresh = {},
                    onRetry = {},
                    onSalesReportRetry = {},
                    onTransactionsRetry = {},
                    onPreviousTransactionPage = {},
                    onNextTransactionPage = {},
                    onExportCsv = {},
                    onDashboardClick = {},
                    onSalesTransactionsClick = {}
                )
            }
        }

        composeRule.onNodeWithTag("reports-cached-timestamp").assertIsDisplayed()
        composeRule.onNodeWithTag("reports-net-revenue-info-btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reports-metric-info-sheet").assertIsDisplayed()
        composeRule.onNodeWithText("Cara hitung laporan").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp")
    fun emptyPeriodRendersClearEmptyStateWithChangePeriodCta() {
        val base = sampleReferenceLaporanBisnisState()
        val emptyState = base.copy(
            salesReport = base.salesReport?.copy(
                totals = SalesReportTotalsDto(
                    transactionCount = 0,
                    grossRevenue = BigDecimal.ZERO,
                    discountAmount = BigDecimal.ZERO,
                    paidAmount = BigDecimal.ZERO,
                    outstandingAmount = BigDecimal.ZERO,
                    grossProfit = BigDecimal.ZERO,
                    refundAmount = BigDecimal.ZERO,
                    netRevenue = BigDecimal.ZERO
                ),
                paymentMethods = emptyList(),
                topProducts = emptyList(),
                cashiers = emptyList()
            ),
            dailySales = emptyList(),
            transactions = emptyList(),
            transactionTotal = 0L
        )

        composeRule.setContent {
            TbterminalappTheme {
                OwnerLaporanBisnisScreen(
                    uiState = emptyState,
                    onDateRangeChanged = { _, _ -> },
                    onRefresh = {},
                    onRetry = {},
                    onSalesReportRetry = {},
                    onTransactionsRetry = {},
                    onPreviousTransactionPage = {},
                    onNextTransactionPage = {},
                    onExportCsv = {},
                    onDashboardClick = {},
                    onSalesTransactionsClick = {}
                )
            }
        }

        composeRule.onNodeWithTag("reports-period-empty").assertIsDisplayed()
        composeRule.onNodeWithText("Belum ada transaksi pada periode ini").assertIsDisplayed()
        composeRule.onNodeWithTag("reports-kpi-profit").assertDoesNotExist()
        composeRule.onNodeWithTag("reports-empty-change-period").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reports-control-sheet").assertIsDisplayed()
    }
}
