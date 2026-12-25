package id.dagara.app.ui.dashboard.cashier

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.CashTransactionItem
import id.dagara.app.ui.checkout.CartItem
import id.dagara.app.ui.checkout.CashierCartScreen
import id.dagara.app.ui.checkout.CashierPaymentScreen
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.PaymentMethod
import id.dagara.app.ui.checkout.Product
import id.dagara.app.ui.dashboard.admin.AdminDestination
import id.dagara.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.transaksi.detail.DetailStrukScreen
import id.dagara.app.ui.transaksi.riwayat.RiwayatPenjualanScreen
import id.dagara.app.ui.transaksi.riwayat.RiwayatPenjualanUiState
import id.dagara.app.ui.transaksi.sampleSalesList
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

@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class CashierIndustryLayoutTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun cashierMenuScreenRendersFullPageOnPhoneAndOpensAccountPopupFromHeaderAvatar() {
        composeRule.setContent {
            DagaraTheme {
                CashierMenuScreen(
                    name = "Andi Pratama",
                    role = "KASIR",
                    onLogout = {},
                )
            }
        }

        composeRule.onRoot().captureRoboImage(
            "build/roborazzi/cashier_menu_phone.png",
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )

        composeRule.onNodeWithTag("cashier-menu-back").assertIsDisplayed()
        val nameBounds = composeRule.onNodeWithTag("owner-menu-profile-name", useUnmergedTree = true).getBoundsInRoot()
        val badgeBounds = composeRule.onNodeWithTag("owner-menu-role-badge", useUnmergedTree = true).getBoundsInRoot()
        assertTrue(
            "Expected role badge left-aligned with profile name (name=${nameBounds.left}, badge=${badgeBounds.left})",
            abs(badgeBounds.left.value - nameBounds.left.value) <= 2f
        )

        // Mengetuk avatar profil di hero header membuka bottom sheet akun bergaya Owner
        composeRule.onNodeWithTag("owner-menu-avatar-btn").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("account-sheet").assertIsDisplayed()
        listOf("profile", "lock", "sync", "logout").forEach { composeRule.onNodeWithTag("account-row-$it").assertIsDisplayed() }
        composeRule.onNodeWithTag("account-row-device-settings").assertDoesNotExist()
        composeRule.onNodeWithText("Keluar semua perangkat").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun cashierMenuListsEveryPageAndAsksBeforeSigningOut() {
        var signOutCount = 0
        val opened = mutableListOf<AdminDestination>()
        composeRule.setContent {
            CompositionLocalProvider(LocalAdminDestinationNavigator provides { opened += it }) {
                DagaraTheme { CashierMenuScreen(name = "Andi Pratama", role = "KASIR", onLogout = { signOutCount++ }) }
            }
        }

        listOf("customers", "sync", "device-settings", "profile", "pin-lock", "help", "about", "logout").forEach {
            composeRule.onNodeWithTag("cashier-menu-item-$it").performScrollTo().assertIsDisplayed()
        }
        composeRule.onNodeWithText("Cek Stok").assertDoesNotExist()
        composeRule.onNodeWithTag("cashier-menu-item-help").performScrollTo().performClick()
        composeRule.onNodeWithTag("cashier-menu-item-about").performScrollTo().performClick()
        assertEquals(listOf(AdminDestination.Help, AdminDestination.About), opened)

        // Baris terakhir harus bisa digulir sampai lepas dari bar bawah.
        composeRule.onNodeWithTag("cashier-menu-item-about").performTouchInput { swipeUp(startY = centerY, endY = centerY - 600f) }
        composeRule.onNodeWithTag("cashier-menu-item-logout").assertIsDisplayed().performClick()
        assertEquals(0, signOutCount)
        composeRule.onNodeWithTag("account-confirm-logout").performClick()
        assertEquals(1, signOutCount)
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun cashierMenuScreenRendersFullPageOnTabletWithNavRail() {
        composeRule.setContent {
            DagaraTheme {
                CashierMenuScreen(name = "Andi Pratama", role = "KASIR", onLogout = {})
            }
        }

        composeRule.onRoot().captureRoboImage(
            "build/roborazzi/cashier_menu_tablet.png",
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )

        composeRule.onNodeWithTag("kasir-sidebar-full").assertIsDisplayed()
        composeRule.onNodeWithTag("owner-menu-avatar-btn").assertIsDisplayed()
        listOf("customers", "sync", "device-settings", "profile", "pin-lock", "help", "about", "logout").forEach {
            composeRule.onNodeWithTag("cashier-menu-item-$it").performScrollTo().assertIsDisplayed()
        }
    }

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

    @Test
    @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun cashierCartPhoneGroupsSecondaryActionsIntoMenuAndProceedsToPayment() {
        var proceedClicks = 0
        var saveRabClicks = 0
        var backClicks = 0
        val sampleState = posStateWithCartItem().copy(
            subtotal = BigDecimal("144000"),
            finalTotal = BigDecimal("144000"),
        )

        composeRule.setContent {
            DagaraTheme {
                CashierCartScreen(
                    name = "Andi",
                    role = "kasir",
                    state = sampleState,
                    snackbarHostState = remember { SnackbarHostState() },
                    onIncrease = {},
                    onDecrease = {},
                    onRemove = {},
                    onCustomerSearchChanged = {},
                    onSelectCustomer = {},
                    onClearCustomer = {},
                    onUseCustomerName = {},
                    onSelectPayment = {},
                    onAmountPaidChanged = {},
                    onClearCart = {},
                    onItemDiscountChanged = { _, _ -> },
                    onTransactionDiscountChanged = {},
                    onCheckout = {},
                    onBackToPos = { backClicks++ },
                    onNavigateToPayment = { proceedClicks++ },
                    onOpenSaveQuotation = { saveRabClicks++ },
                )
            }
        }

        composeRule.onNodeWithText("Keranjang").assertIsDisplayed()
        composeRule.onNodeWithTag("cart-customer-pill").assertIsDisplayed()
        composeRule.onNodeWithTag("cart-discount-pill").assertIsDisplayed()
        composeRule.onNodeWithTag("cart-scan-barcode").assertIsDisplayed()
        // Without adjustments, breakdown card must not duplicate Total tagihan
        composeRule.onNodeWithText("Rincian tagihan").assertDoesNotExist()
        composeRule.onNodeWithText("Subtotal").assertDoesNotExist()

        composeRule.onNodeWithTag("cart-more-menu").assertIsDisplayed().performClick()
        // Parkir is already in bottom bar, so 3-dot menu must not duplicate Parkir actions
        composeRule.onNodeWithText("Tahan transaksi ini").assertDoesNotExist()
        composeRule.onNodeWithText("Simpan sebagai RAB").assertIsDisplayed().performClick()
        assertEquals(1, saveRabClicks)

        composeRule.onNodeWithTag("cart-add-more-btn").assertIsDisplayed().performClick()
        assertEquals(1, backClicks)

        composeRule.onNodeWithTag("cart-proceed-payment-btn").assertIsDisplayed().performClick()
        assertEquals(1, proceedClicks)
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun cashierCartPhoneShowsBreakdownWhenDiscountApplied() {
        val sampleState = posStateWithCartItem().copy(
            subtotal = BigDecimal("144000"),
            transactionDiscountAmount = BigDecimal("10000"),
            finalTotal = BigDecimal("134000"),
        )

        composeRule.setContent {
            DagaraTheme {
                CashierCartScreen(
                    name = "Andi",
                    role = "kasir",
                    state = sampleState,
                    snackbarHostState = remember { SnackbarHostState() },
                    onIncrease = {},
                    onDecrease = {},
                    onRemove = {},
                    onCustomerSearchChanged = {},
                    onSelectCustomer = {},
                    onClearCustomer = {},
                    onUseCustomerName = {},
                    onSelectPayment = {},
                    onAmountPaidChanged = {},
                    onClearCart = {},
                    onItemDiscountChanged = { _, _ -> },
                    onTransactionDiscountChanged = {},
                    onCheckout = {},
                    onBackToPos = {},
                )
            }
        }

        composeRule.onNodeWithText("Rincian tagihan").assertIsDisplayed()
        composeRule.onNodeWithText("Subtotal").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun cashierPaymentPhoneRendersSaasLayoutAndCompletesCashCheckout() {
        var checkoutClicks = 0
        val selectedMethods = mutableListOf<PaymentMethod>()
        val splitToggles = mutableListOf<Boolean>()
        val sampleState = posStateWithCartItem().copy(
            subtotal = BigDecimal("144000"),
            finalTotal = BigDecimal("144000"),
            selectedPaymentMethod = PaymentMethod.TUNAI,
            amountPaidInput = "150000",
        )

        composeRule.setContent {
            DagaraTheme {
                CashierPaymentScreen(
                    name = "Andi",
                    role = "kasir",
                    state = sampleState,
                    snackbarHostState = remember { SnackbarHostState() },
                    onCustomerSearchChanged = {},
                    onSelectCustomer = {},
                    onClearCustomer = {},
                    onUseCustomerName = {},
                    onSelectPayment = { selectedMethods.add(it) },
                    onAmountPaidChanged = {},
                    onToggleSplitPayment = { splitToggles.add(it) },
                    onTransactionDiscountChanged = {},
                    onCheckout = { checkoutClicks++ },
                    onBackToCart = {},
                )
            }
        }

        composeRule.onNodeWithText("Pembayaran").assertIsDisplayed()
        composeRule.onNodeWithText("Total tagihan").assertDoesNotExist()
        composeRule.onNodeWithText("Subtotal").assertDoesNotExist()
        composeRule.onNodeWithText("Metode pembayaran").assertIsDisplayed()
        composeRule.onNodeWithText("Uang tunai diterima").assertIsDisplayed()
        composeRule.onNodeWithText("Kembalian").assertIsDisplayed()
        composeRule.onNodeWithTag("payment-method-qris").performClick()
        composeRule.onNodeWithTag("payment-method-dp").performClick()
        assertEquals(listOf(PaymentMethod.QRIS, PaymentMethod.DP), selectedMethods)

        composeRule.onNodeWithTag("payment-split-toggle").performClick()
        assertEquals(listOf(true), splitToggles)

        composeRule.onNodeWithTag("payment-submit-button").assertIsDisplayed().performClick()
        assertEquals(1, checkoutClicks)
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun cashierPaymentPhoneShowsSummaryCardWhenDiscountApplied() {
        val sampleState = posStateWithCartItem().copy(
            subtotal = BigDecimal("144000"),
            transactionDiscountAmount = BigDecimal("10000"),
            totalDiscount = BigDecimal("10000"),
            finalTotal = BigDecimal("134000"),
            selectedPaymentMethod = PaymentMethod.TUNAI,
            amountPaidInput = "150000",
        )

        composeRule.setContent {
            DagaraTheme {
                CashierPaymentScreen(
                    name = "Andi",
                    role = "kasir",
                    state = sampleState,
                    snackbarHostState = remember { SnackbarHostState() },
                    onCustomerSearchChanged = {},
                    onSelectCustomer = {},
                    onClearCustomer = {},
                    onUseCustomerName = {},
                    onSelectPayment = {},
                    onAmountPaidChanged = {},
                    onTransactionDiscountChanged = {},
                    onCheckout = {},
                    onBackToCart = {},
                )
            }
        }

        composeRule.onNodeWithText("Total tagihan").assertIsDisplayed()
        composeRule.onNodeWithText("Subtotal").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-mdpi")
    fun cashierPaymentTabletSplitShowsSummaryHoldAndSubmitActions() {
        var holdClicks = 0
        var checkoutClicks = 0
        val sampleState = posStateWithCartItem().copy(
            subtotal = BigDecimal("144000"),
            finalTotal = BigDecimal("144000"),
            selectedPaymentMethod = PaymentMethod.TUNAI,
            amountPaidInput = "150000",
        )

        composeRule.setContent {
            DagaraTheme {
                CashierPaymentScreen(
                    name = "Andi",
                    role = "kasir",
                    state = sampleState,
                    snackbarHostState = remember { SnackbarHostState() },
                    onCustomerSearchChanged = {},
                    onSelectCustomer = {},
                    onClearCustomer = {},
                    onUseCustomerName = {},
                    onSelectPayment = {},
                    onAmountPaidChanged = {},
                    onTransactionDiscountChanged = {},
                    onOpenHoldCartDialog = { holdClicks++ },
                    onCheckout = { checkoutClicks++ },
                    onBackToCart = {},
                )
            }
        }

        composeRule.onNodeWithText("Ringkasan tagihan").assertIsDisplayed()
        composeRule.onNodeWithText("Semen Tiga Roda 50kg").assertIsDisplayed()
        composeRule.onNodeWithTag("payment-tablet-hold-button").assertIsDisplayed().performClick()
        assertEquals(1, holdClicks)
        composeRule.onNodeWithTag("payment-submit-button").assertIsDisplayed().performClick()
        assertEquals(1, checkoutClicks)
    }

    private fun posStateWithCartItem(): CheckoutUiState {
        val product = Product(
            productId = "prod-1",
            name = "Semen Tiga Roda 50kg",
            unitPrice = BigDecimal("72000"),
            sku = "SMN-50",
            unitName = "sak",
            categoryName = "Semen",
            stockQty = BigDecimal("40"),
        )
        val cartItem = CartItem(
            productId = product.productId,
            productName = product.name,
            unitPrice = product.unitPrice,
            quantity = 2,
            sku = product.sku,
            unitName = product.unitName,
        )
        return CheckoutUiState(
            products = listOf(product),
            cartItems = listOf(cartItem),
            subtotal = BigDecimal("144000"),
            finalTotal = BigDecimal("144000"),
            hasActiveCashSession = true,
            isCashSessionLoading = false,
        )
    }
}
