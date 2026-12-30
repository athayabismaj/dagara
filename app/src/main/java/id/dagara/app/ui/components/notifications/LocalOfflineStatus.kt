package id.dagara.app.ui.components.notifications

import androidx.compose.runtime.staticCompositionLocalOf
import id.dagara.app.data.sync.OfflineStatus

/** Keadaan sambungan dan antrean kirim, disediakan di akar aplikasi. */
val LocalOfflineStatus = staticCompositionLocalOf { OfflineStatus() }
