package id.dagara.app.ui.dashboard.owner

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import id.dagara.app.ui.components.notifications.LocalNotifCenter
import id.dagara.app.ui.components.notifications.Notif
import id.dagara.app.ui.components.notifications.NotifAction
import id.dagara.app.ui.components.notifications.NotifKind

/**
 * Notif setelah pelanggan, supplier, atau pengguna diaktifkan lagi. Tombol "Batalkan" ikut hilang bila halamannya
 * ditinggalkan, karena tanpa halaman itu tombolnya tidak melakukan apa-apa.
 */
@Composable
internal fun ReactivatedNotif(
    isReactivated: Boolean,
    title: String,
    name: String?,
    canUndo: Boolean,
    onUndo: () -> Unit,
    onShown: () -> Unit,
) {
    val center = LocalNotifCenter.current
    val currentUndo by rememberUpdatedState(onUndo)
    var posted by remember { mutableStateOf<Notif?>(null) }
    LaunchedEffect(isReactivated) {
        if (!isReactivated) return@LaunchedEffect
        val action = if (canUndo) NotifAction("Batalkan") { currentUndo() } else null
        val notif = Notif(NotifKind.BERHASIL, title, name, action)
        posted = notif
        center?.show(notif)
        onShown()
    }
    DisposableEffect(center) {
        onDispose { posted?.let { center?.retract(it) } }
    }
}
