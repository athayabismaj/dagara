package id.dagara.app.ui.produk.shared

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import id.dagara.app.ui.settings.ProfileToastBanner
import id.dagara.app.ui.settings.ProfileToastState
import id.dagara.app.ui.settings.ProfileToastTone
import id.dagara.app.ui.theme.DagaraColorTokens

/** Pesan singkat di atas halaman Produk (Daftar dan Detail). */
@Composable
internal fun BoxScope.ProdukToast(
    toast: ProfileToastState?,
    isTablet: Boolean,
    reduceMotion: Boolean,
    colors: DagaraColorTokens,
    testTag: String,
    onConsume: () -> Unit,
) = ProfileToastBanner(
    toast = toast,
    onDismiss = onConsume,
    colors = colors,
    reduceMotion = reduceMotion,
    testTag = testTag,
    modifier = Modifier
        .align(Alignment.TopCenter)
        .statusBarsPadding()
        .padding(top = if (isTablet) 16.dp else 8.dp, start = 16.dp, end = 16.dp),
)

/** Pesan berhasil dari layar yang baru ditutup, mis. Edit harga. */
@Composable
internal fun rememberSavedToast(message: String?): ProfileToastState? = remember(message) {
    message?.let { ProfileToastState(id = SAVED_TOAST_ID, message = it, tone = ProfileToastTone.SUCCESS) }
}

private const val SAVED_TOAST_ID = -1L
