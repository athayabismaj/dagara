package id.dagara.app.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * `true` selama strip Offline/Online tampil di bawah status bar. Selama itu latar status bar
 * berwarna gelap (`statusOffline`/`statusOnline`), jadi ikon status bar harus terang di semua layar.
 */
val LocalStatusStripVisible = compositionLocalOf { false }

/**
 * Ikon status bar menurut warna di belakangnya: `darkIcons = true` untuk header terang.
 * Selama strip status tampil ikon dipaksa terang. Konfigurasi sebelumnya dikembalikan saat dilepas.
 */
@Composable
internal fun DagaraStatusBarIcons(darkIcons: Boolean) {
    val view = LocalView.current
    if (view.isInEditMode) return
    val effectiveDarkIcons = darkIcons && !LocalStatusStripVisible.current
    DisposableEffect(view, effectiveDarkIcons) {
        val controller = view.insetsController()
        val previous = controller?.isAppearanceLightStatusBars
        controller?.isAppearanceLightStatusBars = effectiveDarkIcons
        onDispose {
            if (controller != null && previous != null) {
                controller.isAppearanceLightStatusBars = previous
            }
        }
    }
}

/**
 * Dipasang oleh host strip status: memaksa ikon status bar terang selama [stripVisible], lalu
 * mengembalikan nilai sebelumnya. Layar yang punya pengatur sendiri ([DagaraSystemBarAppearance],
 * [DagaraStatusBarIcons]) ikut membaca [LocalStatusStripVisible] sehingga hasil akhirnya sama.
 */
@Composable
internal fun StatusStripStatusBarIcons(stripVisible: Boolean) {
    val view = LocalView.current
    if (view.isInEditMode) return
    DisposableEffect(view, stripVisible) {
        if (!stripVisible) return@DisposableEffect onDispose { }
        val controller = view.insetsController()
        val previous = controller?.isAppearanceLightStatusBars
        controller?.isAppearanceLightStatusBars = false
        onDispose {
            if (controller != null && previous != null) {
                controller.isAppearanceLightStatusBars = previous
            }
        }
    }
}

internal fun View.insetsController(): WindowInsetsControllerCompat? {
    val window = context.findStatusBarHostActivity()?.window ?: return null
    return WindowCompat.getInsetsController(window, this)
}

private tailrec fun Context.findStatusBarHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findStatusBarHostActivity()
    else -> null
}
