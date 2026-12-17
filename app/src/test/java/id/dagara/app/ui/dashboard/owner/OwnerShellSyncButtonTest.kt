package id.dagara.app.ui.dashboard.owner

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performTouchInput
import id.dagara.app.ui.statussinkron.InMemorySyncButtonPositionStore
import id.dagara.app.ui.statussinkron.LocalSyncButtonController
import id.dagara.app.ui.statussinkron.SyncButtonController
import id.dagara.app.ui.statussinkron.SyncButtonLayoutClass
import id.dagara.app.ui.statussinkron.SyncButtonPosition
import id.dagara.app.ui.statussinkron.SyncButtonSide
import id.dagara.app.ui.statussinkron.SyncButtonMode
import id.dagara.app.ui.statussinkron.SyncIndicatorState
import id.dagara.app.ui.theme.LightDagaraColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class OwnerShellSyncButtonTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val controller = SyncButtonController(InMemorySyncButtonPositionStore(), onRetry = {}, onOpenSyncPage = null).apply {
        updateState(
            SyncIndicatorState(mode = SyncButtonMode.FAILED, total = 2, unsent = 2, canRetry = true),
        )
    }

    private fun setShell(showFab: Boolean = true) {
        composeRule.setContent {
            CompositionLocalProvider(LocalSyncButtonController provides controller) {
                OwnerBerandaShell(
                    userName = "Pemilik",
                    role = "OWNER",
                    storeName = "Toko",
                    activeSidebarItem = OwnerSidebarActiveItem.BERANDA,
                    activeBottomTab = DashboardNavDestination.BERANDA,
                    headerTitle = "Produk",
                    headerSubtitleTablet = null,
                    isScrolled = false,
                    showCollapsedTitleOnPhone = false,
                    isPrinterConfigured = true,
                    hasUnreadNotifications = false,
                    showPrimaryAddAction = showFab,
                    isLandscapeSidebarCollapsed = false,
                    onToggleLandscapeSidebarCollapsed = {},
                    onAddClick = {},
                    onSwitchTenant = null,
                    onSelectPrimaryTab = {},
                    onSettingsClick = {},
                    onLockScreenClick = null,
                    onProfileClick = {},
                    onLogoutConfirm = {},
                    colors = LightDagaraColors,
                ) { _, _ -> Box(Modifier.fillMaxSize()) }
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun phoneShellHostsTheButtonBelowHeaderAlignedWithTheFab() {
        setShell()
        assertEquals(1, controller.shellLayerCount)
        val button = composeRule.onNodeWithTag("sync-button").getBoundsInRoot()
        val header = composeRule.onNodeWithTag("owner-beranda-header").getBoundsInRoot()
        val fab = composeRule.onNodeWithTag("owner-beranda-add-fab").getBoundsInRoot()
        assertEquals(16f, button.left.value, 0.5f)
        assertTrue(button.top.value >= header.bottom.value + 12f - 0.5f)
        assertEquals((fab.top.value + fab.bottom.value) / 2f, (button.top.value + button.bottom.value) / 2f, 0.5f)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun openDrawerScrimSitsAboveTheButton() {
        // Tombol di tepi kanan, di luar laci: yang menutupinya hanya lapisan redup.
        controller.savePosition(SyncButtonLayoutClass.PHONE, SyncButtonPosition(SyncButtonSide.RIGHT, 400f))
        setShell()
        composeRule.onNodeWithTag("owner-header-menu-btn").performClick()
        composeRule.waitForIdle()
        val button = composeRule.onNodeWithTag("sync-button").getBoundsInRoot()
        val center = Offset(
            ((button.left + button.right) / 2f).value,
            ((button.top + button.bottom) / 2f).value,
        )
        // Ketukan di posisi tombol mengenai lapisan redup (menutup laci), bukan membuka kotak sinkron.
        composeRule.onRoot().performTouchInput { click(center * density) }
        composeRule.waitForIdle()
        assertFalse(controller.boxOpen)
        composeRule.onNodeWithTag("owner-sidebar-drawer").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w800dp-h1280dp-mdpi")
    fun tabletPortraitStartsBesideTheRailAtTheBottom() {
        setShell()
        val rail = composeRule.onNodeWithTag("owner-sidebar-rail").getBoundsInRoot()
        val button = composeRule.onNodeWithTag("sync-button").getBoundsInRoot()
        // Rel 76 + garis 1 → tepi isi 77; tombol 16 dari tepi isi dan 16 dari bawah layar.
        assertEquals(rail.right.value + 1f + 16f, button.left.value, 0.5f)
        assertEquals(1280f - 16f, button.bottom.value, 0.5f)
    }
}
