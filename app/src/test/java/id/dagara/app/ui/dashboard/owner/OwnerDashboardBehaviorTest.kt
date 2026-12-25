package id.dagara.app.ui.dashboard.owner

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.theme.LocalDagaraColors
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
class OwnerDashboardBehaviorTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun phoneBerandaShowsGreetingSegmentedPeriodsEyeToggleLineChartFourTabsAndTambahSheet() {
        var state by mutableStateOf(sampleReferenceDashboardState(recentCount = 5))
        var selectedAddAction: OwnerAddActionId? = null
        var selectedNav: DashboardNavDestination? = null
        var seeAllClicked = 0
        var lastTile: DashboardTileType? = null

        composeRule.setContent {
            CompositionLocalProvider(LocalDagaraColors provides LightDagaraColors) {
                DashboardScreen(
                    state = state,
                    onPeriodChange = { period, customRange ->
                        state = state.copy(period = period, customRange = customRange ?: state.customRange)
                    },
                    onToggleHidden = { state = state.copy(balanceHidden = !state.balanceHidden) },
                    onTileClick = { lastTile = it },
                    onSeeAll = { seeAllClicked++ },
                    onNavSelect = { selectedNav = it },
                    onProfile = {},
                    onAddActionSelect = { selectedAddAction = it },
                )
            }
        }

        // Sapaan, angka besar Penjualan bersih lengkap, 3 kolom mini, Kas masuk = "—"
        composeRule.onNodeWithText("Halo, Hendra Wijaya").assertIsDisplayed()
        composeRule.onNodeWithTag("owner-net-sales-amount").assertTextContains("Rp 1.285.400")
        composeRule.onNodeWithTag("owner-stat-transactions").assertTextContains("9")
        composeRule.onNodeWithTag("owner-stat-profit").assertTextContains("Rp 214.600")
        composeRule.onNodeWithTag("owner-stat-cashin").assertTextContains("—")

        // Segmented Hari/Minggu/Bulan + tombol kalender berada di dalam kartu Penjualan bersih
        val cardBounds = composeRule.onNodeWithTag("owner-net-sales-card").getBoundsInRoot()
        val segBounds = composeRule.onNodeWithTag("owner-period-segmented").getBoundsInRoot()
        val calBounds = composeRule.onNodeWithTag("owner-period-calendar-btn").getBoundsInRoot()
        assertTrue(segBounds.top >= cardBounds.top && segBounds.bottom <= cardBounds.bottom)
        assertTrue(calBounds.top >= cardBounds.top && calBounds.bottom <= cardBounds.bottom)
        composeRule.onNodeWithTag("owner-period-HARI").assertIsSelected()
        composeRule.onNodeWithTag("owner-period-MINGGU").assertIsNotSelected().performClick()
        assertEquals(Period.MINGGU, state.period)
        composeRule.onNodeWithText("dari minggu lalu").assertIsDisplayed()

        composeRule.onNodeWithTag("owner-period-BULAN").performClick()
        assertEquals(Period.BULAN, state.period)
        composeRule.onNodeWithText("dari bulan lalu").assertIsDisplayed()

        composeRule.onNodeWithTag("owner-period-calendar-btn").performClick()
        composeRule.onNodeWithText("Pilih rentang tanggal").assertIsDisplayed()
        composeRule.onNodeWithText("Batal").performClick()

        // Ikon mata menyembunyikan seluruh angka rupiah + tooltip & sumbu grafik
        composeRule.onNodeWithTag("owner-trend-tooltip").performScrollTo().assertIsDisplayed()
        composeRule.onAllNodesWithTag("owner-trend-axis-label", useUnmergedTree = true).assertCountEquals(3)
        composeRule.onNodeWithTag("owner-dashboard-toggle-privacy").performScrollTo().performClick()
        assertTrue(state.balanceHidden)
        composeRule.onAllNodesWithTag("owner-trend-axis-label", useUnmergedTree = true).assertCountEquals(0)
        composeRule.onNodeWithTag("owner-trend-tooltip").assertTextContains("Rp ••••••", substring = true)
        composeRule.onNodeWithTag("owner-net-sales-amount").assertTextContains("Rp ••••••", substring = true)
        composeRule.onNodeWithTag("owner-stat-profit").assertTextContains("Rp ••••••", substring = true)
        composeRule.onNodeWithTag("owner-stat-cashin").assertTextContains("—", substring = true)
        composeRule.onNodeWithTag("owner-dashboard-toggle-privacy").performClick()

