package id.dagara.app.ui.components.notifications

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay

private const val COPIED_MILLIS = 1_500L

/** "Disalin": tulisan atau ikon tombol salin berubah sebentar, tanpa pop up notif. */
@Stable
class CopiedFlag {
    var isCopied by mutableStateOf(false)
        private set
    internal var taps by mutableIntStateOf(0)
        private set

    fun mark() {
        isCopied = true
        taps++
    }

    internal fun clear() {
        isCopied = false
    }
}

@Composable
fun rememberCopiedFlag(): CopiedFlag {
    val flag = remember { CopiedFlag() }
    LaunchedEffect(flag.taps) {
        if (flag.taps == 0) return@LaunchedEffect
        delay(COPIED_MILLIS)
        flag.clear()
    }
    return flag
}
