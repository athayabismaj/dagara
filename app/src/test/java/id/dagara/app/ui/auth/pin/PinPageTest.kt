package id.dagara.app.ui.auth.pin

import android.app.Application
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import id.dagara.app.ui.theme.DagaraTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h844dp-mdpi")
class PinPageTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val awal = PinPageState("Budi Santoso", "Kasir")
    private var state by mutableStateOf(awal)
    private var ketikan = ""
    private val ketukan = mutableListOf<String>()
    private var view: View? = null

    private fun tampilkan(sidikJari: Boolean = false) {
        val actions = PinPageActions(
            onDigit = { ketikan += it; state = state.copy(filled = ketikan.length, message = null) },
            onDelete = { ketikan = ketikan.dropLast(1); state = state.copy(filled = ketikan.length) },
            onClear = { ketikan = ""; state = state.copy(filled = 0) },
            onForgotPin = { ketukan += "lupa" },
            onSwitchAccount = { ketukan += "akun lain" },
            onLogout = { ketukan += "keluar" },
            onBiometric = if (sidikJari) ({ ketukan += "sidik jari" }) else null,
        )
        rule.setContent {
            view = LocalView.current
            DagaraTheme { PinPage(state, actions) }
        }
        rule.waitForIdle()
    }

    private fun tap(tag: String) = rule.onNodeWithTag(tag).performClick()

    @Test
    fun `angka masuk saat disentuh, juga dari dua ibu jari yang tumpang tindih`() {
        tampilkan()
        rule.onNodeWithTag("pin-keypad").performTouchInput {
            val satu = Offset(width * 0.16f, height * 0.12f)
            val tiga = Offset(width * 0.84f, height * 0.12f)
            down(0, satu)
            down(1, tiga)
            up(0)
            down(0, satu)
            up(1)
            up(0)
        }
        rule.waitForIdle()
        assertEquals("131", ketikan)
        "456".forEach { tap("pin-key-$it") }
        assertEquals("131456", ketikan)
        rule.onNodeWithContentDescription("PIN, 6 dari 6 angka").assertIsDisplayed()
    }

    @Test
    fun `hapus satu angka, tekan lama dan C menghapus semua`() {
        tampilkan()
        "1234".forEach { tap("pin-key-$it") }
        tap("pin-key-backspace")
        assertEquals("123", ketikan)
        rule.onNodeWithTag("pin-key-backspace").performTouchInput { down(center) }
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(560)
        rule.onNodeWithTag("pin-key-backspace").performTouchInput { up() }
        rule.waitForIdle()
        assertEquals("", ketikan)
        "12".forEach { tap("pin-key-$it") }
        rule.onNodeWithContentDescription("Hapus semua").performClick()
        assertEquals("", ketikan)
    }

    @Test
    fun `sidik jari hanya tampil selama belum ada angka dan belum terkunci`() {
        tampilkan(sidikJari = true)
        tap("pin-biometric-button")
        assertEquals(listOf("sidik jari"), ketukan)
        tap("pin-key-1")
        rule.onNodeWithTag("pin-biometric-button").assertDoesNotExist()
        rule.onNodeWithTag("pin-key-clear").assertIsDisplayed()
        state = awal.copy(lockedSeconds = 30)
        rule.onNodeWithTag("pin-biometric-button").assertDoesNotExist()
    }

    @Test
    fun `papan angka mati saat memeriksa dan terkunci, Lupa PIN dan menu tetap hidup saat terkunci`() {
        tampilkan()
        state = awal.copy(filled = 6, isChecking = true)
        rule.onNodeWithTag("pin-key-1").assertIsNotEnabled().performClick()
        rule.onNodeWithTag("pin-forgot-link").assertIsNotEnabled()
        rule.onNodeWithText("Memeriksa…").assertIsDisplayed()

        state = awal.copy(lockedSeconds = 58)
        rule.onNodeWithTag("pin-key-1").assertIsNotEnabled().performClick()
        assertEquals("", ketikan)
        rule.onNodeWithText("PIN terkunci").assertIsDisplayed()
        rule.onNodeWithText("00:58").assertIsDisplayed()
        tap("pin-forgot-link")
        tap("pin-user-button")
        tap("pin-logout-option")
        assertEquals(listOf("lupa", "keluar"), ketukan)
    }

    @Test
    fun `menu berisi satu pengguna, dan ketukan di luarnya tidak mengetik angka`() {
        tampilkan()
        tap("pin-user-button")
        rule.onNodeWithTag("pin-menu-current-user").assertIsDisplayed()
        rule.onNodeWithText("Kasir").assertIsDisplayed()
        rule.onNodeWithTag("pin-key-5").assertDoesNotExist()
        rule.onRoot().performTouchInput { click(Offset(width * 0.5f, height * 0.7f)) }
        rule.onNodeWithTag("pin-user-menu").assertDoesNotExist()
        assertEquals("", ketikan)

        tap("pin-user-button")
        rule.onNodeWithTag("pin-user-menu").assertIsDisplayed()
        rule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        rule.onNodeWithTag("pin-user-menu").assertDoesNotExist()

        tap("pin-user-button")
        tap("pin-switch-account-option")
        rule.onNodeWithTag("pin-user-menu").assertDoesNotExist()
        assertEquals(listOf("akun lain"), ketukan)
    }

    @Test
    @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun `papan ketik tablet, dan Esc menutup menu`() {
        tampilkan()
        rule.onRoot().performKeyInput {
            listOf(Key.One, Key.NumPad2, Key.Three, Key.Backspace).forEach { pressKey(it) }
        }
        assertEquals("12", ketikan)
        rule.onRoot().performKeyInput { pressKey(Key.C) }
        assertEquals("", ketikan)
        rule.onRoot().performKeyInput { pressKey(Key.Four); pressKey(Key.Delete) }
        assertEquals("", ketikan)
        tap("pin-user-button")
        rule.onRoot().performKeyInput { pressKey(Key.Five); pressKey(Key.Escape) }
        rule.onNodeWithTag("pin-user-menu").assertDoesNotExist()
        assertEquals("", ketikan)
        rule.onRoot().performKeyInput { pressKey(Key.Six) }
        assertEquals("6", ketikan)
    }

    @Test
    fun `pesan salah dibacakan otomatis dan titik merahnya hilang sendiri`() {
        tampilkan()
        state = awal.copy(message = PinPageMessage("PIN salah. Sisa 2 percobaan.", isWrongPin = true))
        rule.onNodeWithTag("pin-error-text").assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Assertive))
        rule.mainClock.advanceTimeBy(700)
        rule.onNodeWithText("PIN salah. Sisa 2 percobaan.").assertIsDisplayed()
        rule.onNodeWithTag("pin-key-1").assertIsEnabled()
        tap("pin-key-1")
        rule.onNodeWithTag("pin-error-text").assertDoesNotExist()
    }

    @Test
    fun `sisa waktu dibacakan tiap 15 detik`() {
        fun terbaca(detik: Int) = rule.onNodeWithContentDescription("PIN terkunci. Coba lagi dalam $detik detik.").assertExists()
        state = awal.copy(lockedSeconds = 58)
        tampilkan()
        terbaca(58)
        state = awal.copy(lockedSeconds = 46)
        terbaca(58)
        state = awal.copy(lockedSeconds = 45)
        terbaca(45)
        state = awal.copy(lockedSeconds = 44)
        terbaca(45)
    }

    @Test
    fun `judul dan Lupa PIN tidak bergeser di status apa pun`() = tidakBergeser()

    @Test
    @Config(qualifiers = "w360dp-h640dp-mdpi")
    fun `judul dan Lupa PIN tidak bergeser di HP kecil dengan huruf besar`() {
        RuntimeEnvironment.setFontScale(1.5f)
        tidakBergeser()
    }

    private fun tidakBergeser() {
        tampilkan()
        val judul = rule.onNodeWithTag("pin-title").getBoundsInRoot().top
        val tautan = rule.onNodeWithTag("pin-forgot-link").getBoundsInRoot().top
        semuaStatus.forEach { (nama, isi) ->
            state = isi
            rule.waitForIdle()
            assertEquals("Judul, $nama", judul.value, rule.onNodeWithTag("pin-title").getBoundsInRoot().top.value, 0.6f)
            assertEquals("Lupa PIN, $nama", tautan.value, rule.onNodeWithTag("pin-forgot-link").getBoundsInRoot().top.value, 0.6f)
        }
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-mdpi")
    fun `muat di HP 360 x 640 tanpa digulir`() = muat(1f)

    @Test
    @Config(qualifiers = "w360dp-h640dp-mdpi")
    fun `muat di HP 360 x 640 dengan huruf 1,3`() = muat(1.3f)

    @Test
    @Config(qualifiers = "w360dp-h640dp-mdpi")
    fun `muat di HP 360 x 640 dengan huruf 1,5`() = muat(1.5f)

    @Test
    @Config(qualifiers = "w640dp-h360dp-land-mdpi")
    fun `muat di HP yang diputar`() = muat(1.3f)

    @Test
    @Config(qualifiers = "w1024dp-h600dp-land-mdpi")
    fun `muat di tablet pendek`() = muat(1.3f)

    @Test
    @Config(qualifiers = "w600dp-h960dp-mdpi")
    fun `muat di tablet tegak kecil`() = muat(1.5f)

    private fun muat(skala: Float) {
        RuntimeEnvironment.setFontScale(skala)
        state = awal.copy(userName = "Raden Mas Bambang Sulistyo Adiputra Kusumaningrat Wijaya")
        tampilkan()
        rule.runOnIdle {
            val insets = WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, 24, 0, 0))
                .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, 48))
                .build()
            ViewCompat.dispatchApplyWindowInsets(checkNotNull(view), insets)
        }
        val layar = rule.onRoot().getBoundsInRoot()
        semuaStatus.forEach { (nama, isi) ->
            state = isi.copy(userName = state.userName)
            rule.waitForIdle()
            rule.onNode(hasScrollAction()).assertDoesNotExist()
            val judul = rule.onNodeWithTag("pin-title").getBoundsInRoot()
            val tombolMenu = rule.onNodeWithTag("pin-user-button").getBoundsInRoot()
            val tautan = rule.onNodeWithTag("pin-forgot-link").getBoundsInRoot()
            val papan = rule.onNodeWithTag("pin-keypad").getBoundsInRoot()
            assertTrue("$nama: judul di bawah menu ($judul, $tombolMenu)", judul.top >= tombolMenu.bottom - 1.dp)
            assertTrue("$nama: menu di bawah status bar", tombolMenu.top >= 24.dp)
            assertTrue("$nama: menu di dalam layar", tombolMenu.right <= layar.right)
            if (papan.left < tautan.right) assertTrue("$nama: Lupa PIN di atas papan ($tautan, $papan)", tautan.bottom <= papan.top + 1.dp)
            assertTrue("$nama: papan di atas tombol navigasi ($papan)", papan.bottom <= layar.bottom - 48.dp)
            ("0123456789".map { "pin-key-$it" } + "pin-key-clear" + "pin-key-backspace").forEach { tag ->
                val tombol = rule.onNodeWithTag(tag).getBoundsInRoot()
                assertTrue("$nama: $tag ${tombol.bottom - tombol.top}", tombol.bottom - tombol.top >= 48.dp)
            }
        }
    }

    private val semuaStatus: List<Pair<String, PinPageState>> = listOf(
        "biasa" to awal,
        "sebagian" to awal.copy(filled = 3),
        "memeriksa" to awal.copy(filled = 6, isChecking = true),
        "benar" to awal.copy(isUnlocked = true),
        "salah" to awal.copy(message = PinPageMessage("PIN salah. Sisa 2 percobaan.", isWrongPin = true)),
        "tanpa internet" to awal.copy(message = PinPageMessage("Tidak ada internet. Coba lagi.")),
        "perlu internet" to awal.copy(message = PinPageMessage("Butuh koneksi untuk membuka kunci")),
        "terkunci" to awal.copy(lockedSeconds = 1_800),
        "mengirim kode" to awal.copy(isSendingCode = true),
    )

    @Test
    fun `hanya PIN yang ditolak server dianggap salah, koneksi dan server bermasalah tidak`() {
        assertEquals(PinPageMessage("PIN salah.", isWrongPin = true), pinErrorMessage("INVALID_PIN", "x"))
        assertEquals(PinPageMessage("PIN salah. Sisa 1 percobaan.", isWrongPin = true), wrongPinMessage(1))
        assertEquals(PinPageMessage("Tidak ada internet. Coba lagi."), pinErrorMessage("NETWORK_UNAVAILABLE", "x"))
        assertEquals(PinPageMessage("Dagara sedang gangguan. Coba lagi sebentar lagi."), pinErrorMessage("HTTP_503", "x"))
        assertEquals(PinPageMessage("Butuh koneksi"), pinErrorMessage("OFFLINE_VERIFIER_EXPIRED", "Butuh koneksi"))
        assertEquals(PinPageMessage("Tunggu 30 detik."), pinErrorMessage("RATE_LIMITED", "Tunggu 30 detik."))
        assertEquals(PinPageMessage("Terjadi kesalahan."), pinErrorMessage(null, "Terjadi kesalahan."))
    }
}
