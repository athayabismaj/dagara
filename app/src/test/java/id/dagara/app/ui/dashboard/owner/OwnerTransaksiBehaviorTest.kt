package id.dagara.app.ui.dashboard.owner

import android.app.Application
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import id.dagara.app.ui.theme.DagaraTheme
import kotlinx.coroutines.launch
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
class OwnerTransaksiBehaviorTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun phoneSegmentedTabsPrivacyTouchTargetsAndEmptyLoadingStatesWork() {
        var state by mutableStateOf(sampleReferenceTransaksiState(TransaksiTab.PENJUALAN, isTablet = false))
        var primaryActionTab: TransaksiTab? = null
        var seeHistoryTab: TransaksiTab? = null
        var clickedItemId: String? = null
        var clickedNav: DashboardNavDestination? = null
        var profileClicked = 0

        composeRule.setContent {
            DagaraTheme {
                TransaksiScreen(
                    state = state,
                    onTabChange = { tab -> state = state.copy(tab = tab) },
                    onToggleHidden = { state = state.copy(balanceHidden = !state.balanceHidden) },
                    onPrimaryAction = { primaryActionTab = it },
                    onSeeHistory = { seeHistoryTab = it },
                    onItemClick = { clickedItemId = it },
                    onNavSelect = { clickedNav = it },
                    onProfile = { profileClicked++ }
                )
            }
        }

        // Heading, segmented control, avatar, and Penjualan summary
        composeRule.onNode(hasText("Transaksi") and isHeading()).assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Jenis transaksi").assertIsDisplayed()
        composeRule.onNodeWithTag("transaksi-segment-PENJUALAN")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
            .assertIsSelected()
        composeRule.onNodeWithTag("transaksi-segment-PEMBELIAN")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
            .assertIsNotSelected()
        composeRule.onNodeWithTag("dashboard-owner-avatar-btn").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Akun Pemilik Toko, tersinkron").assertIsDisplayed()
        // Status koneksi/sinkron tidak lagi di header: lewat strip Offline dan tombol bundar sinkron.
        composeRule.onNodeWithTag("owner-sync-dot", useUnmergedTree = true).assertDoesNotExist()

        composeRule.onNodeWithText("Ringkasan penjualan").assertIsDisplayed()
        composeRule.onNodeWithText("Hari ini").assertIsDisplayed()
        composeRule.onNodeWithText("Rp 2.450.000").assertIsDisplayed()
        composeRule.onNodeWithText("Total transaksi").assertIsDisplayed()
        composeRule.onNodeWithText("24 struk").assertIsDisplayed()
        composeRule.onNodeWithText("Catat jual").assertDoesNotExist()
        composeRule.onNodeWithText("Aktivitas penjualan").assertIsDisplayed()

        // Touch target verification: >= 48dp for eye, avatar, segmented tabs, and Lihat riwayat
        val eyeBounds = composeRule.onNodeWithTag("owner-dashboard-toggle-privacy").getBoundsInRoot()
        assertTrue((eyeBounds.right - eyeBounds.left) >= 48.dp)
        assertTrue((eyeBounds.bottom - eyeBounds.top) >= 48.dp)

        val avatarBounds = composeRule.onNodeWithTag("dashboard-owner-avatar-btn").getBoundsInRoot()
        assertTrue((avatarBounds.right - avatarBounds.left) >= 48.dp)
        assertTrue((avatarBounds.bottom - avatarBounds.top) >= 48.dp)

        val segPenjualanBounds = composeRule.onNodeWithTag("transaksi-segment-PENJUALAN").getBoundsInRoot()
        val segPembelianBounds = composeRule.onNodeWithTag("transaksi-segment-PEMBELIAN").getBoundsInRoot()
        assertTrue((segPenjualanBounds.bottom - segPenjualanBounds.top) >= 44.dp)
        assertTrue((segPembelianBounds.bottom - segPembelianBounds.top) >= 44.dp)
        assertEquals((segPenjualanBounds.right - segPenjualanBounds.left).value, (segPembelianBounds.right - segPembelianBounds.left).value, 1f)

        val historyBounds = composeRule.onNodeWithTag("transaksi-see-history").getBoundsInRoot()
        assertTrue((historyBounds.bottom - historyBounds.top) >= 48.dp)

