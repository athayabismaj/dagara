package id.dagara.app.ui.checkout

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import id.dagara.app.ui.theme.TbterminalappTheme
import java.math.BigDecimal
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class PosNoActiveSessionBannerUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun cashierPosScreen_showsNoticeAndNavigatesToKas_whenNoSessionAndNotLoading() {
        var navigatedToKasCount = 0

        composeRule.setContent {
            TbterminalappTheme {
                CashierPosScreen(
                    state = CheckoutUiState(
                        isCashSessionLoading = false,
                        hasActiveCashSession = false,
                        canOpenCashSession = true,
                    ),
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
                    onCashSessionClick = { navigatedToKasCount++ },
                )
            }
        }

        composeRule.onNodeWithTag("pos-no-cash-session-scrim").assertIsDisplayed()
        composeRule.onNodeWithTag("pos-no-cash-session-banner").assertIsDisplayed()
        composeRule.onNodeWithText("Shift kasir belum dibuka").assertIsDisplayed()
        composeRule.onNodeWithText("Buka shift untuk mulai transaksi.").assertIsDisplayed()

        val scrimBounds = composeRule.onNodeWithTag("pos-no-cash-session-scrim").getBoundsInRoot()
        val bannerBounds = composeRule.onNodeWithTag("pos-no-cash-session-banner").getBoundsInRoot()
        val scrimCenterX = (scrimBounds.left.value + scrimBounds.right.value) / 2f
        val scrimCenterY = (scrimBounds.top.value + scrimBounds.bottom.value) / 2f
        val bannerCenterX = (bannerBounds.left.value + bannerBounds.right.value) / 2f
        val bannerCenterY = (bannerBounds.top.value + bannerBounds.bottom.value) / 2f
        val topMargin = bannerBounds.top.value - scrimBounds.top.value
        val bottomMargin = scrimBounds.bottom.value - bannerBounds.bottom.value
        assertTrue(
            "Expected popup horizontally centered (scrim=$scrimCenterX, banner=$bannerCenterX)",
            abs(bannerCenterX - scrimCenterX) <= 2f
        )
        assertTrue(
            "Expected popup vertically centered (scrim=$scrimCenterY, banner=$bannerCenterY)",
            abs(bannerCenterY - scrimCenterY) <= 2f
        )
        assertTrue(
            "Expected popup not pinned to top (topMargin=$topMargin, bottomMargin=$bottomMargin)",
            topMargin > 64f && abs(topMargin - bottomMargin) <= 2f
        )

        composeRule.onNodeWithTag("pos-open-cash-session-nav-button").assertIsDisplayed().performClick()
        assertEquals(1, navigatedToKasCount)
        composeRule.onNodeWithText("Buka Shift & Mulai Transaksi").assertDoesNotExist()
    }

    @Test
    fun cashierPosScreen_allowsReadOnlyCatalogVisibility_whileBlockingCartAndCheckoutActions() {
        var productClicks = 0
        val sampleProduct = Product(
            productId = "prod-read-only",
            name = "Cat Tembok 5Kg",
            unitPrice = BigDecimal("125000"),
            sku = "CAT-05",
            unitName = "Pail",
            categoryName = "Cat",
            stockQty = BigDecimal("12"),
        )

        composeRule.setContent {
            TbterminalappTheme {
                CashierPosScreen(
                    state = CheckoutUiState(
                        products = listOf(sampleProduct),
                        isCashSessionLoading = false,
                        hasActiveCashSession = false,
                        canOpenCashSession = true,
                    ),
                    onSearchChanged = {},
                    onRefreshProducts = {},
                    onProductClick = { productClicks++ },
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

        composeRule.onNodeWithTag("pos-no-cash-session-scrim").assertIsDisplayed()
        composeRule.onNodeWithTag("pos-no-cash-session-banner").assertIsDisplayed()
        composeRule.onNodeWithText("Cat Tembok 5Kg").assertIsDisplayed().performClick()
        assertEquals(0, productClicks)
    }

    @Test
    fun cashierPosScreen_hidesNoSessionNotice_whileLoadingOrSessionActive() {
        composeRule.setContent {
            TbterminalappTheme {
                CashierPosScreen(
                    state = CheckoutUiState(
                        isCashSessionLoading = true,
                        hasActiveCashSession = false,
                        canOpenCashSession = true,
                    ),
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

        composeRule.onNodeWithTag("pos-no-cash-session-scrim").assertDoesNotExist()
        composeRule.onNodeWithTag("pos-no-cash-session-banner").assertDoesNotExist()
    }

    @Test
    fun cashierPosScreen_blocksProductAndPayClicks_whenNoActiveSessionEvenDuringLoading() {
        var productClicks = 0
        var navigateToCartClicks = 0
        val sampleProduct = Product(
            productId = "prod-1",
            name = "Semen Tiga Roda",
            unitPrice = BigDecimal("70000"),
            sku = "SMN-50",
            unitName = "Sak",
            categoryName = "Semen",
            stockQty = BigDecimal("40"),
        )
        val leftoverCart = listOf(
            CartItem(
                productId = "prod-1",
                productName = "Semen Tiga Roda",
                unitPrice = BigDecimal("70000"),
                quantity = 1,
                sku = "SMN-50",
                unitName = "Sak",
            )
        )

        composeRule.setContent {
            TbterminalappTheme {
                CashierPosScreen(
                    state = CheckoutUiState(
                        products = listOf(sampleProduct),
                        cartItems = leftoverCart,
                        subtotal = BigDecimal("70000"),
                        finalTotal = BigDecimal("70000"),
                        isCashSessionLoading = true,
                        hasActiveCashSession = false,
                        canOpenCashSession = true,
                    ),
                    onSearchChanged = {},
                    onRefreshProducts = {},
                    onProductClick = { productClicks++ },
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
                )
            }
        }

        composeRule.onNodeWithTag("pos-no-cash-session-scrim").assertDoesNotExist()
        composeRule.onNodeWithTag("pos-no-cash-session-banner").assertDoesNotExist()
        composeRule.onNodeWithText("Semen Tiga Roda").performClick()
        composeRule.onNodeWithTag("pos-bottom-cart-dock").performClick()
        assertEquals(0, productClicks)
        assertEquals(0, navigateToCartClicks)
    }

    @Test
    fun cashierPosScreen_showsPrinterNotConnectedInfoDialog_whenPrinterIconTapped() {
        var openSettingsClicks = 0
        composeRule.setContent {
            TbterminalappTheme {
                CashierPosScreen(
                    state = CheckoutUiState(
                        isCashSessionLoading = false,
                        hasActiveCashSession = true,
                    ),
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
                    onPrinterClick = { openSettingsClicks++ },
                )
            }
        }

        composeRule.onNodeWithContentDescription("Printer belum terhubung").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("pos-printer-info-dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Printer belum terhubung").assertIsDisplayed()
        composeRule.onNodeWithTag("pos-printer-info-settings-btn").assertIsDisplayed().performClick()
        assertEquals(1, openSettingsClicks)
        composeRule.onNodeWithTag("pos-printer-info-dialog").assertDoesNotExist()
    }
}
