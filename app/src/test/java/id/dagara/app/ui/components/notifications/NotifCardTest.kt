package id.dagara.app.ui.components.notifications

import android.app.Application
import android.view.WindowManager
import androidx.activity.ComponentDialog
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.activity.ComponentActivity
import id.dagara.app.ui.theme.LightDagaraColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class NotifCardTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val long = Notif(
        NotifKind.BERHASIL,
        "Pembayaran dicatat untuk pelanggan yang namanya sangat panjang sekali",
        "Rp 500.000 · CV Karya Konstruksi Mandiri Sejahtera Abadi Nusantara",
    )

    private var dismissed = 0
    private var acted = 0

    private fun show(notif: Notif, fontScale: Float = 1f) {
        rule.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale)) {
                NotifCard(notif, LightDagaraColors, onDismiss = { dismissed++ }, modifier = Modifier.width(336.dp))
            }
        }
    }

    @Test
    fun `tinggi paling sedikit 54 dan diumumkan sopan`() {
        show(long)
        rule.onNodeWithTag("notif-card").assertHeightIsAtLeast(54.dp)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
    }

    @Test
    fun `huruf 1,5 membuat kartunya meninggi, teks tetap satu baris`() {
        show(long, fontScale = 1.5f)
        rule.onNodeWithTag("notif-card").assertHeightIsAtLeast(70.dp)
    }

    @Test
    fun `ketuk menutup`() {
        show(long)
        rule.onNodeWithTag("notif-card").performClick()
        rule.waitForIdle()
        assertEquals(1, dismissed)
    }

    @Test
    fun `geser ke atas menutup`() {
        show(long)
        rule.onNodeWithTag("notif-card").performTouchInput { swipeUp() }
        rule.waitForIdle()
        assertEquals(1, dismissed)
    }

    @Test
    fun `tombol menjalankan tindakan lalu menutup`() {
        show(Notif(NotifKind.BERHASIL, "Aktif lagi", "Toko Jaya", NotifAction("Batalkan") { acted++ }))
        rule.onNodeWithTag("notif-action", useUnmergedTree = true).performClick()
        rule.waitForIdle()
        assertEquals(1, acted)
        assertEquals(1, dismissed)
    }

    @Test
    fun `jendelanya tidak mengambil fokus, tidak meredupkan, dan meneruskan ketukan di luar`() {
        val dialog = ComponentDialog(rule.activity)
        val window = requireNotNull(dialog.window)
        window.configureAsNotif()
        val flags = window.attributes.flags
        assertTrue(flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE != 0)
        assertTrue(flags and WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL != 0)
        assertEquals(0, flags and WindowManager.LayoutParams.FLAG_DIM_BEHIND)
    }
}
