package id.dagara.app.ui.components.notifications

import androidx.compose.ui.graphics.Color
import id.dagara.app.data.sync.BackendStatus
import id.dagara.app.data.sync.DataSourceStatus
import id.dagara.app.data.sync.OfflineConnectionStatus
import id.dagara.app.data.sync.OfflineStatus

/** Warna titik status pada baris menu Sinkronisasi (gagal → merah, offline/belum terkirim → kuning). */
fun resolveHeaderStatusDotColor(
    offlineStatus: OfflineStatus,
    synced: Boolean,
    onlineColor: Color,
    warningColor: Color,
    errorColor: Color,
): Color = when {
    offlineStatus.failedSyncCount > 0 ||
        offlineStatus.connectionStatus == OfflineConnectionStatus.SYNC_FAILED -> errorColor
    !offlineStatus.isInternetOnline ||
        offlineStatus.backendStatus == BackendStatus.UNREACHABLE ||
        offlineStatus.dataSourceStatus == DataSourceStatus.LOCAL_ONLY ||
        !synced -> warningColor
    else -> onlineColor
}
