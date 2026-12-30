package id.dagara.app.ui.components.notifications

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState

/**
 * Mengirim [message] sebagai notif tepat sekali lalu memanggil [onShown] supaya state-nya dikosongkan. Karena state-nya
 * langsung habis, notif tidak muncul ulang setelah HP diputar atau aplikasi dipulihkan.
 */
@Composable
fun <T : Any> NotifOnce(message: T?, onShown: () -> Unit, notif: (T) -> Notif?) {
    val center = LocalNotifCenter.current
    val currentOnShown by rememberUpdatedState(onShown)
    val currentNotif by rememberUpdatedState(notif)
    LaunchedEffect(message) {
        val value = message ?: return@LaunchedEffect
        currentNotif(value)?.let { center?.show(it) }
        currentOnShown()
    }
}
