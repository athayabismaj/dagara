package id.dagara.app.ui.dashboard.owner

import android.app.Application
import androidx.compose.foundation.ScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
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
class OwnerDashboardBehaviorTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w390dp-h1320dp-mdpi")
    fun phoneLayoutMatchesStructureAndInteractions() {
        var state by mutableStateOf(sampleReferenceDashboardState(recentCount = 3))
        var lastQuickAction: QuickActionType? = null
        var lastTile: DashboardTileType? = null
        var seeAllClicked = 0
        var lastNav: DashboardNavDestination? = null
        var profileClicked = 0

        composeRule.setContent {
            TbterminalappTheme {
                DashboardScreen(
                    state = state,
                    onPeriodChange = { period, customRange ->
                        state = state.copy(period = period, customRange = customRange ?: state.customRange)
                    },
                    onToggleHidden = { state = state.copy(balanceHidden = !state.balanceHidden) },
                    onQuickAction = { lastQuickAction = it },
                    onTileClick = { lastTile = it },
                    onSeeAll = { seeAllClicked++ },
                    onNavSelect = { lastNav = it },
                    onProfile = { profileClicked++ }
                )
            }
        }

        // Greeting, hero stats, comparison label
        composeRule.onNodeWithText("Halo, Pemilik Toko").assertIsDisplayed()
        composeRule.onNodeWithText("Rp 2.450.000").assertIsDisplayed()
        composeRule.onNodeWithText("Rp 612 rb").assertIsDisplayed()
        composeRule.onNodeWithText("Rp 2,1 jt").assertIsDisplayed()
        composeRule.onNodeWithText("dari kemarin", substring = true).assertIsDisplayed()

        // Privacy toggle hides nominals in header and updates accessibility label
        composeRule.onNodeWithContentDescription("Sembunyikan nominal").assertIsDisplayed()
        composeRule.onNodeWithTag("owner-dashboard-toggle-privacy").performClick()
        composeRule.onNodeWithContentDescription("Tampilkan nominal").assertIsDisplayed()
        composeRule.onNodeWithText("Rp 2.450.000").assertDoesNotExist()
        composeRule.onNodeWithTag("owner-dashboard-toggle-privacy").performClick()
        composeRule.onNodeWithText("Rp 2.450.000").assertIsDisplayed()

        // Touch target checks (>= 48dp for avatar, eye toggle, and period dropdown)
        val eyeBounds = composeRule.onNodeWithTag("owner-dashboard-toggle-privacy").getBoundsInRoot()
        assertTrue((eyeBounds.right - eyeBounds.left) >= 48.dp)
        assertTrue((eyeBounds.bottom - eyeBounds.top) >= 48.dp)

        val avatarBounds = composeRule.onNodeWithTag("dashboard-owner-avatar-btn").getBoundsInRoot()
        assertTrue((avatarBounds.right - avatarBounds.left) >= 48.dp)
        assertTrue((avatarBounds.bottom - avatarBounds.top) >= 48.dp)

        val periodDropdownBounds = composeRule.onNodeWithTag("owner-period-dropdown").getBoundsInRoot()
        assertTrue((periodDropdownBounds.bottom - periodDropdownBounds.top) >= 48.dp)
        assertTrue(periodDropdownBounds.right <= avatarBounds.left)
        assertTrue(periodDropdownBounds.top < avatarBounds.bottom && avatarBounds.top < periodDropdownBounds.bottom)

        // Period dropdown semantics, bottom sheet selection, scrim dismiss, and comparison label updates
        composeRule.onNodeWithTag("owner-period-dropdown").assert(
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.DropdownList) and
                SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Tertutup")
        )
        composeRule.onNodeWithContentDescription("Periode: Hari").assertIsDisplayed()

        composeRule.onNodeWithTag("owner-period-dropdown").performClick()
        composeRule.onNodeWithTag("owner-period-dropdown").assert(
            SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Terbuka")
        )
        composeRule.onNodeWithText("Pilih periode").assertIsDisplayed()
        composeRule.onNodeWithTag("owner-period-selector-handle", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("owner-period-HARI").assertIsSelected()
        composeRule.onNodeWithTag("owner-period-MINGGU").assertIsNotSelected()

        // Tapping scrim closes without changing selection
        composeRule.onNodeWithTag("owner-period-selector-scrim").performClick()
        composeRule.onNodeWithTag("owner-period-selector-sheet").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Periode: Hari").assertIsDisplayed()

        // Select Minggu
        composeRule.onNodeWithTag("owner-period-dropdown").performClick()
        composeRule.onNodeWithTag("owner-period-MINGGU").performClick()
        composeRule.onNodeWithTag("owner-period-selector-sheet").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Periode: Minggu").assertIsDisplayed()
        composeRule.onNodeWithText("dari minggu lalu", substring = true).assertIsDisplayed()

        // Select Bulan
        composeRule.onNodeWithTag("owner-period-dropdown").performClick()
        composeRule.onNodeWithTag("owner-period-BULAN").performClick()
        composeRule.onNodeWithContentDescription("Periode: Bulan").assertIsDisplayed()
        composeRule.onNodeWithText("dari bulan lalu", substring = true).assertIsDisplayed()

        // Kustom opens DateRangePicker dialog
        composeRule.onNodeWithTag("owner-period-dropdown").performClick()
        composeRule.onNodeWithTag("owner-period-KUSTOM").performClick()
        composeRule.onNodeWithText("Terapkan").assertIsDisplayed()
        composeRule.onNodeWithText("Batal").performClick()

        // Quick actions via permanent Speed Dial FAB, attention tiles, see all, profile, bottom nav
        composeRule.onNodeWithTag("owner-qa-CATAT_BELI").assertDoesNotExist()
        composeRule.onNodeWithTag("dashboard-speed-dial-fab").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Catat jual").assertDoesNotExist()
        composeRule.onNodeWithTag("dashboard-speed-dial-CATAT_BELI").performClick()
        assertEquals(QuickActionType.CATAT_BELI, lastQuickAction)

        composeRule.onNodeWithTag("owner-kpi-receivables").performClick()
        assertEquals(DashboardTileType.PIUTANG_AKTIF, lastTile)

        composeRule.onNodeWithTag("owner-see-all-transactions").performScrollTo().performClick()
        assertEquals(1, seeAllClicked)

        composeRule.onNodeWithTag("dashboard-owner-avatar-btn").performClick()
        assertEquals(1, profileClicked)

        composeRule.onNodeWithTag("nav-TRANSACTIONS").performClick()
        assertEquals(DashboardNavDestination.TRANSAKSI, lastNav)
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun tabletLayoutDisplaysSplitColumnsAndEmptyAndCustomRangeStates() {
        var state by mutableStateOf(
            sampleReferenceDashboardState(recentCount = 5).copy(
                period = Period.KUSTOM,
                customRange = 1762905600000L to 1763424000000L, // 12–18 Nov UTC
                synced = false
            )
        )

        composeRule.setContent {
            TbterminalappTheme {
                DashboardScreen(
                    state = state,
                    onPeriodChange = { period, customRange ->
                        state = state.copy(period = period, customRange = customRange)
                    },
                    onToggleHidden = {},
                    onQuickAction = {},
                    onTileClick = {},
                    onSeeAll = {},
                    onNavSelect = {},
                    onProfile = {}
                )
            }
        }

        // Tablet shows "Beranda", custom date range label "12–18 Nov", and "dari periode sebelumnya"
        composeRule.onNodeWithText("Beranda").assertIsDisplayed()
        composeRule.onNodeWithText("12–18 Nov").assertIsDisplayed()
        composeRule.onNodeWithText("dari periode sebelumnya", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard-owner-avatar-btn").assertIsDisplayed()
        composeRule.onNodeWithTag("owner-sync-dot", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("owner-period-dropdown").performClick()
        composeRule.onNodeWithTag("owner-period-selector-handle", useUnmergedTree = true).assertDoesNotExist()
        val sheetBounds = composeRule.onNodeWithTag("owner-period-selector-sheet").getBoundsInRoot()
        assertEquals(480.dp.value, (sheetBounds.right - sheetBounds.left).value, 1f)
        composeRule.onNodeWithTag("owner-period-selector-scrim").performClick()
        composeRule.onNodeWithText("Penjualan #0120").assertIsDisplayed()

        // Empty state messaging
        state = state.copy(recent = emptyList(), chart = emptyList())
        composeRule.onNodeWithText("Belum ada transaksi pada periode ini").assertIsDisplayed()
        composeRule.onNodeWithText("Transaksi kasir yang selesai akan muncul otomatis di sini.").assertIsDisplayed()

        // Loading state hides figures and shows skeleton boxes
        state = sampleReferenceDashboardState().copy(isLoading = true)
        composeRule.onNodeWithText("Rp 2.450.000").assertDoesNotExist()
        composeRule.onNodeWithText("Penjualan #0124").assertDoesNotExist()

        // Error state displays AppAlert
        state = sampleReferenceDashboardState().copy(error = "Koneksi server terputus")
        composeRule.onNodeWithText("Gagal memuat data").assertIsDisplayed()
        composeRule.onNodeWithText("Koneksi server terputus").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun phoneScrollCollapsesHeaderToPinnedBarAndKeepsStatusBarClear() {
        val scrollState = ScrollState(initial = 0)
        lateinit var scope: kotlinx.coroutines.CoroutineScope

        composeRule.setContent {
            scope = rememberCoroutineScope()
            TbterminalappTheme {
                DashboardScreenContent(
                    state = sampleReferenceDashboardState(recentCount = 5),
                    onPeriodChange = { _, _ -> },
                    onToggleHidden = {},
                    onQuickAction = {},
                    onTileClick = {},
                    onSeeAll = {},
                    onNavSelect = {},
                    onProfile = {},
                    phoneScrollState = scrollState
                )
            }
        }

        // Expanded at scroll = 0: title is "Halo, Pemilik Toko", "Penjualan bersih" & permanent Speed Dial visible
        composeRule.onNodeWithText("Halo, Pemilik Toko").assertIsDisplayed()
        composeRule.onNodeWithText("Penjualan bersih").assertIsDisplayed()
        composeRule.onNodeWithTag("owner-qa-CATAT_BELI").assertDoesNotExist()
        composeRule.onNodeWithTag("dashboard-speed-dial-fab").assertIsDisplayed()
        val pinnedBarBounds = composeRule.onNodeWithTag("green-collapsing-pinned-bar").getBoundsInRoot()
        assertTrue((pinnedBarBounds.bottom - pinnedBarBounds.top) >= 80.dp)
        val expandedTitleBounds = composeRule.onNodeWithTag("green-header-title").getBoundsInRoot()
        assertTrue(expandedTitleBounds.top >= 24.dp)

        // Any programmatic downward scroll transitions hero to collapsed while keeping Speed Dial visible
        composeRule.runOnIdle {
            scope.launch { scrollState.scrollTo(40) }
        }
        composeRule.mainClock.advanceTimeBy(600)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("green-header-title")
            .assertIsDisplayed()
            .assertTextEquals("Beranda")
        composeRule.onNodeWithText("Halo, Pemilik Toko").assertDoesNotExist()
        composeRule.onNodeWithText("Penjualan bersih").assertDoesNotExist()
        composeRule.onNodeWithTag("dashboard-speed-dial-fab").assertIsDisplayed()

        val collapsedBarBounds = composeRule.onNodeWithTag("green-collapsing-pinned-bar").getBoundsInRoot()
        val collapsedTitleBounds = composeRule.onNodeWithTag("green-header-title").getBoundsInRoot()
        assertTrue(collapsedTitleBounds.top >= 24.dp)
        val collapsedDropdownBounds = composeRule.onNodeWithTag("owner-period-dropdown").getBoundsInRoot()
        assertTrue(collapsedDropdownBounds.top >= 24.dp)
        composeRule.onNodeWithTag("dashboard-owner-avatar-btn").assertIsDisplayed()

        // Scroll back to top re-expands hero while keeping Speed Dial permanent
        composeRule.runOnIdle {
            scope.launch { scrollState.scrollTo(0) }
        }
        composeRule.mainClock.advanceTimeBy(600)
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Halo, Pemilik Toko").assertIsDisplayed()
        composeRule.onNodeWithText("Penjualan bersih").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard-speed-dial-fab").assertIsDisplayed()
        val attentionLabelBounds = composeRule.onNodeWithText("Perlu perhatian").getBoundsInRoot()
        assertTrue(attentionLabelBounds.top >= collapsedBarBounds.bottom + 24.dp)
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun phoneTouchScrollAutoHidesHeroAndQuickActionsEvenWithShortContent() {
        var refreshCount = 0

        composeRule.setContent {
            TbterminalappTheme {
                RefreshableContent(
                    isRefreshing = false,
                    onRefresh = { refreshCount++ }
                ) {
                    DashboardScreenContent(
                        state = sampleReferenceDashboardState(recentCount = 0).copy(chart = emptyList()),
                        onPeriodChange = { _, _ -> },
                        onToggleHidden = {},
                        onQuickAction = {},
                        onTileClick = {},
                        onSeeAll = {},
                        onNavSelect = {},
                        onProfile = {}
                    )
                }
            }
        }

        composeRule.onNodeWithText("Penjualan bersih").assertIsDisplayed()
        composeRule.onNodeWithTag("owner-qa-CATAT_BELI").assertDoesNotExist()
        composeRule.onNodeWithTag("dashboard-speed-dial-fab").assertIsDisplayed()

        // Small slow nudge (< 36dp threshold) should NOT lock collapsed; springs back open
        composeRule.onRoot().performTouchInput {
            down(androidx.compose.ui.geometry.Offset(200f, 620f))
            moveBy(androidx.compose.ui.geometry.Offset(0f, -20f), delayMillis = 250)
            up()
        }
        composeRule.mainClock.advanceTimeBy(600)
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Halo, Pemilik Toko").assertIsDisplayed()
        composeRule.onNodeWithText("Penjualan bersih").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard-speed-dial-fab").assertIsDisplayed()

        // Deliberate downward scroll gesture (finger swipes up) auto-hides hero while keeping Speed Dial permanent
        composeRule.onRoot().performTouchInput {
            swipeUp(startY = 620f, endY = 480f, durationMillis = 120)
        }
        composeRule.mainClock.advanceTimeBy(600)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("green-header-title")
            .assertIsDisplayed()
            .assertTextEquals("Beranda")
        composeRule.onNodeWithText("Penjualan bersih").assertDoesNotExist()
        composeRule.onNodeWithTag("dashboard-speed-dial-fab").assertIsDisplayed()

        val collapsedBarBounds = composeRule.onNodeWithTag("green-collapsing-pinned-bar").getBoundsInRoot()
        val attentionLabelBounds = composeRule.onNodeWithText("Perlu perhatian").getBoundsInRoot()
        val speedDialBounds = composeRule.onNodeWithTag("dashboard-speed-dial-fab").getBoundsInRoot()
        val bottomNavBounds = composeRule.onNodeWithTag("nav-HOME").getBoundsInRoot()
        assertTrue(attentionLabelBounds.top >= collapsedBarBounds.bottom + 24.dp)
        assertTrue(speedDialBounds.bottom <= bottomNavBounds.top)

        composeRule.onNodeWithTag("dashboard-speed-dial-fab").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dashboard-speed-dial-CATAT_BELI").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard-speed-dial-CEK_STOK").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard-speed-dial-LAPORAN").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard-speed-dial-fab-scrim").performClick()
        composeRule.waitForIdle()

        // Swiping back up at top re-expands hero without triggering pull-to-refresh; Speed Dial remains permanent
        composeRule.onRoot().performTouchInput {
            swipeDown(startY = 480f, endY = 680f, durationMillis = 150)
        }
        composeRule.mainClock.advanceTimeBy(600)
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Halo, Pemilik Toko").assertIsDisplayed()
        composeRule.onNodeWithText("Penjualan bersih").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard-speed-dial-fab").assertIsDisplayed()
        assertEquals(0, refreshCount)
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun greenCollapsingHeaderSupportsReusableSlotsForOtherHubPages() {
        composeRule.setContent {
            TbterminalappTheme {
                GreenCollapsingHeader(
                    expandedTitle = "Keuangan",
                    collapsedTitle = "Keuangan",
                    trailingAction = {
                        GreenHeaderActionChip(
                            label = "Bulan",
                            expanded = false,
                            contentDescription = "Periode: Bulan",
                            testTag = "reusable-chip",
                            onClick = {}
                        )
                    },
                    avatar = { size ->
                        GreenHeaderAvatar(
                            userName = "Pemilik Toko",
                            synced = true,
                            avatarSize = size,
                            onClick = {}
                        )
                    },
                    summaryContent = {
                        GreenHeaderSummaryBlock(
                            label = "Saldo kas aktif",
                            value = "Rp 3.250.000",
                            balanceHidden = false,
                            onToggleHidden = {}
                        )
                    },
                    statsContent = {
                        GreenHeaderStatsCard(
                            items = listOf(
                                GreenHeaderStatSpec("Kas hari ini", "+Rp 480.000"),
                                GreenHeaderStatSpec("Piutang aktif", "Rp 380.000"),
                                GreenHeaderStatSpec("Hutang tempo", "Rp 1,25 jt")
                            )
                        )
                    }
                ) {
                    Text("Konten Keuangan")
                }
            }
        }

        composeRule.onNodeWithText("Keuangan").assertIsDisplayed()
        composeRule.onNodeWithText("Saldo kas aktif").assertIsDisplayed()
        composeRule.onNodeWithText("Rp 3.250.000").assertIsDisplayed()
        composeRule.onNodeWithText("Kas hari ini").assertIsDisplayed()
        composeRule.onNodeWithText("Piutang aktif").assertIsDisplayed()
        composeRule.onNodeWithText("Hutang tempo").assertIsDisplayed()
        composeRule.onNodeWithText("Konten Keuangan").assertIsDisplayed()
        composeRule.onNodeWithTag("reusable-chip").assertIsDisplayed()
    }
}
