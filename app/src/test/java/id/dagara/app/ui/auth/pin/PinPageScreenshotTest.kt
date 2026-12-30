package id.dagara.app.ui.auth.pin

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import id.dagara.app.ui.kasir.pengaturan.potretKasir
import id.dagara.app.ui.kasir.pengaturan.ukuranKasir
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Memotret halaman PIN di HP, tablet tegak, dan tablet mendatar, terang dan gelap, ke `build/roborazzi/kasir_pin_*.png`. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class PinPageScreenshotTest(private val nama: String, private val layar: String, private val gelap: Boolean) {
    @get:Rule
    val rule = createComposeRule()

    private val awal = PinPageState("Budi Santoso", "Kasir")

    @Test
    fun terisi() = potret("pin", awal.copy(filled = 3))

    @Test
    fun salah() = potret("pin_salah", awal.copy(message = PinPageMessage("PIN salah. Sisa 2 percobaan.", isWrongPin = true)))

    @Test
    fun terkunci() = potret("pin_terkunci", awal.copy(lockedSeconds = 58))

    @Test
    fun menu() = potret("pin_menu", awal, isMenuOpen = true)

    @Test
    fun hpKecil() {
        if (nama == "hp") potret("pin", awal.copy(filled = 3), "hp_kecil", "w360dp-h640dp-mdpi")
    }

    @Test
    fun hpKecilTerkunciHurufBesar() {
        if (nama == "hp") potret("pin_terkunci_huruf_1_5", awal.copy(userName = NAMA_PANJANG, lockedSeconds = 58), "hp_kecil", "w360dp-h640dp-mdpi", skalaHuruf = 1.5f)
    }

    @Test
    fun menuNamaPanjang() {
        if (nama == "hp") potret("pin_menu_nama_panjang", awal.copy(userName = NAMA_PANJANG), "hp_kecil", "w360dp-h640dp-mdpi", isMenuOpen = true)
    }

    @Test
    fun hpDiputar() {
        if (nama == "hp") potret("pin", awal.copy(filled = 3), "hp_diputar", "w844dp-h390dp-land-mdpi")
    }

    private fun potret(
        gambar: String,
        state: PinPageState,
        ukuran: String = nama,
        qualifiers: String = layar,
        skalaHuruf: Float = 1f,
        isMenuOpen: Boolean = false,
    ) = rule.potretKasir(gambar, ukuran, qualifiers, gelap, skalaHuruf = skalaHuruf) { colors ->
        PinPage(state, PinPageActions(), colors = colors, isMenuInitiallyOpen = isMenuOpen)
    }

    companion object {
        private const val NAMA_PANJANG = "Raden Mas Bambang Sulistyo Adiputra Kusumaningrat"

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}-{2}")
        fun data(): Collection<Array<Any>> = ukuranKasir
    }
}
