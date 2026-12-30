package id.dagara.app.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

/** Nilainya disalin dari `docs/design/pin-dagara/warna.json`, yang tidak ikut di repo. */
class DagaraPinPaletteTest {

    @Test
    fun `warna halaman PIN mengikuti desain di mode terang`() = with(LightDagaraColors) {
        assertEquals(Color(0xFFF4F1EA), latar)
        assertEquals(Color(0xFFFFFFFF), headerSidebarBilahBawah)
        assertEquals(Color(0xFFFFFFFF), permukaan)
        assertEquals(Color(0xFFE4DED1), garis)
        assertEquals(Color(0xFFD3CBBA), garisHeader)
        assertEquals(Color(0xFFD3CBBA), garisKolom)
        assertEquals(Color(0xFF958E7E), titikPinKosong)
        assertEquals(Color(0xFFEDE8DD), tombolAngkaTekan)
        assertEquals(Color(0xFFB9B3A5), angkaTerkunci)
        assertEquals(Color(0xFF1F6B52), hijau)
        assertEquals(Color(0xFFB42318), merah)
        assertEquals(Color(0xFF1F6B52), panelMerek)
    }

    @Test
    fun `warna halaman PIN mengikuti desain di mode gelap`() = with(DarkDagaraColors) {
        assertEquals(Color(0xFF121212), latar)
        assertEquals(Color(0xFF1A1A1A), headerSidebarBilahBawah)
        assertEquals(Color(0xFF1E1E1E), permukaan)
        assertEquals(Color(0xFF2E2E2E), garis)
        assertEquals(Color(0xFF3A3A3A), garisHeader)
        assertEquals(Color(0xFF3A3A3A), garisKolom)
        assertEquals(Color(0xFF6E6E6E), titikPinKosong)
        assertEquals(Color(0xFF303030), tombolAngkaTekan)
        assertEquals(Color(0xFF4A4A4A), angkaTerkunci)
        assertEquals(Color(0xFF8FD1B3), hijau)
        assertEquals(Color(0xFFF97066), merah)
        assertEquals(Color(0xFF1A1A1A), panelMerek)
    }

    @Test
    fun `titik dan sorotan papan angka di layar lain tidak ikut berubah`() {
        assertEquals(Color(0xFFBEB6A5), LightDagaraColors.titikKosong)
        assertEquals(Color(0xFF5C5C5C), DarkDagaraColors.titikKosong)
        assertEquals(Color(0x0D12382B), LightDagaraColors.tombolAngkaSorot)
        assertEquals(Color(0x0FFFFFFF), DarkDagaraColors.tombolAngkaSorot)
    }
}
