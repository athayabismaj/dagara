package id.dagara.app.ui.statussinkron

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import id.dagara.app.ui.theme.DagaraTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Strip Offline tidak boleh membuat jarak atas dobel atau memotong header pada layar yang menangani
 * status bar sendiri. Dengan inset status bar 24dp: saat strip tampil, isi teratas harus turun tepat
 * setinggi strip (28dp HP, 24dp tablet) dan tetap berada di bawah strip.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h844dp-mdpi")
class StatusStripTopSpacingTest {

    @get:Rule
    val composeRule = createComposeRule()

    private var phase by mutableStateOf(OfflineStripPhase.HIDDEN)
    private val injector = StatusBarInsetInjector()

    private fun assertStripShiftsContentExactly(screen: StripSampleScreen, isTablet: Boolean = false) {
        composeRule.setContent {
            DagaraTheme {
                injector.Capture()
                OfflineStatusStripFrame(
                    phase = phase,
                    enabled = true,
                    isTablet = isTablet,
                    reduceMotion = true,
                    statusBarHeight = TestStatusBarHeight,
                ) {
                    StripSampleScreenContent(screen, isTablet)
                }
            }
        }
        injector.inject(composeRule)

        val statusBar = TestStatusBarHeight.value
        val strip = if (isTablet) 24f else 28f
        val hiddenTop = composeRule.topmostContentTop()
        assertTrue("$screen: isi teratas ($hiddenTop) harus di bawah status bar ($statusBar)", hiddenTop >= statusBar - 0.5f)

        phase = OfflineStripPhase.OFFLINE
        composeRule.waitForIdle()
        val offlineTop = composeRule.topmostContentTop()
        assertEquals("$screen: isi harus turun tepat setinggi strip", hiddenTop + strip, offlineTop, 0.5f)
        assertTrue(
            "$screen: isi teratas ($offlineTop) tertutup strip (sampai ${statusBar + strip})",
            offlineTop >= statusBar + strip - 0.5f,
        )

        phase = OfflineStripPhase.HIDDEN
        composeRule.waitForIdle()
        assertEquals("$screen: isi kembali ke posisi semula", hiddenTop, composeRule.topmostContentTop(), 0.5f)
    }

    @Test fun beranda() = assertStripShiftsContentExactly(StripSampleScreen.BERANDA)
    @Test fun produk() = assertStripShiftsContentExactly(StripSampleScreen.PRODUK)
    @Test fun profil() = assertStripShiftsContentExactly(StripSampleScreen.PROFIL)
    @Test fun transaksi() = assertStripShiftsContentExactly(StripSampleScreen.TRANSAKSI)
    @Test fun keuangan() = assertStripShiftsContentExactly(StripSampleScreen.KEUANGAN)
    @Test fun menuKasir() = assertStripShiftsContentExactly(StripSampleScreen.MENU_KASIR)
    @Test fun pos() = assertStripShiftsContentExactly(StripSampleScreen.POS)
    @Test fun keranjang() = assertStripShiftsContentExactly(StripSampleScreen.KERANJANG)
    @Test fun pembayaran() = assertStripShiftsContentExactly(StripSampleScreen.PEMBAYARAN)
    @Test fun sinkronisasiPemilik() = assertStripShiftsContentExactly(StripSampleScreen.SINKRONISASI_PEMILIK)
    @Test fun sinkronisasiKasir() = assertStripShiftsContentExactly(StripSampleScreen.SINKRONISASI_KASIR)

    @Test
    @Config(qualifiers = "w1280dp-h800dp-mdpi")
    fun berandaTablet() = assertStripShiftsContentExactly(StripSampleScreen.BERANDA, isTablet = true)

    @Test
    @Config(qualifiers = "w1280dp-h800dp-mdpi")
    fun produkTablet() = assertStripShiftsContentExactly(StripSampleScreen.PRODUK, isTablet = true)

    @Test
    @Config(qualifiers = "w1280dp-h800dp-mdpi")
    fun transaksiTablet() = assertStripShiftsContentExactly(StripSampleScreen.TRANSAKSI, isTablet = true)

    @Test
    @Config(qualifiers = "w1280dp-h800dp-mdpi")
    fun keuanganTablet() = assertStripShiftsContentExactly(StripSampleScreen.KEUANGAN, isTablet = true)

    @Test
    @Config(qualifiers = "w1280dp-h800dp-mdpi")
    fun menuKasirTablet() = assertStripShiftsContentExactly(StripSampleScreen.MENU_KASIR, isTablet = true)

    @Test
    @Config(qualifiers = "w1280dp-h800dp-mdpi")
    fun posTablet() = assertStripShiftsContentExactly(StripSampleScreen.POS, isTablet = true)

    @Test
    @Config(qualifiers = "w1280dp-h800dp-mdpi")
    fun pembayaranTablet() = assertStripShiftsContentExactly(StripSampleScreen.PEMBAYARAN, isTablet = true)
}
