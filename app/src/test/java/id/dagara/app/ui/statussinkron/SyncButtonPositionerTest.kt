package id.dagara.app.ui.statussinkron

import android.app.Application
import androidx.compose.ui.geometry.Rect
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SyncButtonPositionerTest {

    // HP 390 × 844: header sampai 103 (status bar 47 + 56), bilah bawah mulai 760, FAB 56 kanan 16 di atasnya.
    private val phone = SyncButtonBounds(
        width = 390f,
        height = 844f,
        headerBottom = 103f,
        bottomLimit = 760f,
        fab = Rect(left = 318f, top = 688f, right = 374f, bottom = 744f),
    )

    // Tablet tegak 800 × 1280: rel 76, header sampai 104.
    private val tabletPortrait = SyncButtonBounds(
        width = 800f,
        height = 1280f,
        contentStart = 76f,
        headerBottom = 104f,
        bottomLimit = 1280f,
    )

    @Test
    fun `layout classes follow the shell breakpoints`() {
        assertEquals(SyncButtonLayoutClass.PHONE, SyncButtonLayoutClass.fromWidthDp(390f))
        assertEquals(SyncButtonLayoutClass.TABLET_PORTRAIT, SyncButtonLayoutClass.fromWidthDp(800f))
        assertEquals(SyncButtonLayoutClass.TABLET_LANDSCAPE, SyncButtonLayoutClass.fromWidthDp(1280f))
    }

    @Test
    fun `phone starts on the left aligned with the fab centre`() {
        val initial = SyncButtonPositioner.initial(phone)
        assertEquals(SyncButtonSide.LEFT, initial.side)
        assertEquals(16f, SyncButtonPositioner.x(initial.side, phone), 0.01f)
        assertEquals(phone.fab!!.center.y, initial.top + 24f, 0.01f)
    }

    @Test
    fun `tablet starts bottom left of the content area beside the rail`() {
        val initial = SyncButtonPositioner.initial(tabletPortrait)
        assertEquals(SyncButtonSide.LEFT, initial.side)
        assertEquals(92f, SyncButtonPositioner.x(initial.side, tabletPortrait), 0.01f)
        assertEquals(1280f - 16f - 48f, initial.top, 0.01f)
    }

    @Test
    fun `clamp keeps the button below the header and above the bottom bar`() {
        val top = SyncButtonPositioner.clamp(SyncButtonPosition(SyncButtonSide.LEFT, -50f), phone)
        assertEquals(103f + 12f, top.top, 0.01f)
        val bottom = SyncButtonPositioner.clamp(SyncButtonPosition(SyncButtonSide.LEFT, 5_000f), phone)
        assertEquals(760f - 16f - 48f, bottom.top, 0.01f)
    }

    @Test
    fun `right edge on phone never covers the fab`() {
        val right = SyncButtonPositioner.clamp(SyncButtonPosition(SyncButtonSide.RIGHT, 5_000f), phone)
        assertEquals(688f - 12f - 48f, right.top, 0.01f)
        assertTrue(right.top + 48f <= phone.fab!!.top - 12f + 0.01f)
    }

    @Test
    fun `phone without registered fab still keeps clear of the standard fab area`() {
        val noFab = phone.copy(fab = null)
        val right = SyncButtonPositioner.clamp(SyncButtonPosition(SyncButtonSide.RIGHT, 5_000f), noFab)
        // FAB standar 56 di kanan 16, 16 di atas bilah bawah 760 → atas FAB 688.
        assertEquals(688f - 12f - 48f, right.top, 0.01f)
    }

    @Test
    fun `strip offset moves the top limit down`() {
        val withStrip = phone.copy(headerBottom = phone.headerBottom + 28f)
        val clamped = SyncButtonPositioner.clamp(SyncButtonPosition(SyncButtonSide.LEFT, 0f), withStrip)
        assertEquals(103f + 28f + 12f, clamped.top, 0.01f)
    }

    @Test
    fun `release snaps to the nearest edge`() {
        assertEquals(SyncButtonSide.LEFT, SyncButtonPositioner.snap(150f, 300f, phone).side)
        val right = SyncButtonPositioner.snap(250f, 300f, phone)
        assertEquals(SyncButtonSide.RIGHT, right.side)
        assertEquals(390f - 16f - 48f, SyncButtonPositioner.x(right.side, phone), 0.01f)
        // Tablet: titik tengah dihitung dari area isi (76..800).
        assertEquals(SyncButtonSide.LEFT, SyncButtonPositioner.snap(420f, 300f, tabletPortrait).side)
        assertEquals(SyncButtonSide.RIGHT, SyncButtonPositioner.snap(460f, 300f, tabletPortrait).side)
    }

    @Test
    fun `keyboard moves to an edge or by twenty four`() {
        val start = SyncButtonPosition(SyncButtonSide.LEFT, 400f)
        assertEquals(SyncButtonSide.RIGHT, SyncButtonPositioner.moveByKey(start, SyncButtonKey.RIGHT, phone).side)
        assertEquals(376f, SyncButtonPositioner.moveByKey(start, SyncButtonKey.UP, phone).top, 0.01f)
        assertEquals(424f, SyncButtonPositioner.moveByKey(start, SyncButtonKey.DOWN, phone).top, 0.01f)
        val atTop = SyncButtonPosition(SyncButtonSide.LEFT, 115f)
        assertEquals(115f, SyncButtonPositioner.moveByKey(atTop, SyncButtonKey.UP, phone).top, 0.01f)
    }

    @Test
    fun `remembered position is re clamped when the screen gets smaller`() {
        val controller = SyncButtonController(InMemorySyncButtonPositionStore(), onRetry = {}, onOpenSyncPage = null)
        controller.savePosition(SyncButtonLayoutClass.PHONE, SyncButtonPosition(SyncButtonSide.LEFT, 690f))
        val shorter = phone.copy(height = 640f, bottomLimit = 560f, fab = null)
        val position = controller.positionFor(shorter)
        assertEquals(560f - 16f - 48f, position.top, 0.01f)
    }

    @Test
    fun `positions are remembered separately per layout class`() {
        val store = InMemorySyncButtonPositionStore()
        val controller = SyncButtonController(store, onRetry = {}, onOpenSyncPage = null)
        controller.savePosition(SyncButtonLayoutClass.PHONE, SyncButtonPosition(SyncButtonSide.RIGHT, 300f))
        assertEquals(SyncButtonSide.RIGHT, controller.positionFor(phone).side)
        assertEquals(SyncButtonSide.LEFT, controller.positionFor(tabletPortrait).side)
        assertNull(store.load(SyncButtonLayoutClass.TABLET_LANDSCAPE))
    }

    @Test
    fun `shared preferences store keeps side and top per layout class`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val store = SharedPrefsSyncButtonPositionStore(context)
        assertNull(store.load(SyncButtonLayoutClass.TABLET_PORTRAIT))
        store.save(SyncButtonLayoutClass.TABLET_PORTRAIT, SyncButtonPosition(SyncButtonSide.RIGHT, 512f))
        store.save(SyncButtonLayoutClass.TABLET_LANDSCAPE, SyncButtonPosition(SyncButtonSide.LEFT, 200f))
        val reloaded = SharedPrefsSyncButtonPositionStore(context)
        assertEquals(SyncButtonPosition(SyncButtonSide.RIGHT, 512f), reloaded.load(SyncButtonLayoutClass.TABLET_PORTRAIT))
        assertEquals(SyncButtonPosition(SyncButtonSide.LEFT, 200f), reloaded.load(SyncButtonLayoutClass.TABLET_LANDSCAPE))
        assertNull(reloaded.load(SyncButtonLayoutClass.PHONE))
    }

    @Test
    fun `info box opens above in the lower half and below in the upper half on the inner side`() {
        val density = 1f
        val lower = syncBoxOffset(0, 0, 390, buttonLeft = 16f, buttonTop = 700f, side = SyncButtonSide.LEFT,
            layerHeight = 844f, density = density, popupWidth = 264, popupHeight = 150)
        assertEquals(16, lower.x)
        assertEquals(700 - 8 - 150, lower.y)
        val upper = syncBoxOffset(0, 0, 390, buttonLeft = 326f, buttonTop = 200f, side = SyncButtonSide.RIGHT,
            layerHeight = 844f, density = density, popupWidth = 264, popupHeight = 150)
        assertEquals(326 + 48 - 264, upper.x)
        assertEquals(200 + 48 + 8, upper.y)
    }

    @Test
    fun `right panel on tablet pos becomes the right edge for the button`() {
        val withCartPane = tabletPortrait.copy(contentEnd = 450f)
        val right = SyncButtonPositioner.snap(430f, 300f, withCartPane)
        assertEquals(SyncButtonSide.RIGHT, right.side)
        assertEquals(450f - 16f - 48f, SyncButtonPositioner.x(right.side, withCartPane), 0.01f)
    }

    @Test
    fun `most restrictive obstacle wins when shell and page both register`() {
        val controller = SyncButtonController(InMemorySyncButtonPositionStore(), onRetry = {}, onOpenSyncPage = null)
        val shellHeader = Any()
        val pageHeader = Any()
        val bottomNav = Any()
        val cartDock = Any()
        controller.reportObstacle(shellHeader, SyncObstacleKind.HEADER, Rect(0f, 0f, 390f, 56f))
        controller.reportObstacle(pageHeader, SyncObstacleKind.HEADER, Rect(0f, 0f, 390f, 140f))
        controller.reportObstacle(cartDock, SyncObstacleKind.BOTTOM_BAR, Rect(0f, 690f, 390f, 760f))
        controller.reportObstacle(bottomNav, SyncObstacleKind.BOTTOM_BAR, Rect(0f, 760f, 390f, 844f))
        assertEquals(140f, controller.obstacle(SyncObstacleKind.HEADER)!!.bottom, 0.01f)
        assertEquals(690f, controller.obstacle(SyncObstacleKind.BOTTOM_BAR)!!.top, 0.01f)
        controller.removeObstacle(cartDock)
        assertEquals(760f, controller.obstacle(SyncObstacleKind.BOTTOM_BAR)!!.top, 0.01f)
        assertNull(controller.obstacle(SyncObstacleKind.FAB))
    }
}
