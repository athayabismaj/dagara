package id.dagara.app.ui.components.notifications

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned

/** Sisi isi halaman, supaya di tablet notif berada di tengahnya, bukan di atas menu samping atau panel merek. */
@Stable
class NotifContentArea {
    var leftPx by mutableStateOf(0)
    var widthPx by mutableStateOf(0)
    /** Kepala halamannya pendek, mis. Profil: notif 8 dari atas, bukan 24. */
    var isShortHeader by mutableStateOf(false)
}

@Stable
class NotifAnchor {
    private val areas = mutableStateListOf<NotifContentArea>()

    /** Halaman yang terakhir tampil; `null` berarti selebar layar. */
    val area: NotifContentArea? get() = areas.lastOrNull { it.widthPx > 0 }

    fun register(area: NotifContentArea) {
        areas.add(area)
    }

    fun unregister(area: NotifContentArea) {
        areas.remove(area)
    }
}

val LocalNotifAnchor = staticCompositionLocalOf<NotifAnchor?> { null }

/** Dipasang pada isi halaman di samping menu atau panel. */
@Composable
fun Modifier.notifContentArea(isShortHeader: Boolean = false): Modifier {
    val anchor = LocalNotifAnchor.current ?: return this
    val area = remember { NotifContentArea() }
    area.isShortHeader = isShortHeader
    DisposableEffect(anchor, area) {
        anchor.register(area)
        onDispose { anchor.unregister(area) }
    }
    return onGloballyPositioned {
        val bounds = it.boundsInWindow()
        area.leftPx = bounds.left.toInt()
        area.widthPx = bounds.width.toInt()
    }
}
