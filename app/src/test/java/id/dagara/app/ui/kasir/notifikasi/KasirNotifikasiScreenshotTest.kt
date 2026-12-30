package id.dagara.app.ui.kasir.notifikasi

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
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
class KasirNotifikasiScreenshotTest(private val ukuran: String, private val layar: String, private val gelap: Boolean) {
    @get:Rule
    val rule = createComposeRule()

    private val contoh = listOf(
        StokMenipis("1", "Pasir Pasang", null, "Stok habis", isOut = true),
        StokMenipis("2", "Nat Keramik AM 1kg Abu-abu Muda untuk Kamar Mandi dan Dapur", null, "Stok tinggal 4 kg", isOut = false),
        StokMenipis("3", "Semen Gresik 40kg", null, "Stok tinggal 2,5 sak", isOut = false),
    )

    private fun potret(nama: String, state: KasirNotifikasiUiState, onOpen: (StokMenipis) -> Unit = {}, sebelum: () -> Unit = {}) =
        rule.potretKasir("notifikasi_$nama", ukuran, layar, gelap, sebelumPotret = { sebelum() }) { colors ->
            KasirNotifikasiScreen(state, onBack = {}, onOpenProduct = onOpen, onRetry = {}, onLoadMore = {}, colors = colors)
        }

    @Test
    fun daftar() {
        val opened = mutableListOf<String>()
        potret("daftar", KasirNotifikasiUiState(contoh, isLoading = false), { opened += it.name }) {
            rule.onNodeWithTag("notifikasi-1").performClick()
        }
        assertEquals(listOf("Pasir Pasang"), opened)
    }

    @Test
    fun offline() = potret("offline", KasirNotifikasiUiState(contoh, isLoading = false, dataAsOf = "Tidak tersambung. Data terakhir kemarin 10:00."))

    @Test
    fun kosong() = potret("kosong", KasirNotifikasiUiState(isLoading = false))

    @Test
    fun gagal() = potret("gagal", KasirNotifikasiUiState(isLoading = false, error = "Tidak tersambung ke internet. Periksa internet, lalu coba lagi."))

    @Test
    fun memuat() = potret("memuat", KasirNotifikasiUiState())

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0} gelap={2}")
        fun ukuran() = ukuranKasir
    }
}
