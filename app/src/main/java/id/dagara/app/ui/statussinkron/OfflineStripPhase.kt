package id.dagara.app.ui.statussinkron

import id.dagara.app.data.sync.BackendStatus
import id.dagara.app.data.sync.OfflineStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged

/** Keadaan strip di bawah status bar. */
enum class OfflineStripPhase {
    /** Lancar: tidak ada strip, status bar menyatu dengan header. */
    HIDDEN,

    /** Tidak ada koneksi (sudah bertahan [OFFLINE_DELAY_MILLIS]). */
    OFFLINE,

    /** Baru tersambung lagi: "Online" selama [ONLINE_HOLD_MILLIS], lalu strip naik. */
    ONLINE,
}

internal const val OFFLINE_DELAY_MILLIS = 2_000L
internal const val ONLINE_HOLD_MILLIS = 2_000L

/**
 * Offline untuk strip: perangkat tanpa internet atau server tidak terjangkau. Mode data lokal
 * (`OFFLINE_ONLY`) bukan putus koneksi, jadi tidak menampilkan strip.
 */
fun OfflineStatus.isOfflineForStrip(): Boolean =
    !isInternetOnline || backendStatus == BackendStatus.UNREACHABLE

/**
 * Mengubah aliran "sedang offline" menjadi fase strip:
 * - Offline baru ditampilkan setelah bertahan [offlineDelayMillis] (putus sesaat tidak membuat strip berkedip).
 * - Online lagi setelah strip tampil: [OfflineStripPhase.ONLINE] selama [onlineHoldMillis], lalu disembunyikan.
 * - Offline lagi selagi "Online" masih tampil: langsung kembali ke Offline (strip sudah terlihat).
 */
fun offlineStripPhases(
    isOffline: Flow<Boolean>,
    offlineDelayMillis: Long = OFFLINE_DELAY_MILLIS,
    onlineHoldMillis: Long = ONLINE_HOLD_MILLIS,
): Flow<OfflineStripPhase> = channelFlow {
    var current = OfflineStripPhase.HIDDEN
    suspend fun emit(phase: OfflineStripPhase) {
        current = phase
        send(phase)
    }
    send(current)
    isOffline.distinctUntilChanged().collectLatest { offline ->
        if (offline) {
            if (current == OfflineStripPhase.HIDDEN) delay(offlineDelayMillis)
            emit(OfflineStripPhase.OFFLINE)
        } else {
            when (current) {
                OfflineStripPhase.OFFLINE -> {
                    emit(OfflineStripPhase.ONLINE)
                    delay(onlineHoldMillis)
                    emit(OfflineStripPhase.HIDDEN)
                }
                OfflineStripPhase.ONLINE -> {
                    delay(onlineHoldMillis)
                    emit(OfflineStripPhase.HIDDEN)
                }
                OfflineStripPhase.HIDDEN -> Unit
            }
        }
    }
}.distinctUntilChanged()
