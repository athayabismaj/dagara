package id.dagara.app.ui.kasir.kalkulator

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import id.dagara.app.ui.kasir.pengaturan.potretKasir
import id.dagara.app.ui.kasir.pengaturan.ukuranKasir
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class KalkulatorScreenshotTest(private val ukuran: String, private val layar: String, private val gelap: Boolean) {
    @get:Rule
    val rule = createComposeRule()

    private var input by mutableStateOf(KalkulatorInput())
    private var searched = 0
    private var copied: HasilKalkulator? = null

    private fun potret(nama: String, awal: KalkulatorInput, sebelum: () -> Unit = {}) {
        input = awal
        rule.potretKasir("kalkulator_$nama", ukuran, layar, gelap, sebelumPotret = { sebelum() }) { colors ->
            KalkulatorScreen(
                input, isCopied = false, onInputChange = { input = it }, onBack = {}, onCopy = { copied = it }, onSearch = { searched++ }, colors = colors,
            )
        }
    }

    @Test
    fun keramik() = potret("keramik", KalkulatorInput()) {
        rule.onNodeWithTag("kalkulator-ukuran-Panjang").performTextReplacement("5.0")
        rule.onNodeWithTag("kalkulator-ukuran-Lebar").performTextReplacement("10")
        rule.onNodeWithTag("kalkulator-jumlah").assertTextEquals("55 dus")
        rule.onNodeWithTag("kalkulator-keramik-2").performClick()
        rule.onNodeWithTag("kalkulator-jumlah").assertTextEquals("39 dus")
        rule.onNodeWithTag("kalkulator-salin").performClick()
        rule.onNodeWithTag("kalkulator-cari").performClick()
        assertEquals("39 dus", copied?.jumlah)
        assertEquals(1, searched)
        assertEquals("Granit 60x60", input.kataCari)
    }

    @Test
    fun bata() = potret("bata", KalkulatorInput(KalkulatorTab.SEMEN)) {
        rule.onNodeWithTag("kalkulator-pekerjaan-1").performClick()
        rule.onNodeWithTag("kalkulator-jumlah").assertTextEquals("7 sak")
    }

    @Test
    fun cat() = potret("cat", KalkulatorInput()) {
        rule.onNodeWithTag("kalkulator-tab-CAT").performClick()
        rule.onNodeWithTag("kalkulator-luas-2").performClick()
        rule.onNodeWithTag("kalkulator-jumlah").assertTextEquals("8 galon")
    }

    @Test
    fun kosong() = potret("kosong", KalkulatorInput(panjangRuangan = "")) {
        rule.onNodeWithTag("kalkulator-cari").assertDoesNotExist()
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0} gelap={2}")
        fun ukuran() = ukuranKasir
    }
}
