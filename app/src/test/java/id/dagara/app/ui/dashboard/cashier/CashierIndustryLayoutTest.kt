package id.dagara.app.ui.dashboard.cashier

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.CashTransactionItem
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
}
