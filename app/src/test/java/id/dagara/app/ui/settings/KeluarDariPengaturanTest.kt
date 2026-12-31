package id.dagara.app.ui.settings

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import id.dagara.app.data.sync.OfflineStatus
import id.dagara.app.ui.auth.LocalSignOut
import id.dagara.app.ui.components.notifications.LocalOfflineStatus
import id.dagara.app.ui.dashboard.owner.OwnerSettingsScreen
import id.dagara.app.ui.dashboard.owner.sampleOwnerSettingsUiState
import id.dagara.app.ui.kasir.pengaturan.KasirPengaturanItem
import id.dagara.app.ui.kasir.pengaturan.KasirPengaturanScreen
import id.dagara.app.ui.kasir.shell.KasirSidebarSignals
import id.dagara.app.ui.theme.DagaraTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Baris Keluar memakai konfirmasi dan jalan keluar yang sama dengan menu lain. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h844dp-mdpi")
class KeluarDariPengaturanTest {
    @get:Rule
    val rule = createComposeRule()

    private var signOuts = 0

    private fun show(belumTerkirim: Int = 0, content: @Composable () -> Unit) = rule.setContent {
        DagaraTheme {
            CompositionLocalProvider(
                LocalSignOut provides { signOuts++ },
                LocalOfflineStatus provides OfflineStatus(pendingSyncCount = belumTerkirim),
                content = content,
            )
        }
    }

    private fun periksa(baris: String) {
        rule.onNodeWithTag(baris).performScrollTo().performClick()
        rule.onNodeWithTag("profile-logout-dialog").assertIsDisplayed()
        rule.onNodeWithText("Ada 3 data belum terkirim.", substring = true).assertIsDisplayed()
        rule.onNodeWithTag("profile-logout-cancel").performClick()
        rule.onNodeWithTag("profile-logout-dialog").assertDoesNotExist()
        assertEquals("Batal tidak mengeluarkan akun", 0, signOuts)

        rule.onNodeWithTag(baris).performScrollTo().performClick()
        rule.onNodeWithTag("account-confirm-logout").performClick()
        assertEquals(1, signOuts)
    }

    @Test
    fun `pemilik diingatkan data belum terkirim sebelum keluar`() {
        show(belumTerkirim = 3) { OwnerSettingsScreen(state = sampleOwnerSettingsUiState()) }
        periksa("owner-settings-item-LOGOUT")
    }

    @Test
    fun `kasir diingatkan data belum terkirim sebelum keluar`() {
        show(belumTerkirim = 3) {
            KasirPengaturanScreen(KasirPengaturanItem.entries, KasirSidebarSignals(), "Rina", onBack = {}, onOpen = {})
        }
        periksa("kasir-pengaturan-KELUAR")
    }
}