        // Eye toggle hides big amount in both modes; row amounts stay visible
        composeRule.onNodeWithContentDescription("Sembunyikan nominal").assertIsDisplayed()
        composeRule.onNodeWithTag("owner-dashboard-toggle-privacy").performClick()
        composeRule.onNodeWithContentDescription("Tampilkan nominal").assertIsDisplayed()
        composeRule.onNodeWithText("Rp 2.450.000").assertDoesNotExist()
        composeRule.onNodeWithText("Rp •••••").assertIsDisplayed()
        composeRule.onNodeWithText("Rp 185.000").assertIsDisplayed()

        // Switching to Pembelian via segmented button updates summary while keeping hidden state
        composeRule.onNodeWithTag("transaksi-segment-PEMBELIAN").performClick()
        composeRule.mainClock.advanceTimeBy(250)
        composeRule.onNodeWithTag("transaksi-segment-PEMBELIAN").assertIsSelected()
        composeRule.onNodeWithTag("transaksi-segment-PENJUALAN").assertIsNotSelected()
        composeRule.onNodeWithText("Total pembelian bulan ini").assertIsDisplayed()
        composeRule.onNodeWithText("Bulan berjalan").assertIsDisplayed()
        composeRule.onNodeWithText("Rp •••••").assertIsDisplayed()
        composeRule.onNodeWithText("6 faktur").assertIsDisplayed()
        composeRule.onNodeWithTag("transaksi-primary-cta").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Tambah barang masuk").assertIsDisplayed()
        val ctaBounds = composeRule.onNodeWithTag("transaksi-floating-cta").getBoundsInRoot()
        assertTrue((ctaBounds.bottom - ctaBounds.top) >= 48.dp)
        composeRule.onNodeWithText("Aktivitas pembelian").assertIsDisplayed()
        composeRule.onNodeWithText("14 Nov · Belum lunas").assertIsDisplayed()

        // Untoggle eye reveals Pembelian amount
        composeRule.onNodeWithTag("owner-dashboard-toggle-privacy").performClick()
        composeRule.onNodeWithText("Rp 6.800.000").assertIsDisplayed()

        // Callbacks
        composeRule.onNodeWithTag("transaksi-floating-cta").performClick()
        assertEquals(TransaksiTab.PEMBELIAN, primaryActionTab)

        composeRule.onNodeWithTag("transaksi-see-history").performClick()
        assertEquals(TransaksiTab.PEMBELIAN, seeHistoryTab)

        composeRule.onNodeWithTag("transaksi-row-p1").performClick()
        assertEquals("p1", clickedItemId)

        composeRule.onNodeWithTag("dashboard-owner-avatar-btn").performClick()
        assertEquals(1, profileClicked)

        composeRule.onNodeWithTag("nav-HOME").performClick()
        assertEquals(DashboardNavDestination.BERANDA, clickedNav)

        // Empty states per tab
        state = state.copy(purchaseItems = emptyList(), salesItems = emptyList())
        composeRule.onNodeWithText("Belum ada pembelian").assertIsDisplayed()
        composeRule.onNodeWithText("Faktur barang masuk akan muncul di sini setelah dicatat.").assertIsDisplayed()

        composeRule.onNodeWithTag("transaksi-segment-PENJUALAN").performClick()
        composeRule.mainClock.advanceTimeBy(250)
        composeRule.onNodeWithText("Belum ada penjualan").assertIsDisplayed()
        composeRule.onNodeWithText("Penjualan kasir yang selesai akan muncul otomatis di sini.").assertIsDisplayed()

