package id.dagara.app.ui.checkout

import android.app.Application
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.ui.dashboard.cashier.CashierDashboardShell
import id.dagara.app.ui.dashboard.cashier.CashierDestination
import id.dagara.app.ui.theme.TbterminalappTheme
import java.math.BigDecimal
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
class CashierPosScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val sampleProducts = listOf(
        Product(
            productId = "P01",
            name = "Semen Gresik PPC 40kg",
            unitPrice = BigDecimal("65000"),
            sku = "SMN-40",
            unitName = "Sak",
            categoryName = "Semen",
            stockQty = BigDecimal("150")
        ),
        Product(
            productId = "P02",
            name = "Besi Beton Polos 10mm SNI",
            unitPrice = BigDecimal("72000"),
            sku = "BSI-10",
            unitName = "Btg",
            categoryName = "Besi",
            stockQty = BigDecimal("4")
        ),
        Product(
            productId = "P03",
            name = "Cat Tembok Avitex White 5kg",
            unitPrice = BigDecimal("115000"),
            sku = "CAT-05",
            unitName = "Pail",
            categoryName = "Cat",
            stockQty = BigDecimal("30")
        ),
        Product(
            productId = "P04",
            name = "Thinner Super High Gloss Cobra 1L",
            unitPrice = BigDecimal("32000"),
            sku = "THN-01",
            unitName = "Klg",
            categoryName = "Cat",
            stockQty = BigDecimal("45")
        ),
        Product(
            productId = "P05",
            name = "Paku Kayu 5cm (2 Inci)",
            unitPrice = BigDecimal("18000"),
            sku = "PKU-05",
            unitName = "Kg",
            categoryName = "Alat",
            stockQty = BigDecimal("200")
        ),
        Product(
            productId = "P06",
            name = "Bata Ringan Hebel Standard 10cm",
            unitPrice = BigDecimal("12500"),
            sku = "BTA-10",
            unitName = "Pcs",
            categoryName = "Batu & Bata",
            stockQty = BigDecimal("0")
        ),
    )

    private val sampleCart = listOf(
        CartItem(
            productId = "P01",
            productName = "Semen Gresik PPC 40kg",
            unitPrice = BigDecimal("65000"),
            quantity = 2,
            sku = "SMN-40",
            unitName = "Sak"
        ),
        CartItem(
            productId = "P04",
            productName = "Thinner Super High Gloss Cobra 1L",
            unitPrice = BigDecimal("32000"),
            quantity = 1,
            sku = "THN-01",
            unitName = "Klg"
        ),
    )

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun capturePosPhoneWithCart() {
        val state = CheckoutUiState(
            products = sampleProducts,
            productTotal = 128,
            cartItems = sampleCart,
            subtotal = BigDecimal("162000"),
            finalTotal = BigDecimal("162000"),
            hasActiveCashSession = true,
            activeCashSession = ActiveCashSessionUi(
                serverId = "sess-1",
                cashierUserId = "usr-1",
                openedAt = "2026-12-07T08:00:00+07:00",
                startingCash = BigDecimal("500000"),
                status = "OPEN"
            ),
            heldCarts = listOf(
                HeldCart(
                    note = "Pak Budi",
                    items = sampleCart,
                    subtotal = BigDecimal("162000"),
                    finalTotal = BigDecimal("162000")
                ),
                HeldCart(
                    note = "Proyek Ruko",
                    items = sampleCart,
                    subtotal = BigDecimal("162000"),
                    finalTotal = BigDecimal("162000")
                )
            )
        )
        composeRule.setContent {
            TbterminalappTheme {
                CashierDashboardShell(
                    userName = "Andi",
                    role = "kasir",
                    activeDestination = CashierDestination.Pos,
                    showHeader = false,
                    showBottomBar = true,
                    onDashboardClick = {},
                    onPosClick = {},
                    onCashSessionClick = {},
                    onTransactionHistoryClick = {},
                    onProfileClick = {},
                    onSettingsClick = {},
                    onLogout = {},
                    onLockScreen = {},
                ) { contentModifier ->
                    CashierPosScreen(
                        state = state,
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
                        modifier = contentModifier
                    )
                }
            }
        }
        composeRule.onRoot().captureRoboImage(
            "build/roborazzi/cashier_pos_phone_cart.png",
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun capturePosPhoneSessionClosedOffline() {
        val state = CheckoutUiState(
            products = sampleProducts,
            productTotal = 128,
            cartItems = emptyList(),
            hasActiveCashSession = false,
            canOpenCashSession = true,
            isCashSessionLoading = false
        )
        composeRule.setContent {
            TbterminalappTheme {
                CashierDashboardShell(
                    userName = "Andi",
                    role = "kasir",
                    activeDestination = CashierDestination.Pos,
                    showHeader = false,
                    showBottomBar = true,
                    onDashboardClick = {},
                    onPosClick = {},
                    onCashSessionClick = {},
                    onTransactionHistoryClick = {},
                    onProfileClick = {},
                    onSettingsClick = {},
                    onLogout = {},
                    onLockScreen = {},
                ) { contentModifier ->
                    CashierPosScreen(
                        state = state,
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
                        modifier = contentModifier
                    )
                }
            }
        }
        composeRule.onRoot().captureRoboImage(
            "build/roborazzi/cashier_pos_phone_session_closed.png",
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun capturePosPhoneSearchExpanded() {
        val state = CheckoutUiState(
            products = sampleProducts.filter { it.name.contains("Semen", ignoreCase = true) },
            searchQuery = "Semen",
            productTotal = 128,
            cartItems = sampleCart,
            subtotal = BigDecimal("162000"),
            finalTotal = BigDecimal("162000"),
            hasActiveCashSession = true,
            activeCashSession = ActiveCashSessionUi(
                serverId = "sess-1",
                cashierUserId = "usr-1",
                openedAt = "2026-12-07T08:00:00+07:00",
                startingCash = BigDecimal("500000"),
                status = "OPEN"
            ),
        )
        composeRule.setContent {
            TbterminalappTheme {
                CashierDashboardShell(
                    userName = "Andi",
                    role = "kasir",
                    activeDestination = CashierDestination.Pos,
                    showHeader = false,
                    showBottomBar = true,
                    onDashboardClick = {},
                    onPosClick = {},
                    onCashSessionClick = {},
                    onTransactionHistoryClick = {},
                    onProfileClick = {},
                    onSettingsClick = {},
                    onLogout = {},
                    onLockScreen = {},
                ) { contentModifier ->
                    CashierPosScreen(
                        state = state,
                        cashierName = "Andi",
                        isSearchExpanded = true,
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
                        modifier = contentModifier
                    )
                }
            }
        }
        composeRule.onRoot().captureRoboImage(
            "build/roborazzi/cashier_pos_phone_search_open.png",
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun capturePosPhoneSearchEmpty() {
        val state = CheckoutUiState(
            products = sampleProducts,
            searchQuery = "",
            productTotal = 128,
            cartItems = sampleCart,
            subtotal = BigDecimal("162000"),
            finalTotal = BigDecimal("162000"),
            hasActiveCashSession = true,
            activeCashSession = ActiveCashSessionUi(
                serverId = "sess-1",
                cashierUserId = "usr-1",
                openedAt = "2026-12-07T08:00:00+07:00",
                startingCash = BigDecimal("500000"),
                status = "OPEN"
            ),
        )
        composeRule.setContent {
            TbterminalappTheme {
                CashierDashboardShell(
                    userName = "Andi",
                    role = "kasir",
                    activeDestination = CashierDestination.Pos,
                    showHeader = false,
                    showBottomBar = true,
                    onDashboardClick = {},
                    onPosClick = {},
                    onCashSessionClick = {},
                    onTransactionHistoryClick = {},
                    onProfileClick = {},
                    onSettingsClick = {},
                    onLogout = {},
                    onLockScreen = {},
                ) { contentModifier ->
                    CashierPosScreen(
                        state = state,
                        cashierName = "Andi",
                        isSearchExpanded = true,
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
                        modifier = contentModifier
                    )
                }
            }
        }
        composeRule.onRoot().captureRoboImage(
            "build/roborazzi/cashier_pos_phone_search_empty.png",
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun capturePosTabletSplitWithRail() {
        val state = CheckoutUiState(
            products = sampleProducts,
            productTotal = 128,
            cartItems = sampleCart,
            subtotal = BigDecimal("162000"),
            finalTotal = BigDecimal("162000"),
            hasActiveCashSession = true,
            activeCashSession = ActiveCashSessionUi(
                serverId = "sess-1",
                cashierUserId = "usr-1",
                openedAt = "2026-12-07T08:00:00+07:00",
                startingCash = BigDecimal("500000"),
                status = "OPEN"
            ),
            heldCarts = listOf(
                HeldCart(
                    note = "Pak Budi",
                    items = sampleCart,
                    subtotal = BigDecimal("162000"),
                    finalTotal = BigDecimal("162000")
                )
            )
        )
        composeRule.setContent {
            TbterminalappTheme {
                CashierDashboardShell(
                    userName = "Andi",
                    role = "kasir",
                    activeDestination = CashierDestination.Pos,
                    showHeader = false,
                    showBottomBar = true,
                    onDashboardClick = {},
                    onPosClick = {},
                    onCashSessionClick = {},
                    onTransactionHistoryClick = {},
                    onProfileClick = {},
                    onSettingsClick = {},
                    onLogout = {},
                    onLockScreen = {},
                ) { contentModifier ->
                    CashierPosScreen(
                        state = state,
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
                        modifier = contentModifier
                    )
                }
            }
        }
        composeRule.onRoot().captureRoboImage(
            "build/roborazzi/cashier_pos_tablet_rail.png",
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun capturePosTabletSessionClosed() {
        val state = CheckoutUiState(
            products = sampleProducts,
            productTotal = 128,
            cartItems = emptyList(),
            hasActiveCashSession = false,
            canOpenCashSession = true,
            isCashSessionLoading = false
        )
        composeRule.setContent {
            TbterminalappTheme {
                CashierDashboardShell(
                    userName = "Andi",
                    role = "kasir",
                    activeDestination = CashierDestination.Pos,
                    showHeader = false,
                    showBottomBar = true,
                    onDashboardClick = {},
                    onPosClick = {},
                    onCashSessionClick = {},
                    onTransactionHistoryClick = {},
                    onProfileClick = {},
                    onSettingsClick = {},
                    onLogout = {},
                    onLockScreen = {},
                ) { contentModifier ->
                    CashierPosScreen(
                        state = state,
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
                        modifier = contentModifier
                    )
                }
            }
        }
        composeRule.onRoot().captureRoboImage(
            "build/roborazzi/cashier_pos_tablet_session_closed.png",
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureCartPhone() {
        val state = CheckoutUiState(
            products = sampleProducts,
            cartItems = listOf(
                sampleCart[0].copy(
                    baseUnitName = "Sak",
                    secondaryUnitId = "unit-palet",
                    secondaryUnitName = "Palet",
                    secondaryUnitFactor = BigDecimal("40"),
                    note = "Kirim pagi"
                ),
                sampleCart[1],
            ),
            subtotal = BigDecimal("162000"),
            finalTotal = BigDecimal("162000"),
            hasActiveCashSession = true,
            heldCarts = listOf(
                HeldCart(
                    note = "Pak Budi",
                    items = sampleCart,
                    subtotal = BigDecimal("162000"),
                    finalTotal = BigDecimal("162000")
                )
            )
        )
        composeRule.setContent {
            TbterminalappTheme {
                CashierCartScreen(
                    name = "Andi",
                    role = "kasir",
                    state = state,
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
        composeRule.onRoot().captureRoboImage(
            "build/roborazzi/cashier_cart_phone.png",
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun capturePaymentPhone() {
        val state = CheckoutUiState(
            products = sampleProducts,
            cartItems = sampleCart,
            subtotal = BigDecimal("162000"),
            finalTotal = BigDecimal("162000"),
            selectedPaymentMethod = PaymentMethod.TUNAI,
            amountPaidInput = "200000",
            hasActiveCashSession = true,
        )
        composeRule.setContent {
            TbterminalappTheme {
                CashierPaymentScreen(
                    name = "Andi",
                    role = "kasir",
                    state = state,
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
        composeRule.onRoot().captureRoboImage(
            "build/roborazzi/cashier_payment_phone.png",
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun capturePaymentTablet() {
        val state = CheckoutUiState(
            products = sampleProducts,
            cartItems = sampleCart,
            subtotal = BigDecimal("162000"),
            finalTotal = BigDecimal("162000"),
            selectedPaymentMethod = PaymentMethod.TUNAI,
            amountPaidInput = "200000",
            hasActiveCashSession = true,
        )
        composeRule.setContent {
            TbterminalappTheme {
                CashierPaymentScreen(
                    name = "Andi",
                    role = "kasir",
                    state = state,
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
        composeRule.onRoot().captureRoboImage(
            "build/roborazzi/cashier_payment_tablet.png",
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }
}
