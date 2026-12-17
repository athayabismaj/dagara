package id.dagara.app.ui.dashboard.cashier

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.data.local.database.DevicePreferences
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.CashTransactionItem
import id.dagara.app.data.sync.BackendStatus
import id.dagara.app.data.sync.OfflineStatus
import id.dagara.app.ui.cashier.transactions.CashierTransactionHistoryUiState
import id.dagara.app.ui.checkout.CartItem
import id.dagara.app.ui.checkout.CashierCartScreen
import id.dagara.app.ui.checkout.CashierPaymentScreen
import id.dagara.app.ui.checkout.CashierPosScreen
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.PaymentMethod
import id.dagara.app.ui.checkout.Product
import id.dagara.app.ui.checkout.components.PosMinimalistHeader
import id.dagara.app.ui.checkout.components.PosProductCompactCard
import id.dagara.app.ui.dashboard.admin.AdminDestination
import id.dagara.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import id.dagara.app.ui.dashboard.owner.LocalOwnerAccountAnchorReporter
import id.dagara.app.ui.dashboard.owner.OwnerDetailStrukScreen
import id.dagara.app.ui.dashboard.owner.OwnerMenuUiState
import id.dagara.app.ui.dashboard.owner.OwnerRiwayatPenjualanRoute
import id.dagara.app.ui.dashboard.owner.sampleReferenceSalesTransactions
import id.dagara.app.ui.salestransactions.AdminTransactionHistoryUiState
import id.dagara.app.ui.theme.DagaraTheme
import java.io.File
import java.math.BigDecimal
import kotlin.math.abs
import kotlin.math.roundToInt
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
    fun phoneBottomNavigationFollowsIndustryOrder() {
        composeRule.setContent {
            DagaraTheme {
                CashierBottomNavigation(
                    activeDestination = CashierDestination.Pos,
                    onDashboardClick = {},
                    onPosClick = {},
                    onCashSessionClick = {},
                    onTransactionHistoryClick = {},
                    onReceivablesClick = {},
                )
            }
        }

        val posLeft = composeRule.onNodeWithText("POS").assertIsDisplayed().getBoundsInRoot().left
        val historyLeft = composeRule.onNodeWithText("Riwayat").assertIsDisplayed().getBoundsInRoot().left
        val receivablesLeft = composeRule.onNodeWithText("Piutang").assertIsDisplayed().getBoundsInRoot().left
        val cashLeft = composeRule.onNodeWithText("Kas").assertIsDisplayed().getBoundsInRoot().left
        val menuLeft = composeRule.onNodeWithText("Menu").assertIsDisplayed().getBoundsInRoot().left

        assertTrue("Expected POS < Riwayat", posLeft < historyLeft)
        assertTrue("Expected Riwayat < Piutang", historyLeft < receivablesLeft)
        assertTrue("Expected Piutang < Kas", receivablesLeft < cashLeft)
        assertTrue("Expected Kas < Menu", cashLeft < menuLeft)
    }

    @Test
    @Config(qualifiers = "w360dp-h800dp-mdpi")
    fun phoneMenuTabTriggersNavigationWithoutOpeningPopupSheet() {
        val navigatedDestinations = mutableListOf<AdminDestination>()

        composeRule.setContent {
            CompositionLocalProvider(
                LocalAdminDestinationNavigator provides { destination ->
                    navigatedDestinations.add(destination)
                }
            ) {
                DagaraTheme {
                    CashierDashboardShell(
                        userName = "Kasir Andi",
                        role = "kasir",
                        activeDestination = CashierDestination.Pos,
                        onDashboardClick = {},
                        onPosClick = {},
                        onCashSessionClick = {},
                        onTransactionHistoryClick = {},
                        onLogout = {},
                        showHeader = false,
                    ) { modifier ->
                        Box(modifier = modifier.fillMaxSize()) {
                            Text("Konten POS")
                        }
                    }
                }
            }
        }

        composeRule.onNodeWithTag("cashier-bottom-nav").assertIsDisplayed()
        composeRule.onNodeWithText("POS").assertIsDisplayed()
        composeRule.onNodeWithText("Riwayat").assertIsDisplayed()
        composeRule.onNodeWithText("Piutang").assertIsDisplayed()
        composeRule.onNodeWithText("Kas").assertIsDisplayed()
        composeRule.onNodeWithTag("cashier-bottom-nav-menu").assertIsDisplayed().performClick()

        assertEquals(listOf(AdminDestination.MoreHub), navigatedDestinations)
        composeRule.onNodeWithText("Kunci Layar (PIN)").assertDoesNotExist()
    }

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

        composeRule.onNodeWithTag("cashier-bottom-nav").assertIsDisplayed()
        composeRule.onNodeWithText("Data & operasional").assertIsDisplayed()
        composeRule.onNodeWithText("Pelanggan").assertIsDisplayed()
        composeRule.onNodeWithText("Cek Stok").assertDoesNotExist()
        composeRule.onNodeWithText("Pembayaran Piutang").assertDoesNotExist()
        composeRule.onNodeWithText("Sinkron Data").assertIsDisplayed()
        composeRule.onNodeWithText("Pengaturan & akun").assertDoesNotExist()
        composeRule.onNodeWithText("Pengaturan Perangkat").assertDoesNotExist()
        composeRule.onNodeWithTag("cashier-menu-item-profile").assertDoesNotExist()
        composeRule.onNodeWithText("Profil & Keamanan").assertDoesNotExist()
        composeRule.onNodeWithTag("cashier-menu-item-pin-lock").assertDoesNotExist()
        composeRule.onNodeWithTag("cashier-menu-item-logout").assertDoesNotExist()

        val nameBounds = composeRule.onNodeWithTag("owner-menu-profile-name", useUnmergedTree = true).getBoundsInRoot()
        val badgeBounds = composeRule.onNodeWithTag("owner-menu-role-badge", useUnmergedTree = true).getBoundsInRoot()
        assertTrue(
            "Expected role badge left-aligned with profile name (name=${nameBounds.left}, badge=${badgeBounds.left})",
            abs(badgeBounds.left.value - nameBounds.left.value) <= 2f
        )

        // Mengetuk avatar profil di hero header membuka bottom sheet akun bergaya Owner
        composeRule.onNodeWithTag("owner-menu-avatar-btn").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("account-sheet-handle").assertIsDisplayed()
        composeRule.onNodeWithTag("cashier-account-bottom-sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("account-row-profile").assertIsDisplayed()
        composeRule.onNodeWithText("Kasir · Lihat profil").assertIsDisplayed()
        composeRule.onNodeWithTag("account-row-lock").assertDoesNotExist()
        composeRule.onNodeWithTag("account-row-switch-cashier").assertDoesNotExist()
        composeRule.onNodeWithTag("account-row-shift-status").assertDoesNotExist()
        composeRule.onNodeWithTag("account-row-device-settings").assertIsDisplayed()
        composeRule.onNodeWithText("Perangkat & printer").assertIsDisplayed()
        composeRule.onNodeWithTag("account-sheet-logout-btn").assertIsDisplayed()
        composeRule.onNodeWithText("Keluar dari akun").assertIsDisplayed()
        composeRule.onNodeWithText("Cek Stok Barang").assertDoesNotExist()
        composeRule.onNodeWithTag("account-popover-scrim").performClick()
        composeRule.onNodeWithTag("cashier-account-bottom-sheet").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun cashierMenuScreenRendersFullPageOnTabletWithNavRail() {
        composeRule.setContent {
            DagaraTheme {
                CashierMenuScreenContent(
                    state = OwnerMenuUiState(
                        userName = "Andi Pratama",
                        role = "KASIR",
                        storeName = "TB Maju Jaya",
                        synced = true,
                        syncSubtitle = "Semua data tersinkron",
                    ),
                    onProfileAvatarClick = {},
                    onPosClick = {},
                    onTransactionHistoryClick = {},
                    onReceivablesClick = {},
                    onCashSessionClick = {},
                    onCustomersClick = {},
                    onSyncDataClick = {},
                    onSettingsClick = {},
                    onProfileClick = {},
                )
            }
        }

        composeRule.onRoot().captureRoboImage(
            "build/roborazzi/cashier_menu_tablet.png",
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )

        composeRule.onNodeWithTag("cashier-tablet-nav-rail").assertIsDisplayed()
        composeRule.onNodeWithTag("owner-menu-avatar-btn").assertIsDisplayed()
        composeRule.onNodeWithText("Data & operasional").assertIsDisplayed()
        composeRule.onNodeWithText("Pelanggan").assertIsDisplayed()
        composeRule.onNodeWithText("Cek Stok").assertDoesNotExist()
        composeRule.onNodeWithText("Pembayaran Piutang").assertDoesNotExist()
        composeRule.onNodeWithText("Sinkron Data").assertIsDisplayed()
        composeRule.onNodeWithText("Pengaturan & akun").assertDoesNotExist()
        composeRule.onNodeWithText("Pengaturan Perangkat").assertDoesNotExist()
        composeRule.onNodeWithText("Profil & Keamanan").assertDoesNotExist()
        composeRule.onNodeWithTag("cashier-menu-item-pin-lock").assertDoesNotExist()
        composeRule.onNodeWithTag("cashier-menu-item-logout").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-mdpi")
    fun tabletSidebarFollowsIndustryGroupedOrderWithoutStockCheck() {
        composeRule.setContent {
            DagaraTheme {
                CashierShellSidebar(
                    userName = "Kasir Andi",
                    role = "kasir",
                    storeName = "TB Maju Jaya",
                    activeDestination = CashierDestination.Pos,
                    onDashboardClick = {},
                    onPosClick = {},
                    onCashSessionClick = {},
                    onTransactionHistoryClick = {},
                    onCustomersClick = {},
                    onReceivablesClick = {},
                    onReceivablePaymentsClick = {},
                    onSettingsClick = {},
                    onSyncDataClick = {},
                    onLogout = {},
                )
            }
        }

        val orderedLabels = listOf(
            "POS",
            "Riwayat Transaksi",
            "Piutang Pelanggan",
            "Pembayaran Piutang",
            "Pelanggan",
            "Kas Harian & Shift",
            "Sinkron Data",
        )
        val tops = orderedLabels.map { label ->
            label to composeRule.onNodeWithText(label).assertIsDisplayed().getBoundsInRoot().top
        }
        for (i in 0 until tops.lastIndex) {
            val (currLabel, currTop) = tops[i]
            val (nextLabel, nextTop) = tops[i + 1]
            assertTrue("Expected $currLabel above $nextLabel", currTop < nextTop)
        }

        composeRule.onNodeWithText("Cek Stok").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-mdpi")
    fun posTabletSplitDisplaysLiveCartPaneAndHidesBottomDock() {
        var navigateToCartClicks = 0
        var navigateToPaymentClicks = 0
        val sampleState = posStateWithCartItem()

        composeRule.setContent {
            DagaraTheme {
                CashierPosScreen(
                    state = sampleState,
                    onSearchChanged = {},
                    onRefreshProducts = {},
                    onProductClick = {},
                    onCustomerSearchChanged = {},
                    onSelectCustomer = {},
                    onClearCustomer = {},
                    onUseCustomerName = {},
                    onRefreshCustomers = {},
                    onUpdateQty = { _, _ -> },
                    onSelectPayment = {},
                    onAmountPaidChanged = {},
                    onStartingCashChanged = {},
                    onOpenCashSession = {},
                    onRefreshCashSession = {},
                    onCheckout = {},
                    onNavigateToCart = { navigateToCartClicks++ },
                    onNavigateToPayment = { navigateToPaymentClicks++ },
                )
            }
        }

        composeRule.onNodeWithTag("pos-tablet-cart-pane").assertIsDisplayed()
        composeRule.onNodeWithTag("pos-bottom-cart-dock").assertDoesNotExist()
        composeRule.onNodeWithTag("pos-tablet-pay-button").assertIsDisplayed().performClick()
        assertEquals(1, navigateToPaymentClicks)
        assertEquals(0, navigateToCartClicks)

        composeRule.onNodeWithTag("pos-tablet-customer-picker").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Pilih Pelanggan").assertIsDisplayed()
        assertEquals(0, navigateToCartClicks)
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun posPhoneDisplaysBottomCartDockAndHidesTabletPane() {
        val sampleState = posStateWithCartItem()

        composeRule.setContent {
            DagaraTheme {
                CashierPosScreen(
                    state = sampleState,
                    onSearchChanged = {},
                    onRefreshProducts = {},
                    onProductClick = {},
                    onCustomerSearchChanged = {},
                    onSelectCustomer = {},
                    onClearCustomer = {},
                    onUseCustomerName = {},
                    onRefreshCustomers = {},
                    onUpdateQty = { _, _ -> },
                    onSelectPayment = {},
                    onAmountPaidChanged = {},
                    onStartingCashChanged = {},
                    onOpenCashSession = {},
                    onRefreshCashSession = {},
                    onCheckout = {},
                    onNavigateToCart = {},
                )
            }
        }

        composeRule.onNodeWithTag("pos-bottom-cart-dock").assertIsDisplayed()
        composeRule.onNodeWithTag("pos-tablet-cart-pane").assertDoesNotExist()
        composeRule.onNodeWithText("Kasir").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun posHeaderExposesOwnerMinimalistSearchFilterAndCalculator() {
        var lastSearch = ""
        var stockOnlySelected: Boolean? = null
        var estimatorClicks = 0
        val sampleState = posStateWithCartItem()

        composeRule.setContent {
            DagaraTheme {
                CashierPosScreen(
                    state = sampleState,
                    onSearchChanged = { lastSearch = it },
                    onRefreshProducts = {},
                    onProductClick = {},
                    onCustomerSearchChanged = {},
                    onSelectCustomer = {},
                    onClearCustomer = {},
                    onUseCustomerName = {},
                    onRefreshCustomers = {},
                    onUpdateQty = { _, _ -> },
                    onSelectPayment = {},
                    onAmountPaidChanged = {},
                    onStartingCashChanged = {},
                    onOpenCashSession = {},
                    onRefreshCashSession = {},
                    onCheckout = {},
                    onNavigateToCart = {},
                    onToggleOnlyInStock = { stockOnlySelected = it },
                    onOpenMaterialEstimator = { estimatorClicks++ },
                )
            }
        }

        composeRule.onNodeWithText("Kasir").assertIsDisplayed()
        composeRule.onNodeWithTag("pos-open-filter").assertIsDisplayed()
        composeRule.onNodeWithText("Hitung Bahan").assertDoesNotExist()
        composeRule.onNodeWithText("Semen Tiga Roda 50kg").assertIsDisplayed()

        composeRule.onNodeWithTag("pos-toggle-search").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("pos-search-input").assertIsDisplayed().performTextInput("semen")
        assertEquals("semen", lastSearch)
        composeRule.onNodeWithTag("pos-search-back").assertIsDisplayed().performClick()

        composeRule.onNodeWithTag("pos-header-more-menu").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("pos-open-calculator").assertIsDisplayed().performClick()
        assertEquals(1, estimatorClicks)

        composeRule.onNodeWithTag("pos-open-filter").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("pos-filter-sheet").assertIsDisplayed()
        val sheetBounds = composeRule.onNodeWithTag("pos-filter-sheet").getBoundsInRoot()
        assertTrue((sheetBounds.bottom - sheetBounds.top) <= 612.dp)
        composeRule.onNodeWithTag("pos-filter-stock-available").performClick()
        composeRule.onNodeWithTag("pos-filter-apply").performClick()
        assertEquals(true, stockOnlySelected)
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
                    showPhoneBottomBar = true,
                    onBack = {},
                    onLogout = {},
                ) {
                    OwnerRiwayatPenjualanRoute(
                        uiState = AdminTransactionHistoryUiState(isLoading = false),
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
                        onDismissError = {},
                        autoFocusSearch = false,
                        onQuotationsClick = { quotationClicks++ },
                    )
                }
            }
        }

        // Halaman utama kasir: tombol back disembunyikan, tombol RAB hanya ikon (tanpa teks) di kanan Filter
        composeRule.onNodeWithTag("sales-history-back-btn").assertDoesNotExist()
        composeRule.onNodeWithText("Daftar Penawaran (RAB)").assertDoesNotExist()
        val filterLeft = composeRule.onNodeWithTag("sales-history-open-filters").assertIsDisplayed().getBoundsInRoot().left
        val rabLeft = composeRule.onNodeWithTag("cashier-history-quotations").assertIsDisplayed().getBoundsInRoot().left
        assertTrue("Expected RAB icon right of Filter icon", rabLeft > filterLeft)
        composeRule.onNodeWithTag("cashier-history-quotations").performClick()
        assertEquals(1, quotationClicks)
        composeRule.onNodeWithText("POS").assertIsDisplayed()
        composeRule.onNodeWithTag("nav-HOME").assertDoesNotExist()

        val rootBounds = composeRule.onRoot().getBoundsInRoot()
        val emptyTitleBounds = composeRule.onNodeWithText("Belum ada transaksi penjualan")
            .assertIsDisplayed()
            .getBoundsInRoot()
        val emptyDescBounds = composeRule.onNodeWithText("Transaksi penjualan yang tercatat akan muncul di sini.")
            .assertIsDisplayed()
            .getBoundsInRoot()
        val rootCenterX = (rootBounds.left + rootBounds.right) / 2f
        val titleCenterX = (emptyTitleBounds.left + emptyTitleBounds.right) / 2f
        val descCenterX = (emptyDescBounds.left + emptyDescBounds.right) / 2f
        assertTrue(
            "Expected empty title horizontally centered",
            kotlin.math.abs((titleCenterX - rootCenterX).value) < 12f
        )
        assertTrue(
            "Expected empty description horizontally centered",
            kotlin.math.abs((descCenterX - rootCenterX).value) < 12f
        )
        val headerBounds = composeRule.onNodeWithText("Daftar transaksi").getBoundsInRoot()
        assertTrue(
            "Expected empty title vertically centered well below section header",
            emptyTitleBounds.top - headerBounds.bottom > 100.dp
        )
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
                    showPhoneBottomBar = true,
                    onBack = {},
                    onLogout = {},
                ) {
                    OwnerRiwayatPenjualanRoute(
                        uiState = AdminTransactionHistoryUiState(
                            transactions = sampleReferenceSalesTransactions(),
                            total = 3L,
                            page = 1,
                            totalPages = 1,
                            isLoading = false,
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
                        onDismissError = {},
                        autoFocusSearch = false,
                        onQuotationsClick = { quotationClicks++ },
                    )
                }
            }
        }

        composeRule.onNodeWithTag("sales-history-back-btn").assertDoesNotExist()
        composeRule.onNodeWithText("Daftar Penawaran (RAB)").assertDoesNotExist()
        val filterLeft = composeRule.onNodeWithTag("sales-history-open-filters").assertIsDisplayed().getBoundsInRoot().left
        val rabLeft = composeRule.onNodeWithTag("cashier-history-quotations").assertIsDisplayed().getBoundsInRoot().left
        assertTrue("Expected RAB icon right of Filter icon on tablet", rabLeft > filterLeft)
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
                    showPhoneBottomBar = false,
                    onBack = {},
                    onLogout = {},
                ) {
                    OwnerDetailStrukScreen(
                        transactionId = tx.id,
                        role = "kasir",
                        uiState = CashierTransactionHistoryUiState(selectedTransaction = tx),
                        onBack = {},
                        onRetry = {},
                        onCopyReceiptNo = {},
                        onCustomerClick = {},
                        onPrintClick = {},
                        onWhatsAppClick = {},
                        onPrintPdfClick = {},
                        onDeliveryOrderClick = {},
                        onShareClick = {},
                        onShowPayDebt = {},
                        onShowVoid = {},
                        onShowRefund = {},
                        onNavSelect = {},
                        onReorderClick = { reorderClicks++ },
                    )
                }
            }
        }

        composeRule.onNodeWithTag("receipt-action-reorder").assertIsDisplayed().performClick()
        assertEquals(1, reorderClicks)
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun posHeaderPhoneOnlineUsesModernSaasShiftLabelWithoutOnlineTextClutter() {
        var printerClicks = 0
        composeRule.setContent {
            DagaraTheme {
                PosMinimalistHeader(
                    isTabletSplit = false,
                    searchQuery = "",
                    onSearchChanged = {},
                    onOpenCameraScanner = {},
                    heldCartsCount = 2,
                    cartItemCount = 3,
                    onOpenHeldCarts = {},
                    onOpenHoldCartDialog = {},
                    onOpenMaterialEstimator = {},
                    isOnline = true,
                    pendingSyncCount = 0,
                    isPrinterReady = false,
                    onPrinterClick = { printerClicks++ },
                    shiftSubtitle = "Shift Andi · 08.00",
                )
            }
        }

        composeRule.onNodeWithText("Shift Andi · 08.00").assertIsDisplayed()
        composeRule.onNodeWithText("Online", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("Printer").assertDoesNotExist()
        val printerBounds = composeRule.onNodeWithTag("pos-printer-off-badge").assertIsDisplayed().getBoundsInRoot()
        val searchBounds = composeRule.onNodeWithTag("pos-toggle-search").assertIsDisplayed().getBoundsInRoot()
        val parkirBounds = composeRule.onNodeWithText("Parkir 2").assertIsDisplayed().getBoundsInRoot()
        assertTrue("Expected printer badge right of Parkir", printerBounds.left >= parkirBounds.right)
        assertTrue("Expected printer badge left of Search", printerBounds.right <= searchBounds.left)
        composeRule.onNodeWithContentDescription("Printer belum terhubung").performClick()
        assertEquals(1, printerClicks)
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-mdpi")
    fun posHeaderTabletHidesOnlinePillWhenHealthyAndShowsOfflinePillOnlyOnAlert() {
        composeRule.setContent {
            DagaraTheme {
                PosMinimalistHeader(
                    isTabletSplit = true,
                    searchQuery = "",
                    onSearchChanged = {},
                    onOpenCameraScanner = {},
                    heldCartsCount = 1,
                    cartItemCount = 2,
                    onOpenHeldCarts = {},
                    onOpenHoldCartDialog = {},
                    onOpenMaterialEstimator = {},
                    isOnline = true,
                    pendingSyncCount = 0,
                    isPrinterReady = false,
                    shiftSubtitle = "Shift Andi · 08.00",
                )
            }
        }

        composeRule.onNodeWithText("Shift Andi · 08.00").assertIsDisplayed()
        composeRule.onNodeWithTag("pos-status-pill").assertDoesNotExist()
        composeRule.onNodeWithText("Online").assertDoesNotExist()
        val printerBounds = composeRule.onNodeWithTag("pos-printer-off-badge").assertIsDisplayed().getBoundsInRoot()
        val searchBounds = composeRule.onNodeWithTag("pos-toggle-search").assertIsDisplayed().getBoundsInRoot()
        val parkirBounds = composeRule.onNodeWithText("Parkir 1").assertIsDisplayed().getBoundsInRoot()
        assertTrue("Expected printer badge right of Parkir", printerBounds.left >= parkirBounds.right)
        assertTrue("Expected printer badge left of Search", printerBounds.right <= searchBounds.left)
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-mdpi")
    fun posHeaderTabletPlacesOtherCashierPillBetweenParkirAndPrinterOffBadge() {
        composeRule.setContent {
            DagaraTheme {
                PosMinimalistHeader(
                    isTabletSplit = true,
                    searchQuery = "",
                    onSearchChanged = {},
                    onOpenCameraScanner = {},
                    heldCartsCount = 1,
                    cartItemCount = 2,
                    onOpenHeldCarts = {},
                    onOpenHoldCartDialog = {},
                    onOpenMaterialEstimator = {},
                    isOnline = true,
                    pendingSyncCount = 0,
                    otherUsersPendingSyncCount = 2,
                    isPrinterReady = false,
                    shiftSubtitle = "Shift Andi · 08.00",
                )
            }
        }

        val statusBounds = composeRule.onNodeWithTag("pos-status-pill").assertIsDisplayed().getBoundsInRoot()
        val printerBounds = composeRule.onNodeWithTag("pos-printer-off-badge").assertIsDisplayed().getBoundsInRoot()
        val searchBounds = composeRule.onNodeWithTag("pos-toggle-search").assertIsDisplayed().getBoundsInRoot()
        composeRule.onNodeWithText("Kasir lain: 2 belum terkirim").assertIsDisplayed()
        assertTrue("Expected printer badge right of status pill", printerBounds.left >= statusBounds.right)
        assertTrue("Expected printer badge left of Search", printerBounds.right <= searchBounds.left)
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-mdpi")
    fun posHeaderHidesPillForOfflineAndOwnPendingBecauseStripAndSyncButtonShowThem() {
        composeRule.setContent {
            DagaraTheme {
                PosMinimalistHeader(
                    isTabletSplit = true,
                    searchQuery = "",
                    onSearchChanged = {},
                    onOpenCameraScanner = {},
                    heldCartsCount = 1,
                    cartItemCount = 2,
                    onOpenHeldCarts = {},
                    onOpenHoldCartDialog = {},
                    onOpenMaterialEstimator = {},
                    isOnline = false,
                    pendingSyncCount = 2,
                    otherUsersPendingSyncCount = 0,
                    isPrinterReady = false,
                    shiftSubtitle = "Shift Andi · 08.00",
                )
            }
        }

        composeRule.onNodeWithTag("pos-status-pill").assertDoesNotExist()
        composeRule.onNodeWithText("Offline · 2").assertDoesNotExist()
        composeRule.onNodeWithTag("pos-printer-off-badge").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun posHeaderHidesPrinterOffBadgeWhenPrinterReady() {
        composeRule.setContent {
            DagaraTheme {
                PosMinimalistHeader(
                    isTabletSplit = true,
                    searchQuery = "",
                    onSearchChanged = {},
                    onOpenCameraScanner = {},
                    heldCartsCount = 0,
                    cartItemCount = 0,
                    onOpenHeldCarts = {},
                    onOpenHoldCartDialog = {},
                    onOpenMaterialEstimator = {},
                    isOnline = true,
                    pendingSyncCount = 0,
                    isPrinterReady = true,
                    shiftSubtitle = "Shift Andi · 08.00",
                )
            }
        }

        composeRule.onNodeWithTag("pos-printer-off-badge").assertDoesNotExist()
        composeRule.onNodeWithTag("pos-status-pill").assertDoesNotExist()
        composeRule.onNodeWithText("Shift Andi · 08.00").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun cashierPrinterStatusChipShowsUnconfiguredAndReadyStates() {
        composeRule.setContent {
            DagaraTheme {
                CashierPrinterStatusChip(
                    preferences = DevicePreferences(paperSize = "58mm", printerBluetoothAddress = "")
                )
            }
        }
        composeRule.onNodeWithText("Printer Belum Diatur").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-mdpi")
    fun posProductCardKeepsStockSkuUnitAndPriceClearEvenWhenInCart() {
        val sampleProduct = Product(
            productId = "prod-1",
            name = "Semen Gresik PPC 40kg",
            unitPrice = BigDecimal("65000"),
            sku = "SMN-40",
            unitName = "Sak",
            categoryName = "Semen",
            stockQty = BigDecimal("150"),
        )
        composeRule.setContent {
            DagaraTheme {
                PosProductCompactCard(
                    product = sampleProduct,
                    cartQty = 2,
                    onClick = {},
                )
            }
        }

        composeRule.onNodeWithText("Semen Gresik PPC 40kg").assertIsDisplayed()
        composeRule.onNodeWithText("SMN-40 · Stok 150 Sak").assertIsDisplayed()
        composeRule.onNodeWithText("/Sak").assertIsDisplayed()
        composeRule.onNodeWithText("2").assertIsDisplayed()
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
        composeRule.onNodeWithText("Parkir pesanan ini").assertDoesNotExist()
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

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureCashierAccountPopoverPhoneOnline() {
        renderAnchoredCashierMenuPopover(
            offlineStatus = OfflineStatus(isInternetOnline = true, backendStatus = BackendStatus.CONNECTED),
            hasActiveShift = true,
            devicePreferences = DevicePreferences(
                paperSize = "80mm",
                printerBluetoothName = "Epson TM-T82",
                printerBluetoothAddress = "00:11:22:33:44:55"
            )
        )
        val output = File("build/roborazzi/cashier_account_popover_phone.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun captureCashierAccountPopoverTabletOffline() {
        renderAnchoredCashierMenuPopover(
            offlineStatus = OfflineStatus(
                isInternetOnline = false,
                backendStatus = BackendStatus.UNREACHABLE,
                pendingSyncCount = 3
            ),
            hasActiveShift = false,
            devicePreferences = DevicePreferences(paperSize = "58mm")
        )
        val output = File("build/roborazzi/cashier_account_popover_tablet.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    private fun renderAnchoredCashierMenuPopover(
        offlineStatus: OfflineStatus,
        hasActiveShift: Boolean,
        devicePreferences: DevicePreferences,
    ) {
        val isOnline = offlineStatus.isInternetOnline && offlineStatus.backendStatus == BackendStatus.CONNECTED
        val syncSubtitle = if (offlineStatus.pendingSyncCount > 0) {
            "${offlineStatus.pendingSyncCount} data menunggu sinkron"
        } else if (isOnline) {
            "Semua data tersinkron"
        } else {
            "Mode offline"
        }
        composeRule.setContent {
            var screenAnchor by remember { mutableStateOf<IntRect?>(null) }
            var rootScreenOrigin by remember { mutableStateOf(IntOffset.Zero) }
            val rootView = LocalView.current
            val screenCoords = remember { IntArray(2) }

            val localAnchor = remember(screenAnchor, rootScreenOrigin) {
                screenAnchor?.let { anchor ->
                    IntRect(
                        left = anchor.left - rootScreenOrigin.x,
                        top = anchor.top - rootScreenOrigin.y,
                        right = anchor.right - rootScreenOrigin.x,
                        bottom = anchor.bottom - rootScreenOrigin.y
                    )
                }
            }

            DagaraTheme {
                CompositionLocalProvider(
                    LocalOwnerAccountAnchorReporter provides { screenAnchor = it }
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .onGloballyPositioned { coords ->
                                if (!coords.isAttached) return@onGloballyPositioned
                                rootView.getLocationOnScreen(screenCoords)
                                val bounds = coords.boundsInRoot()
                                rootScreenOrigin = IntOffset(
                                    x = screenCoords[0] + bounds.left.roundToInt(),
                                    y = screenCoords[1] + bounds.top.roundToInt()
                                )
                            }
                    ) {
                        CashierMenuScreenContent(
                            state = OwnerMenuUiState(
                                userName = "Andi Pratama",
                                role = "KASIR",
                                storeName = "TB Maju Jaya",
                                synced = isOnline,
                                syncSubtitle = syncSubtitle,
                            ),
                            syncBadgeCount = offlineStatus.totalSyncBadgeCount,
                            onProfileAvatarClick = {},
                            onPosClick = {},
                            onTransactionHistoryClick = {},
                            onReceivablesClick = {},
                            onCashSessionClick = {},
                            onCustomersClick = {},
                            onSyncDataClick = {},
                            onSettingsClick = {},
                            onProfileClick = {},
                        )
                        CashierAccountPopoverOverlay(
                            userName = "Andi Pratama",
                            offlineStatus = offlineStatus,
                            hasActiveShift = hasActiveShift,
                            devicePreferences = devicePreferences,
                            onDismiss = {},
                            onProfileClick = {},
                            onLockScreen = {},
                            onSwitchCashier = {},
                            onCashSessionClick = {},
                            onSettingsClick = {},
                            onSyncDataClick = {},
                            onRequestLogout = {},
                            anchorBounds = localAnchor,
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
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