        // Loading state hides list items & displays header structure
        state = sampleReferenceTransaksiState().copy(loading = true)
        composeRule.onNodeWithText("Penjualan #0124").assertDoesNotExist()
        composeRule.onNodeWithText("Belum ada penjualan").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun phoneScrollPinsTopBarAndSegmentedButtonBelowStatusBar() {
        var state by mutableStateOf(sampleReferenceTransaksiState(TransaksiTab.PENJUALAN, isTablet = false))
        val scrollState = ScrollState(initial = 0)
        var primaryActionTab: TransaksiTab? = null
        lateinit var scope: kotlinx.coroutines.CoroutineScope

        composeRule.setContent {
            scope = rememberCoroutineScope()
            DagaraTheme {
                TransaksiScreenContent(
                    state = state,
                    onTabChange = { tab -> state = state.copy(tab = tab) },
                    onToggleHidden = {},
                    onPrimaryAction = { primaryActionTab = it },
                    onSeeHistory = {},
                    onItemClick = {},
                    onNavSelect = {},
                    phoneScrollState = scrollState
                )
            }
        }

        // Expanded at scroll = 0
        composeRule.onNodeWithText("Ringkasan penjualan").assertIsDisplayed()
        val expandedTitleBounds = composeRule.onNodeWithTag("green-header-title").getBoundsInRoot()
        assertTrue(expandedTitleBounds.top >= 24.dp)

        // Touch swipe up collapses summary while keeping title, avatar, and segmented button pinned
        composeRule.onRoot().performTouchInput {
            swipeUp(startY = 620f, endY = 420f, durationMillis = 120)
        }
        composeRule.mainClock.advanceTimeBy(600)
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Ringkasan penjualan").assertDoesNotExist()
        composeRule.onNodeWithTag("green-header-title").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard-owner-avatar-btn").assertIsDisplayed()
        composeRule.onNodeWithTag("transaksi-segment-PENJUALAN").assertIsDisplayed()
        composeRule.onNodeWithTag("transaksi-segment-PEMBELIAN").assertIsDisplayed()

        val pinnedBarBounds = composeRule.onNodeWithTag("green-collapsing-pinned-bar").getBoundsInRoot()
        val collapsedTitleBounds = composeRule.onNodeWithTag("green-header-title").getBoundsInRoot()
        val collapsedSegBounds = composeRule.onNodeWithTag("transaksi-segmented-control").getBoundsInRoot()
        assertTrue(collapsedTitleBounds.top >= 24.dp)
        assertTrue(collapsedSegBounds.top >= collapsedTitleBounds.bottom)
        assertTrue(collapsedSegBounds.bottom <= pinnedBarBounds.bottom)
        val activityTitleBounds = composeRule.onNodeWithText("Aktivitas penjualan").getBoundsInRoot()
        assertTrue(activityTitleBounds.top >= pinnedBarBounds.bottom + 24.dp)

        // Switching mode directly from pinned segmented control updates bottom-right floating "Barang masuk" pill above bottom nav
        composeRule.onNodeWithTag("transaksi-segment-PEMBELIAN").performClick()
        composeRule.mainClock.advanceTimeBy(450)
        composeRule.onNodeWithTag("transaksi-primary-cta").assertDoesNotExist()
        composeRule.onNodeWithTag("transaksi-collapsed-cta").assertDoesNotExist()
        composeRule.onNodeWithTag("transaksi-floating-cta").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Tambah barang masuk").assertIsDisplayed()
        composeRule.onNodeWithText("Aktivitas pembelian").assertIsDisplayed()

        val rootBounds = composeRule.onRoot().getBoundsInRoot()
        val floatingCtaBounds = composeRule.onNodeWithTag("transaksi-floating-cta").getBoundsInRoot()
        val bottomNavBounds = composeRule.onNodeWithTag("nav-HOME").getBoundsInRoot()
        assertTrue(floatingCtaBounds.left >= (rootBounds.right - rootBounds.left) / 2f)
        assertTrue(floatingCtaBounds.bottom <= bottomNavBounds.top)
        assertTrue((floatingCtaBounds.bottom - floatingCtaBounds.top) >= 48.dp)

        composeRule.onNodeWithTag("transaksi-floating-cta").performClick()
        assertEquals(TransaksiTab.PEMBELIAN, primaryActionTab)

        // Swipe down at top re-expands summary while keeping floating pill permanent
        composeRule.onRoot().performTouchInput {
            swipeDown(startY = 480f, endY = 680f, durationMillis = 150)
        }
        composeRule.mainClock.advanceTimeBy(600)
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Total pembelian bulan ini").assertIsDisplayed()
        composeRule.onNodeWithTag("transaksi-primary-cta").assertDoesNotExist()
        composeRule.onNodeWithTag("transaksi-floating-cta").assertIsDisplayed()

        // Programmatic scroll on scrollable Penjualan list collapses and re-expands header
        composeRule.onNodeWithTag("transaksi-segment-PENJUALAN").performClick()
        composeRule.mainClock.advanceTimeBy(250)
        composeRule.runOnIdle {
            scope.launch {
                scrollState.scrollTo(40)
            }
        }
        composeRule.mainClock.advanceTimeBy(600)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Ringkasan penjualan").assertDoesNotExist()
        composeRule.onNodeWithTag("transaksi-segment-PENJUALAN").assertIsDisplayed()

        composeRule.runOnIdle {
            scope.launch {
                scrollState.scrollTo(0)
            }
        }
        composeRule.mainClock.advanceTimeBy(600)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Ringkasan penjualan").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun tabletDisplaysRailBottomPinnedSummarySegmentedControlAndEmptyPurchaseState() {
        var state by mutableStateOf(
            sampleReferenceTransaksiState(TransaksiTab.PENJUALAN, isTablet = true).copy(
                userName = "Budi Santoso",
                synced = false
            )
        )
        var profileClicked = 0

        composeRule.setContent {
            DagaraTheme {
                TransaksiScreen(
                    state = state,
                    onTabChange = { tab -> state = state.copy(tab = tab) },
                    onToggleHidden = {},
                    onPrimaryAction = {},
                    onSeeHistory = {},
                    onItemClick = {},
                    onNavSelect = {},
                    onProfile = { profileClicked++ }
                )
            }
        }

        composeRule.onNodeWithTag("dashboard-owner-avatar-btn").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Akun Budi Santoso, offline").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard-owner-avatar-btn").performClick()
        assertEquals(1, profileClicked)

