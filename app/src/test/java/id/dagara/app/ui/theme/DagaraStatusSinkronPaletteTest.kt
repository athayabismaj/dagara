package id.dagara.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlin.math.max
import kotlin.math.min
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DagaraStatusSinkronPaletteTest {

    @Test
    fun `offline strip tokens follow warna json in light and dark`() {
        assertEquals(Color(0xFF3A4540), LightDagaraColors.statusOffline)
        assertEquals(Color(0xFF474747), DarkDagaraColors.statusOffline)
        assertEquals(Color(0xFF1F6B52), LightDagaraColors.statusOnline)
        assertEquals(Color(0xFF247A5E), DarkDagaraColors.statusOnline)
        assertEquals(Color(0xFFFFFFFF), LightDagaraColors.teksStatusOffline)
        assertEquals(Color(0xFFFFFFFF), DarkDagaraColors.teksStatusOffline)
    }

    @Test
    fun `sync button tokens follow warna json in light and dark`() {
        assertEquals(Color(0xFFFFFFFF), LightDagaraColors.tombolSinkron)
        assertEquals(Color(0xFF1E1E1E), DarkDagaraColors.tombolSinkron)
        assertEquals(Color(0xFF1F6B52), LightDagaraColors.progres)
        assertEquals(Color(0xFF8FD1B3), DarkDagaraColors.progres)
        assertEquals(Color(0xFFE4DED1), LightDagaraColors.jalurProgres)
        assertEquals(Color(0xFF2E2E2E), DarkDagaraColors.jalurProgres)
        assertEquals(Color(0xFF12382B), LightDagaraColors.angkaProgres)
        assertEquals(Color(0xFFEDEDED), DarkDagaraColors.angkaProgres)

        assertEquals(Color(0xFFFBEFD6), LightDagaraColors.tombolPeringatan)
        assertEquals(Color(0xFF33291A), DarkDagaraColors.tombolPeringatan)
        assertEquals(Color(0xFFF6E2BA), LightDagaraColors.tombolPeringatanDisentuh)
        assertEquals(Color(0xFF3D3120), DarkDagaraColors.tombolPeringatanDisentuh)
        assertEquals(Color(0xFF7A4D05), LightDagaraColors.ikonTombolPeringatan)
        assertEquals(Color(0xFFF2C37A), DarkDagaraColors.ikonTombolPeringatan)
        assertEquals(Color(0xFFEBD3A0), LightDagaraColors.garisTombolPeringatan)
        assertEquals(Color(0xFF5A4626), DarkDagaraColors.garisTombolPeringatan)
        assertEquals(Color(0xFF9A6206), LightDagaraColors.lencanaPeringatan)
        assertEquals(Color(0xFFF2C37A), DarkDagaraColors.lencanaPeringatan)
        assertEquals(Color(0xFFFFFFFF), LightDagaraColors.teksLencanaPeringatan)
        assertEquals(Color(0xFF121212), DarkDagaraColors.teksLencanaPeringatan)
    }

    @Test
    fun `strip and button contents stay readable`() {
        for (colors in listOf(LightDagaraColors, DarkDagaraColors)) {
            assertTrue(contrast(colors.teksStatusOffline, colors.statusOffline) >= 4.5f)
            assertTrue(contrast(colors.teksStatusOffline, colors.statusOnline) >= 4.5f)
            assertTrue(contrast(colors.ikonTombolPeringatan, colors.tombolPeringatan) >= 4.5f)
            assertTrue(contrast(colors.teksLencanaPeringatan, colors.lencanaPeringatan) >= 4.5f)
            assertTrue(contrast(colors.angkaProgres, colors.tombolSinkron) >= 4.5f)
        }
    }

    private fun contrast(first: Color, second: Color): Float {
        val a = first.luminance()
        val b = second.luminance()
        return (max(a, b) + 0.05f) / (min(a, b) + 0.05f)
    }
}
