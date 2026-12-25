package id.dagara.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf

/** Hak akses efektif sesi yang sedang masuk; `null` di pratinjau dan test tampilan. */
internal val LocalEffectiveCapabilities = staticCompositionLocalOf<Set<String>?> { null }

/** Sumber izin untuk menu dan tombol, sama dengan yang dipakai [AppRouteAccessPolicy] untuk menjaga halaman. */
@Composable
internal fun effectiveCapabilitiesFor(role: String?): Set<String> =
    LocalEffectiveCapabilities.current ?: AppAccessPolicy.defaultCapabilitiesForRole(role)