        // Summary is pinned below the segmented control in the green panel
        val segBounds = composeRule.onNodeWithTag("transaksi-segmented-control").getBoundsInRoot()
        val summaryLabelBounds = composeRule.onNodeWithText("Ringkasan penjualan").getBoundsInRoot()
        assertTrue(summaryLabelBounds.top > segBounds.bottom + 100.dp)

        // Penjualan sheet shows meta text and 8 sales rows
        composeRule.onNodeWithText("Hari ini · 24 struk").assertIsDisplayed()
        composeRule.onNodeWithText("Penjualan #0117").assertIsDisplayed()

        // Switching to Pembelian updates summary and right-panel content
        composeRule.onNodeWithTag("transaksi-segment-PEMBELIAN").performClick()
        composeRule.mainClock.advanceTimeBy(250)
        composeRule.onNodeWithText("Rp 6.800.000").assertIsDisplayed()
        composeRule.onNodeWithText("Tambah barang masuk").assertIsDisplayed()
        composeRule.onNodeWithText("Faktur #0026").assertIsDisplayed()

        // Empty Pembelian state on tablet
        state = state.copy(purchaseItems = emptyList())
        composeRule.onNodeWithText("Belum ada pembelian").assertIsDisplayed()
        composeRule.onNodeWithText("Faktur barang masuk akan muncul di sini setelah dicatat.").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w360dp-h800dp-mdpi")
    fun narrowScreenLargeFontKeepsSegmentedButtonsSummaryAndAvatarIntact() {
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 1.6f)) {
                DagaraTheme {
                    TransaksiScreen(
                        state = sampleReferenceTransaksiState(TransaksiTab.PEMBELIAN, isTablet = false),
                        onTabChange = {},
                        onToggleHidden = {},
                        onPrimaryAction = {},
                        onSeeHistory = {},
                        onItemClick = {},
                        onNavSelect = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("transaksi-segment-PENJUALAN").assertIsDisplayed()
        composeRule.onNodeWithTag("transaksi-segment-PEMBELIAN").assertIsDisplayed()
        composeRule.onNodeWithText("Bulan berjalan").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard-owner-avatar-btn").assertIsDisplayed()
        val avatarBounds = composeRule.onNodeWithTag("dashboard-owner-avatar-btn").getBoundsInRoot()
        assertTrue((avatarBounds.right - avatarBounds.left) >= 44.dp)
    }
}
