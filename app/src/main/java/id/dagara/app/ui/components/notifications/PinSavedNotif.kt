package id.dagara.app.ui.components.notifications

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import id.dagara.app.ui.theme.DagaraColorTokens
import kotlinx.coroutines.delay

/**
 * "PIN baru tersimpan" di halaman PIN dan layar kunci, satu-satunya notif yang boleh tampil di sana. Digambar di halaman itu
 * sendiri karena antrean notif diblokir selama PIN belum dimasukkan.
 */
@Composable
fun PinSavedNotif(
    message: String?,
    onShown: () -> Unit,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
) {
    var isVisible by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(message) {
        if (!message.isNullOrBlank()) {
            isVisible = true
            onShown()
        }
    }
    LaunchedEffect(isVisible) {
        if (isVisible) {
            delay(PIN_SAVED.durationMillis)
            isVisible = false
        }
    }
    if (!isVisible) return
    NotifCard(
        notif = PIN_SAVED,
        colors = colors,
        onDismiss = { isVisible = false },
        modifier = modifier
            .statusBarsPadding()
            .padding(start = 12.dp, end = 12.dp, top = if (isTablet) 24.dp else 1.dp)
            .widthIn(max = 400.dp)
            .fillMaxWidth(),
    )
}

internal val PIN_SAVED = Notif(NotifKind.BERHASIL, "PIN baru tersimpan", "Pakai PIN ini untuk membuka kunci")
