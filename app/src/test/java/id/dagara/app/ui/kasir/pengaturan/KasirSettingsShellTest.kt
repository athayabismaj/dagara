package id.dagara.app.ui.kasir.pengaturan

import android.app.Application
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import id.dagara.app.ui.kasir.shell.KasirTujuan
import id.dagara.app.ui.kasir.shell.LocalKasirNavigator
import id.dagara.app.ui.settings.pages.SettingsPageFrame
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.LightDagaraColors
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Halaman pengaturan yang dibuka kasir memakai sidebar kasir, bukan halaman lepas. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w1180dp-h820dp-mdpi")
class KasirSettingsShellTest {
    @get:Rule
    val rule = createComposeRule()

    private val dibuka = mutableListOf<KasirTujuan>()

    private fun show(belumDisimpan: Boolean = false) = rule.setContent {
        CompositionLocalProvider(LocalKasirNavigator provides { dibuka += it }) {
            DagaraTheme {
                SettingsPageFrame(
                    title = "Perangkat & printer",
                    sidebar = null,
                    colors = LightDagaraColors,
                    onBack = {},
                    kasir = KasirSettingsUser("Rina", "KASIR") {},
                    hasUnsavedChanges = belumDisimpan,
                ) { Text("isi") }
            }
        }
    }

    @Test
    fun `tablet mendatar menampilkan sidebar dan berpindah langsung`() {
        show()
        rule.onNodeWithTag("kasir-sidebar-full").assertIsDisplayed()

        rule.onNodeWithTag("kasir-sidebar-KASIR").performClick()

        assertEquals(listOf(KasirTujuan.KASIR), dibuka)
    }

    @Test
    @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun `tablet tegak menampilkan rel`() {
        show()
        rule.onNodeWithTag("kasir-sidebar-rail").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun `HP tetap memakai isi penuh`() {
        show()
        rule.onNodeWithTag("kasir-sidebar-rail").assertDoesNotExist()
        rule.onNodeWithTag("settings-back").assertIsDisplayed()
    }

    @Test
    fun `perubahan yang belum disimpan ditanyakan dulu sebelum pindah lewat sidebar`() {
        show(belumDisimpan = true)

        rule.onNodeWithTag("kasir-sidebar-KASIR").performClick()
        rule.onNodeWithTag("settings-discard-dialog").assertIsDisplayed()
        assertEquals(emptyList<KasirTujuan>(), dibuka)

        rule.onNodeWithTag("settings-discard-confirm").performClick()
        assertEquals(listOf(KasirTujuan.KASIR), dibuka)
    }
}
