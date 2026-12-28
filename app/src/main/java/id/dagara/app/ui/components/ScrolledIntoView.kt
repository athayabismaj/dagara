package id.dagara.app.ui.components

import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier

/** Digulir ke layar begitu muncul, untuk kabar yang harus terbaca walau pengguna sedang berada di bagian lain. */
@Composable
internal fun Modifier.scrolledIntoView(): Modifier {
    val position = remember { BringIntoViewRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos {} // Letaknya baru diketahui setelah digambar.
        position.bringIntoView()
    }
    return bringIntoViewRequester(position)
}
