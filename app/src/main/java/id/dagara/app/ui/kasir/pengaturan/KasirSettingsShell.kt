package id.dagara.app.ui.kasir.pengaturan

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import id.dagara.app.ui.kasir.shell.KasirMenu
import id.dagara.app.ui.kasir.shell.KasirShell
import id.dagara.app.ui.kasir.shell.LocalKasirNavigator
import id.dagara.app.ui.theme.DagaraColorTokens

/** Kasir yang sedang membuka halaman pengaturan. */
@Immutable
internal data class KasirSettingsUser(val name: String, val role: String, val onLogout: () -> Unit)

/**
 * Sidebar kasir di sekeliling halaman pengaturan. Pindah halaman lewat sidebar melewati [leave], supaya
 * perubahan yang belum disimpan tidak hilang tanpa bertanya.
 */
@Composable
internal fun KasirSettingsShell(
    user: KasirSettingsUser,
    colors: DagaraColorTokens,
    leave: (() -> Unit) -> Unit = { it() },
    content: @Composable () -> Unit,
) {
    val open = LocalKasirNavigator.current
    CompositionLocalProvider(LocalKasirNavigator provides open?.let { go -> { tujuan -> leave { go(tujuan) } } }) {
        KasirShell(
            userName = user.name,
            role = user.role,
            activeMenu = KasirMenu.PENGATURAN,
            lockKey = "pengaturan",
            onLogout = user.onLogout,
            colors = colors,
        ) { content() }
    }
}
