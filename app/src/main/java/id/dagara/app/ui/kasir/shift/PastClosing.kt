package id.dagara.app.ui.kasir.shift

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import id.dagara.app.data.hours.ShopHours
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.delay

internal const val PAST_CLOSING_TEXT = "Sudah lewat jam tutup. Jangan lupa tutup shift."

/** Diperiksa tiap menit selama layarnya terlihat; kasir bisa berada di halaman yang sama saat jam tutup lewat. */
@Composable
internal fun rememberPastClosing(hours: ShopHours, openedAt: String?): Boolean {
    var isPastClosing by remember(hours, openedAt) { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(hours, openedAt, lifecycle) {
        val opened = openedAt?.toInstantOrNull() ?: return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                isPastClosing = hours.isPastClosing(opened)
                delay(1.minutes)
            }
        }
    }
    return isPastClosing
}
