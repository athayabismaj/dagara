package id.dagara.app.ui.kasir.pengaturan

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import id.dagara.app.data.local.database.DevicePreferences
import id.dagara.app.data.session.SessionUser
import id.dagara.app.navigation.AppRoute
import id.dagara.app.ui.help.AboutContent
import id.dagara.app.ui.help.HelpContent
import id.dagara.app.ui.help.SupportContact
import id.dagara.app.ui.help.previewSupportInfo
import id.dagara.app.ui.kasir.shell.KasirSidebarSignals
import id.dagara.app.ui.kasir.shell.KasirSyncNotice
import id.dagara.app.ui.kasir.shell.KasirSyncStatus
import id.dagara.app.ui.settings.ProfileScreen
import id.dagara.app.ui.settings.ProfileScreenUiModel
import id.dagara.app.ui.settings.pages.SettingsPageFrame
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
internal class KasirPengaturanScreenshotTest(private val ukuran: String, private val layar: String, private val gelap: Boolean) {
    @get:Rule
    val rule = createComposeRule()

    private val kasir = SessionUser(userId = "k-1", name = "Budi Santoso", role = "KASIR", isActive = true)
    private val pengguna = KasirSettingsUser("Budi Santoso", "KASIR") {}

    @Test
    fun `semua baris terlihat dan membuka halamannya`() {
        val dibuka = mutableListOf<AppRoute>()
        rule.potretKasir(
            "pengaturan", ukuran, layar, gelap,
            KasirSidebarSignals(outletName = "Pusat", isPrinterConfigured = false, device = DevicePreferences(), unsentCount = 3, sync = KasirSyncNotice("Belum terkirim (3)", KasirSyncStatus.BELUM_TERKIRIM)),
        ) { KasirPengaturanRoute(kasir, onBack = {}, onOpen = { dibuka += it }, onLogout = {}) }

        rule.onNodeWithText("Belum diatur").assertIsDisplayed()
        KasirPengaturanItem.entries.forEach { rule.onNodeWithTag("kasir-pengaturan-${it.name}").performScrollTo().performClick() }
        assertEquals(KasirPengaturanItem.entries.map { it.route }, dibuka)
    }

    @Test
    fun `bantuan dan tentang menjadi satu halaman`() {
        rule.potretKasir("bantuan", ukuran, layar, gelap) { colors ->
            SettingsPageFrame("Bantuan", sidebar = null, colors = colors, onBack = {}, kasir = pengguna) {
                HelpContent(previewSupportInfo, SupportContact("6281234567890", "bantuan@contoh.id"), null, colors, {}, null, showLostPhoneTip = false, {}, {})
                AboutContent("1.0.0", colors, storeName = "Toko Bangunan Demo · Pusat", terminalCode = "04")
            }
        }
        rule.onNodeWithTag("help-lost-phone").assertDoesNotExist()
        rule.onNodeWithTag("about-version").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Toko Bangunan Demo · Pusat").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun profil() = rule.potretKasir("profil", ukuran, layar, gelap) { colors ->
        KasirSettingsShell(pengguna, colors) {
            ProfileScreen(
                model = ProfileScreenUiModel("Budi Santoso", "KASIR", username = "budi", storeName = "Toko Bangunan Demo"),
                onBack = {}, onEditProfileClick = null, onChangePasswordClick = {}, onChangePinClick = {}, onLogoutClick = {},
                colors = colors,
            )
        }
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0} gelap={2}")
        fun ukuran() = ukuranKasir
    }
}
