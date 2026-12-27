package id.dagara.app.ui.dashboard.cashier

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.CashTransactionItem
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.transaksi.detail.DetailStrukScreen
import id.dagara.app.ui.transaksi.riwayat.RiwayatPenjualanScreen
import id.dagara.app.ui.transaksi.riwayat.RiwayatPenjualanUiState
import id.dagara.app.ui.transaksi.sampleSalesList
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class CashierIndustryLayoutTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun unifiedHistoryShowsQuotationShortcutAndOwnerChrome() {
        var quotationClicks = 0

        composeRule.setContent {
            DagaraTheme {
                CashierOwnerScreenHost(
                    userName = "Kasir Andi",
                    role = "kasir",
                    activeDestination = CashierDestination.TransactionHistory,
                    onBack = {},
                    onLogout = {},
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            RiwayatPenjualanScreen(
                                state = RiwayatPenjualanUiState(isLoading = false),
                                canViewReviewFlags = false,
                                showBackButton = false,
                                onBack = {},
                                onSearchQueryChange = {},
                                onApplyPeriod = { _, _, _ -> },
                                onSeeAllDates = {},
                                onApplyFilter = {},
                                onRemoveFilterChip = {},
                                onResetFilters = {},
                                onFilterDraftChanged = {},
                                onLoadNextPage = {},
                                onRetryLoadMore = {},
                                onRefresh = null,
                                onDismissError = {},
                                onSaleClick = {},
                                onQuotationsClick = { quotationClicks++ },
                                autoFocusSearch = false,
                            )
                        }
                    }
                }
            }
        }

        // Halaman utama kasir: tombol back disembunyikan, tombol RAB hanya ikon (tanpa teks) di kanan Filter
        composeRule.onNodeWithTag("riwayat-penjualan-back-btn").assertDoesNotExist()
        composeRule.onNodeWithText("Daftar Penawaran (RAB)").assertDoesNotExist()
        val filterLeft = composeRule.onNodeWithTag("riwayat-penjualan-filter-btn").assertIsDisplayed().getBoundsInRoot().left
        val rabLeft = composeRule.onNodeWithTag("cashier-history-quotations").assertIsDisplayed().getBoundsInRoot().left
        assertTrue("Expected RAB icon next to Search/Filter icons", rabLeft < filterLeft)
        composeRule.onNodeWithTag("cashier-history-quotations").performClick()
        assertEquals(1, quotationClicks)
        composeRule.onNodeWithTag("nav-HOME").assertDoesNotExist()
        composeRule.onNodeWithText("Belum ada penjualan di periode ini").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-mdpi")
    fun unifiedHistoryTabletDataHidesBackAndPlacesRabIconRightOfFilter() {
        var quotationClicks = 0

        composeRule.setContent {
            DagaraTheme {
                CashierOwnerScreenHost(
                    userName = "Kasir Andi",
                    role = "kasir",
                    activeDestination = CashierDestination.TransactionHistory,
                    onBack = {},
                    onLogout = {},
                ) {
                    RiwayatPenjualanScreen(
                        state = RiwayatPenjualanUiState(
                            items = sampleSalesList(),
                            totalCount = 3L,
                            page = 1,
                            totalPages = 1,
                            isLoading = false,
                        ),
                        canViewReviewFlags = false,
                        showBackButton = false,
                        onBack = {},
                        onSearchQueryChange = {},
                        onApplyPeriod = { _, _, _ -> },
                        onSeeAllDates = {},
                        onApplyFilter = {},
                        onRemoveFilterChip = {},
                        onResetFilters = {},
                        onFilterDraftChanged = {},
                        onLoadNextPage = {},
                        onRetryLoadMore = {},
                        onRefresh = null,
                        onDismissError = {},
                        onSaleClick = {},
                        onQuotationsClick = { quotationClicks++ },
                        autoFocusSearch = false,
                    )
                }
            }
        }

        composeRule.onNodeWithTag("riwayat-penjualan-back-btn").assertDoesNotExist()
        composeRule.onNodeWithText("Daftar Penawaran (RAB)").assertDoesNotExist()
        val filterLeft = composeRule.onNodeWithTag("riwayat-penjualan-filter-btn").assertIsDisplayed().getBoundsInRoot().left
        val rabLeft = composeRule.onNodeWithTag("cashier-history-quotations").assertIsDisplayed().getBoundsInRoot().left
        assertTrue("Expected RAB icon next to Search/Filter icons on tablet", rabLeft < filterLeft)
        composeRule.onNodeWithTag("cashier-history-quotations").performClick()
        assertEquals(1, quotationClicks)
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun unifiedReceiptDetailSupportsCashierReorderAction() {
        var reorderClicks = 0
        val tx = CashTransactionDetail(
            id = "trx-cashier-1",
            receiptId = "TRX-9001",
            sessionId = "sess-1",
            customerId = null,
            customerName = "Pelanggan Umum",
            cashierName = "Kasir Andi",
            paymentMethods = listOf("TUNAI"),
            type = "PENJUALAN",
            status = "LUNAS",
            total = BigDecimal("72000"),
            paidAmount = BigDecimal("100000"),
            amountTendered = BigDecimal("100000"),
            changeAmount = BigDecimal("28000"),
            createdAt = "2026-12-01T08:00:00Z",
            items = listOf(
                CashTransactionItem(
                    productId = "prod-1",
                    productName = "Semen Tiga Roda 50kg",
                    unitId = "unit-sak",
                    unitName = "sak",
                    quantity = BigDecimal.ONE,
                    priceAtTransaction = BigDecimal("72000"),
                    subtotal = BigDecimal("72000"),
                )
            ),
        )

        composeRule.setContent {
            DagaraTheme {
                CashierOwnerScreenHost(
                    userName = "Kasir Andi",
                    role = "kasir",
                    activeDestination = CashierDestination.TransactionHistory,
                    onBack = {},
                    onLogout = {},
                ) {
                    DetailStrukScreen(
                        transaction = tx,
                        isLoading = false,
                        errorMessage = null,
                        offlineDataLabel = null,
                        isServerActionsDisabled = false,
                        serverActionsDisabledMessage = null,
                        canViewMargin = false,
                        canVoid = false,
                        canRefund = false,
                        canPayReceivable = false,
                        canOpenCustomer = false,
                        canReorder = true,
                        toastMessage = null,
                        onBack = {},
                        onRetry = {},
                        onCopyReceiptNo = {},
                        onWhatsAppClick = {},
                        onPdfClick = {},
                        onDeliveryOrderClick = {},
                        onShareClick = {},
                        onPrintClick = {},
                        onPayReceivableClick = {},
                        onCustomerClick = null,
                        onReorderClick = { reorderClicks++ },
                        onVoidClick = {},
                        onRefundClick = {},
                    )
                }
            }
        }

        composeRule.onNodeWithTag("detail-struk-reorder-btn").assertIsDisplayed().performClick()
        assertEquals(1, reorderClicks)
    }
}
