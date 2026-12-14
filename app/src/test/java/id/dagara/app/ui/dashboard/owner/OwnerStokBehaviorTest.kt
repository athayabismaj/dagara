package id.dagara.app.ui.dashboard.owner

import android.app.Application
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import id.dagara.app.ui.components.RefreshableContent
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
class OwnerStokBehaviorTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w390dp-h1118dp-mdpi")
    fun phoneLayoutPrivacyMenuCallbacksAndZeroRestockStateWork() {
        var state by mutableStateOf(sampleReferenceStokState())
        var clickedAction: StokActionId? = null
        var clickedNav: DashboardNavDestination? = null
        var profileClicked = 0

        composeRule.setContent {
            TbterminalappTheme {
                StokScreen(
                    state = state,
                    onToggleHidden = { state = state.copy(balanceHidden = !state.balanceHidden) },
                    onActionClick = { clickedAction = it },
                    onNavSelect = { clickedNav = it },
                    onProfile = { profileClicked++ }
                )
            }
        }

        // Hero header and 3-column metrics
        composeRule.onNode(hasText("Stok") and isHeading()).assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard-owner-avatar-btn").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Akun Pemilik Toko, tersinkron").assertIsDisplayed()
        composeRule.onNodeWithTag("owner-sync-dot", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithText("Total nilai aset (HPP)").assertIsDisplayed()
        composeRule.onNodeWithText("3 perlu restok").assertIsDisplayed()
        composeRule.onNodeWithText("Rp 18.640.000").assertIsDisplayed()
        composeRule.onNodeWithText("Katalog aktif").assertIsDisplayed()
        composeRule.onNodeWithText("128 item").assertIsDisplayed()
        composeRule.onNodeWithText("Perlu restok").assertIsDisplayed()
        composeRule.onNodeWithText("3 item").assertIsDisplayed()
        composeRule.onNodeWithText("Status sync").assertIsDisplayed()
        composeRule.onNodeWithText("Tersinkron").assertIsDisplayed()

        // No search or scan buttons on Stok header
        composeRule.onNodeWithContentDescription("Cari produk").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Scan barcode").assertDoesNotExist()

        // Permanent floating pill CTA & touch target checks (inline sheet button removed on phone)
        composeRule.onNodeWithTag("stok-primary-add-product").assertDoesNotExist()
        composeRule.onNodeWithText("Tambah produk").assertIsDisplayed()
        val addBounds = composeRule.onNodeWithTag("stok-floating-cta").getBoundsInRoot()
        assertTrue((addBounds.bottom - addBounds.top) >= 48.dp)

        val eyeBounds = composeRule.onNodeWithTag("owner-dashboard-toggle-privacy").getBoundsInRoot()
        assertTrue((eyeBounds.right - eyeBounds.left) >= 48.dp)
        assertTrue((eyeBounds.bottom - eyeBounds.top) >= 48.dp)

        val avatarBounds = composeRule.onNodeWithTag("dashboard-owner-avatar-btn").getBoundsInRoot()
        assertTrue((avatarBounds.right - avatarBounds.left) >= 48.dp)
        assertTrue((avatarBounds.bottom - avatarBounds.top) >= 48.dp)

        val rowBounds = composeRule.onNodeWithTag("stok-menu-PRODUCTS_STOCK").getBoundsInRoot()
        assertTrue((rowBounds.bottom - rowBounds.top) >= 78.dp)

        val lowStockBounds = composeRule.onNodeWithTag("stok-stat-low-stock").getBoundsInRoot()
        assertTrue((lowStockBounds.bottom - lowStockBounds.top) >= 48.dp)

        // 3 menu group headings & 6 rows
        composeRule.onNodeWithText("Katalog & nilai jual").assertIsDisplayed()
        composeRule.onNodeWithText("Daftar produk").assertIsDisplayed()
        composeRule.onNodeWithText("128 produk aktif").assertIsDisplayed()
        composeRule.onNodeWithText("Harga & margin").assertIsDisplayed()
        composeRule.onNodeWithText("Harga jual, HPP, dan margin").assertIsDisplayed()

        composeRule.onNodeWithText("Audit & kontrol stok").assertIsDisplayed()
        composeRule.onNodeWithText("Kartu stok").assertIsDisplayed()
        composeRule.onNodeWithText("3 produk di bawah stok minimum").assertIsDisplayed()
        composeRule.onNodeWithText("Sesuaikan stok").assertIsDisplayed()
        composeRule.onNodeWithText("Opname, koreksi, retur, saldo awal").assertIsDisplayed()

        composeRule.onNodeWithTag("stok-menu-UNITS").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Data produk").assertIsDisplayed()
        composeRule.onNodeWithText("Kategori produk").assertIsDisplayed()
        composeRule.onNodeWithText("12 kategori").assertIsDisplayed()
        composeRule.onNodeWithText("Satuan produk").assertIsDisplayed()
        composeRule.onNodeWithText("13 satuan").assertIsDisplayed()

        // Privacy eye toggle hides asset valuation nominal
        composeRule.onNodeWithTag("owner-dashboard-toggle-privacy").performClick()
        composeRule.onNodeWithText("Rp 18.640.000").assertDoesNotExist()
        composeRule.onNodeWithText("Rp ••••••").assertIsDisplayed()

        // Action callbacks
        composeRule.onNodeWithTag("stok-floating-cta").performClick()
        assertEquals(StokActionId.ADD_PRODUCT, clickedAction)

        composeRule.onNodeWithTag("stok-menu-PRODUCTS_STOCK").performScrollTo().performClick()
        assertEquals(StokActionId.PRODUCTS_STOCK, clickedAction)

        composeRule.onNodeWithTag("stok-menu-PRODUCT_PRICES").performScrollTo().performClick()
        assertEquals(StokActionId.PRODUCT_PRICES, clickedAction)

        composeRule.onNodeWithTag("stok-menu-STOCK_CARD").performScrollTo().performClick()
        assertEquals(StokActionId.STOCK_CARD, clickedAction)

        composeRule.onNodeWithTag("stok-menu-ADJUST_STOCK").performScrollTo().performClick()
        assertEquals(StokActionId.ADJUST_STOCK, clickedAction)

        composeRule.onNodeWithTag("stok-menu-CATEGORIES").performScrollTo().performClick()
        assertEquals(StokActionId.CATEGORIES, clickedAction)

        composeRule.onNodeWithTag("stok-menu-UNITS").performScrollTo().performClick()
        assertEquals(StokActionId.UNITS, clickedAction)

        // When lowStockCount == 0: chip becomes "Stok aman", Kartu stok subtitle hides
        state = state.copy(lowStockCount = 0, balanceHidden = false)
        composeRule.onNodeWithText("Stok aman").assertIsDisplayed()
        composeRule.onNodeWithText("3 perlu restok").assertDoesNotExist()
        composeRule.onNodeWithText("3 produk di bawah stok minimum").assertDoesNotExist()

        composeRule.onNodeWithTag("dashboard-owner-avatar-btn").performClick()
        assertEquals(1, profileClicked)

        // Bottom nav switches
        composeRule.onNodeWithTag("nav-FINANCE").performClick()
        assertEquals(DashboardNavDestination.KEUANGAN, clickedNav)
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun phoneScrollCollapsesEvenWhenContentFitsAndMovesAddProductIntoPinnedBar() {
        var state by mutableStateOf(sampleReferenceStokState())
        var clickedAction: StokActionId? = null
        var refreshCount = 0
        val scrollState = ScrollState(initial = 0)

        composeRule.setContent {
            TbterminalappTheme {
                RefreshableContent(
                    isRefreshing = false,
                    onRefresh = { refreshCount++ }
                ) {
                    StokScreenContent(
                        state = state,
                        onToggleHidden = { state = state.copy(balanceHidden = !state.balanceHidden) },
                        onActionClick = { clickedAction = it },
                        onNavSelect = {},
                        phoneScrollState = scrollState
                    )
                }
            }
        }

        // Expanded state respects status bar inset and keeps permanent floating pill above bottom nav
        composeRule.onNodeWithText("Total nilai aset (HPP)").assertIsDisplayed()
        composeRule.onNodeWithTag("stok-primary-add-product").assertDoesNotExist()
        composeRule.onNodeWithTag("stok-collapsed-cta").assertDoesNotExist()
        composeRule.onNodeWithTag("stok-floating-cta").assertIsDisplayed()
        val expandedTitleBounds = composeRule.onNodeWithTag("green-header-title").getBoundsInRoot()
        assertTrue(expandedTitleBounds.top >= 24.dp)

        // Small slow nudge (< 36dp threshold) snaps back open (never stuck halfway)
        composeRule.onRoot().performTouchInput {
            down(Offset(200f, 620f))
            moveBy(Offset(0f, -20f), delayMillis = 250)
            up()
        }
        composeRule.mainClock.advanceTimeBy(600)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Total nilai aset (HPP)").assertIsDisplayed()
        composeRule.onNodeWithTag("stok-floating-cta").assertIsDisplayed()

        // Swipe up collapses header into pinned bar while floating "Tambah produk" pill stays permanent above bottom nav
        composeRule.onRoot().performTouchInput {
            swipeUp(startY = 640f, endY = 380f, durationMillis = 120)
        }
        composeRule.mainClock.advanceTimeBy(600)
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Total nilai aset (HPP)").assertDoesNotExist()
        composeRule.onNodeWithTag("stok-primary-add-product").assertDoesNotExist()
        composeRule.onNodeWithTag("stok-collapsed-cta").assertDoesNotExist()
        composeRule.onNodeWithTag("green-header-title").assertIsDisplayed()
        composeRule.onNodeWithTag("stok-floating-cta").assertIsDisplayed()
        composeRule.onNodeWithText("Tambah produk").assertIsDisplayed()
        composeRule.onNodeWithTag("stok-menu-UNITS").assertIsDisplayed()

        val rootBounds = composeRule.onRoot().getBoundsInRoot()
        val pinnedBarBounds = composeRule.onNodeWithTag("green-collapsing-pinned-bar").getBoundsInRoot()
        val collapsedTitleBounds = composeRule.onNodeWithTag("green-header-title").getBoundsInRoot()
        val ctaBounds = composeRule.onNodeWithTag("stok-floating-cta").getBoundsInRoot()
        val bottomNavBounds = composeRule.onNodeWithTag("nav-STOCK").getBoundsInRoot()
        val firstSectionBounds = composeRule.onNodeWithText("Katalog & nilai jual").getBoundsInRoot()

        assertTrue(collapsedTitleBounds.top >= 24.dp)
        assertTrue(ctaBounds.left >= (rootBounds.right - rootBounds.left) / 2f)
        assertTrue(ctaBounds.bottom <= bottomNavBounds.top)
        assertTrue((ctaBounds.bottom - ctaBounds.top) >= 48.dp)
        assertTrue(firstSectionBounds.top >= pinnedBarBounds.bottom + 24.dp)

        composeRule.onNodeWithTag("stok-floating-cta").performClick()
        assertEquals(StokActionId.ADD_PRODUCT, clickedAction)

        // Swipe down re-expands hero without triggering pull-to-refresh while keeping pill permanent
        composeRule.onRoot().performTouchInput {
            swipeDown(startY = 460f, endY = 720f, durationMillis = 150)
        }
        composeRule.mainClock.advanceTimeBy(600)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Total nilai aset (HPP)").assertIsDisplayed()
        composeRule.onNodeWithTag("stok-primary-add-product").assertDoesNotExist()
        composeRule.onNodeWithTag("stok-floating-cta").assertIsDisplayed()
        assertEquals(0, refreshCount)
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun tabletLayoutDisplaysHeroSummaryGreenCtaAndMenuGroups() {
        var clickedAction: StokActionId? = null
        var clickedNav: DashboardNavDestination? = null
        var profileClicked = 0

        composeRule.setContent {
            TbterminalappTheme {
                StokScreen(
                    state = sampleReferenceStokState().copy(
                        userName = "Budi Santoso",
                        synced = false
                    ),
                    onToggleHidden = {},
                    onActionClick = { clickedAction = it },
                    onNavSelect = { clickedNav = it },
                    onProfile = { profileClicked++ }
                )
            }
        }

        composeRule.onNode(hasText("Stok") and isHeading()).assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard-owner-avatar-btn").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Akun Budi Santoso, offline").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard-owner-avatar-btn").performClick()
        assertEquals(1, profileClicked)
        composeRule.onNodeWithTag("stok-hero-valuation").assertIsDisplayed()
        composeRule.onNodeWithText("Rp 18.640.000").assertIsDisplayed()
        composeRule.onNodeWithTag("stok-primary-add-product").assertIsDisplayed()
        composeRule.onNodeWithText("Katalog & nilai jual").assertIsDisplayed()
        composeRule.onNodeWithText("Audit & kontrol stok").assertIsDisplayed()
        composeRule.onNodeWithText("Data produk").assertIsDisplayed()

        composeRule.onNodeWithTag("stok-primary-add-product").performClick()
        assertEquals(StokActionId.ADD_PRODUCT, clickedAction)

        composeRule.onNodeWithTag("stok-menu-STOCK_CARD").performClick()
        assertEquals(StokActionId.STOCK_CARD, clickedAction)

        composeRule.onNodeWithTag("nav-HOME").performClick()
        assertEquals(DashboardNavDestination.BERANDA, clickedNav)
    }
}