        // Ketuk hari di grafik garis mengubah hari aktif
        composeRule.onNodeWithTag("owner-trend-day-hit-0").performScrollTo().performClick()
        composeRule.onNodeWithTag("owner-trend-tooltip").assertTextContains("16 Nov", substring = true)

        // Bilah bawah 4 tab tanpa tab Menu
        composeRule.onNodeWithTag("nav-HOME").assertIsDisplayed()
        composeRule.onNodeWithTag("nav-TRANSACTIONS").assertIsDisplayed()
        composeRule.onNodeWithTag("nav-FINANCE").assertIsDisplayed()
        composeRule.onNodeWithTag("nav-STOCK").assertIsDisplayed()
        composeRule.onNodeWithTag("nav-MENU").assertDoesNotExist()
        composeRule.onNodeWithTag("nav-TRANSACTIONS").performClick()
        assertEquals(DashboardNavDestination.TRANSAKSI, selectedNav)

        // FAB + membuka sheet Tambah aksi pemilik (tanpa POS checkout)
        composeRule.onNodeWithTag("owner-beranda-add-fab").performClick()
        composeRule.onNodeWithTag("owner-add-action-INCOMING_GOODS").assertIsDisplayed()
        composeRule.onNodeWithText("Catat jual").assertDoesNotExist()
        composeRule.onNodeWithTag("owner-add-action-ADD_PRODUCT").performClick()
        assertEquals(OwnerAddActionId.ADD_PRODUCT, selectedAddAction)

