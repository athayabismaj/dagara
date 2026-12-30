package id.dagara.app.ui.kasir.kunci

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import id.dagara.app.ui.auth.QuickPinLockUiState
import id.dagara.app.ui.kasir.pengaturan.potretKasir
import id.dagara.app.ui.kasir.pengaturan.ukuranKasir
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class KasirLockScreenshotTest(private val nama: String, private val layar: String, private val gelap: Boolean) {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun terisi() = potret("kunci", nama, layar, QuickPinLockUiState(isScreenLocked = true, pinInput = "123"))

    @Test
    fun salah() = potret("kunci_salah", nama, layar, QuickPinLockUiState(isScreenLocked = true, errorMessage = "PIN salah. Sisa percobaan: 4."))

    /** PIN lama 4 angka di HP kecil: semua tombol masih terlihat. */
    @Test
    fun layarKecil() {
        if (nama == "hp") potret("kunci_4_angka", "hp_kecil", "w360dp-h640dp-mdpi", QuickPinLockUiState(isScreenLocked = true, pinInput = "1234"))
    }

    private fun potret(gambar: String, ukuran: String, qualifiers: String, lock: QuickPinLockUiState) =
        rule.potretKasir(gambar, ukuran, qualifiers, gelap) { colors ->
            KasirLockScreen("Budi Santoso", lock, {}, {}, {}, {}, {}, colors = colors)
        }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}-{2}")
        fun data(): Collection<Array<Any>> = ukuranKasir
    }
}
