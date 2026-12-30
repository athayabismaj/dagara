package id.dagara.app.ui.auth.pin

import android.app.Application
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import id.dagara.app.ui.auth.ForgotPinContent
import id.dagara.app.ui.auth.ForgotPinStep
import id.dagara.app.ui.auth.ForgotPinUiState
import id.dagara.app.ui.theme.DagaraTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Lupa PIN di HP kecil, juga saat papan ketik HP terbuka. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w360dp-h640dp-mdpi")
class PinRecoveryLayoutTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private var state by mutableStateOf(ForgotPinUiState(isActive = true, maskedEmail = "h•••@usaha.id", resendRemainingSeconds = 5))
    private var view: View? = null

    private fun tampilkan(skala: Float = 1f) {
        rule.setContent {
            view = LocalView.current
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, skala)) {
                DagaraTheme {
                    ForgotPinContent(
                        state = state,
                        onCodeDigitsChanged = { state = state.copy(codeDigits = it) },
                        onSubmitCode = {},
                        onResendCode = {},
                        onNewPinDigitsChanged = { state = state.copy(newPinDigits = it) },
                        onConfirmPinDigitsChanged = { state = state.copy(confirmPinDigits = it) },
                        onSubmitNewPin = {},
                        onBackToPin = {},
                    )
                }
            }
        }
        papanKetik(0)
    }

    private fun papanKetik(tinggi: Int) {
        rule.runOnUiThread {
            val insets = WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, 24, 0, 0))
                .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, 24))
                .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, tinggi))
                .setVisible(WindowInsetsCompat.Type.ime(), tinggi > 0)
                .build()
            ViewCompat.dispatchApplyWindowInsets(checkNotNull(view), insets)
        }
        rule.waitForIdle()
    }

    private fun bawah(tag: String) = rule.onNodeWithTag(tag).getBoundsInRoot().bottom
    private fun atas(tag: String) = rule.onNodeWithTag(tag).getBoundsInRoot().top

    @Test
    fun `papan ketik terbuka, kotak kode dan tombol Lanjut tetap terlihat`() = kodeTerlihat(1f)

    @Test
    fun `papan ketik terbuka dengan huruf 1,5, kotak kode tetap terlihat`() = kodeTerlihat(1.5f)

    private fun kodeTerlihat(skala: Float) {
        tampilkan(skala)
        rule.onNodeWithTag("forgot-pin-otp-0").performClick()
        papanKetik(PAPAN_KETIK)
        rule.onNodeWithTag("forgot-pin-otp-0").assertIsFocused().assertIsDisplayed()
        assertTrue("Kotak kode tertutup papan ketik", bawah("forgot-pin-otp") <= BATAS)
        assertTrue("Tombol Lanjut tertutup papan ketik", bawah("forgot-pin-code-submit") <= BATAS)
        rule.onNodeWithTag("forgot-pin-back").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `papan ketik terbuka, kolom ulangi dan tombol Simpan PIN tetap terlihat`() = pinBaruTerlihat(1f)

    @Test
    fun `papan ketik terbuka dengan huruf 1,5, kolom ulangi tetap terlihat`() = pinBaruTerlihat(1.5f)

    private fun pinBaruTerlihat(skala: Float) {
        state = state.copy(step = ForgotPinStep.NEW_PIN)
        tampilkan(skala)
        rule.onNodeWithTag("forgot-pin-new-0").performClick()
        papanKetik(PAPAN_KETIK)
        assertTrue("PIN baru tertutup papan ketik", bawah("forgot-pin-new") <= BATAS)
        rule.onNodeWithTag("forgot-pin-confirm-0").performClick()
        rule.waitForIdle()
        assertTrue("Ulangi PIN baru tertutup papan ketik", bawah("forgot-pin-confirm") <= BATAS)
        assertTrue("Ulangi PIN baru tertutup status bar", atas("forgot-pin-confirm") >= 24.dp)
        assertTrue("Tombol Simpan PIN tertutup papan ketik", bawah("forgot-pin-submit") <= BATAS)
    }

    @Test
    fun `tanpa papan ketik kedua langkah muat, dan logo serta penanda langkah satu baris`() {
        tampilkan()
        rule.onNodeWithText("Langkah 1 dari 2").assertIsDisplayed()
        assertEquals(atas("pin-logo").value, atas("forgot-password-step-indicator").value, 6f)
        assertTrue(bawah("forgot-pin-back") <= 616.dp)
        state = state.copy(step = ForgotPinStep.NEW_PIN)
        rule.waitForIdle()
        rule.onNodeWithText("Langkah 2 dari 2").assertIsDisplayed()
        assertTrue(bawah("forgot-pin-back") <= 616.dp)
    }

    @Test
    fun `tombol Lanjut tidak bergeser saat hitung mundur kirim ulang habis`() {
        tampilkan()
        val semula = atas("forgot-pin-code-submit")
        state = state.copy(resendRemainingSeconds = 0)
        rule.waitForIdle()
        rule.onNodeWithTag("forgot-pin-resend-button").assertIsDisplayed()
        assertEquals(semula, atas("forgot-pin-code-submit"))
    }

    private companion object {
        const val PAPAN_KETIK = 280
        val BATAS = 360.dp
    }
}
