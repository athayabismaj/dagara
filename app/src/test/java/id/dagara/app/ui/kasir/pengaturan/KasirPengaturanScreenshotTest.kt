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
import id.dagara.app.ui.help.HelpContent
import id.dagara.app.ui.help.previewSupportInfo
import id.dagara.app.ui.kasir.shell.KasirSidebarSignals
import id.dagara.app.ui.kasir.shell.KasirSyncNotice
import id.dagara.app.ui.kasir.shell.KasirSyncStatus
import id.dagara.app.ui.settings.ProfileScreen
import id.dagara.app.ui.settings.ProfileScreenUiModel
import id.dagara.app.ui.settings.assertCompactRows
import id.dagara.app.ui.settings.assertGroupTitlesAreHeadings
import id.dagara.app.ui.settings.assertNotCut
import id.dagara.app.ui.settings.pages.SettingsPageFrame
import id.dagara.app.ui.sync.SyncPageContent
import id.dagara.app.ui.sync.previewSyncState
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
        (KasirPengaturanItem.entries - KasirPengaturanItem.KELUAR).forEach { rule.onNodeWithTag("kasir-pengaturan-${it.name}").performScrollTo().performClick() }
        assertEquals(KasirPengaturanItem.entries.mapNotNull { it.route }, dibuka)
        rule.onNodeWithTag("kasir-pengaturan-KELUAR").performScrollTo().assertIsDisplayed()
        rule.assertGroupTitlesAreHeadings("Operasional", "Akun", "Aplikasi")
        rule.assertCompactRows(*KasirPengaturanItem.entries.map { "kasir-pengaturan-${it.name}" }.toTypedArray())
    }

    @Test
    fun `huruf besar tidak memotong nama menu`() {
        rule.potretKasir(
            "pengaturan_huruf_besar", ukuran, layar, gelap,
            KasirSidebarSignals(outletName = "Pusat", device = DevicePreferences(), unsentCount = 3, sync = KasirSyncNotice("Belum terkirim (3)", KasirSyncStatus.BELUM_TERKIRIM)),
            skalaHuruf = 1.5f,
        ) { KasirPengaturanRoute(kasir, onBack = {}, onOpen = {}, onLogout = {}) }

        KasirPengaturanItem.entries.forEach { rule.assertNotCut(it.title) }
    }

    @Test
    fun `bantuan dan info`() {
        rule.potretKasir("bantuan", ukuran, layar, gelap) { colors ->
            SettingsPageFrame("Bantuan & info", sidebar = null, colors = colors, onBack = {}, kasir = pengguna) {
                HelpContent("1.0.0", previewSupportInfo, true, "6281234567890", null, colors, isOwner = false, onSetupGuideClick = null, onWhatsAppClick = {})
            }
        }
        rule.onNodeWithTag("help-copy").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun sinkronisasi() = rule.potretKasir("sinkronisasi", ukuran, layar, gelap) { colors ->
        SettingsPageFrame("Sinkronisasi", sidebar = null, colors = colors, onBack = {}, kasir = pengguna) {
            SyncPageContent(previewSyncState, colors, {}, {}, {}, { _, _ -> }, onOpenReviews = null)
        }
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
