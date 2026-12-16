package id.dagara.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlin.math.max
import kotlin.math.min
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemePaletteTest {
    @Test
    fun `light palette is muted without sacrificing text contrast`() {
        assertTrue(TbBackground != Color.White)
        assertTrue(TbSurfaceMuted != Color.White)
        assertTrue(TbSurface.luminance() >= TbBackground.luminance())
        assertTrue(contrastRatio(TbText, TbBackground) >= 7.0f)
        assertTrue(contrastRatio(Color.White, TbGreen) >= 4.5f)
    }

    @Test
    fun `unified dagara dark palette uses neutral dark gray with accessible accents and preserves light mode`() {
        assertFalse(LightDagaraColors.isDark)
        assertEquals(Color(0xFFF4F1EA), LightDagaraColors.latar)
        assertEquals(Color(0xFFFFFFFF), LightDagaraColors.permukaan)
        assertEquals(Color(0xFF1F6B52), LightDagaraColors.panelMerek)

        assertTrue(DarkDagaraColors.isDark)
        assertEquals(Color(0xFF121212), DarkDagaraColors.latar)
        assertEquals(Color(0xFF1E1E1E), DarkDagaraColors.permukaan)
        assertEquals(Color(0xFF1A1A1A), DarkDagaraColors.headerSidebarBilahBawah)
        assertEquals(Color(0xFFEDEDED), DarkDagaraColors.teks)
        assertEquals(Color(0xFFA3A3A3), DarkDagaraColors.teksKedua)
        assertEquals(Color(0xFF8A8A8A), DarkDagaraColors.teksContoh)
        assertEquals(Color(0xFF3A3A3A), DarkDagaraColors.garisKolom)
        assertEquals(Color(0xFF4A4A4A), DarkDagaraColors.garisHover)
        assertEquals(Color(0xFF2E2E2E), DarkDagaraColors.garis)
        assertEquals(Color(0xFF2A2A2A), DarkDagaraColors.penggunaTerpilih)
        assertEquals(Color(0xFF242424), DarkDagaraColors.hover)
        assertEquals(Color(0xFF121212), DarkDagaraColors.jalurSegmented)
        assertEquals(Color(0xFF2A2A2A), DarkDagaraColors.pilSegmentedAktif)
        assertEquals(Color(0xFF1A1A1A), DarkDagaraColors.kakiKartu)
        assertEquals(Color(0xFF333333), DarkDagaraColors.garisBantuGrafik)
        assertEquals(Color(0x99000000), DarkDagaraColors.lapisanGelap)
        assertEquals(Color(0xFFEDEDED), DarkDagaraColors.tombol)
        assertEquals(Color(0xFFFFFFFF), DarkDagaraColors.tombolTekan)
        assertEquals(Color(0xFF121212), DarkDagaraColors.teksTombol)
        assertEquals(Color(0xFFEDEDED), DarkDagaraColors.toast)
        assertEquals(Color(0xFF121212), DarkDagaraColors.teksToast)
        assertEquals(Color(0xFF8FD1B3), DarkDagaraColors.hijau)
        assertEquals(Color(0xFFF97066), DarkDagaraColors.merah)
        assertEquals(Color(0xFFF2C37A), DarkDagaraColors.kuning)
        assertEquals(Color(0xFFE8A33D), DarkDagaraColors.titikLonceng)
        assertEquals(Color(0xFF1A1A1A), DarkDagaraColors.panelMerek)
        assertEquals(Color(0xFF2E2E2E), DarkDagaraColors.garisPanelMerek)
        assertEquals(Color(0xFFEDEDED), DarkDagaraColors.teksPanelMerek)
        assertEquals(Color(0xFF2A2A2A), DarkDagaraColors.notaBelakang)

        assertTrue(contrastRatio(DarkDagaraColors.teks, DarkDagaraColors.latar) >= 12.0f)
        assertTrue(contrastRatio(DarkDagaraColors.teksKedua, DarkDagaraColors.latar) >= 6.0f)
        assertTrue(contrastRatio(DarkDagaraColors.hijau, DarkDagaraColors.latar) >= 8.0f)
        assertTrue(contrastRatio(DarkDagaraColors.teksTombol, DarkDagaraColors.tombol) >= 12.0f)
    }

    private fun contrastRatio(first: Color, second: Color): Float {
        val firstLuminance = first.luminance()
        val secondLuminance = second.luminance()
        return (max(firstLuminance, secondLuminance) + 0.05f) /
            (min(firstLuminance, secondLuminance) + 0.05f)
    }
}
