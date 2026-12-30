package id.dagara.app.ui.kasir.kunci

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import id.dagara.app.ui.auth.QuickPinLockUiState
import id.dagara.app.ui.auth.pin.PinPageActions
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
    fun terisi() = potret("kunci", QuickPinLockUiState(isScreenLocked = true, pinInput = "123"))

    @Test
    fun terkunci() = potret("kunci_terkunci", QuickPinLockUiState(isScreenLocked = true, remainingLockSeconds = 30L))

    private fun potret(gambar: String, lock: QuickPinLockUiState) = rule.potretKasir(gambar, nama, layar, gelap) { colors ->
        KasirLockScreen("Budi Santoso", lock, PinPageActions(), colors = colors)
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}-{2}")
        fun data(): Collection<Array<Any>> = ukuranKasir
    }
}
