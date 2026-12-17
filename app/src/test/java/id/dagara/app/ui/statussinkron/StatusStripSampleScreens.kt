package id.dagara.app.ui.statussinkron

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import id.dagara.app.ui.cashier.sync.CashierSyncScreen
import id.dagara.app.ui.cashier.sync.CashierSyncUiState
import id.dagara.app.ui.checkout.ActiveCashSessionUi
import id.dagara.app.ui.checkout.CartItem
import id.dagara.app.ui.checkout.CashierCartScreen
import id.dagara.app.ui.checkout.CashierPaymentScreen
import id.dagara.app.ui.checkout.CashierPosScreen
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.Product
import id.dagara.app.ui.dashboard.cashier.CashierDashboardShell
import id.dagara.app.ui.dashboard.cashier.CashierDestination
import id.dagara.app.ui.dashboard.cashier.CashierMenuScreen
import id.dagara.app.ui.dashboard.owner.DashboardNavDestination
import id.dagara.app.ui.dashboard.owner.KeuanganScreen
import id.dagara.app.ui.dashboard.owner.OwnerBerandaShell
import id.dagara.app.ui.dashboard.owner.OwnerSidebarActiveItem
import id.dagara.app.ui.dashboard.owner.TransaksiScreen
import id.dagara.app.ui.dashboard.owner.TransaksiTab
import id.dagara.app.ui.dashboard.owner.sampleReferenceKeuanganState
import id.dagara.app.ui.dashboard.owner.sampleReferenceTransaksiState
import id.dagara.app.ui.produk.ProdukScreen
import id.dagara.app.ui.produk.sampleProdukUiState
import id.dagara.app.ui.settings.ProfileScreen
import id.dagara.app.ui.settings.ProfileScreenUiModel
import id.dagara.app.ui.sync.SyncCenterScreen
import id.dagara.app.ui.sync.sampleOwnerSyncState
import java.math.BigDecimal

/** Layar asli (stateless) yang punya penanganan status bar sendiri, untuk uji strip Offline. */
internal enum class StripSampleScreen {
    BERANDA, PRODUK, PROFIL, TRANSAKSI, KEUANGAN, MENU_KASIR, POS, KERANJANG, PEMBAYARAN, SINKRONISASI_PEMILIK,
    SINKRONISASI_KASIR,
}

private val sampleProducts = listOf(
    Product(productId = "P01", name = "Semen Gresik PPC 40kg", unitPrice = BigDecimal("65000"), sku = "SMN-40", unitName = "Sak", categoryName = "Semen", stockQty = BigDecimal("150")),
    Product(productId = "P02", name = "Besi Beton Polos 10mm SNI", unitPrice = BigDecimal("72000"), sku = "BSI-10", unitName = "Btg", categoryName = "Besi", stockQty = BigDecimal("4")),
    Product(productId = "P03", name = "Cat Tembok Avitex White 5kg", unitPrice = BigDecimal("115000"), sku = "CAT-05", unitName = "Pail", categoryName = "Cat", stockQty = BigDecimal("30")),
    Product(productId = "P04", name = "Paku Kayu 5cm (2 Inci)", unitPrice = BigDecimal("18000"), sku = "PKU-05", unitName = "Kg", categoryName = "Alat", stockQty = BigDecimal("200")),
)

private val sampleCart = listOf(
    CartItem(productId = "P01", productName = "Semen Gresik PPC 40kg", unitPrice = BigDecimal("65000"), quantity = 2, sku = "SMN-40", unitName = "Sak"),
    CartItem(productId = "P04", productName = "Paku Kayu 5cm (2 Inci)", unitPrice = BigDecimal("18000"), quantity = 1, sku = "PKU-05", unitName = "Kg"),
)

internal fun sampleCheckoutState() = CheckoutUiState(
    products = sampleProducts,
    productTotal = 128,
    cartItems = sampleCart,
    subtotal = BigDecimal("148000"),
    finalTotal = BigDecimal("148000"),
    hasActiveCashSession = true,
    activeCashSession = ActiveCashSessionUi(
        serverId = "sess-1",
        cashierUserId = "usr-1",
        openedAt = "2026-12-07T08:00:00+07:00",
        startingCash = BigDecimal("500000"),
        status = "OPEN",
    ),
)

