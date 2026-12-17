package id.dagara.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlin.math.max
import kotlin.math.min
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DagaraProdukPaletteTest {

    @Test
    fun `header line follows produk and profil design in both modes`() {
        assertEquals(Color(0xFFD3CBBA), LightDagaraColors.garisHeader)
        assertEquals(Color(0xFF3A3A3A), DarkDagaraColors.garisHeader)
    }

    @Test
    fun `produk tokens follow warna json in light and dark`() {
        assertEquals(Color(0xFFF1EDE4), LightDagaraColors.disentuh)
        assertEquals(Color(0xFF2A2A2A), DarkDagaraColors.disentuh)
        assertEquals(Color(0xFFECE7DC), LightDagaraColors.kerangkaMemuat)
        assertEquals(Color(0xFF262626), DarkDagaraColors.kerangkaMemuat)

        assertEquals(Color(0xFF1F6B52), LightDagaraColors.tombolHijau)
        assertEquals(Color(0xFF1F6B52), DarkDagaraColors.tombolHijau)
        assertEquals(Color(0xFF185A45), LightDagaraColors.tombolHijauTekan)
        assertEquals(Color(0xFF247A5E), DarkDagaraColors.tombolHijauTekan)
        assertEquals(Color(0xFFFFFFFF), LightDagaraColors.teksTombolHijau)
        assertEquals(Color(0xFFFFFFFF), DarkDagaraColors.teksTombolHijau)

        assertEquals(Color(0xFF2FB37A), LightDagaraColors.titikAman)
        assertEquals(Color(0xFF2FB37A), DarkDagaraColors.titikAman)
    }

    @Test
    fun `white text on green button stays readable`() {
        assertTrue(contrastRatio(LightDagaraColors.teksTombolHijau, LightDagaraColors.tombolHijau) >= 4.5f)
        assertTrue(contrastRatio(DarkDagaraColors.teksTombolHijau, DarkDagaraColors.tombolHijau) >= 4.5f)
    }

    private fun contrastRatio(first: Color, second: Color): Float {
        val a = first.luminance()
        val b = second.luminance()
        return (max(a, b) + 0.05f) / (min(a, b) + 0.05f)
    }
}