        // Tile perhatian & lihat semua
        composeRule.onNodeWithTag("owner-attention-receivables").performScrollTo().performClick()
        assertEquals(DashboardTileType.PIUTANG_AKTIF, lastTile)
        composeRule.onNodeWithTag("owner-recent-see-all").performScrollTo().performClick()
        assertEquals(1, seeAllClicked)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun failedComparisonShowsDashAndUnavailablePeriodHidesFigures() {
        var state by mutableStateOf(
            sampleReferenceDashboardState(recentCount = 0).copy(
                period = Period.MINGGU,
                deltaPercent = null,
                deltaUnavailable = true,
            )
        )
        composeRule.setContent {
            CompositionLocalProvider(LocalDagaraColors provides LightDagaraColors) {
                DashboardScreen(
                    state = state,
                    onPeriodChange = { _, _ -> },
                    onToggleHidden = {},
                    onTileClick = {},
                    onSeeAll = {},
                    onNavSelect = {},
                    onProfile = {},
                    onAddActionSelect = {},
                )
            }
        }

        // Perbandingan gagal: "—" + label, tanpa persentase; angka kartu yang berhasil tetap tampil
        composeRule.onNodeWithTag("owner-net-sales-delta-unavailable").assertIsDisplayed()
        composeRule.onNodeWithText("dari minggu lalu").assertIsDisplayed()
        composeRule.onAllNodesWithTag("owner-net-sales-delta").assertCountEquals(0)
        composeRule.onNodeWithTag("owner-net-sales-amount").assertTextContains("Rp 1.285.400")

        // Angka periode terpilih tidak tersedia: nominal, Transaksi, Laba tampil "—"
        state = state.copy(netSalesUnavailable = true)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("owner-net-sales-amount").assertTextContains("—")
        composeRule.onNodeWithTag("owner-stat-transactions").assertTextContains("—")
        composeRule.onNodeWithTag("owner-stat-profit").assertTextContains("—")
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun phoneSidebarOpensOnlyViaMenuButtonNotLeftSwipeAndShowsConfirmationOnLogout() {
        var lockClicked = 0
        var logoutConfirmed = 0
        var settingsClicked = 0
        var switchTenantClicked = 0

        composeRule.setContent {
            CompositionLocalProvider(LocalDagaraColors provides LightDagaraColors) {
                DashboardScreen(
                    state = sampleReferenceDashboardState(),
                    onPeriodChange = { _, _ -> },
                    onToggleHidden = {},
                    onTileClick = {},
                    onSeeAll = {},
                    onNavSelect = {},
                    onProfile = {},
                    onSettingsClick = { settingsClicked++ },
                    onSwitchTenant = { switchTenantClicked++ },
                    onLockScreenClick = { lockClicked++ },
                    onLogoutConfirm = { logoutConfirmed++ },
                )
            }
        }

        // Swipe dari tepi kiri tidak membuka laci
        composeRule.onNodeWithTag("owner-beranda-scroll").performTouchInput { swipeRight(startX = 0f, endX = 280f) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("owner-sidebar-drawer").assertDoesNotExist()

        // Buka via tombol menu di header
        composeRule.onNodeWithTag("owner-header-menu-btn").performClick()
        composeRule.onNodeWithTag("owner-sidebar-drawer").assertIsDisplayed()
        composeRule.onNodeWithTag("owner-sidebar-business").assertIsDisplayed()
        // Tab Utama tidak tampil di HP
        composeRule.onNodeWithTag("owner-sidebar-BERANDA").assertDoesNotExist()
        // Pengaturan punya titik status printer belum diatur
        composeRule.onNodeWithTag("owner-sidebar-SETTINGS").assertIsDisplayed()
        composeRule.onNodeWithTag("owner-sidebar-SETTINGS-dot", useUnmergedTree = true).assertExists()

        // Swipe kiri menutup laci
        composeRule.onNodeWithTag("owner-sidebar-drawer").performTouchInput { swipeLeft() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("owner-sidebar-drawer").assertDoesNotExist()

        // Buka lagi -> Kunci layar & Keluar dengan konfirmasi
        composeRule.onNodeWithTag("owner-header-menu-btn").performClick()
        composeRule.onNodeWithTag("owner-sidebar-LOCK").performClick()
        assertEquals(1, lockClicked)

        composeRule.onNodeWithTag("owner-header-menu-btn").performClick()
        composeRule.onNodeWithTag("owner-sidebar-business").performClick()
        assertEquals(1, switchTenantClicked)

        composeRule.onNodeWithTag("owner-header-menu-btn").performClick()
        composeRule.onNodeWithTag("owner-sidebar-logout").performClick()
        composeRule.onNodeWithTag("profile-logout-dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("profile-logout-cancel").performClick()
        assertEquals(0, logoutConfirmed)

        composeRule.onNodeWithTag("owner-header-menu-btn").performClick()
        composeRule.onNodeWithTag("owner-sidebar-logout").performClick()
        composeRule.onNodeWithTag("account-confirm-logout").performClick()
        assertEquals(1, logoutConfirmed)
    }

    @Test
    @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun tabletLandscapeShowsPersistentCollapsibleSidebarAndNotificationsState() {
        var collapsed by mutableStateOf(false)
        val initialNotifs = OwnerNotificationsBuilder.build(
            dashboard = sampleReferenceDashboardState().v1Summary,
            isPrinterConfigured = false,
            role = "OWNER",
            readFingerprints = emptyMap(),
        )
        var notifs by mutableStateOf(initialNotifs)

        composeRule.setContent {
            CompositionLocalProvider(LocalDagaraColors provides LightDagaraColors) {
                DashboardScreen(
                    state = sampleReferenceDashboardState().copy(notifications = notifs),
                    isLandscapeSidebarCollapsed = collapsed,
                    onToggleLandscapeSidebarCollapsed = { collapsed = !collapsed },
                    onPeriodChange = { _, _ -> },
                    onToggleHidden = {},
                    onTileClick = {},
                    onSeeAll = {},
                    onNavSelect = {},
                    onProfile = {},
                    onMarkAllNotificationsRead = {
                        notifs = notifs.map { it.copy(isRead = true) }
                    },
                    onNotificationClick = { clicked ->
                        notifs = notifs.map { if (it.id == clicked.id) it.copy(isRead = true) else it }
                    },
                )
            }
        }

        // Sidebar 272dp penuh + penanda aktif garis hijau + header Tambah + tanpa bilah bawah
        composeRule.onNodeWithTag("owner-sidebar-full").assertIsDisplayed()
        composeRule.onNodeWithTag("owner-sidebar-BERANDA-active-bar", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("owner-header-add-btn").assertIsDisplayed()
        composeRule.onNodeWithTag("nav-HOME").assertDoesNotExist()
        val sidebarBounds = composeRule.onNodeWithTag("owner-sidebar-full").getBoundsInRoot()
        assertEquals(272.dp.value, (sidebarBounds.right - sidebarBounds.left).value, 2f)

        // Ciutkan menjadi rel 76dp
        composeRule.onNodeWithTag("owner-sidebar-toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("owner-sidebar-rail").assertIsDisplayed()

        // Lonceng notifikasi -> buka dropdown tanpa lapisan "Lihat semua notifikasi", tandai sudah dibaca hilangkan titik
        composeRule.onNodeWithTag("owner-header-bell-dot", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("owner-header-bell-btn").performClick()
        composeRule.onNodeWithTag("owner-notification-dropdown").assertIsDisplayed()
        composeRule.onNodeWithText("Lihat semua notifikasi").assertDoesNotExist()
        composeRule.onNodeWithTag("owner-notif-mark-all-read").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("owner-header-bell-dot", useUnmergedTree = true).assertDoesNotExist()
    }
}
