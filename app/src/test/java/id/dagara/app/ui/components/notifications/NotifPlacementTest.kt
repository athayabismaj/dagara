package id.dagara.app.ui.components.notifications

import org.junit.Assert.assertEquals
import org.junit.Test

class NotifPlacementTest {
    @Test
    fun `HP selebar layar kurang 12 tiap sisi, 1 di bawah status bar`() {
        assertEquals(NotifPlacement(left = 12, top = 1, width = 336), notifPlacement(screenWidthDp = 360))
    }

    @Test
    fun `tablet lebar 400 di tengah sisi isi`() {
        assertEquals(
            NotifPlacement(left = 264 + (1016 - 400) / 2, top = 24, width = 400),
            notifPlacement(screenWidthDp = 1280, contentLeftDp = 264, contentWidthDp = 1016),
        )
    }

    @Test
    fun `kolom sempit dikurangi 24, kepala pendek 8 dari atas`() {
        assertEquals(
            NotifPlacement(left = 72 + 12, top = 8, width = 576),
            notifPlacement(screenWidthDp = 672, contentLeftDp = 72, contentWidthDp = 600, isShortHeader = true),
        )
    }
}
