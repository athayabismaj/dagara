package id.dagara.app.ui.auth

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import id.dagara.app.DagaraApplication
import id.dagara.app.data.local.isolation.TenantLocalIsolationManager.TenantBlockingSummary
import id.dagara.app.data.sync.runSuspendCatching
import id.dagara.app.ui.components.notifications.LocalOfflineStatus
import id.dagara.app.ui.settings.ProfileLogoutConfirmDialog
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.rememberDagaraColors

/** Keluar dari HP ini: sesi dicabut di server lalu kembali ke halaman masuk. `null` di pratinjau dan test tampilan. */
internal val LocalSignOut = staticCompositionLocalOf<(() -> Unit)?> { null }

/**
 * Satu-satunya konfirmasi keluar akun, dipakai dari semua menu. Selalu mengingatkan shift yang masih buka
 * dan data yang belum terkirim, termasuk milik kasir lain di HP ini.
 */
@Composable
internal fun LogoutConfirmation(
    onDismiss: () -> Unit,
    onLogout: () -> Unit,
    isBusy: Boolean = false,
    colors: DagaraColorTokens = rememberDagaraColors(),
) {
    val container = (LocalContext.current.applicationContext as? DagaraApplication)?.appContainer
    val offlineStatus = LocalOfflineStatus.current
    val signOut = LocalSignOut.current ?: onLogout
    var summary by remember { mutableStateOf(TenantBlockingSummary()) }
    LaunchedEffect(container) {
        if (container != null) {
            summary = runSuspendCatching {
                container.tenantLocalIsolationManager.readBlockingSummary(container.sessionManager.resolveOwnerUserId())
            }.getOrDefault(TenantBlockingSummary())
        }
    }
    ProfileLogoutConfirmDialog(
        isBusy = isBusy,
        onDismiss = { if (!isBusy) onDismiss() },
        onConfirm = {
            onDismiss()
            signOut()
        },
        colors = colors,
        hasActiveShift = summary.openCashSessionsCount > 0,
        unsyncedDataCount = maxOf(
            summary.unsyncedDataCount,
            offlineStatus.totalSyncBadgeCount + offlineStatus.otherUsersPendingSyncCount,
        ),
    )
}

/** Pesan sebelum mengakhiri semua sesi akun ini. [unsentCount] = data belum terkirim di HP ini. */
internal fun logoutAllDevicesMessage(unsentCount: Int): String = buildString {
    append("Semua HP yang masuk ke akun ini, termasuk HP ini, harus masuk lagi. ")
    append("HP lain mungkin masih menyimpan transaksi yang belum terkirim. ")
    append("Datanya tidak terhapus dan bisa dikirim setelah kasirnya masuk lagi di HP itu.")
    if (unsentCount > 0) append(" HP ini punya $unsentCount data belum terkirim. Sebaiknya kirim dulu.")
}