@Composable
internal fun StripSampleScreenContent(screen: StripSampleScreen, isTablet: Boolean) {
    when (screen) {
        StripSampleScreen.BERANDA -> OwnerBerandaShell(
            userName = "Hendra",
            role = "OWNER",
            storeName = "Toko Barokah Jaya",
            activeSidebarItem = OwnerSidebarActiveItem.BERANDA,
            activeBottomTab = DashboardNavDestination.BERANDA,
            headerTitle = "Beranda",
            headerSubtitleTablet = null,
            isScrolled = false,
            showCollapsedTitleOnPhone = false,
            isPrinterConfigured = true,
            hasUnreadNotifications = false,
            showPrimaryAddAction = true,
            isLandscapeSidebarCollapsed = false,
            onToggleLandscapeSidebarCollapsed = {},
            onAddClick = {},
            onSwitchTenant = null,
            onSelectPrimaryTab = {},
            onSettingsClick = {},
            onLockScreenClick = null,
            onProfileClick = {},
            onLogoutConfirm = {},
        ) { _, _ -> Box(Modifier.fillMaxSize()) }
        StripSampleScreen.PRODUK -> ProdukScreen(state = sampleProdukUiState(), onAction = {})
        StripSampleScreen.PROFIL -> ProfileScreen(
            model = ProfileScreenUiModel(
                userName = "Hendra Wijaya",
                role = "OWNER",
                email = "hendra@usaha.id",
                userId = "OWN-540",
                storeName = "Toko Barokah Jaya",
            ),
            onBack = {},
            onEditProfileClick = {},
            onCopyUserId = {},
            onChangePasswordClick = {},
            onChangePinClick = {},
            onLogoutClick = {},
            showOwnerSidebar = isTablet,
        )
        StripSampleScreen.TRANSAKSI -> TransaksiScreen(
            state = sampleReferenceTransaksiState(TransaksiTab.PENJUALAN, isTablet = isTablet),
            onTabChange = {},
            onToggleHidden = {},
            onPrimaryAction = {},
            onSeeHistory = {},
            onItemClick = {},
            onNavSelect = {},
        )
        StripSampleScreen.KEUANGAN -> KeuanganScreen(
            state = sampleReferenceKeuanganState(),
            onToggleHidden = {},
            onActionClick = {},
            onNavSelect = {},
        )
        StripSampleScreen.MENU_KASIR -> CashierMenuScreen(name = "Andi Pratama", role = "KASIR", onLogout = {})
        StripSampleScreen.POS -> CashierShell(CashierDestination.Pos, showHeader = false, showBottomBar = true) { modifier ->
            CashierPosScreen(
                state = sampleCheckoutState(),
                cashierName = "Andi",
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
                modifier = modifier,
            )
        }
        StripSampleScreen.KERANJANG -> CashierCartScreen(
            name = "Andi",
            role = "kasir",
            state = sampleCheckoutState(),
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
        StripSampleScreen.PEMBAYARAN -> CashierPaymentScreen(
            name = "Andi",
            role = "kasir",
            state = sampleCheckoutState(),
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
        StripSampleScreen.SINKRONISASI_PEMILIK -> SyncCenterScreen(
            uiState = sampleOwnerSyncState(),
            onRetryItem = {},
            onMarkConflictReviewed = {},
            onRetryAllPending = {},
            onRetryAllFailed = {},
            onDismissMessage = {},
        )
        StripSampleScreen.SINKRONISASI_KASIR -> CashierShell(
            CashierDestination.SyncData,
            showHeader = true,
            showBottomBar = false,
            pageTitle = "Sinkron Data",
        ) { modifier ->
            CashierSyncScreen(
                uiState = CashierSyncUiState(isInitialLoading = false, isServerOnline = true),
                onSyncNowClick = {},
                onRefreshServerStatus = {},
                onDismissFeedback = {},
                modifier = modifier,
            )
        }
    }
}

@Composable
private fun CashierShell(
    destination: CashierDestination,
    showHeader: Boolean,
    showBottomBar: Boolean,
    pageTitle: String? = null,
    content: @Composable (Modifier) -> Unit,
) {
    CashierDashboardShell(
        userName = "Andi",
        role = "kasir",
        activeDestination = destination,
        showHeader = showHeader,
        showBottomBar = showBottomBar,
        pageTitle = pageTitle,
        onBackClick = if (pageTitle != null) ({}) else null,
        onDashboardClick = {},
        onPosClick = {},
        onCashSessionClick = {},
        onTransactionHistoryClick = {},
        onProfileClick = {},
        onSettingsClick = {},
        onLogout = {},
        onLockScreen = {},
        content = content,
    )
}
